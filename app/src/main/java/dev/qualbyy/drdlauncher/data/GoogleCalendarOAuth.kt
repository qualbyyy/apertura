package dev.qualbyy.drdlauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Zero-dependency Google Calendar OAuth 2.0 (PKCE + Custom URI scheme redirect) & REST v3 client.
 * Tokens are stored encrypted using Android Keystore (KeystoreCrypto).
 */
class GoogleCalendarOAuth(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("drd_gcal_oauth", Context.MODE_PRIVATE)

    fun getClientId(): String = prefs.getString("client_id", "") ?: ""

    fun setClientId(clientId: String) {
        prefs.edit().putString("client_id", clientId.trim()).apply()
    }

    fun isConnected(): Boolean = getDecrypted("refresh_token").isNotBlank() ||
        (getDecrypted("access_token").isNotBlank() && System.currentTimeMillis() < prefs.getLong("expires_at", 0L))

    fun getAccountEmail(): String = prefs.getString("account_email", "") ?: ""

    fun disconnect() {
        prefs.edit()
            .remove("access_token_enc")
            .remove("refresh_token_enc")
            .remove("expires_at")
            .remove("account_email")
            .remove("pkce_verifier")
            .apply()
    }

    /** Launches system browser with PKCE authorization URL. Returns false if clientId is empty. */
    fun buildAuthIntent(): Intent? {
        val clientId = getClientId().trim()
        if (clientId.isEmpty()) return null
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        prefs.edit().putString("pkce_verifier", verifier).apply()

        val authUri = Uri.Builder()
            .scheme("https")
            .authority("accounts.google.com")
            .path("/o/oauth2/v2/auth")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
        return Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Handles `dev.qualbyy.drdlauncher://oauth2redirect?code=...` redirect URI. */
    suspend fun handleRedirectUri(uri: Uri): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val err = uri.getQueryParameter("error")
            if (!err.isNullOrBlank()) error("OAuth: $err")
            val code = uri.getQueryParameter("code") ?: error("Missing authorization code")
            val verifier = prefs.getString("pkce_verifier", "") ?: error("Missing PKCE verifier")
            val clientId = getClientId()
            require(clientId.isNotBlank()) { "Missing OAuth Client ID" }

            val form = formEncode(
                mapOf(
                    "code" to code,
                    "client_id" to clientId,
                    "redirect_uri" to REDIRECT_URI,
                    "grant_type" to "authorization_code",
                    "code_verifier" to verifier
                )
            )
            val resp = httpPostForm("https://oauth2.googleapis.com/token", form)
            saveTokenResponse(JSONObject(resp))
            prefs.edit().remove("pkce_verifier").apply()
            true
        }
    }

    suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
        val current = getDecrypted("access_token")
        val expiresAt = prefs.getLong("expires_at", 0L)
        if (current.isNotBlank() && System.currentTimeMillis() < expiresAt - 60_000L) {
            return@withContext current
        }
        val refresh = getDecrypted("refresh_token")
        val clientId = getClientId()
        if (refresh.isBlank() || clientId.isBlank()) return@withContext null
        runCatching {
            val form = formEncode(
                mapOf(
                    "client_id" to clientId,
                    "refresh_token" to refresh,
                    "grant_type" to "refresh_token"
                )
            )
            val resp = httpPostForm("https://oauth2.googleapis.com/token", form)
            saveTokenResponse(JSONObject(resp))
            getDecrypted("access_token").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun fetchEvents(rangeStartMs: Long, rangeEndMs: Long): Result<List<CalendarEvent>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = getValidAccessToken() ?: error("Not authorized")
                val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val timeMin = URLEncoder.encode(isoFmt.format(Date(rangeStartMs)), "UTF-8")
                val timeMax = URLEncoder.encode(isoFmt.format(Date(rangeEndMs)), "UTF-8")
                val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events" +
                    "?singleEvents=true&orderBy=startTime&maxResults=120" +
                    "&timeMin=$timeMin&timeMax=$timeMax"
                val raw = httpGetAuth(url, token)
                parseGoogleEventsJson(raw)
            }
        }

    suspend fun createEvent(
        title: String,
        startMs: Long,
        endMs: Long,
        allDay: Boolean,
        location: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getValidAccessToken() ?: error("Not authorized")
            val body = JSONObject().apply {
                put("summary", title.trim())
                if (location.isNotBlank()) put("location", location.trim())
                if (allDay) {
                    val dFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    put("start", JSONObject().put("date", dFmt.format(Date(startMs))))
                    put("end", JSONObject().put("date", dFmt.format(Date(maxOf(endMs, startMs + 86_400_000L)))))
                } else {
                    val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    put("start", JSONObject().put("dateTime", isoFmt.format(Date(startMs))))
                    put("end", JSONObject().put("dateTime", isoFmt.format(Date(maxOf(endMs, startMs + 3_600_000L)))))
                }
            }
            val conn = (URL("https://www.googleapis.com/calendar/v3/calendars/primary/events")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                true
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun saveTokenResponse(obj: JSONObject) {
        val access = obj.optString("access_token", "")
        val refresh = obj.optString("refresh_token", "")
        val expiresIn = obj.optLong("expires_in", 3600L)
        val ed = prefs.edit()
        if (access.isNotBlank()) {
            ed.putString("access_token_enc", KeystoreCrypto.encrypt(access))
            ed.putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L)
        }
        if (refresh.isNotBlank()) {
            ed.putString("refresh_token_enc", KeystoreCrypto.encrypt(refresh))
        }
        ed.apply()
    }

    private fun getDecrypted(key: String): String {
        val enc = prefs.getString("${key}_enc", "") ?: ""
        if (enc.isBlank()) return ""
        return KeystoreCrypto.decrypt(enc)
    }

    private fun formEncode(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    private fun httpPostForm(urlStr: String, body: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("HTTP $code: ${text.take(120)}")
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetAuth(urlStr: String, token: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val REDIRECT_URI = "dev.qualbyy.drdlauncher://oauth2redirect"
        private const val SCOPE = "https://www.googleapis.com/auth/calendar.events"

        fun parseGoogleEventsJson(raw: String): List<CalendarEvent> {
            val root = JSONObject(raw)
            val items = root.optJSONArray("items") ?: return emptyList()
            val out = mutableListOf<CalendarEvent>()
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val isoZ = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val isoOff = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)

            fun parseIso(s: String): Long? =
                runCatching { isoOff.parse(s)?.time }.getOrNull()
                    ?: runCatching { isoZ.parse(s)?.time }.getOrNull()

            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                if (o.optString("status") == "cancelled") continue
                val startObj = o.optJSONObject("start") ?: continue
                val endObj = o.optJSONObject("end")
                val dateOnly = startObj.optString("date", "")
                val allDay = dateOnly.isNotBlank()
                val startMs = if (allDay) {
                    runCatching { dateFmt.parse(dateOnly)?.time }.getOrNull()
                } else {
                    parseIso(startObj.optString("dateTime", ""))
                } ?: continue
                val endMs = if (allDay) {
                    val endDate = endObj?.optString("date", "").orEmpty()
                    runCatching { dateFmt.parse(endDate)?.time }.getOrNull() ?: (startMs + 86_400_000L)
                } else {
                    parseIso(endObj?.optString("dateTime", "").orEmpty()) ?: (startMs + 3_600_000L)
                }
                out.add(
                    CalendarEvent(
                        id = "gcal_${o.optString("id", i.toString())}",
                        title = o.optString("summary", "").ifBlank { "(без названия)" },
                        startMs = startMs,
                        endMs = endMs,
                        allDay = allDay,
                        location = o.optString("location", ""),
                        sourceLabel = "GOOGLE"
                    )
                )
            }
            return out.sortedBy { it.startMs }
        }
    }
}
