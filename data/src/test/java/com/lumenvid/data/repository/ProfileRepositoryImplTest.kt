package com.lumenvid.data.repository

import com.lumenvid.data.datastore.ProfileDataStore
import com.lumenvid.data.db.ProfileDao
import com.lumenvid.data.db.ProfileEntity
import com.lumenvid.domain.model.Profile
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * In-memory stand-in for the Room DAO. It deliberately does NOT override the
 * @Transaction default methods (setActiveProfile / deleteAndPromoteActive) so the
 * real transaction logic (clearActive + activate, delete + promote) is executed
 * and verified — no Robolectric or in-memory Room required.
 */
private class FakeProfileDao : ProfileDao {
    val rows = linkedMapOf<String, ProfileEntity>()

    override suspend fun insert(profile: ProfileEntity) {
        rows[profile.id] = profile // OnConflictStrategy.REPLACE semantics
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }

    override suspend fun getById(id: String): ProfileEntity? = rows[id]

    override suspend fun getActive(): ProfileEntity? = rows.values.firstOrNull { it.isActive }

    override suspend fun getAll(): List<ProfileEntity> =
        rows.values.sortedByDescending { it.createdAt }

    override suspend fun clearActive() {
        rows.keys.toList().forEach { id ->
            rows[id] = rows.getValue(id).copy(isActive = false)
        }
    }

    override suspend fun activate(id: String) {
        rows[id]?.let { rows[id] = it.copy(isActive = true) }
    }

    override suspend fun getLatest(): ProfileEntity? = rows.values.maxByOrNull { it.createdAt }
}

/** Records calls and injects failures on demand (TEST-01 ARCH-04 coverage). */
private class FakeProfileDataStore : ProfileDataStore {
    val saved = mutableMapOf<String, String>()
    val clearedNamespaces = mutableListOf<String>()
    var clearError: Exception? = null

    override suspend fun saveString(profileId: String, key: String, value: String) {
        saved["$profileId:$key"] = value
    }

    override suspend fun readString(profileId: String, key: String, default: String): String =
        saved["$profileId:$key"] ?: default

    override suspend fun clearNamespace(profileId: String) {
        clearError?.let { throw it }
        clearedNamespaces += profileId
        saved.keys.filter { it.startsWith("$profileId:") }.forEach { saved.remove(it) }
    }
}

/**
 * TEST-01: ProfileRepositoryImpl behavior on top of real DAO transaction logic.
 * android.util.Log on the cleanup-failure path returns default values via
 * testOptions.unitTests.isReturnDefaultValues (no Robolectric).
 */
class ProfileRepositoryImplTest {

    private lateinit var dao: FakeProfileDao
    private lateinit var store: FakeProfileDataStore
    private lateinit var repo: ProfileRepositoryImpl

    @Before
    fun setUp() {
        dao = FakeProfileDao()
        store = FakeProfileDataStore()
        repo = ProfileRepositoryImpl(dao, store)
    }

    private fun entity(id: String, name: String, createdAt: Long, active: Boolean = false) =
        ProfileEntity(
            id = id,
            name = name,
            createdAt = createdAt,
            pinHash = null,
            isActive = active
        )

    // ---- create / read ----

    @Test
    fun `saveProfile inserts and maps to entity`() = runTest {
        repo.saveProfile(
            Profile(id = "p1", name = "Lumen", colorKey = "blue", iconKey = "star")
        )
        val saved = dao.getById("p1")
        assertEquals("Lumen", saved?.name)
        assertEquals("blue", saved?.colorKey)
        assertEquals("star", saved?.iconKey)
    }

    @Test
    fun `getAllProfiles maps entities back to domain`() = runTest {
        dao.insert(entity("a", "A", 100, active = true))
        dao.insert(entity("b", "B", 200))
        val profiles = repo.getAllProfiles()
        assertEquals(listOf("b", "a"), profiles.map { it.id }) // createdAt DESC
        assertEquals(2, profiles.size)
        assertTrue(profiles.first { it.id == "a" }.isActive)
    }

    @Test
    fun `preferences round-trip through the data store`() = runTest {
        repo.savePreference("p1", "dark_mode", "true")
        assertEquals("true", repo.readPreference("p1", "dark_mode", "false"))
        assertEquals("fallback", repo.readPreference("ghost", "dark_mode", "fallback"))
    }

    // ---- DATA-06: activation validation ----

    @Test
    fun `setActiveProfile succeeds for an existing profile and marks exactly one active`() = runTest {
        dao.insert(entity("a", "A", 100, active = true))
        dao.insert(entity("b", "B", 200))

        val result = repo.setActiveProfile("b")

        assertTrue(result.isSuccess)
        assertEquals("b", dao.getActive()?.id)
        assertFalse(dao.getById("a")!!.isActive)
    }

    @Test
    fun `setActiveProfile fails for a nonexistent id and changes nothing`() = runTest {
        dao.insert(entity("a", "A", 100, active = true))

        val result = repo.setActiveProfile("missing")

        assertTrue(result.isFailure)
        assertEquals("a", dao.getActive()?.id) // state untouched, no silent half-activation
    }

    // ---- DATA-04: deleting the active profile ----

    @Test
    fun `deleting the active profile promotes the most recent remaining one`() = runTest {
        dao.insert(entity("old", "Old", 100))
        dao.insert(entity("mid", "Mid", 200))
        dao.insert(entity("active", "Active", 300, active = true))

        repo.deleteProfile("active")

        assertNull(dao.getById("active"))
        assertEquals("mid", dao.getActive()?.id)
    }

    @Test
    fun `deleting the last profile clears active state entirely`() = runTest {
        dao.insert(entity("only", "Only", 100, active = true))

        repo.deleteProfile("only")

        assertTrue(dao.getAll().isEmpty())
        assertNull(dao.getActive())
    }

    @Test
    fun `deleting a non-active profile keeps the current active one`() = runTest {
        dao.insert(entity("active", "A", 100, active = true))
        dao.insert(entity("other", "B", 200))

        repo.deleteProfile("other")

        assertEquals("active", dao.getActive()?.id)
    }

    // ---- DATA-05 / ARCH-04: DataStore cleanup failure handling ----

    @Test
    fun `delete clears the profile namespace in the data store`() = runTest {
        dao.insert(entity("p1", "P1", 100))
        store.saved["p1:dark_mode"] = "true"

        repo.deleteProfile("p1")

        assertEquals(listOf("p1"), store.clearedNamespaces)
        assertNull(store.saved["p1:dark_mode"])
    }

    @Test
    fun `CancellationException during DataStore cleanup is rethrown`() = runTest {
        dao.insert(entity("p1", "P1", 100, active = true))
        store.clearError = CancellationException("scope cancelled")

        try {
            repo.deleteProfile("p1")
            fail("expected CancellationException to propagate")
        } catch (expected: CancellationException) {
            // Rethrowing is required: swallowing it would break structured concurrency.
        }

        // The authoritative Room delete already happened before cleanup.
        assertNull(dao.getById("p1"))
    }

    @Test
    fun `non-cancellation failures during DataStore cleanup are absorbed`() = runTest {
        dao.insert(entity("p1", "P1", 100))
        store.clearError = IOException("disk full")

        repo.deleteProfile("p1") // must not throw
        assertNull(dao.getById("p1"))
        assertTrue(store.clearedNamespaces.isEmpty())

        dao.insert(entity("p2", "P2", 200))
        store.clearError = RuntimeException("unexpected")

        repo.deleteProfile("p2") // must not throw either
        assertNull(dao.getById("p2"))
    }
}
