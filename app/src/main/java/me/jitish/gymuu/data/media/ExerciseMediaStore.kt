package me.jitish.gymuu.data.media

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Owns the media files picked for custom exercises.
 *
 * A picker result is a short-lived `content://` grant that means nothing on another device (or
 * even on this one after a reinstall), so media that has to survive is copied here and
 * referenced by a `file://` URI. Remote http(s) links stay links and are never copied.
 */
internal class ExerciseMediaStore(private val context: Context) {

    private val directory: File
        get() = File(context.filesDir, DIRECTORY_NAME).apply { mkdirs() }

    /** Opens local or still-granted media for reading. Null for links and dead URIs. */
    fun open(mediaUrl: String): InputStream? =
        try {
            when {
                mediaUrl.startsWith("content://") ->
                    context.contentResolver.openInputStream(mediaUrl.toUri())

                // Only this store's own files are readable: an imported payload can name any path.
                mediaUrl.startsWith("file://") || mediaUrl.startsWith("/") ->
                    fileFor(mediaUrl).takeIf { it.parentFile == directory }?.let(::FileInputStream)

                else -> null
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    fun sameMedia(first: String, second: String): Boolean {
        // Only compare durable copies. A picker's read grant can expire.
        if (!first.startsWith("file://") || !second.startsWith("file://")) return false
        fun digest(url: String) = open(url)?.use { stream ->
            val hash = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val size = stream.read(buffer)
                if (size < 0) break
                total += size
                if (total > MAX_MEDIA_BYTES) return@use null
                hash.update(buffer, 0, size)
            }
            hash.digest()
        }
        val a = digest(first) ?: return false
        return a.contentEquals(digest(second))
    }

    /**
     * Copies [input] into app storage and returns the `file://` URI to store on the exercise.
     * The extension is preserved so media type detection still works after a restore, when the
     * original file name is gone.
     */
    fun store(originalName: String?, mimeType: String?, input: InputStream, expectedSize: Long? = null): String? {
        val file = File(directory, "${UUID.randomUUID()}${mediaExtension(originalName, mimeType)}")
        var complete = false
        return try {
            val size = file.outputStream().use { output ->
                copyLimited(input, output, minOf(expectedSize ?: MAX_MEDIA_BYTES, MAX_MEDIA_BYTES))
            }
            require(size > 0 && (expectedSize == null || size == expectedSize))
            Uri.fromFile(file).toString().also { complete = true }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } finally {
            // A failed or size-capped copy must not leave a half-written file behind.
            if (!complete) file.delete()
        }
    }

    /** Deletes a file this store created. Anything outside it is left alone. */
    fun delete(mediaUrl: String?) {
        val file = mediaUrl?.takeIf { it.startsWith("file://") || it.startsWith("/") }
            ?.let(::fileFor) ?: return
        if (file.parentFile == directory) file.delete()
    }

    private fun fileFor(mediaUrl: String): File =
        if (mediaUrl.startsWith("/")) File(mediaUrl) else File(mediaUrl.toUri().path.orEmpty())

    companion object {
        private const val DIRECTORY_NAME = "exercise_media"
        const val MAX_MEDIA_BYTES = 64L * 1024L * 1024L
    }
}

internal fun copyLimited(input: InputStream, output: OutputStream, limit: Long): Long {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return total
        total += read
        require(total <= limit) { "File exceeds the size limit." }
        output.write(buffer, 0, read)
    }
}

/** File extension for a stored copy or backup entry: file name first, then MIME type. */
internal fun mediaExtension(originalName: String?, mimeType: String?): String {
    originalName?.substringAfterLast('.', "")
        ?.takeIf { it.length in 1..5 && it.all(Char::isLetterOrDigit) }
        ?.let { return ".${it.lowercase()}" }
    return when {
        mimeType.equals("image/gif", ignoreCase = true) -> ".gif"
        mimeType.equals("image/jpeg", ignoreCase = true) -> ".jpg"
        mimeType.equals("image/png", ignoreCase = true) -> ".png"
        mimeType.equals("image/webp", ignoreCase = true) -> ".webp"
        mimeType.equals("video/mp4", ignoreCase = true) -> ".mp4"
        mimeType.equals("video/webm", ignoreCase = true) -> ".webm"
        mimeType.equals("video/quicktime", ignoreCase = true) -> ".mov"
        mimeType?.contains("matroska", ignoreCase = true) == true -> ".mkv"
        else -> ""
    }
}
