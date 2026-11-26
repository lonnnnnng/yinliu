package com.lonnnnnng.musicplayer.persistence

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.persistence.db.AppDatabase
import com.lonnnnnng.musicplayer.userapi.UserApiCapability
import com.lonnnnnng.musicplayer.userapi.UserApiLoadResult
import com.lonnnnnng.musicplayer.userapi.UserApiScript
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UserApiRepositoryInstrumentedTest {
    private lateinit var database: AppDatabase
    private lateinit var repository: UserApiRepository
    private lateinit var scriptsDir: File
    private var now: Long = 1_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        scriptsDir = File(context.filesDir, "scripts")
        scriptsDir.deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UserApiRepository(
            context = context,
            database = database,
            nowProvider = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
        scriptsDir.deleteRecursively()
    }

    @Test
    fun savesLoadedUserApiScriptAndRestoresCurrentApi() = runTest {
        val result = loadResult(script("api-one", "First Source"))

        repository.saveLoadedUserApi(result)

        val savedScript = File(scriptsDir, "api-one.js")
        assertTrue(savedScript.isFile)
        assertEquals(result.script.rawScript, savedScript.readText())

        val restored = repository.loadCurrentUserApi()

        assertEquals(result.script, restored?.script)
        assertEquals(result.capabilities, restored?.capabilities)
        val summaries = repository.observeUserApis().first()
        assertEquals(1, summaries.size)
        assertEquals("First Source", summaries.single().name)
        assertTrue(summaries.single().isCurrent)
    }

    @Test
    fun savingAnotherApiMakesItCurrentWithoutDeletingPreviousApi() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-one", "First Source")))
        now += 1_000L

        repository.saveLoadedUserApi(
            loadResult(
                script = script("api-two", "Second Source"),
                source = "tx",
                qualities = setOf(Quality.K128, Quality.FLAC),
            ),
        )

        val restored = repository.loadCurrentUserApi()

        assertEquals("api-two", restored?.script?.id)
        assertEquals(SourceId("tx"), restored?.capabilities?.single()?.source)
        assertEquals(setOf(Quality.K128, Quality.FLAC), restored?.capabilities?.single()?.qualities)

        val summaries = repository.observeUserApis().first()
        assertEquals(2, summaries.size)
        assertEquals(listOf("api-two", "api-one"), summaries.map { it.id })
        assertEquals(listOf(true, false), summaries.map { it.isCurrent })
    }

    @Test
    fun loadsSavedUserApiByIdEvenWhenItIsNotCurrent() = runTest {
        val first = loadResult(script("api-one", "First Source"))
        val second = loadResult(
            script = script("api-two", "Second Source"),
            source = "tx",
            qualities = setOf(Quality.K128, Quality.FLAC),
        )
        repository.saveLoadedUserApi(first)
        now += 1_000L
        repository.saveLoadedUserApi(second)

        val restoredFirst = repository.loadUserApi("api-one")
        val restoredMissing = repository.loadUserApi("missing-api")

        assertEquals(first.script, restoredFirst?.script)
        assertEquals(first.capabilities, restoredFirst?.capabilities)
        assertNull(restoredMissing)
        assertEquals("api-two", repository.loadCurrentUserApi()?.script?.id)
    }

    @Test
    fun loadsEnabledUserApisWithCurrentApiFirstThenSortOrder() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-one", "First Source")))
        now += 1_000L
        repository.saveLoadedUserApi(loadResult(script("api-two", "Second Source"), source = "tx"))
        now += 1_000L
        repository.saveLoadedUserApi(loadResult(script("api-three", "Third Source"), source = "wy"), makeCurrent = false)
        repository.setUserApiEnabled("api-one", enabled = false)

        val enabledApis = repository.loadEnabledUserApis()

        assertEquals(listOf("api-two", "api-three"), enabledApis.map { it.script.id })
    }

    @Test
    fun settingCurrentApiReEnablesItForPlaybackFallback() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-one", "First Source")))
        repository.setUserApiEnabled("api-one", enabled = false)

        val current = repository.setCurrentUserApi("api-one")
        val enabledApis = repository.loadEnabledUserApis()

        assertEquals("api-one", current?.id)
        assertTrue(current?.enabled ?: false)
        assertTrue(current?.isCurrent ?: false)
        assertEquals(listOf("api-one"), enabledApis.map { it.script.id })
    }

    @Test
    fun repairsSavedUserApiScriptWithoutChangingPlaybackPreferences() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-one", "First Source")))
        now += 1_000L
        repository.saveLoadedUserApi(loadResult(script("api-two", "Second Source"), source = "tx"), makeCurrent = false)
        repository.setUserApiEnabled("api-two", enabled = false)
        val originalSummary = repository.observeUserApis().first().first { it.id == "api-two" }
        File(scriptsDir, "api-two.js").delete()

        val repaired = repository.repairSavedUserApiScript(script("api-two", "Second Source Repaired"))

        val repairedSource = repository.loadUserApi("api-two")
        val repairedSummary = repository.observeUserApis().first().first { it.id == "api-two" }
        assertTrue(repaired)
        assertEquals("Second Source Repaired", repairedSource?.script?.name)
        assertEquals(false, repairedSummary.isCurrent)
        assertEquals(false, repairedSummary.enabled)
        assertEquals(originalSummary.sortOrder, repairedSummary.sortOrder)
    }

    @Test
    fun returnsNullWhenCurrentScriptFileIsMissing() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-missing-file", "Missing File Source")))
        scriptsDir.deleteRecursively()

        val restored = repository.loadCurrentUserApi()

        assertNull(restored)
        assertFalse(scriptsDir.exists())
    }

    @Test
    fun clearsCurrentSourceWhenCurrentScriptFileIsMissing() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-missing-file", "Missing File Source")))
        scriptsDir.deleteRecursively()

        repository.loadCurrentUserApi()

        assertNull(repository.loadCurrentUserApi())
        assertEquals(listOf(false), repository.observeUserApis().first().map { it.isCurrent })
    }

    @Test
    fun deletesSavedUserApiRecordCapabilitiesAndScriptFile() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-one", "First Source")))
        now += 1_000L
        repository.saveLoadedUserApi(loadResult(script("api-two", "Second Source"), source = "tx"))
        val firstScript = File(scriptsDir, "api-one.js")
        val secondScript = File(scriptsDir, "api-two.js")

        val deleted = repository.deleteUserApi("api-one")

        assertEquals("api-one", deleted?.id)
        assertEquals("First Source", deleted?.name)
        assertFalse(deleted?.wasCurrent ?: true)
        assertTrue(deleted?.scriptDeleted ?: false)
        assertFalse(firstScript.exists())
        assertTrue(secondScript.exists())
        assertNull(repository.loadUserApi("api-one"))
        assertEquals("api-two", repository.loadCurrentUserApi()?.script?.id)
        assertEquals(listOf("api-two"), repository.observeUserApis().first().map { it.id })
    }

    @Test
    fun deletingCurrentUserApiClearsCurrentSource() = runTest {
        repository.saveLoadedUserApi(loadResult(script("api-current", "Current Source")))
        val savedScript = File(scriptsDir, "api-current.js")

        val deleted = repository.deleteUserApi("api-current")

        assertEquals("api-current", deleted?.id)
        assertTrue(deleted?.wasCurrent ?: false)
        assertTrue(deleted?.scriptDeleted ?: false)
        assertFalse(savedScript.exists())
        assertNull(repository.loadCurrentUserApi())
        assertTrue(repository.observeUserApis().first().isEmpty())
    }

    private fun loadResult(
        script: UserApiScript,
        source: String = "kw",
        qualities: Set<Quality> = setOf(Quality.K320, Quality.FLAC),
    ) = UserApiLoadResult(
        script = script,
        capabilities = listOf(
            UserApiCapability(
                apiId = script.id,
                source = SourceId(source),
                actions = setOf("musicUrl"),
                qualities = qualities,
            ),
        ),
    )

    private fun script(
        id: String,
        name: String,
    ) = UserApiScript(
        id = id,
        name = name,
        description = "A persisted user api source",
        version = "1.0.0",
        author = "Tester",
        homepage = "https://example.test",
        rawScript = """
            /*!
             * @name $name
             * @description A persisted user api source
             * @version 1.0.0
             * @author Tester
             * @homepage https://example.test
             */
            globalThis.lx.send(globalThis.lx.EVENT_NAMES.inited, { status: true, sources: {} })
        """.trimIndent(),
    )
}
