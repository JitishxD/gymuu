package me.jitish.gymuu.ui

import android.graphics.Bitmap
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import me.jitish.gymuu.data.media.ExerciseMediaStore
import me.jitish.gymuu.data.routine.CreateExerciseDraft
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.ui.components.CreateExerciseDialog
import me.jitish.gymuu.ui.exercise.ExerciseMediaPreview
import me.jitish.gymuu.ui.media.savePickedMedia
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

class PickedMediaTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = ExerciseMediaStore(context)
    private val image = ByteArrayOutputStream().apply {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, this)
    }.toByteArray()
    private val source = checkNotNull(store.store(null, "image/png", image.inputStream()))
    @Volatile private var confirmed: CreateExerciseDraft? = null

    @After fun cleanUp() {
        store.delete(source)
        store.delete(confirmed?.mediaUrl)
    }

    @Test fun inactiveWorkoutDoesNotKeepVideoControlsAttached() {
        val active = mutableStateOf(false)
        compose.setContent {
            ExerciseMediaPreview("$source.mp4", Modifier.size(200.dp), mediaActive = active.value)
        }
        val controls = compose.onAllNodes(hasClickAction())
        controls.assertCountEquals(0)
        compose.runOnIdle { active.value = true }
        assertTrue(controls.fetchSemanticsNodes().isNotEmpty())
        compose.runOnIdle { active.value = false }
        controls.assertCountEquals(0)
    }

    @Test fun restoredPickCreatesAnIndependentFileOnlyOnConfirm() {
        val picker = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
                ) {
                    dispatchResult(requestCode, source.toUri())
                }
            }
        }
        val restore = StateRestorationTester(compose)
        restore.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                CreateExerciseDialog(CustomExercise(id = "row", name = "Press"), onDismiss = {}) {
                    confirmed = it
                }
            }
        }
        compose.onNodeWithText("PHOTOS").assertExists()
        compose.onNodeWithText("CHOOSE FILE").performScrollTo().performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.waitUntil {
            compose.onAllNodes(hasText("CONFIRM") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("IMAGE SELECTED").assertExists()
        assertNull(confirmed)
        compose.onNodeWithText("CONFIRM").performScrollTo().performClick()
        compose.waitUntil { confirmed != null }
        val draft = checkNotNull(confirmed)
        val local = checkNotNull(draft.mediaUrl)
        assertEquals("row", draft.id)
        assertEquals("image/png", draft.mediaMimeType)
        assertNotEquals(source, local)
        store.delete(source)
        assertArrayEquals(image, store.open(local)?.use { it.readBytes() })
    }

    @Test fun failedCopiesDoNotSubmitTheDraft() = runBlocking {
        val draft = CreateExerciseDraft(name = "Press", mediaUrl = source, mediaMimeType = "image/png")
        val invalid = checkNotNull(store.store(null, "image/png", "broken".byteInputStream()))
        try {
            assertFalse(savePickedMedia(context, draft.copy(mediaUrl = invalid)) { fail() })
            store.delete(source)
            assertFalse(savePickedMedia(context, draft) { fail() })
        } finally {
            store.delete(invalid)
        }
    }

    @Test fun cancellationAtHandoffDeletesTheUnclaimedCopyOnly() = runBlocking {
        val draft = CreateExerciseDraft(name = "Press", mediaUrl = source, mediaMimeType = "image/png")
        try {
            savePickedMedia(context, draft) {
                confirmed = it
                throw CancellationException("Dialog dismissed")
            }
            fail("Cancellation did not propagate")
        } catch (_: CancellationException) {
            assertNull(store.open(checkNotNull(confirmed?.mediaUrl)))
            assertArrayEquals(image, store.open(source)?.use { it.readBytes() })
        }
    }
}
