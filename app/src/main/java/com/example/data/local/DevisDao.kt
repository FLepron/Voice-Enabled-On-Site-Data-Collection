package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DevisDao {
    @Query("SELECT * FROM devis_chantier ORDER BY createdAtMillis DESC")
    fun observeAllDevis(): Flow<List<DevisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevis(devis: DevisEntity): Long

    @Query("DELETE FROM devis_chantier WHERE id = :id")
    suspend fun deleteDevisById(id: Long)
}
