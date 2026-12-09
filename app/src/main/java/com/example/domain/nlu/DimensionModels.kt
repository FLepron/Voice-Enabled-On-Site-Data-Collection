package com.example.domain.nlu

import kotlin.math.abs

enum class DimensionField(val labelFr: String) {
    HAUTEUR("Hauteur"),
    LARGEUR("Largeur"),
    LONGUEUR("Longueur")
}

data class ParsedDimensionValue(
    val field: DimensionField,
    val meters: Double,
    val originalValue: Double,
    val unitLabel: String
)

data class DimensionParseResult(
    val hauteurMeters: Double? = null,
    val largeurMeters: Double? = null,
    val longueurMeters: Double? = null,
    val nomChantier: String? = null,
    val prixAuM2Eur: Double? = null,
    val extractedFields: List<ParsedDimensionValue> = emptyList(),
    val clearRequested: Boolean = false,
    val understood: Boolean,
    val confirmationSpeechFr: String
) {
    val updatedFieldSet: Set<DimensionField>
        get() = buildSet {
            if (hauteurMeters != null) add(DimensionField.HAUTEUR)
            if (largeurMeters != null) add(DimensionField.LARGEUR)
            if (longueurMeters != null) add(DimensionField.LONGUEUR)
        }
}

object FrenchFormatters {
    fun formatMetersForDisplay(value: Double): String {
        val roundedMillis = kotlin.math.round(value * 1000.0).toLong()
        val sign = if (roundedMillis < 0L) "-" else ""
        val absMillis = abs(roundedMillis)
        val whole = absMillis / 1000L
        val rem = absMillis % 1000L
        return if (rem == 0L) {
            "$sign$whole"
        } else {
            val frac = rem.toString().padStart(3, '0').trimEnd('0')
            "$sign$whole,$frac"
        }
    }

    fun formatCentimetersForDisplay(meters: Double): String {
        val roundedMillis = kotlin.math.round(meters * 1000.0).toLong()
        val sign = if (roundedMillis < 0L) "-" else ""
        val absMillis = abs(roundedMillis)
        val wholeCm = absMillis / 10L
        val remMm = absMillis % 10L
        return if (remMm == 0L) {
            "$sign$wholeCm"
        } else {
            "$sign$wholeCm,$remMm"
        }
    }

    fun formatCurrencyForDisplay(value: Double): String {
        val roundedCents = kotlin.math.round(value * 100.0).toLong()
        val sign = if (roundedCents < 0L) "-" else ""
        val absCents = abs(roundedCents)
        val whole = absCents / 100L
        val cents = absCents % 100L
        return if (cents == 0L) {
            "$sign$whole €"
        } else {
            "$sign$whole,${cents.toString().padStart(2, '0')} €"
        }
    }

    fun formatMetersForSpeech(value: Double): String {
        return formatMetersForDisplay(value).replace(",", " virgule ")
    }

    fun formatInputText(value: Double): String = formatMetersForDisplay(value)
}
