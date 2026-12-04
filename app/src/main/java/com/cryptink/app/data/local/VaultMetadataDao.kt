package com.cryptink.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultMetadataDao {

    @Query("SELECT * FROM vault_metadata WHERE id = 1 LIMIT 1")
    suspend fun getMetadata(): VaultMetadataEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM vault_metadata WHERE id = 1)")
    fun observeIsInitialized(): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: VaultMetadataEntity)

    @Query("SELECT * FROM vault_metadata WHERE id = 1 LIMIT 1") fun observeMetadata(): Flow<VaultMetadataEntity?>
}