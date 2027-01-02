package com.lumenvid.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * TEST-02: key namespacing + clearNamespace contract against a REAL
 * PreferenceDataStore instance on a temp file — no Robolectric needed because
 * PreferenceDataStoreFactory(scope, produceFile) is pure JVM (okio file IO).
 * Each test gets its own file (DataStore forbids multiple instances per file).
 */
class ProfileDataStoreImplTest {

    @get:Rule
    val tmpFolder: TemporaryFolder = TemporaryFolder.builder().build()

    private lateinit var scope: CoroutineScope
    private lateinit var store: ProfileDataStoreImpl

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Do NOT create the file: DataStore wants to create it itself.
        val file = File(tmpFolder.root, "prefs-${System.nanoTime()}.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file }
        )
        store = ProfileDataStoreImpl(dataStore)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `saving under profile A never leaks to profile B`() = runTest {
        store.saveString("profileA", "dark_mode", "true")
        store.saveString("profileB", "dark_mode", "false")

        assertEquals("true", store.readString("profileA", "dark_mode", "missing"))
        assertEquals("false", store.readString("profileB", "dark_mode", "missing"))
        // profileC never saved anything -> default comes back
        assertEquals("missing", store.readString("profileC", "dark_mode", "missing"))
    }

    @Test
    fun `same key name under different profiles maps to different stored values`() = runTest {
        store.saveString("a", "theme", "violet")
        store.saveString("b", "theme", "blue")

        assertEquals("violet", store.readString("a", "theme", ""))
        assertEquals("blue", store.readString("b", "theme", ""))
    }

    @Test
    fun `clearNamespace removes only that profile's keys and preserves others`() = runTest {
        store.saveString("a", "k1", "va1")
        store.saveString("a", "k2", "va2")
        store.saveString("b", "k1", "vb1")
        // Prefix trap: "ab:" starts with "a" but not with "a:" — must survive.
        store.saveString("ab", "k1", "vab")

        store.clearNamespace("a")

        assertEquals("gone", store.readString("a", "k1", "gone"))
        assertEquals("gone", store.readString("a", "k2", "gone"))
        assertEquals("vb1", store.readString("b", "k1", "gone"))
        assertEquals("vab", store.readString("ab", "k1", "gone"))
    }

    @Test
    fun `clearNamespace on an unknown namespace is a harmless no-op`() = runTest {
        store.saveString("a", "k1", "va1")

        store.clearNamespace("ghost") // must not throw

        assertEquals("va1", store.readString("a", "k1", "gone"))
    }

    @Test
    fun `readNamespace returns only that profile's keys with prefix stripped`() = runTest {
        store.saveString("a", "dark_mode", "true")
        store.saveString("a", "theme", "violet")
        store.saveString("b", "dark_mode", "false")

        val namespace = store.readNamespace("a")

        assertEquals(mapOf("dark_mode" to "true", "theme" to "violet"), namespace)
    }

    @Test
    fun `readNamespace on unknown profile returns empty map`() = runTest {
        assertEquals(emptyMap<String, String>(), store.readNamespace("ghost"))
    }

    @Test
    fun `cleared keys can be written again`() = runTest {
        store.saveString("a", "k1", "old")
        store.clearNamespace("a")

        store.saveString("a", "k1", "new")

        assertEquals("new", store.readString("a", "k1", "gone"))
    }
}
