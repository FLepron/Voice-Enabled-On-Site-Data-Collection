package com.example.domain.nlu

import java.util.Locale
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
        val rounded = kotlin.math.round(value * 1000.0) / 1000.0
        val asLong = rounded.toLong()
        return if (abs(rounded - asLong.toDouble()) < 1e-6) {
            asLong.toString()
        } else {
            String.format(Locale.FRANCE, "%.2f", rounded)
                .trimEnd('0')
                .trimEnd(',')
        }
    }

    fun formatCurrencyForDisplay(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        val asLong = rounded.toLong()
        return if (abs(rounded - asLong.toDouble()) < 1e-6) {
            "$asLong €"
        } else {
            String.format(Locale.FRANCE, "%.2f €", rounded)
        }
    }

    fun formatMetersForSpeech(value: Double): String {
        val rounded = kotlin.math.round(value * 1000.0) / 1000.0
        val asLong = rounded.toLong()
        return if (abs(rounded - asLong.toDouble()) < 1e-6) {
            asLong.toString()
        } else {
            val formatted = String.format(Locale.FRANCE, "%.3f", rounded)
                .trimEnd('0')
                .trimEnd(',')
            formatted.replace(",", " virgule ")
        }
    }

    fun formatInputText(value: Double): String = formatMetersForDisplay(value)
}
