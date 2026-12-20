package me.jitish.gymuu.ui.media

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import me.jitish.gymuu.data.media.ExerciseMediaStore
import me.jitish.gymuu.data.routine.CreateExerciseDraft
import me.jitish.gymuu.data.routine.isRemoteMedia
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException

internal fun inferExerciseMediaMimeType(mediaUrl: String, detectedMimeType: String?): String? {
    detectedMimeType
        ?.takeIf { it.startsWith("image/", ignoreCase = true) || it.startsWith("video/", ignoreCase = true) }
        ?.let { return it }

    val path = mediaUrl.substringBefore('?').substringBefore('#').lowercase()
    return when {
        path.endsWith(".gif") -> "image/gif"
        path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
        path.endsWith(".png") -> "image/png"
        path.endsWith(".webp") -> "image/webp"
        path.endsWith(".mp4") || path.endsWith(".m4v") -> "video/mp4"
        path.endsWith(".mov") -> "video/quicktime"
        path.endsWith(".webm") -> "video/webm"
        path.endsWith(".3gp") || path.endsWith(".3gpp") -> "video/3gpp"
        path.endsWith(".mkv") -> "video/x-matroska"
        path.endsWith(".avi") -> "video/x-msvideo"
        else -> null
    }
}

internal fun isVideoMedia(mediaUrl: String, mimeType: String?): Boolean =
    inferExerciseMediaMimeType(mediaUrl, mimeType).isVideoMimeType()

internal fun webMediaLinkError(mediaUrl: String, mimeType: String?): String? {
    if (mediaUrl.isBlank()) return null
    val link = try {
        URI(mediaUrl)
    } catch (_: URISyntaxException) {
        null
    }
    if (!mediaUrl.isRemoteMedia() || link?.host.isNullOrBlank() || link.path.isNullOrBlank()) {
        return "Use a direct http or https media link."
    }
    if (!isMediaMimeType(mimeType)) return "Use a direct GIF, image, or video file link."
    return null
}

internal data class PickedMedia(val mimeType: String?, val error: String?)

internal fun checkPickedMedia(context: Context, uri: Uri): PickedMedia = try {
    val mimeType = inferExerciseMediaMimeType(uri.toString(), context.contentResolver.getType(uri))
    val error = when {
        !isMediaMimeType(mimeType) -> "Choose a GIF, image, or video file."
        mimeType.isVideoMimeType() -> pickedVideoError(context, uri)
        else -> null
    }
    PickedMedia(mimeType, error)
} catch (_: IOException) {
    PickedMedia(null, "This file could not be read. Choose another file.")
} catch (_: SecurityException) {
    PickedMedia(null, "Access to this file expired. Choose it again.")
} catch (_: IllegalArgumentException) {
    PickedMedia(null, "This file could not be opened. Choose another file.")
}

internal suspend fun savePickedMedia(
    context: Context,
    draft: CreateExerciseDraft,
    onConfirm: (CreateExerciseDraft) -> Unit
): Boolean {
    val source = draft.mediaUrl ?: return false
    val store = ExerciseMediaStore(context)
    var unclaimed: String? = null
    try {
        val local = withContext(Dispatchers.IO) {
            try {
                store.open(source)?.use { input ->
                    // Track ownership here in case dismissal cancels the return to Main.
                    unclaimed = store.store(source, draft.mediaMimeType, input)
                }
                unclaimed?.takeIf { url ->
                    isVideoMedia(source, draft.mediaMimeType) || store.hasReadableImage(url)
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: return false
        onConfirm(draft.copy(mediaUrl = local))
        unclaimed = null
        return true
    } finally {
        unclaimed?.let { file ->
            withContext(NonCancellable + Dispatchers.IO) { store.delete(file) }
        }
    }
}

// Check the local copy without reopening the picker grant or allocating the full image.
private fun ExerciseMediaStore.hasReadableImage(url: String): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open(url)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    return bounds.outWidth > 0 && bounds.outHeight > 0
}

internal fun mediaAttachmentLabel(mediaUrl: String, mediaMimeType: String?): String {
    val type = inferExerciseMediaMimeType(mediaUrl, mediaMimeType)
    return when {
        type.equals("image/gif", ignoreCase = true) -> "GIF SELECTED"
        type?.startsWith("image/", ignoreCase = true) == true -> "IMAGE SELECTED"
        type.isVideoMimeType() -> "VIDEO SELECTED"
        mediaUrl.isRemoteMedia() -> "LINK SELECTED"
        else -> "MEDIA SELECTED"
    }
}

private fun String?.isVideoMimeType(): Boolean {
    return this?.startsWith("video/", ignoreCase = true) == true
}

private fun isMediaMimeType(mimeType: String?): Boolean {
    return mimeType?.startsWith("image/", ignoreCase = true) == true || mimeType.isVideoMimeType()
}

private fun pickedVideoError(context: Context, uri: Uri): String? {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        val formats = buildList {
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                if (format.mediaMimeType()?.startsWith("video/", ignoreCase = true) == true) {
                    add(format)
                }
            }
        }

        when {
            formats.isEmpty() -> "Choose a video file with a visible video track."
            formats.none { it.hasReadableFrameSize() } -> "This video has no readable frame size. Choose another video."
            formats.none { it.hasSupportedDecoder() } -> "This video uses a codec this device cannot display. Choose another MP4/WebM video."
            else -> pickedVideoFrameError(context, uri)
        }
    } catch (_: RuntimeException) {
        "This video could not be read. Choose another video file."
    } finally {
        extractor.release()
    }
}

private fun pickedVideoFrameError(context: Context, uri: Uri): String? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val hasVideo = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            ?.equals("yes", ignoreCase = true) == true
        if (!hasVideo) return "Choose a video file with a visible video track."

        val width = retriever.metadataIntValue(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val height = retriever.metadataIntValue(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        if (width <= 0 || height <= 0) {
            return "This video has no readable frame size. Choose another video."
        }

        val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(0L, option, 256, 256)
                ?: retriever.getScaledFrameAtTime(-1L, option, 256, 256)
        } else {
            retriever.getFrameAtTime(0L, option) ?: retriever.getFrameAtTime(-1L)
        }
        val hasFrame = frame != null && frame.width > 0 && frame.height > 0
        frame?.recycle()

        if (hasFrame) {
            null
        } else {
            "This video's audio can be read, but Android could not decode a visible frame."
        }
    } catch (_: RuntimeException) {
        "This video could not be read. Choose another video file."
    } finally {
        retriever.release()
    }
}

private fun MediaFormat.mediaMimeType(): String? {
    return if (containsKey(MediaFormat.KEY_MIME)) getString(MediaFormat.KEY_MIME) else null
}

private fun MediaFormat.hasReadableFrameSize(): Boolean {
    val width = intValueOrNull(MediaFormat.KEY_WIDTH) ?: 0
    val height = intValueOrNull(MediaFormat.KEY_HEIGHT) ?: 0
    return width > 0 && height > 0
}

private fun MediaFormat.hasSupportedDecoder(): Boolean {
    return runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(this)
    }.getOrNull().isNullOrBlank().not()
}

private fun MediaFormat.intValueOrNull(key: String): Int? {
    if (!containsKey(key)) return null
    return runCatching { getInteger(key) }.getOrNull()
}

private fun MediaMetadataRetriever.metadataIntValue(keyCode: Int): Int {
    return extractMetadata(keyCode)?.toIntOrNull() ?: 0
}
