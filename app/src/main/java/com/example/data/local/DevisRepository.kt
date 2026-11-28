package com.example.data.local

import kotlinx.coroutines.flow.Flow

class DevisRepository(private val devisDao: DevisDao) {
    val allDevis: Flow<List<DevisEntity>> = devisDao.observeAllDevis()

    suspend fun saveDevis(devis: DevisEntity): Long = devisDao.upsertDevis(devis)

    suspend fun deleteDevis(id: Long) = devisDao.deleteDevisById(id)
}
