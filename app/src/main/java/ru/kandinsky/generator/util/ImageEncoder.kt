package ru.kandinsky.generator.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Кодирует выбранное изображение в Base64 (JPEG/PNG) с ограничением по стороне. */
object ImageEncoder {

    /** Ограничение входного изображения для i2i и upscale — 4096x4096. */
    const val MAX_SIDE = 4096

    fun encode(context: Context, uri: Uri, maxSide: Int = MAX_SIDE): Result<String> = runCatching {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) error("Не удалось прочитать изображение")

        var sample = 1
        while (maxOf(width, height) / (sample * 2) >= maxSide) {
            sample *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        } ?: error("Не удалось открыть изображение")

        val largest = maxOf(decoded.width, decoded.height)
        val bitmap = if (largest > maxSide) {
            val scale = maxSide.toFloat() / largest
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt().coerceAtLeast(1),
                (decoded.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }

        val out = ByteArrayOutputStream()
        if (bitmap.hasAlpha()) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } else {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
