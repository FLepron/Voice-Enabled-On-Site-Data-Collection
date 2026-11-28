package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "devis_chantier")
data class DevisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nomChantier: String,
    val nomPiece: String,
    val hauteurM: Double?,
    val largeurM: Double?,
    val longueurM: Double?,
    val prixAuM2: Double = 45.0,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val surfaceSolM2: Double?
        get() = if (largeurM != null && longueurM != null) largeurM * longueurM else null

    val perimetreM: Double?
        get() = if (largeurM != null && longueurM != null) 2.0 * (largeurM + longueurM) else null

    val surfaceMursM2: Double?
        get() = if (hauteurM != null && largeurM != null && longueurM != null) {
            2.0 * (largeurM + longueurM) * hauteurM
        } else null

    val volumeM3: Double?
        get() = if (hauteurM != null && largeurM != null && longueurM != null) {
            hauteurM * largeurM * longueurM
        } else null

    val montantEstimeEur: Double?
        get() = surfaceSolM2?.let { it * prixAuM2 }
}
