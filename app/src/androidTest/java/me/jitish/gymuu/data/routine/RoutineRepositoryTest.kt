package me.jitish.gymuu.data.routine

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.jitish.gymuu.data.exercise.Exercise
import me.jitish.gymuu.data.media.ExerciseMediaStore
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RoutineRepositoryTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "workout-test-${UUID.randomUUID()}"
    private val root = File(app.cacheDir, name).apply { mkdirs() }
    private val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val context = object : ContextWrapper(app) {
        override fun getSharedPreferences(name: String, mode: Int) = prefs
        override fun getFilesDir() = root
        override fun getCacheDir() = root
    }
    private val scope = CoroutineScope(Dispatchers.IO)
    private val store = ExerciseMediaStore(context)
    private val files get() = root.walk().filter { it.isFile }.toSet()
    private fun open() = RoutineRepository(context, scope).apply { load() }

    @After fun cleanUp() {
        scope.cancel()
        app.deleteSharedPreferences(name)
        root.deleteRecursively()
    }

    @Test fun damagedStateAndFutureVersionsAreNeverReplacedByDefaults() = runBlocking {
        for ((key, value) in listOf(
            "app_state" to "{", "app_state" to """{"version":2,"routines":[{}]}""",
            "app_state" to """{"version":1,"routines":[null]}""", "unknown" to "unrecognized"
        )) {
            prefs.edit().clear().putString(key, value).commit()
            val repository = open()
            assertTrue(repository.loadFailed.value)
            repository.createRoutine("new")
            repository.flush().join()
            assertEquals(mapOf(key to value), prefs.all)
        }
    }

    @Test fun editsFlushOnceAndNoOpFlushPreservesTheOriginalPayload() = runBlocking {
        val repository = open()
        val r = repository.state.value.routines.single()
        val d = r.days.single().id
        repository.addBuiltInExercise(r.id, d, Exercise("row", "Row"))
        fun row() = repository.state.value.routines.single().days.single().exercises.single()
        val ex = row()
        repository.updateSet(r.id, d, ex.id, ex.sets.last().id, "6", "23.5", true)
        repository.removeSet(r.id, d, ex.id, ex.sets.first().id)
        assertEquals(listOf(1, 2), row().sets.map { it.setNo })
        repository.swapWithBuiltInExercise(r.id, d, ex.id, Exercise("press", "Press"))
        assertEquals("23.5", row().sets.last().weight)
        assertTrue(row().sets.last().completed)
        repeat(100) { repository.updateNotes(r.id, d, ex.id, "edit $it") }
        repository.flush().join()
        val json = prefs.getString("app_state", null)
        repository.flush().join()
        assertEquals(json, prefs.getString("app_state", null))
        assertEquals(repository.state.value, open().state.value)
        row().sets.forEach { repository.removeSet(r.id, d, ex.id, it.id) }
        repository.flush().join()
        assertTrue(open().state.value.routines.single().days.single().exercises.single().sets.isEmpty())
        repository.removeExercise(r.id, d, ex.id)
        assertTrue(repository.state.value.routines.single().days.single().exercises.isEmpty())
        repository.removeDay(r.id, d)
        assertNotEquals(d, repository.state.value.routines.single().days.single().id)
        repository.deleteRoutine(r.id)
        assertNotEquals(r.id, repository.state.value.routines.single().id)
        repository.flush().join()
    }

    @Test fun gifRefreshOnlyReplacesOutdatedBuiltInRows() {
        val repo = open()
        val routine = repo.state.value.routines.single()
        val day = routine.days.single()
        val exercise = Exercise("row", "Row", "https://example.com/old.gif")
        repo.addBuiltInExercise(routine.id, day.id, exercise)
        repo.addCustomExercise(routine.id, day.id, CustomExercise(id = "row", name = "My row"))
        repo.addDay(routine.id)
        val before = repo.state.value.routines.single().days
        val updated = exercise.copy(gifUrl = "https://example.com/new.gif")
        val library = mapOf(updated.exerciseId to updated)
        repo.refreshBuiltInGifUrls(library)
        val after = repo.state.value.routines.single().days
        assertEquals(updated.gifUrl, after.first().exercises.first().gifUrl)
        assertSame(before.first().exercises.last(), after.first().exercises.last())
        assertSame(before.last(), after.last())
        repo.refreshBuiltInGifUrls(library)
        assertSame(after, repo.state.value.routines.single().days)
    }

    @Test fun customEditsOnlyReplaceUntouchedSets() {
        val repo = open()
        val r = repo.state.value.routines.single()
        val d = r.days.single().id
        val draft = CreateExerciseDraft(name = "Row", sets = 2, reps = "8", rest = "2")
        repo.upsertCustomExercise(draft)
        val custom = repo.state.value.customExercises.single()
        repeat(2) { repo.addCustomExercise(r.id, d, custom) }
        fun rows() = repo.state.value.routines.single().days.single().exercises
        val first = rows().first()
        repo.updateSet(r.id, d, first.id, first.sets.first().id, weight = "40")
        repo.upsertCustomExercise(draft.copy(id = custom.id, name = "Cable row", sets = 4))
        assertEquals(listOf(2, 4), rows().map { it.sets.size })
        assertEquals("40", rows().first().sets.first().weight)
        assertTrue(rows().all { it.name == "Cable row" })
        repo.upsertCustomExercise(draft.copy(name = " "))
        assertEquals(1, repo.state.value.customExercises.size)
    }

    @Test fun recoveryRequiresConsentAndAValidBackupAndRetainsTheOriginal() {
        val backup = ByteArrayOutputStream().also(open()::exportBackupTo).toByteArray()
        val original = "{damaged"
        prefs.edit().putString("app_state", original).commit()
        val repo = open()
        assertThrows(IllegalStateException::class.java) { repo.importBackupFrom(backup.inputStream()) }
        assertThrows(IOException::class.java) { repo.importBackupFrom("{}".byteInputStream(), recover = true) }
        assertEquals(mapOf("app_state" to original), prefs.all)
        repo.importBackupFrom(backup.inputStream(), recover = true)
        assertFalse(repo.loadFailed.value)
        assertEquals("DEMO", open().state.value.routines.single().name)
        assertEquals(original, prefs.all.entries.single { it.key.startsWith("recovery_") }.value)
        assertThrows(IllegalStateException::class.java) { repo.importBackupFrom(backup.inputStream(), recover = true) }
    }

    @Test fun duplicateImportsPreserveOriginalAndDeduplicateMediaByContents() {
        val repo = open()
        val r = repo.state.value.routines.single()
        val media = requireNotNull(store.store("demo.gif", null, "demo".byteInputStream()))
        repo.upsertCustomExercise(CreateExerciseDraft(name = "Row", mediaUrl = media, mediaMimeType = "image/gif"))
        val custom = repo.state.value.customExercises.single()
        repo.addCustomExercise(r.id, r.days.single().id, custom)
        val before = repo.state.value
        val backup = ByteArrayOutputStream().also(repo::exportBackupTo).toByteArray()
        repeat(2) { repo.importBackupFrom(backup.inputStream()) }
        val after = repo.state.value
        assertEquals(before.routines.single(), after.routines.first())
        assertEquals(listOf(custom), after.customExercises)
        val rows = after.routines.map { it.days.single().exercises.single() }
        assertEquals(3, rows.map { it.id }.distinct().size)
        assertEquals(9, rows.flatMap { it.sets }.map { it.id }.distinct().size)
        assertTrue(rows.all { it.gifUrl == media && it.exerciseId == custom.id })
        assertEquals(1, files.size)
        assertEquals(after, open().state.value)
    }

    @Test fun unlinkedCustomRowsCannotClaimAnotherRowsExerciseId() {
        val repo = open()
        val backup = zip(
            "state.json" to """{"version":1,"routines":[{"name":"R","days":[{"exercises":[
                {"id":"shared","source":"CUSTOM","name":"Row"},
                {"exerciseId":"shared","source":"CUSTOM","name":"Curl"},
                {"exerciseId":"shared","source":"CUSTOM","name":"Old curl"}]}]}]}""",
            "media.json" to "{}"
        )
        repo.importBackupFrom(backup.inputStream())
        val state = open().state.value
        val customs = state.customExercises.associateBy { it.id }
        val rows = state.routines.last().days.single().exercises
        assertEquals(listOf("Row", "Curl", "Curl"), rows.map { customs[it.exerciseId]?.name })
    }

    @Test fun deletedLibraryEntryStillExportsItsWorkoutMedia() {
        val repo = open()
        val r = repo.state.value.routines.single()
        val url = requireNotNull(store.store("demo.gif", null, "bytes".byteInputStream()))
        repo.upsertCustomExercise(CreateExerciseDraft(name = "Row", mediaUrl = url))
        val custom = repo.state.value.customExercises.single()
        repo.addCustomExercise(r.id, r.days.single().id, custom)
        repo.deleteCustomExercise(custom.id)
        val archive = ByteArrayOutputStream().also(repo::exportBackupTo)
        repo.importBackupFrom(archive.toByteArray().inputStream())
        val copy = repo.state.value.routines.last().days.single().exercises.single().gifUrl!!
        assertNotEquals(url, copy)
        assertEquals("bytes", store.open(copy)!!.bufferedReader().use { it.readText() })
        store.delete(url)
        assertThrows(IllegalStateException::class.java) { repo.exportBackupTo(ByteArrayOutputStream()) }
    }

    @Test fun failedCommitRestoresPreferencesAndDiscardsStagedFiles() {
        val original = open().state.value
        val previous = prefs.all
        val failing = object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                val real = prefs.edit()
                return object : SharedPreferences.Editor by real {
                    override fun putString(key: String?, value: String?) = apply { real.putString(key, value) }
                    override fun remove(key: String?) = apply { real.remove(key) }
                    override fun commit(): Boolean {
                        real.apply()
                        return false
                    }
                }
            }
        }
        val failingContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int) = failing
        }
        val repo = RoutineRepository(failingContext, scope).apply { load() }
        val backup = zip(
            "state.json" to """{"version":1,"routines":[{"name":"Press","days":[{"name":"D"}]}],
                "customExercises":[{"name":"Curl","mediaUrl":"content://pick"}]}""",
            "media.json" to """{"content://pick":{"entry":"media/0.gif"}}""",
            "media/0.gif" to "demo"
        )
        assertThrows(IOException::class.java) { repo.importBackupFrom(backup.inputStream()) }
        assertEquals(original, repo.state.value)
        assertEquals(previous, prefs.all)
        assertTrue(files.isEmpty())
    }

    @Test fun aSnapshotCopiedBeforeACustomEditKeepsItsOwnAttachment() {
        val repo = open()
        val backup = zip(
            "state.json" to """{"version":1,"routines":[{"name":"R","days":[{"name":"D","exercises":[
                {"exerciseId":"c","source":"CUSTOM","name":"Curl","gifUrl":"content://old"}]}]}],
                "customExercises":[{"id":"c","name":"Curl","mediaUrl":"content://new"}]}""",
            "media.json" to """{"content://old":{"entry":"media/0.gif"},"content://new":{"entry":"media/1.gif"}}""",
            "media/0.gif" to "before", "media/1.gif" to "after"
        )
        repo.importBackupFrom(backup.inputStream())
        val state = repo.state.value
        val row = state.routines.last().days.single().exercises.single()
        val custom = state.customExercises.single()
        assertEquals(custom.id, row.exerciseId)
        assertEquals("before", store.open(row.gifUrl!!)!!.bufferedReader().use { it.readText() })
        assertEquals("after", store.open(custom.mediaUrl!!)!!.bufferedReader().use { it.readText() })
    }

    @Test fun incompleteOrMalformedImportsDoNotChangeStateOrLeaveFiles() {
        val repo = open()
        val original = repo.state.value
        val prefsBefore = prefs.all
        val state = "state.json" to """{"version":1,"routines":[{"name":"Push","days":[{"name":"D"}]}]}"""
        val manifest = "media.json" to """{"content://pick":{"entry":"media/0.gif"}}"""
        val media = "media/0.gif" to "abc"
        val complete = zip(state, media, manifest)
        val bad = listOf(
            zip(state), zip(manifest, media), zip(state, manifest),
            complete.copyOf(complete.size - 10),
            zip("state.json" to "{", media, manifest),
            zip(state, media, "media.json" to "invalid"),
            zip(state, "media.json" to "{}", "other.txt" to "extra"),
            zip("state.json" to " ".repeat(8 * 1024 * 1024 + 1), "media.json" to "{}"),
            state.second.toByteArray(),
            zip("state.json" to """{"version":1,"routines":[]}""", "media.json" to "{}"),
            zip("state.json" to """{"version":1,"routines":[{"name":"R"}]}""", "media.json" to "{}"),
            zip("state.json" to """{"version":1,"routines":[{"name":"R","days":[]}]}""", "media.json" to "{}"),
            zip("state.json" to """{"version":1,"routines":[{"days":[{"name":"D"}]}],"customExercises":[{"name":"x","id":"1"},{"name":"y","id":"1"}]}""", "media.json" to "{}"),
            zip("state.json" to """{"version":1,"routines":[{"days":[{"name":"D"}]}],"customExercises":[{"name":"x","mediaUrl":"file:///missing.gif"}]}""", "media.json" to "{}")
        )
        bad.forEachIndexed { i, bytes ->
            assertThrows("case $i", Exception::class.java) { repo.importBackupFrom(bytes.inputStream()) }
            assertEquals(original, repo.state.value)
            assertEquals(prefsBefore, prefs.all)
            assertTrue(files.isEmpty())
        }
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
