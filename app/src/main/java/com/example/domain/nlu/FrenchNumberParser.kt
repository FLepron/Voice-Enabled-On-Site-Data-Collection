package com.example.domain.nlu

import java.text.Normalizer

/**
 * Pure offline parser for French spoken and numeric numbers (e.g., "2,5", "312",
 * "deux virgule cinq", "trois cent douze", "quatre-vingt-cinq").
 */
object FrenchNumberParser {

    private val unitsMap = mapOf(
        "zero" to 0,
        "un" to 1,
        "une" to 1,
        "deux" to 2,
        "trois" to 3,
        "quatre" to 4,
        "cinq" to 5,
        "ceint" to 5,
        "ceints" to 5,
        "sain" to 5,
        "sains" to 5,
        "saint" to 5,
        "saints" to 5,
        "sein" to 5,
        "seins" to 5,
        "seing" to 5,
        "seings" to 5,
        "six" to 6,
        "sept" to 7,
        "huit" to 8,
        "neuf" to 9,
        "dix" to 10,
        "onze" to 11,
        "douze" to 12,
        "treize" to 13,
        "quatorze" to 14,
        "quinze" to 15,
        "seize" to 16
    )

    private val twentyWords = setOf("vingt", "vingts", "vin", "vins", "vain", "vains")

    private val tensMap = mapOf(
        "vingt" to 20,
        "vingts" to 20,
        "vin" to 20,
        "vins" to 20,
        "vain" to 20,
        "vains" to 20,
        "trente" to 30,
        "quarante" to 40,
        "cinquante" to 50,
        "soixante" to 60,
        "septante" to 70,
        "huitante" to 80,
        "octante" to 80,
        "nonante" to 90
    )

    private val scaleWords = setOf("cent", "cents", "mille", "milles")
    private val connectorWords = setOf("et")

    fun normalizeAscii(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun isNumberToken(rawToken: String): Boolean {
        val token = normalizeAscii(rawToken).trim(',', '.', ';', ':')
        if (token.isEmpty()) return false
        if (token.matches(Regex("^\\d+([.,]\\d+)?$"))) return true
        val parts = token.split('-').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return false
        return parts.all {
            it in unitsMap || it in tensMap || it in scaleWords || it in connectorWords
        }
    }

    /**
     * Parses a list of normalized tokens representing a single number (e.g., ["2,5"],
     * ["deux", "virgule", "cinq"], ["trois", "cent", "douze"]).
     */
    fun parseTokens(tokens: List<String>): Double? {
        if (tokens.isEmpty()) return null

        // Single numeric token like "2,5", "312", "4.0"
        if (tokens.size == 1) {
            val cleaned = tokens[0].replace(',', '.')
            cleaned.toDoubleOrNull()?.let { return it }
        }

        val decimalSeparatorIdx = tokens.indexOfFirst { it == "virgule" || it == "point" }
        if (decimalSeparatorIdx >= 0) {
            val intTokens = tokens.subList(0, decimalSeparatorIdx)
            val fracTokens = tokens.subList(decimalSeparatorIdx + 1, tokens.size)
            val intPart = if (intTokens.isEmpty()) 0L else parseFrenchIntegerWords(intTokens) ?: return null
            if (fracTokens.isEmpty()) return intPart.toDouble()

            // Handle "deux virgule zéro cinq" -> 2.05 vs "deux virgule cinq" -> 2.5 vs "trois virgule douze" -> 3.12
            val leadingZeros = fracTokens.takeWhile { it == "zero" || it == "0" }.size
            val nonZeroFracTokens = fracTokens.drop(leadingZeros)
            if (nonZeroFracTokens.isEmpty()) {
                return intPart.toDouble()
            }
            val fracNumber = if (nonZeroFracTokens.size == 1 && nonZeroFracTokens[0].all { it.isDigit() }) {
                nonZeroFracTokens[0]
            } else {
                // If user says "deux virgule cinq zéro" or "un virgule deux cinq", check digit-by-digit vs compound
                val allSingleDigits = nonZeroFracTokens.size > 1 && nonZeroFracTokens.all {
                    val v = unitsMap[it]
                    v != null && v in 0..9
                }
                if (allSingleDigits) {
                    nonZeroFracTokens.map { unitsMap[it]!!.toString() }.joinToString("")
                } else {
                    (parseFrenchIntegerWords(nonZeroFracTokens) ?: return null).toString()
                }
            }
            val zeroPrefix = "0".repeat(leadingZeros)
            return "$intPart.$zeroPrefix$fracNumber".toDoubleOrNull()
        }

        // Pure integer words
        return parseFrenchIntegerWords(tokens)?.toDouble()
    }

    fun parseFrenchIntegerWords(rawTokens: List<String>): Long? {
        if (rawTokens.isEmpty()) return null
        if (rawTokens.size == 1 && rawTokens[0].all { it.isDigit() }) {
            return rawTokens[0].toLongOrNull()
        }

        val words = rawTokens
            .flatMap { it.split('-') }
            .map { normalizeAscii(it) }
            .filter { it.isNotEmpty() }

        if (words.isEmpty()) return null

        var total = 0L
        var current = 0L
        var parsedAny = false

        var i = 0
        while (i < words.size) {
            val w = words[i]
            when {
                w.all { it.isDigit() } -> {
                    current += w.toLong()
                    parsedAny = true
                }
                w in connectorWords -> {
                    // "vingt et un", "soixante et onze"
                }
                w == "quatre" && i + 1 < words.size && words[i + 1] in twentyWords -> {
                    current += 80
                    parsedAny = true
                    i += 1
                }
                w in unitsMap -> {
                    current += unitsMap.getValue(w)
                    parsedAny = true
                }
                w in tensMap -> {
                    current += tensMap.getValue(w)
                    parsedAny = true
                }
                w == "cent" || w == "cents" -> {
                    current = if (current == 0L) 100L else current * 100L
                    parsedAny = true
                }
                w == "mille" || w == "milles" -> {
                    val mult = if (current == 0L) 1L else current
                    total += mult * 1000L
                    current = 0L
                    parsedAny = true
                }
                else -> return null
            }
            i++
        }

        return if (parsedAny) total + current else null
    }
}
