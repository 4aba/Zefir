// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import helium314.keyboard.latin.utils.Log
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** A photo of the user with its settings, everything is in the [name] of the theme.
 *  @param dim how dark the photo is made, so that the letters can be read
 *  @param shift which part is visible: 0 is the top of the photo, 1 is the bottom */
data class PhotoTheme(val id: String, val dim: Float = DEFAULT_DIM, val shift: Float = DEFAULT_SHIFT) {
    val name get() = "photo:$id:${(dim * 100).roundToInt()}:${(shift * 100).roundToInt()}"

    companion object {
        const val DEFAULT_DIM = 0.4f
        const val DEFAULT_SHIFT = 0.5f
        private val pattern = "photo:(\\d+):(\\d{1,3}):(\\d{1,3})".toRegex()

        fun parse(name: String): PhotoTheme? {
            val (id, dim, shift) = pattern.matchEntire(name)?.destructured ?: return null
            return PhotoTheme(id, (dim.toInt() / 100f).coerceAtMost(1f), (shift.toInt() / 100f).coerceAtMost(1f))
        }
    }
}

/** Copies of the photos chosen for themes. */
object ThemePhotos {
    private const val TAG = "ThemePhotos"
    private const val PREFIX = "theme_photo_"
    private const val MAX_SIZE = 2000 // pixels, enough for the width of a phone in landscape
    private val cache = LruCache<String, Bitmap>(3)

    private fun dir(context: Context) = DeviceProtectedUtils.getFilesDir(context)
    private fun file(context: Context, id: String) = File(dir(context), "$PREFIX$id.jpg")

    /** newest first */
    fun ids(context: Context): List<String> = dir(context).list().orEmpty()
        .filter { it.startsWith(PREFIX) && it.endsWith(".jpg") }
        .map { it.removePrefix(PREFIX).removeSuffix(".jpg") }
        .filter { PhotoTheme.parse(PhotoTheme(it).name) != null }
        .sortedByDescending { it.toLongOrNull() ?: 0 }

    /** Not for the main thread. Returns null if the file is not a readable picture. */
    fun add(context: Context, uri: Uri): PhotoTheme? {
        try {
            fun open() = context.contentResolver.openInputStream(uri)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open()?.use { BitmapFactory.decodeStream(it, null, options) }
            val size = max(options.outWidth, options.outHeight)
            if (size <= 0) return null
            options.inJustDecodeBounds = false
            options.inSampleSize = Integer.highestOneBit(max(1, size / MAX_SIZE))
            val source = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            val scale = (MAX_SIZE.toFloat() / max(source.width, source.height)).coerceAtMost(1f)
            val matrix = Matrix().apply { setScale(scale, scale); postRotate(open()?.use { rotation(it) } ?: 0f) }
            val photo = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

            val theme = PhotoTheme(System.currentTimeMillis().toString())
            val temp = File(dir(context), "temp_theme_photo")
            val isWritten = temp.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            return theme.takeIf { isWritten && temp.renameTo(file(context, theme.id)) }
        } catch (e: Exception) {
            Log.w(TAG, "can't use the photo", e)
            return null
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "the photo is too large", e)
            return null
        }
    }

    private fun rotation(stream: java.io.InputStream): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return 0f
        return when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }

    fun delete(context: Context, id: String) {
        file(context, id).delete()
        cache.evictAll()
    }

    private fun averageColor(photo: Bitmap): Int {
        val steps = 12
        val pixels = (0 until steps * steps).map {
            photo.getPixel((it % steps * 2 + 1) * photo.width / (2 * steps), (it / steps * 2 + 1) * photo.height / (2 * steps))
        }
        fun average(shift: Int) = pixels.sumOf { it shr shift and 0xFF } / pixels.size
        return android.graphics.Color.rgb(average(16), average(8), average(0))
    }

    /** @param sample draws a photo that is this many times smaller, for small pictures */
    fun load(context: Context, theme: PhotoTheme, sample: Int = 1): PictureTheme? {
        val file = file(context, theme.id)
        if (!file.isFile) return null
        val key = "${theme.id} $sample"
        val photo = cache[key] ?: try {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "can't show the photo", e)
            null
        } ?: return null
        cache.put(key, photo)
        // for the bar below the keyboard
        val background = ColorUtils.blendARGB(averageColor(photo), android.graphics.Color.BLACK, theme.dim) or 0xFF000000.toInt()
        val shade = ColorUtils.setAlphaComponent(android.graphics.Color.BLACK, (theme.dim * 255).roundToInt())
        return PictureTheme(theme.name, true, 0xFF5C7FA8.toInt(), background, emptyList()) { canvas, w, h ->
            val scale = max(w / photo.width, h / photo.height)
            val left = (w - photo.width * scale) / 2
            val top = (h - photo.height * scale) * theme.shift
            canvas.drawBitmap(photo, null, RectF(left, top, left + photo.width * scale, top + photo.height * scale),
                Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawColor(shade)
        }
    }
}
