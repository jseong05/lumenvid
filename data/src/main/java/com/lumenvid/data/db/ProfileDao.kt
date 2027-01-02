package com.lumenvid.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface ProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: String): ProfileEntity?

    @Query("SELECT * FROM profiles WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): ProfileEntity?

    @Query("SELECT * FROM profiles ORDER BY createdAt DESC")
    suspend fun getAll(): List<ProfileEntity>

    /**
     * DATA-02: deactivate-then-activate must be atomic. Doing it as one @Transaction
     * guarantees exactly one active row even if the process dies mid-call (the old
     * read-modify-write loop was neither atomic nor crash-safe).
     */
    @Transaction
    suspend fun setActiveProfile(id: String) {
        clearActive()
        activate(id)
    }

    @Query("UPDATE profiles SET isActive = 0 WHERE isActive = 1")
    suspend fun clearActive()

    @Query("UPDATE profiles SET isActive = 1 WHERE id = :id")
    suspend fun activate(id: String)

    /**
     * DATA-04: deleting the active profile must not leave the DB with zero active
     * rows. If the deleted profile was active, promote the most recent remaining one.
     */
    @Transaction
    suspend fun deleteAndPromoteActive(id: String) {
        delete(id)
        if (getActive() == null) {
            getLatest()?.let { activate(it.id) }
        }
    }

    @Query("SELECT * FROM profiles ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatest(): ProfileEntity?
}
