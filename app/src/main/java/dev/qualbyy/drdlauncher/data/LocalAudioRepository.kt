package dev.qualbyy.drdlauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArraySet

data class LocalAudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: Uri
)

data class LocalPlayerState(
    val currentTrack: LocalAudioTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatOne: Boolean = false,
    val albumArt: Bitmap? = null,
    val sleepStopAtMs: Long = 0L
)

/**
 * Local MediaStore.Audio scanner & lightweight MediaPlayer controller for Apertura's Music module.
 */
class LocalAudioRepository(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var queue: List<LocalAudioTrack> = emptyList()
    private var currentIndex: Int = -1
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    @Volatile
    var state: LocalPlayerState = LocalPlayerState()
        private set

    private val sleepCheckRunnable = object : Runnable {
        override fun run() {
            val stopAt = state.sleepStopAtMs
            if (stopAt > 0L) {
                if (System.currentTimeMillis() >= stopAt) {
                    pause()
                    state = state.copy(sleepStopAtMs = 0L)
                    notifyListeners()
                    return
                }
                mainHandler.postDelayed(this, 5_000L)
            }
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    private fun notifyListeners() {
        mainHandler.post { listeners.forEach { runCatching { it() } } }
    }

    fun hasAudioPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadTracks(): List<LocalAudioTrack> = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) return@withContext emptyList()
        val list = mutableListOf<LocalAudioTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 15000",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { c ->
                while (c.moveToNext() && list.size < 400) {
                    val id = c.getLong(0)
                    val title = c.getString(1)?.trim().orEmpty().ifBlank { "Track $id" }
                    val artist = c.getString(2)?.trim().orEmpty().let { if (it == "<unknown>") "" else it }
                    val album = c.getString(3)?.trim().orEmpty()
                    val dur = c.getLong(4).coerceAtLeast(0L)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    list.add(LocalAudioTrack(id, title, artist, album, dur, uri))
                }
            }
        }
        queue = list
        list
    }

    fun playTrack(track: LocalAudioTrack, fullList: List<LocalAudioTrack> = queue) {
        if (fullList.isNotEmpty()) queue = fullList
        currentIndex = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        releasePlayer()
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setOnCompletionListener {
                if (state.repeatOne) {
                    seekTo(0)
                    start()
                } else {
                    skipNext()
                }
            }
        }
        val started = runCatching {
            mp.setDataSource(appContext, track.contentUri)
            mp.prepare()
            mp.start()
            true
        }.getOrDefault(false)

        if (!started) {
            runCatching { mp.release() }
            return
        }
        player = mp
        val art = extractEmbeddedArt(track.contentUri)
        state = state.copy(
            currentTrack = track,
            isPlaying = true,
            positionMs = 0L,
            durationMs = mp.duration.toLong().coerceAtLeast(track.durationMs),
            albumArt = art
        )
        notifyListeners()
    }

    fun playPause() {
        val mp = player
        if (mp == null) {
            queue.firstOrNull()?.let { playTrack(it) }
            return
        }
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                state = state.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
            } else {
                mp.start()
                state = state.copy(isPlaying = true, positionMs = mp.currentPosition.toLong())
            }
            notifyListeners()
        }
    }

    fun pause() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) mp.pause()
            state = state.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
            notifyListeners()
        }
    }

    fun skipNext() {
        if (queue.isEmpty()) return
        val nextIdx = if (state.shuffle && queue.size > 1) {
            (queue.indices - currentIndex).random()
        } else {
            (currentIndex + 1) % queue.size
        }
        playTrack(queue[nextIdx])
    }

    fun skipPrevious() {
        val mp = player
        if (mp != null && runCatching { mp.currentPosition }.getOrDefault(0) > 4000) {
            seekTo(0L)
            return
        }
        if (queue.isEmpty()) return
        val prevIdx = if (currentIndex <= 0) queue.lastIndex else currentIndex - 1
        playTrack(queue[prevIdx])
    }

    fun seekTo(ms: Long) {
        val mp = player ?: return
        runCatching {
            val target = ms.coerceIn(0L, state.durationMs.coerceAtLeast(0L)).toInt()
            mp.seekTo(target)
            state = state.copy(positionMs = target.toLong())
            notifyListeners()
        }
    }

    fun currentPositionMs(): Long = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: state.positionMs

    fun toggleShuffle() {
        state = state.copy(shuffle = !state.shuffle)
        notifyListeners()
    }

    fun toggleRepeat() {
        state = state.copy(repeatOne = !state.repeatOne)
        notifyListeners()
    }

    fun cycleSleepTimerMinutes(): Int {
        val now = System.currentTimeMillis()
        val remMin = if (state.sleepStopAtMs > now) ((state.sleepStopAtMs - now) / 60_000L).toInt() else 0
        val nextMin = when {
            remMin <= 0 -> 15
            remMin <= 15 -> 30
            remMin <= 30 -> 60
            else -> 0
        }
        mainHandler.removeCallbacks(sleepCheckRunnable)
        state = state.copy(sleepStopAtMs = if (nextMin > 0) now + nextMin * 60_000L else 0L)
        if (nextMin > 0) {
            mainHandler.postDelayed(sleepCheckRunnable, 5_000L)
        }
        notifyListeners()
        return nextMin
    }

    fun releasePlayer() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
    }

    private fun extractEmbeddedArt(uri: Uri): Bitmap? = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(appContext, uri)
            val bytes = mmr.embeddedPicture ?: return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            val longest = maxOf(opts.outWidth, opts.outHeight)
            var sample = 1
            while (longest / (sample * 2) >= 512) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally {
            runCatching { mmr.release() }
        }
    }.getOrNull()
}
