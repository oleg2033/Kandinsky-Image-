package ru.kandinsky.generator.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Открывает системное меню «Поделиться» для локальных изображений. */
fun shareImages(context: Context, paths: List<String>) {
    val uris = paths.map { path ->
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
    }
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Поделиться изображением"))
}

/**
 * Сохраняет локальные изображения в Галерею (альбом «Kandinsky 6»).
 * На Android 10+ используется MediaStore, разрешение не нужно.
 * На Android 8–9 нужна запись в память (WRITE_EXTERNAL_STORAGE).
 * Возвращает число сохранённых файлов.
 */
fun saveImages(context: Context, paths: List<String>): Int {
    var saved = 0
    paths.forEachIndexed { index, path ->
        val file = File(path)
        if (!file.exists()) return@forEachIndexed
        val ext = file.extension.lowercase().ifBlank { "jpg" }
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val name = "kandinsky_${System.currentTimeMillis()}_$index.$ext"
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Kandinsky 6")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                val stream = resolver.openOutputStream(uri) ?: return@runCatching false
                stream.use { out -> file.inputStream().use { it.copyTo(out) } }
                val done = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
                true
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Kandinsky 6"
                )
                if (!dir.exists()) dir.mkdirs()
                val dest = File(dir, name)
                file.inputStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
                true
            }
        }.getOrDefault(false)
        if (ok) saved++
    }
    return saved
}
