package com.lumenvid.app.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Phase 3 Part 2: reads/writes backup documents through the Storage Access
 * Framework — zero storage permissions required (CreateDocument/OpenDocument
 * hand out the URI grants). Kept out of :data/:domain so the repositories stay
 * free of Android UI/storage types; JSON generation/validation lives in
 * ProfileBackupRepository.
 */
@Singleton
class BackupFileStore @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /** @return true on success; false on any IO failure (never throws). */
    suspend fun write(uri: Uri, content: String): Boolean = try {
        withContext(Dispatchers.IO) {
            context.contentResolver
                .openOutputStream(uri, "w")
                ?.use { stream -> stream.write(content.toByteArray(Charsets.UTF_8)) } != null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Failed to write backup to $uri", e)
        false
    }

    /** @return file content or null on any IO failure (never throws). */
    suspend fun read(uri: Uri): String? = try {
        withContext(Dispatchers.IO) {
            context.contentResolver
                .openInputStream(uri)
                ?.use { stream -> stream.readBytes().toString(Charsets.UTF_8) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Failed to read backup from $uri", e)
        null
    }

    private companion object {
        const val TAG = "BackupFileStore"
    }
}
