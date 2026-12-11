package com.satiiish.smartpdf.core.filemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class UriFileMetadata(
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String?
)

@Singleton
class SafFileManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getMetadata(uriString: String): UriFileMetadata {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            val file = File(requireNotNull(uri.path))
            return UriFileMetadata(
                displayName = file.name,
                sizeBytes = file.length(),
                mimeType = "application/pdf"
            )
        }
        var name = "document.pdf"
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx) ?: name
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        val mime = context.contentResolver.getType(uri)
        return UriFileMetadata(
            displayName = name,
            sizeBytes = size.coerceAtLeast(0L),
            mimeType = mime
        )
    }

    fun takePersistableReadPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Transient URI grants (e.g. from external viewers or some providers) are still readable in-session.
        }
    }

    fun copyUriToTempFile(uriString: String, prefix: String = "pdf_in_", suffix: String = ".pdf"): File {
        val uri = Uri.parse(uriString)
        val cacheDir = File(context.cacheDir, "pdf_work").apply { mkdirs() }
        val tempFile = File.createTempFile(prefix, suffix, cacheDir)
        try {
            if (uri.scheme == "file") {
                val src = File(requireNotNull(uri.path))
                FileInputStream(src).use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                }
            } else {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open input stream for $uriString")
                input.use { src ->
                    FileOutputStream(tempFile).use { dst -> src.copyTo(dst) }
                }
            }
            return tempFile
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    fun createWorkTempFile(prefix: String = "pdf_out_", suffix: String = ".pdf"): File {
        val cacheDir = File(context.cacheDir, "pdf_work").apply { mkdirs() }
        return File.createTempFile(prefix, suffix, cacheDir)
    }

    fun writeFileToUri(sourceFile: File, destinationUriString: String): Long {
        val uri = Uri.parse(destinationUriString)
        if (uri.scheme == "file") {
            val dest = File(requireNotNull(uri.path))
            dest.parentFile?.mkdirs()
            FileInputStream(sourceFile).use { src ->
                FileOutputStream(dest).use { dst -> src.copyTo(dst) }
            }
            return dest.length()
        }
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Unable to open output stream for $destinationUriString")
        out.use { dst ->
            FileInputStream(sourceFile).use { src -> src.copyTo(dst) }
        }
        return sourceFile.length()
    }

    fun openReadOnlyFileDescriptor(uriString: String): ParcelFileDescriptor? {
        val uri = Uri.parse(uriString)
        return if (uri.scheme == "file") {
            ParcelFileDescriptor.open(File(requireNotNull(uri.path)), ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(uri, "r")
        }
    }

    fun createShareUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun buildShareIntent(uriString: String, title: String = "Share PDF"): Intent {
        val uri = Uri.parse(uriString)
        val shareUri = if (uri.scheme == "file") {
            createShareUri(File(requireNotNull(uri.path)))
        } else {
            uri
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, title)
    }

    fun cleanupOldWorkFiles(maxAgeMillis: Long = 6L * 60L * 60L * 1000L) {
        val cacheDir = File(context.cacheDir, "pdf_work")
        if (!cacheDir.exists()) return
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        cacheDir.listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }
}
