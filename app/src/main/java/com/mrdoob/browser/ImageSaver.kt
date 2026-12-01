package com.mrdoob.browser

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File

/** Saves an image from the Network panel into the public Downloads folder (Downloads/Netex, like HAR files). */
object ImageSaver {

    private const val FOLDER = "Netex"

    /** Returns where it was saved (for the toast), or null on failure. */
    fun save(context: Context, bytes: ByteArray, mime: String, rawName: String): String? {
        val name = fileName(rawName, mime)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) viaMediaStore(context, bytes, mime, name)
        else viaFile(context, bytes, name)
    }

    private fun viaMediaStore(context: Context, bytes: ByteArray, mime: String, name: String): String? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val out = resolver.openOutputStream(uri) ?: throw IllegalStateException("no stream")
            out.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/$FOLDER/$name"
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun viaFile(context: Context, bytes: ByteArray, name: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            == PackageManager.PERMISSION_GRANTED
        ) {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FOLDER)
            try {
                if (dir.isDirectory || dir.mkdirs()) {
                    val dest = unique(dir, name)
                    dest.writeBytes(bytes)
                    return "Downloads/$FOLDER/${dest.name}"
                }
            } catch (_: Exception) { }
        }
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
        return try {
            dir.mkdirs()
            val dest = unique(dir, name)
            dest.writeBytes(bytes)
            dest.absolutePath
        } catch (_: Exception) { null }
    }

    private fun unique(dir: File, name: String): File {
        var file = File(dir, name)
        if (!file.exists()) return file
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var i = 1
        while (file.exists() && i < 1000) { file = File(dir, "$base ($i)$ext"); i++ }
        return file
    }

    private fun extFor(mime: String): String = when (mime.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/avif" -> "avif"
        "image/svg+xml" -> "svg"
        "image/bmp" -> "bmp"
        "image/x-icon", "image/vnd.microsoft.icon" -> "ico"
        "model/gltf-binary" -> "glb"
        "model/gltf+json" -> "gltf"
        else -> ""
    }

    private fun fileName(raw: String, mime: String): String {
        var name = raw.substringBefore('?').substringBefore('#').replace(Regex("[^\\w.\\- ]+"), "_").trim().take(100)
        if (name.isBlank() || name == "." || name == "..") name = "image"
        val ext = extFor(mime)
        if (ext.isNotEmpty() && !Regex("\\.[A-Za-z0-9]{2,5}$").containsMatchIn(name)) name += ".$ext"
        return name
    }
}
