package dev.qualbyy.drdlauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GalleryPhoto(
    val id: Long,
    val displayName: String,
    val bucketName: String,
    val dateTakenMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val contentUri: Uri
)

/**
 * Low-RAM MediaStore.Images repository with bounded 12 MB LruCache thumbnails and EXIF reader.
 */
class MediaGalleryRepository(context: Context) {
    private val appContext = context.applicationContext
    private val thumbCache = object : LruCache<Long, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.allocationByteCount
    }

    fun hasImagesPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadPhotos(limit: Int = 600): List<GalleryPhoto> = withContext(Dispatchers.IO) {
        if (!hasImagesPermission()) return@withContext emptyList()
        val list = mutableListOf<GalleryPhoto>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE
        )
        runCatching {
            appContext.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                while (c.moveToNext() && list.size < limit) {
                    val id = c.getLong(0)
                    val name = c.getString(1)?.trim().orEmpty().ifBlank { "IMG_$id" }
                    val bucket = c.getString(2)?.trim().orEmpty().ifBlank { "Other" }
                    val dateSec = c.getLong(3)
                    val w = c.getInt(4)
                    val h = c.getInt(5)
                    val size = c.getLong(6)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    list.add(GalleryPhoto(id, name, bucket, dateSec * 1000L, w, h, size, uri))
                }
            }
        }
        list
    }

    fun getCachedThumbnail(id: Long): Bitmap? = thumbCache.get(id)

    suspend fun loadThumbnail(photo: GalleryPhoto, sizePx: Int = 320): Bitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(photo.id)?.let { return@withContext it }
        val bmp = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appContext.contentResolver.loadThumbnail(photo.contentUri, Size(sizePx, sizePx), null)
            } else {
                decodeUriDownsampled(photo.contentUri, sizePx)
            }
        }.getOrNull()
        if (bmp != null) {
            thumbCache.put(photo.id, bmp)
        }
        bmp
    }

    suspend fun loadFullImage(photo: GalleryPhoto, maxDim: Int = 1440): Bitmap? = withContext(Dispatchers.IO) {
        decodeUriDownsampled(photo.contentUri, maxDim)
    }

    suspend fun readExifSummary(photo: GalleryPhoto, locale: Locale): String = withContext(Dispatchers.IO) {
        val parts = mutableListOf<String>()
        if (photo.width > 0 && photo.height > 0) {
            parts.add("${photo.width}×${photo.height}")
        }
        if (photo.sizeBytes > 0) {
            val mb = photo.sizeBytes / (1024.0 * 1024.0)
            parts.add(String.format(Locale.US, "%.1f MB", mb))
        }
        runCatching {
            appContext.contentResolver.openInputStream(photo.contentUri)?.use { stream ->
                val exif = ExifInterface(stream)
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                val fNum = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.trim().orEmpty()
                if (model.isNotEmpty()) parts.add(model)
                if (fNum.isNotEmpty()) parts.add("f/$fNum")
            }
        }
        if (photo.dateTakenMs > 0L) {
            val fmt = SimpleDateFormat("d MMM HH:mm", locale)
            parts.add(fmt.format(Date(photo.dateTakenMs)))
        }
        parts.joinToString(" · ")
    }

    private fun decodeUriDownsampled(uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return@runCatching null
        var sample = 1
        while (longest / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()
}
