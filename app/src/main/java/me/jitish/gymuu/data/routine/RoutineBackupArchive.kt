package me.jitish.gymuu.data.routine

import androidx.annotation.Keep
import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import com.google.gson.reflect.TypeToken
import me.jitish.gymuu.data.media.ExerciseMediaStore
import me.jitish.gymuu.data.media.ExerciseMediaStore.Companion.MAX_MEDIA_BYTES
import me.jitish.gymuu.data.media.copyLimited
import me.jitish.gymuu.data.media.mediaExtension
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

internal class RoutineBackupArchive(
    private val cacheDir: File,
    private val mediaStore: ExerciseMediaStore
) {
    @Keep
    private data class MediaEntry(val entry: String?, val mimeType: String?)

    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()

    fun write(output: OutputStream, stateJson: String, media: Map<String, String?>) {
        require(media.size <= MAX_FILES)
        val manifest = linkedMapOf<String, MediaEntry>()
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            zip.writeEntry(STATE, stateJson, MAX_STATE)
            var remaining = MAX_MEDIA_TOTAL
            media.entries.forEachIndexed { index, (reference, mimeType) ->
                val name = "media/$index${mediaExtension(reference, mimeType)}"
                val input = mediaStore.open(reference) ?: error("An exercise attachment is unavailable. Reattach or remove it and retry.")
                input.use {
                    zip.putNextEntry(ZipEntry(name))
                    val size = copyLimited(it, zip, minOf(remaining, MAX_MEDIA_BYTES))
                    require(size > 0) { "An exercise attachment is empty." }
                    remaining -= size
                    zip.closeEntry()
                }
                manifest[reference] = MediaEntry(name, mimeType.orEmpty())
            }
            zip.writeEntry(MANIFEST, gson.toJson(manifest), MAX_MANIFEST)
        }
    }

    // ZipFile requires the central directory, so a truncated export cannot look complete.
    fun read(input: InputStream, consume: (String, Map<String, String>) -> ImportedMergeResult): ImportedMergeResult {
        val temp = File.createTempFile("import-", ".gymuu", cacheDir)
        val staged = mutableMapOf<String, String>()
        var retained = emptySet<String>()
        try {
            temp.outputStream().use { copyLimited(input, it, MAX_ARCHIVE) }
            val json = ZipFile(temp).use { zip ->
                require(zip.size() in 2..MAX_FILES + 2)
                val entries = zip.entries().asSequence().associateByTo(mutableMapOf()) { it.name }
                require(entries.size == zip.size())
                val state = zip.readChecked(entries.remove(STATE), MAX_STATE) { it.readTextLimited(MAX_STATE) }
                val manifest = zip.readChecked(entries.remove(MANIFEST), MAX_MANIFEST) { it.readTextLimited(MAX_MANIFEST) }
                val type = object : TypeToken<Map<String, MediaEntry?>>() {}
                val files = requireNotNull(gson.fromJson(manifest, type))
                require(files.size == entries.size)
                var remaining = MAX_MEDIA_TOTAL
                for ((reference, file) in files) {
                    val name = requireNotNull(file?.entry)
                    require(MEDIA_NAME.matches(name) && !reference.isRemoteMedia())
                    val entry = requireNotNull(entries.remove(name))
                    zip.readChecked(entry, minOf(remaining, MAX_MEDIA_BYTES)) {
                        staged[reference] = requireNotNull(mediaStore.store(name, file.mimeType, it, entry.size)) {
                            "Failed to restore exercise media. Check available space."
                        }
                    }
                    remaining -= entry.size
                }
                state
            }
            val merged = consume(json, staged)
            if (staged.isNotEmpty()) retained = mediaReferences(merged.routines, merged.customExercises).keys
            return merged
        } finally {
            temp.delete()
            for (url in staged.values) if (url !in retained) mediaStore.delete(url)
        }
    }

    private fun <T> ZipFile.readChecked(entry: ZipEntry?, limit: Long, read: (InputStream) -> T): T {
        require(entry != null && entry.size in 1..limit)
        return CheckedInputStream(getInputStream(entry), CRC32()).use { input ->
            val result = read(input)
            require(input.checksum.value == entry.crc) { "Corrupted backup entry." }
            result
        }
    }

    private fun InputStream.readTextLimited(limit: Long): String {
        val bytes = ByteArrayOutputStream()
        copyLimited(this, bytes, limit)
        return bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
    }

    private fun ZipOutputStream.writeEntry(name: String, content: String, limit: Long) {
        val bytes = content.toByteArray()
        require(bytes.size <= limit) { "Backup metadata exceeds the size limit." }
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private companion object {
        const val STATE = "state.json"
        const val MANIFEST = "media.json"
        val MEDIA_NAME = Regex("""media/\d+(?:\.[\p{L}\p{N}]{1,5})?""")
        const val MAX_FILES = 4096
        const val MAX_STATE = 8L * 1024 * 1024
        const val MAX_MANIFEST = 1024L * 1024
        const val MAX_MEDIA_TOTAL = 512L * 1024 * 1024
        const val MAX_ARCHIVE = MAX_MEDIA_TOTAL + MAX_STATE + MAX_MANIFEST + 2L * 1024 * 1024
    }
}

// A custom exercise can be deleted from the library while its workout rows still own the media.
internal fun mediaReferences(routines: List<Routine>, customs: List<CustomExercise>) = buildMap {
    fun add(url: String?, mimeType: String?) {
        if (!url.isNullOrBlank() && !url.isRemoteMedia()) put(url, mimeType)
    }
    customs.forEach { add(it.mediaUrl, it.mediaMimeType) }
    routines.forEach { routine ->
        routine.days.forEach { day ->
            day.exercises.forEach { add(it.gifUrl, it.mediaMimeType) }
        }
    }
}
