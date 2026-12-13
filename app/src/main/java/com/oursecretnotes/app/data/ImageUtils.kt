package com.oursecretnotes.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {
    /** Keeps a document well under Firestore's 1 MB limit and the free tier happy. */
    private const val PHOTO_MAX_EDGE = 1280
    private const val PHOTO_MAX_BYTES = 350 * 1024

    /** Loads a photo from the camera/gallery, shrinks it and returns small JPEG bytes. */
    fun compressPhoto(context: Context, uri: Uri): ByteArray {
        val bitmap = decodeScaled(context, uri, PHOTO_MAX_EDGE)
        var quality = 82
        var bytes: ByteArray
        do {
            bytes = bitmap.toJpeg(quality)
            quality -= 8
        } while (bytes.size > PHOTO_MAX_BYTES && quality >= 40)
        if (bytes.size > PHOTO_MAX_BYTES) {
            // Still too big: shrink the picture itself and try once more.
            bytes = scaleDown(bitmap, 900).toJpeg(70)
        }
        return bytes
    }

    private fun decodeScaled(context: Context, uri: Uri, maxEdge: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also turns the photo the right way up automatically.
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = maxEdge.toFloat() / max(w, h)
                if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw FriendlyException("Couldn't open that picture.")
        return scaleDown(bmp, maxEdge)
    }

    fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val edge = max(src.width, src.height)
        if (edge <= maxEdge) return src
        val s = maxEdge.toFloat() / edge
        return Bitmap.createScaledBitmap(src, (src.width * s).roundToInt().coerceAtLeast(1), (src.height * s).roundToInt().coerceAtLeast(1), true)
    }

    fun Bitmap.toJpeg(quality: Int): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    fun Bitmap.toPng(): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** Decodes stored bytes, shrinking big ones so lists and the widget stay light. */
    fun decode(bytes: ByteArray, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        return scaleDown(bmp, maxEdge)
    }
}
