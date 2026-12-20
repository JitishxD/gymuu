package me.jitish.gymuu.ui

import me.jitish.gymuu.ui.media.inferExerciseMediaMimeType
import me.jitish.gymuu.ui.media.isVideoMedia
import me.jitish.gymuu.ui.media.mediaAttachmentLabel
import me.jitish.gymuu.ui.media.webMediaLinkError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomExerciseMediaValidationTest {
    @Test fun pickerTypeWinsOverFilenameAndIsUsedForThePreview() {
        val url = "content://picker/renamed.mp4"
        assertEquals("image/gif", inferExerciseMediaMimeType(url, "image/gif"))
        assertFalse(isVideoMedia(url, "image/gif"))
        assertEquals("GIF SELECTED", mediaAttachmentLabel(url, "image/gif"))
        assertTrue(isVideoMedia("content://picker/42", "VIDEO/MP4"))
    }

    @Test fun fileTypeFallbackIgnoresQueryParametersAndFragments() {
        val url = "https://example.org/press.WebM?name=demo.jpg#clip"
        assertEquals("video/webm", inferExerciseMediaMimeType(url, "application/octet-stream"))
        assertTrue(isVideoMedia(url, null))
        assertNull(inferExerciseMediaMimeType("https://example.org/?file=demo.mp4", null))
    }

    @Test fun linksAreOptionalAndRequireAHostAndDirectMediaPath() {
        fun error(url: String) = webMediaLinkError(url, inferExerciseMediaMimeType(url, null))
        assertNull(error(""))
        assertNull(error("HTTPS://cdn.example.org/demo.GIF?download=1"))
        for (url in listOf("file:///demo.jpg", "https:///demo.jpg", "https://demo.jpg",
            "https://bad host/demo.jpg", "https://example.org/watch?v=demo.mp4")) {
            assertNotNull(url, error(url))
        }
    }
}
