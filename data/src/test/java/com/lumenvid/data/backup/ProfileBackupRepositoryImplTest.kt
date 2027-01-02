package com.lumenvid.data.backup

import com.lumenvid.data.FakeProfileDao
import com.lumenvid.data.FakeProfileDataStore
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.data.repository.ProfileBackupRepositoryImpl
import com.lumenvid.domain.repository.RestoreFailure
import com.lumenvid.domain.repository.RestoreResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Phase 3 Part 2: backup JSON serialization, validation and conflict handling.
 * Runs on real kotlinx-serialization codec + shared fakes — pure JVM.
 */
class ProfileBackupRepositoryImplTest {

    private lateinit var dao: FakeProfileDao
    private lateinit var store: FakeProfileDataStore
    private lateinit var repo: ProfileBackupRepositoryImpl

    @Before
    fun setUp() {
        dao = FakeProfileDao()
        store = FakeProfileDataStore()
        repo = ProfileBackupRepositoryImpl(dao, store)
    }

    private fun entity(
        id: String,
        name: String,
        createdAt: Long = 100L,
        active: Boolean = false,
        pinHash: String? = null
    ) = ProfileEntity(
        id = id, name = name, createdAt = createdAt, pinHash = pinHash, isActive = active
    )

    // ---- export ----

    @Test
    fun `export includes preferences and no pinHash material`() = runTest {
        dao.insert(entity("p1", "Secret", pinHash = "pbkdf2sha256:60000:aa:bb"))
        store.saved["p1:dark_mode"] = "true"
        store.saved["other:dark_mode"] = "false" // different profile must not leak in

        val json = repo.createBackupJson("p1")
        val decoded = ProfileBackupCodec.decode(json)

        assertEquals(ProfileBackupFile.SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals(1, decoded.profiles.size)
        assertEquals("Secret", decoded.profiles[0].name)
        assertEquals(mapOf("dark_mode" to "true"), decoded.profiles[0].preferences)
        // SECURITY: the model has no pinHash field and the JSON must not carry
        // any hash material either.
        assertFalse(json.contains("pinHash"))
        assertFalse(json.contains("pbkdf2sha256"))
        assertFalse(json.contains("other"))
    }

    @Test
    fun `export of unknown profile throws`() = runTest {
        try {
            repo.createBackupJson("ghost")
            org.junit.Assert.fail("expected NoSuchElementException")
        } catch (expected: NoSuchElementException) {
            // pass
        }
    }

    @Test
    fun `codec round-trips a document`() {
        val document = ProfileBackupFile(
            exportedAtEpochMs = 42L,
            profiles = listOf(
                ProfileBackupEntry(
                    id = "id1",
                    name = "Name",
                    createdAtEpochMs = 7L,
                    colorKey = "blue",
                    iconKey = "star",
                    preferences = mapOf("k" to "v")
                )
            )
        )

        val decoded = ProfileBackupCodec.decode(ProfileBackupCodec.encode(document))

        assertEquals(document, decoded)
    }

    @Test
    fun `codec ignores unknown keys for forward compatibility`() {
        val jsonWithUnknownKeys = """
            {"schemaVersion":1,"exportedAtEpochMs":1,
             "profiles":[{"id":"i","name":"N","createdAtEpochMs":2,
                          "colorKey":"violet","iconKey":"person","preferences":{},
                          "someFutureField":123}]}
        """.trimIndent()

        val decoded = ProfileBackupCodec.decode(jsonWithUnknownKeys)

        assertEquals("N", decoded.profiles.single().name)
    }

    // ---- restore validation ----

    @Test
    fun `restore rejects malformed json`() = runTest {
        val result = repo.restoreBackup("not json at all {")

        assertEquals(RestoreResult.Failure(RestoreFailure.MALFORMED_JSON), result)
    }

    @Test
    fun `restore rejects unsupported schema version`() = runTest {
        val json = ProfileBackupCodec.encode(
            ProfileBackupFile(schemaVersion = 999, profiles = listOf(entry("p1", "A")))
        )

        val result = repo.restoreBackup(json)

        assertEquals(RestoreResult.Failure(RestoreFailure.UNSUPPORTED_SCHEMA_VERSION), result)
    }

    @Test
    fun `restore rejects an empty backup`() = runTest {
        val json = ProfileBackupCodec.encode(ProfileBackupFile(profiles = emptyList()))

        val result = repo.restoreBackup(json)

        assertEquals(RestoreResult.Failure(RestoreFailure.EMPTY_BACKUP), result)
    }

    @Test
    fun `restore rejects invalid profile names`() = runTest {
        val blank = ProfileBackupCodec.encode(ProfileBackupFile(profiles = listOf(entry("p1", "   "))))
        val tooLong = ProfileBackupCodec.encode(
            ProfileBackupFile(profiles = listOf(entry("p1", "a".repeat(25))))
        )

        assertEquals(
            RestoreResult.Failure(RestoreFailure.INVALID_PROFILE_NAME),
            repo.restoreBackup(blank)
        )
        assertEquals(
            RestoreResult.Failure(RestoreFailure.INVALID_PROFILE_NAME),
            repo.restoreBackup(tooLong)
        )
    }

    // ---- restore success paths ----

    @Test
    fun `restore imports profiles with preferences and never activates them`() = runTest {
        dao.insert(entity("existing", "Existing", active = true))
        val json = ProfileBackupCodec.encode(
            ProfileBackupFile(
                profiles = listOf(
                    entry("p1", "Imported", preferences = mapOf("dark_mode" to "true"))
                )
            )
        )

        val result = repo.restoreBackup(json)

        val success = result as RestoreResult.Success
        assertEquals(1, success.importedProfiles)
        assertNotNull(dao.getById("p1"))
        assertEquals("Imported", dao.getById("p1")?.name)
        assertNull_active(dao.getById("p1"))
        assertEquals("true", store.saved["p1:dark_mode"])
        assertTrue(dao.getActive()?.id == "existing") // untouched
    }

    @Test
    fun `restore resolves name conflicts with auto-suffix within the length limit`() = runTest {
        dao.insert(entity("e1", "Lumen"))
        val json = ProfileBackupCodec.encode(
            ProfileBackupFile(
                profiles = listOf(entry("p1", "Lumen"), entry("p2", "Lumen"))
            )
        )

        val result = repo.restoreBackup(json)

        assertEquals(RestoreResult.Success(2), result)
        val names = dao.rows.values.map { it.name }.toSet()
        assertTrue("Lumen" in names)
        assertTrue("Lumen (2)" in names)
        assertTrue("Lumen (3)" in names)
        // Even the suffix must respect the 24-char limit.
        assertTrue(names.all { it.length <= 24 })
    }

    @Test
    fun `restore truncates long conflicting names so the suffix fits`() = runTest {
        dao.insert(entity("e1", "a".repeat(24)))
        val json = ProfileBackupCodec.encode(
            ProfileBackupFile(profiles = listOf(entry("p1", "a".repeat(24))))
        )

        val result = repo.restoreBackup(json)

        assertEquals(RestoreResult.Success(1), result)
        val second = dao.rows.values.map { it.name }.first { it != "a".repeat(24) }
        // "a"*20 + " (2)" = 24 chars
        assertEquals(24, second.length)
        assertTrue(second.endsWith(" (2)"))
    }

    @Test
    fun `restore keeps the original id when free and regenerates it when taken`() = runTest {
        dao.insert(entity("taken", "Taken"))
        val json = ProfileBackupCodec.encode(
            ProfileBackupFile(
                profiles = listOf(entry("fresh", "Fresh"), entry("taken", "Collision"))
            )
        )

        repo.restoreBackup(json)

        assertEquals("Fresh", dao.getById("fresh")?.name) // free id preserved
        val collision = dao.rows.values.first { it.name.startsWith("Collision") }
        assertTrue(collision.id != "taken") // old row never overwritten
        assertEquals("Taken", dao.getById("taken")?.name)
    }

    @Test
    fun `restored profiles have no pin even if the source profile had one`() = runTest {
        dao.insert(entity("p1", "Pinned", pinHash = "whatever"))
        val json = repo.createBackupJson("p1")
        dao.delete("p1")

        repo.restoreBackup(json)

        val restored = dao.rows.values.single()
        assertEquals("Pinned", restored.name)
        assertTrue(restored.pinHash.isNullOrBlank())
    }

    // ---- Phase 8: ProfileMode / study prefs travel with the backup ----

    @Test
    fun `profile mode and study prefs round-trip through export and restore`() = runTest {
        dao.insert(entity("p1", "Student"))
        store.saved["p1:profile_mode"] = "STUDY"
        store.saved["p1:study_daily_watch_limit_minutes"] = "45"

        val json = repo.createBackupJson("p1")
        dao.delete("p1")

        val result = repo.restoreBackup(json)

        assertTrue(result is RestoreResult.Success)
        assertEquals("STUDY", store.saved["p1:profile_mode"])
        assertEquals("45", store.saved["p1:study_daily_watch_limit_minutes"])
        // SECURITY: the YouTube API key never lives in the per-profile
        // namespace and must never appear inside a backup document.
        assertFalse(json.contains("api_key"))
    }

    @Test
    fun `local queue json travels with the backup verbatim`() = runTest {
        dao.insert(entity("p1", "Music"))
        val queueJson =
            """{"tracks":[{"uri":"content://x/1","title":"T","artist":"","durationMs":1000,"isVideo":false}],"activeIndex":0}"""
        store.saved["p1:local_queue_json_v1"] = queueJson

        val json = repo.createBackupJson("p1")
        dao.delete("p1")
        repo.restoreBackup(json)

        assertEquals(queueJson, store.saved["p1:local_queue_json_v1"])
    }

    // ---- helpers ----

    private fun entry(
        id: String,
        name: String,
        preferences: Map<String, String> = emptyMap()
    ) = ProfileBackupEntry(
        id = id,
        name = name,
        createdAtEpochMs = 100L,
        colorKey = "violet",
        iconKey = "person",
        preferences = preferences
    )

    private fun assertNull_active(entity: ProfileEntity?) {
        assertFalse(entity?.isActive == true)
    }
}
