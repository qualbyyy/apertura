package dev.qualbyy.drdlauncher.data

import android.app.ActivityOptions
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Optional NotificationListenerService providing:
 * - Unread notification badge counts per package (excluding ongoing/foreground notifications)
 * - Active media session metadata & transport controls for the MEDIA widget
 */
class AperturaNotificationService : NotificationListenerService() {

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val artGenSeq = AtomicLong(0L)
    @Volatile
    private var lastArtCacheKey: String = ""
    @Volatile
    private var lastScaledArt: Bitmap? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMedia(activeController)
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (state?.state != PlaybackState.STATE_PLAYING) {
                refreshSessions()
            } else {
                publishMedia(activeController)
            }
        }
        override fun onSessionDestroyed() = refreshSessions()
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        refreshNotifications()
        runCatching {
            val mgr = getSystemService(MediaSessionManager::class.java)
            mediaSessionManager = mgr
            val cn = ComponentName(this, AperturaNotificationService::class.java)
            mgr?.addOnActiveSessionsChangedListener(sessionsChangedListener, cn, mainHandler)
            refreshSessions()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        cleanupMedia()
        if (instance === this) instance = null
        notificationCounts = emptyMap()
        mediaState = MediaState()
        notifyListeners()
    }

    override fun onDestroy() {
        cleanupMedia()
        runCatching { artExecutor.shutdownNow() }
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    private fun refreshNotifications() {
        val counts = runCatching {
            val map = HashMap<String, Int>()
            activeNotifications?.forEach { sbn ->
                val flags = sbn.notification.flags
                val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
                    (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
                    (flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (!isOngoing && sbn.packageName != packageName) {
                    map[sbn.packageName] = (map[sbn.packageName] ?: 0) + 1
                }
            }
            map.toMap()
        }.getOrDefault(emptyMap())
        notificationCounts = counts
        notifyListeners()
    }

    private fun refreshSessions() {
        runCatching {
            val cn = ComponentName(this, AperturaNotificationService::class.java)
            val list = mediaSessionManager?.getActiveSessions(cn).orEmpty()
            bindBestController(list)
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val best = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        if (activeController?.sessionToken != best?.sessionToken) {
            runCatching { activeController?.unregisterCallback(controllerCallback) }
            activeController = best
            runCatching { best?.registerCallback(controllerCallback, mainHandler) }
        }
        publishMedia(best)
    }

    private fun publishMedia(controller: MediaController?) {
        if (controller == null) {
            artGenSeq.incrementAndGet()
            lastArtCacheKey = ""
            lastScaledArt = null
            mediaState = MediaState()
            notifyListeners()
            return
        }
        val meta = controller.metadata
        val title = (meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "").trim()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "").trim()
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        val pkg = controller.packageName ?: ""
        val hasSession = title.isNotBlank() || artist.isNotBlank() || playing

        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val artKey = if (rawArt != null) "$pkg|$title|$artist|${rawArt.generationId}|${rawArt.width}x${rawArt.height}" else ""

        if (rawArt == null) {
            artGenSeq.incrementAndGet()
            lastArtCacheKey = ""
            lastScaledArt = null
            mediaState = MediaState(
                title = title,
                artist = artist,
                isPlaying = playing,
                packageName = pkg,
                hasSession = hasSession,
                albumArt = null
            )
            notifyListeners()
            return
        }

        if (artKey == lastArtCacheKey && lastScaledArt != null) {
            mediaState = MediaState(
                title = title,
                artist = artist,
                isPlaying = playing,
                packageName = pkg,
                hasSession = hasSession,
                albumArt = lastScaledArt
            )
            notifyListeners()
            return
        }

        // Publish metadata immediately with previous/null art, process letterbox crop off main thread
        mediaState = MediaState(
            title = title,
            artist = artist,
            isPlaying = playing,
            packageName = pkg,
            hasSession = hasSession,
            albumArt = if (lastArtCacheKey.startsWith("$pkg|$title|$artist|")) lastScaledArt else null
        )
        notifyListeners()

        val seq = artGenSeq.incrementAndGet()
        runCatching {
            artExecutor.execute {
                if (artGenSeq.get() != seq) return@execute
                val scaledArt = runCatching {
                    val bmp = cropLetterbox(rawArt)
                    val maxSide = maxOf(bmp.width, bmp.height)
                    if (maxSide > 512) {
                        val scale = 512f / maxSide.toFloat()
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width * scale).toInt().coerceAtLeast(1),
                            (bmp.height * scale).toInt().coerceAtLeast(1),
                            true
                        )
                    } else bmp
                }.getOrDefault(rawArt)
                if (artGenSeq.get() != seq) return@execute
                lastArtCacheKey = artKey
                lastScaledArt = scaledArt
                mediaState = mediaState.copy(albumArt = scaledArt)
                notifyListeners()
            }
        }
    }

    private fun cleanupMedia() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        mediaSessionManager = null
    }

    companion object {
        @Volatile
        private var instance: AperturaNotificationService? = null

        @Volatile
        var notificationCounts: Map<String, Int> = emptyMap()
            private set

        @Volatile
        var mediaState: MediaState = MediaState()
            private set

        private val listeners = CopyOnWriteArraySet<() -> Unit>()
        private val mainHandler = Handler(Looper.getMainLooper())

        fun addListener(listener: () -> Unit) {
            listeners.add(listener)
        }

        fun removeListener(listener: () -> Unit) {
            listeners.remove(listener)
        }

        private fun notifyListeners() {
            mainHandler.post {
                listeners.forEach { runCatching { it() } }
            }
        }

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, AperturaNotificationService::class.java).flattenToString()
            return flat.split(':').any { it.equals(target, ignoreCase = true) }
        }

        fun playPause(): Boolean {
            val ctrl = instance?.activeController ?: return false
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            return runCatching {
                if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
                true
            }.getOrDefault(false)
        }

        fun skipNext(): Boolean {
            val ctrl = instance?.activeController ?: return false
            return runCatching {
                ctrl.transportControls.skipToNext()
                true
            }.getOrDefault(false)
        }

        fun skipPrevious(): Boolean {
            val ctrl = instance?.activeController ?: return false
            return runCatching {
                ctrl.transportControls.skipToPrevious()
                true
            }.getOrDefault(false)
        }

        fun openActiveMediaApp(context: Context): Boolean {
            val ctrl = instance?.activeController
            val pkg = ctrl?.packageName?.takeIf { it.isNotBlank() } ?: mediaState.packageName
            // On Android 14/15, launching the app directly from foreground Activity is never blocked by BAL restrictions.
            if (pkg.isNotBlank()) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    val ok = runCatching {
                        context.startActivity(launchIntent)
                        true
                    }.getOrDefault(false)
                    if (ok) return true
                }
            }
            val pending = ctrl?.sessionActivity ?: return false
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                    pending.send(null, 0, null, null, null, null, opts.toBundle())
                } else {
                    pending.send()
                }
                true
            }.getOrDefault(false)
        }

        /** Crops black letterbox bars from top and bottom (e.g. YouTube / YT Music 16:9 art in 1:1 frame). */
        internal fun cropLetterbox(bmp: Bitmap): Bitmap {
            val w = bmp.width
            val h = bmp.height
            if (w < 8 || h < 8) return bmp

            val samples = 16
            fun isBlackRow(y: Int): Boolean {
                for (i in 0 until samples) {
                    val x = ((i + 0.5f) * w / samples).toInt().coerceIn(0, w - 1)
                    val px = bmp.getPixel(x, y)
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    if (r >= 18 || g >= 18 || b >= 18) return false
                }
                return true
            }

            var top = 0
            while (top < h - 1 && isBlackRow(top)) top++
            var bottom = h - 1
            while (bottom > top && isBlackRow(bottom)) bottom--

            val newH = bottom - top + 1
            if ((top == 0 && bottom == h - 1) || newH < (h * 0.30f).toInt()) {
                return bmp
            }
            return runCatching { Bitmap.createBitmap(bmp, 0, top, w, newH) }.getOrDefault(bmp)
        }
    }
}
