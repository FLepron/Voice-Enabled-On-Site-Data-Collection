package com.example.domain.nlu

import kotlin.math.round

/**
 * Offline French NLU interpreter for construction site voice data collection.
 * Extracts:
 * - Room dimensions (Hauteur, Largeur, Longueur) with unit conversion (cm, mm, dm, m)
 * - Alphanumeric construction site name ("Chantier Villa Martin 12B")
 * - Floating-point price per m² in euros ("Prix 48,50 euros par mètre carré")
 */
object FrenchDimensionInterpreter {

    private enum class Unit(val factorToMeters: Double, val displayLabel: String) {
        METER(1.0, "m"),
        DECIMETER(0.1, "dm"),
        CENTIMETER(0.01, "cm"),
        MILLIMETER(0.001, "mm")
    }

    private data class Token(val raw: String, val norm: String)

    private val hauteurAliases = setOf("hauteur", "hauteurs", "haute", "auteur", "auteurs", "plafond")
    private val largeurAliases = setOf("largeur", "largeurs", "large")
    private val longueurAliases = setOf("longueur", "longueurs", "longeur", "longeurs", "longueure", "longeure", "long")

    private val chantierAliases = setOf("chantier", "chantiers")
    private val prixAliases = setOf("prix", "tarif", "tarifs", "cout", "montant")
    private val currencyTokens = setOf("euro", "euros", "eur")

    private val fillerWords = setOf(
        "de", "du", "d", "a", "est", "fait", "faire", "environ", "egal", "egale",
        "mesure", "mesurant", "sous", "pour", "avec", "et", "une", "un", "la", "le", "les", "l"
    )

    private val trailingFieldLinkWords = setOf(
        "de", "du", "d", "en", "pour", "sous", "la", "le", "l"
    )

    private val postDecimalNoiseWords = setOf(
        "le", "la", "l", "les", "de", "du", "d", "euh", "hum", "ben", "et"
    )

    private val ambiguousNumberHomophones = setOf(
        "ceint", "ceints", "sain", "sains", "saint", "saints", "sein", "seins", "seing", "seings",
        "vin", "vins", "vain", "vains"
    )

    private val priceFillerWords = fillerWords + setOf(
        "au", "par", "en", "metre", "metres", "carre", "carres", "m2", "m²"
    )

    private val chantierIntroWords = setOf("nom", "du", "de", "le", "l", "a", "est", "s", "appelle", "appele", "intitule")

    private val clearKeywords = setOf("effacer", "efface", "reinitialiser", "reinitialise", "vider", "vide")

    fun interpret(transcript: String): DimensionParseResult {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) {
            return notUnderstood()
        }

        val tokens = tokenizePreservingDecimalCommas(trimmed)
        if (tokens.isEmpty()) {
            return notUnderstood()
        }

        // Check if explicit clear command without fields
        if (tokens.any { it.norm in clearKeywords } &&
            tokens.none { detectField(it.norm) != null || it.norm in chantierAliases || it.norm in prixAliases }
        ) {
            return DimensionParseResult(
                clearRequested = true,
                understood = true,
                confirmationSpeechFr = "D'accord, les dimensions ont été effacées."
            )
        }

        val extractedDimensions = linkedMapOf<DimensionField, ParsedDimensionValue>()
        var extractedChantier: String? = null
        var extractedPrixAuM2: Double? = null

        var i = 0
        while (i < tokens.size) {
            val norm = tokens[i].norm

            // 1. Construction site name ("chantier <alphanumeric>")
            if (norm in chantierAliases && extractedChantier == null) {
                val parsedChantier = parseChantierAfterKeyword(tokens, i + 1)
                if (parsedChantier != null) {
                    extractedChantier = parsedChantier.first
                    i = parsedChantier.second
                    continue
                }
            }

            // 2. Price per m² ("prix 48,50 euros par mètre carré")
            if (norm in prixAliases && extractedPrixAuM2 == null) {
                val parsedPrice = parsePriceAfterKeyword(tokens, i + 1)
                if (parsedPrice != null) {
                    extractedPrixAuM2 = parsedPrice.first
                    i = parsedPrice.second
                    continue
                }
            }

            // 3. Dimension field ("hauteur 2,5 mètres", "largeur 312 cm")
            val field = detectField(norm)
            if (field != null) {
                val parsed = parseQuantityAfterField(tokens, i + 1)
                if (parsed != null) {
                    val (quantity, nextIndex) = parsed
                    extractedDimensions[field] = quantity.copy(field = field)
                    i = nextIndex
                    continue
                }
            } else if (isQuantityStart(tokens, i)) {
                // 4a. Trailing currency / price ("48,50 euros par mètre carré")
                val priceLook = parsePriceValueOnly(tokens, i)
                if (priceLook != null && extractedPrixAuM2 == null) {
                    val (priceVal, afterPriceIdx, hasCurrencyCue) = priceLook
                    if (hasCurrencyCue) {
                        extractedPrixAuM2 = priceVal
                        i = afterPriceIdx
                        continue
                    }
                }

                // 4b. Trailing dimension keyword ("4 mètres de longueur")
                val parsed = parseQuantityAt(tokens, i)
                if (parsed != null) {
                    val (quantity, afterQtyIdx) = parsed
                    var look = afterQtyIdx
                    while (look < tokens.size && look < afterQtyIdx + 3 && tokens[look].norm in trailingFieldLinkWords) {
                        look++
                    }
                    if (look < tokens.size) {
                        val trailingField = detectField(tokens[look].norm)
                        if (trailingField != null && trailingField !in extractedDimensions) {
                            extractedDimensions[trailingField] = quantity.copy(field = trailingField)
                            i = look + 1
                            continue
                        }
                    }
                }
            }
            i++
        }

        if (extractedDimensions.isEmpty() && extractedChantier == null && extractedPrixAuM2 == null) {
            return notUnderstood()
        }

        val hauteur = extractedDimensions[DimensionField.HAUTEUR]?.meters
        val largeur = extractedDimensions[DimensionField.LARGEUR]?.meters
        val longueur = extractedDimensions[DimensionField.LONGUEUR]?.meters

        val confirmation = buildConfirmationSpeech(
            values = extractedDimensions.values.toList(),
            nomChantier = extractedChantier,
            prixAuM2Eur = extractedPrixAuM2
        )
        return DimensionParseResult(
            hauteurMeters = hauteur,
            largeurMeters = largeur,
            longueurMeters = longueur,
            nomChantier = extractedChantier,
            prixAuM2Eur = extractedPrixAuM2,
            extractedFields = extractedDimensions.values.toList(),
            understood = true,
            confirmationSpeechFr = confirmation
        )
    }

    private fun tokenizePreservingDecimalCommas(input: String): List<Token> {
        // Build parallel normalized and raw tokens while keeping decimal commas/dots intact
        var prepared = input.trim()
        prepared = prepared.replace(Regex("(\\d),(\\d)"), "$1__DEC__$2")
        prepared = prepared.replace(Regex("(\\d)\\.(\\d)"), "$1__DEC__$2")

        // Normalize attached units & euro symbols ("45,50€" -> "45,50 euros", "2,5m" -> "2,5 m", "2m50" -> "2 m 50")
        prepared = prepared.replace("€", " euros ")
        prepared = prepared.replace(Regex("(\\d+)\\s*m\\s*(\\d{1,2})\\b", RegexOption.IGNORE_CASE), "$1 m $2")
        prepared = prepared.replace(
            Regex("(\\d+(?:__DEC__\\d+)?)\\s*(centi[-\\s]?m[eè]tres?|milli[-\\s]?m[eè]tres?|d[eé]ci[-\\s]?m[eè]tres?|m[eè]tres?|ma[iî]tres?|mettre|cm|mm|dm|m)\\b", RegexOption.IGNORE_CASE),
            "$1 $2"
        )

        prepared = prepared.replace(Regex("\\bcenti[-\\s]+m[eè]tres?\\b", RegexOption.IGNORE_CASE), "centimetres")
        prepared = prepared.replace(Regex("\\bmilli[-\\s]+m[eè]tres?\\b", RegexOption.IGNORE_CASE), "millimetres")
        prepared = prepared.replace(Regex("\\bd[eé]ci[-\\s]+m[eè]tres?\\b", RegexOption.IGNORE_CASE), "decimetres")
        prepared = prepared.replace(Regex("\\bm['’][eê]tres?\\b", RegexOption.IGNORE_CASE), "metre")
        prepared = prepared.replace(Regex("\\bsous[-\\s]+plafond\\b", RegexOption.IGNORE_CASE), "plafond")
        prepared = prepared.replace(Regex("\\bm[²2]\\b", RegexOption.IGNORE_CASE), "m2")

        prepared = prepared.replace(Regex("[,.;:!?()\"'’/]"), " ")
        prepared = prepared.replace("__DEC__", ".")

        return prepared
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { raw ->
                val norm = FrenchNumberParser.normalizeAscii(raw)
                Token(raw = raw, norm = norm)
            }
    }

    private fun parseChantierAfterKeyword(tokens: List<Token>, startIdx: Int): Pair<String, Int>? {
        var idx = startIdx
        // Skip intro words like "est", "du", "s'appelle"
        var skipped = 0
        while (idx < tokens.size && skipped < 3 && tokens[idx].norm in chantierIntroWords) {
            idx++
            skipped++
        }
        if (idx >= tokens.size) return null

        val collectedRaw = mutableListOf<String>()
        while (idx < tokens.size) {
            val norm = tokens[idx].norm
            if (isStopTokenForChantier(tokens, idx)) {
                break
            }
            val cleaned = tokens[idx].raw.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            if (cleaned.isNotEmpty()) {
                collectedRaw.add(cleaned)
            }
            idx++
        }

        if (collectedRaw.isEmpty()) return null
        val name = collectedRaw.joinToString(" ").trim()
        return name to idx
    }

    private fun isStopTokenForChantier(tokens: List<Token>, idx: Int): Boolean {
        val norm = tokens[idx].norm
        if (detectField(norm) != null || norm in prixAliases) return true
        if (norm == "et" || norm == "avec" || norm == "pour") {
            val next = tokens.getOrNull(idx + 1)?.norm ?: return false
            if (detectField(next) != null || next in prixAliases) return true
        }
        return false
    }

    private fun parsePriceAfterKeyword(tokens: List<Token>, startIdx: Int): Pair<Double, Int>? {
        var idx = startIdx
        var skipped = 0
        while (idx < tokens.size && skipped < 6 && tokens[idx].norm in priceFillerWords && !isNumberStart(tokens, idx)) {
            idx++
            skipped++
        }
        if (idx >= tokens.size) return null
        val parsed = parsePriceValueOnly(tokens, idx) ?: return null
        return parsed.value to parsed.nextIdx
    }

    private data class PriceParseOutcome(
        val value: Double,
        val nextIdx: Int,
        val hasCurrencyOrPerSqmCue: Boolean
    )

    private fun parsePriceValueOnly(tokens: List<Token>, startIdx: Int): PriceParseOutcome? {
        var idx = startIdx
        val numberTokens = mutableListOf<String>()

        while (idx < tokens.size) {
            val norm = tokens[idx].norm
            if (norm == "virgule" || norm == "point") {
                if (numberTokens.isEmpty()) break
                numberTokens.add(norm)
                idx = advancePastPostDecimalNoise(tokens, idx + 1)
            } else if (norm == "et" && numberTokens.isNotEmpty() && idx + 1 < tokens.size && FrenchNumberParser.isNumberToken(tokens[idx + 1].norm)) {
                numberTokens.add(norm)
                idx++
            } else if (FrenchNumberParser.isNumberToken(norm)) {
                if (numberTokens.isNotEmpty() && norm.all { it.isDigit() } && numberTokens.last().all { it.isDigit() || it == '.' }) {
                    break
                }
                numberTokens.add(norm)
                idx++
            } else {
                break
            }
        }

        if (numberTokens.isEmpty()) return null
        var priceValue = FrenchNumberParser.parseTokens(numberTokens) ?: return null
        var hasCurrencyCue = false

        if (idx < tokens.size && tokens[idx].norm in currencyTokens) {
            hasCurrencyCue = true
            idx++

            // Handle "48 euros 50" or "quarante cinq euros cinquante"
            if (idx < tokens.size && FrenchNumberParser.isNumberToken(tokens[idx].norm)) {
                val centsTokens = mutableListOf<String>()
                var centsIdx = idx
                while (centsIdx < tokens.size && (FrenchNumberParser.isNumberToken(tokens[centsIdx].norm) || (tokens[centsIdx].norm == "et" && centsTokens.isNotEmpty()))) {
                    centsTokens.add(tokens[centsIdx].norm)
                    centsIdx++
                }
                val centsVal = FrenchNumberParser.parseTokens(centsTokens)
                val afterCentsNorm = tokens.getOrNull(centsIdx)?.norm
                val nextIsDimensionOrUnit = afterCentsNorm != null && (detectUnit(afterCentsNorm) != null || detectField(afterCentsNorm) != null)
                if (!nextIsDimensionOrUnit && centsVal != null && centsVal >= 0.0 && centsVal < 100.0) {
                    val centsFraction = if (centsTokens.size == 1 && centsTokens[0].length == 1 && centsTokens[0].all { it.isDigit() }) {
                        centsVal / 10.0
                    } else {
                        centsVal / 100.0
                    }
                    priceValue += centsFraction
                    idx = centsIdx
                }
            }
        }

        // Consume trailing "par mètre carré" / "du m2" / "le mètre carré"
        var unitLook = idx
        var consumedSqm = false
        while (unitLook < tokens.size && unitLook < idx + 5) {
            val norm = tokens[unitLook].norm
            if (norm in setOf("par", "du", "le", "au", "de", "metre", "metres", "carre", "carres", "m2")) {
                if (norm == "carre" || norm == "carres" || norm == "m2") {
                    consumedSqm = true
                }
                unitLook++
            } else {
                break
            }
        }
        if (consumedSqm || (hasCurrencyCue && unitLook > idx)) {
            idx = unitLook
        }
        if (consumedSqm) {
            hasCurrencyCue = true
        }

        val roundedPrice = round(priceValue * 100.0) / 100.0
        if (roundedPrice < 0.0 || roundedPrice > 100_000.0) return null

        return PriceParseOutcome(
            value = roundedPrice,
            nextIdx = idx,
            hasCurrencyOrPerSqmCue = hasCurrencyCue
        )
    }

    private fun detectField(norm: String): DimensionField? = when (norm) {
        in hauteurAliases -> DimensionField.HAUTEUR
        in largeurAliases -> DimensionField.LARGEUR
        in longueurAliases -> DimensionField.LONGUEUR
        else -> null
    }

    private fun detectUnit(norm: String): Unit? = when (norm) {
        "m", "metre", "metres", "maitre", "maitres", "mettre" -> Unit.METER
        "cm", "centimetre", "centimetres" -> Unit.CENTIMETER
        "mm", "millimetre", "millimetres" -> Unit.MILLIMETER
        "dm", "decimetre", "decimetres" -> Unit.DECIMETER
        else -> null
    }

    private fun parseQuantityAfterField(tokens: List<Token>, startIdx: Int): Pair<ParsedDimensionValue, Int>? {
        var idx = startIdx
        var skipped = 0
        while (idx < tokens.size && skipped < 4 && tokens[idx].norm in fillerWords && !isNumberStart(tokens, idx)) {
            idx++
            skipped++
        }
        if (idx >= tokens.size) return null
        return parseQuantityAt(tokens, idx)
    }

    private fun isQuantityStart(tokens: List<Token>, idx: Int): Boolean {
        return isNumberStart(tokens, idx)
    }

    private fun isNumberStart(tokens: List<Token>, idx: Int): Boolean {
        if (idx >= tokens.size) return false
        val norm = tokens[idx].norm
        if (norm.matches(Regex("^\\d+(\\.\\d+)?$"))) return true
        if (norm == "un" || norm == "une") {
            val next = tokens.getOrNull(idx + 1)?.norm
            return next != null && (detectUnit(next) != null || next == "virgule" || next == "point")
        }
        if (norm in ambiguousNumberHomophones) {
            val next = tokens.getOrNull(idx + 1)?.norm
            return next != null && (
                detectUnit(next) != null ||
                    next == "virgule" ||
                    next == "point" ||
                    FrenchNumberParser.isNumberToken(next)
                )
        }
        return FrenchNumberParser.isNumberToken(norm)
    }

    private fun parseQuantityAt(tokens: List<Token>, startIdx: Int): Pair<ParsedDimensionValue, Int>? {
        var idx = startIdx
        val numberTokens = mutableListOf<String>()

        while (idx < tokens.size) {
            val norm = tokens[idx].norm
            if (norm == "virgule" || norm == "point") {
                if (numberTokens.isEmpty()) break
                numberTokens.add(norm)
                idx = advancePastPostDecimalNoise(tokens, idx + 1)
            } else if (norm == "et" && numberTokens.isNotEmpty() && idx + 1 < tokens.size && FrenchNumberParser.isNumberToken(tokens[idx + 1].norm)) {
                numberTokens.add(norm)
                idx++
            } else if (FrenchNumberParser.isNumberToken(norm)) {
                if (numberTokens.isNotEmpty() && norm.all { it.isDigit() } && numberTokens.last().all { it.isDigit() || it == '.' }) {
                    break
                }
                numberTokens.add(norm)
                idx++
            } else {
                break
            }
        }

        if (numberTokens.isEmpty()) return null
        val baseValue = FrenchNumberParser.parseTokens(numberTokens) ?: return null

        val unit = if (idx < tokens.size) detectUnit(tokens[idx].norm) else null
        if (unit != null) {
            idx++
        }

        var finalValue = baseValue
        var finalUnit = unit ?: Unit.METER
        if (unit == Unit.METER && idx < tokens.size && isCompoundSubMeterStart(tokens, idx)) {
            val subTokens = mutableListOf<String>()
            var subIdx = idx
            val hasLeadingZero = tokens[subIdx].norm == "zero" || tokens[subIdx].norm == "0"
            while (subIdx < tokens.size && (FrenchNumberParser.isNumberToken(tokens[subIdx].norm) || (tokens[subIdx].norm == "et" && subTokens.isNotEmpty()))) {
                subTokens.add(tokens[subIdx].norm)
                subIdx++
            }
            val subVal = FrenchNumberParser.parseTokens(subTokens)
            val tokenAfterSub = tokens.getOrNull(subIdx)?.norm
            val nextIsDifferentUnit = tokenAfterSub != null && detectUnit(tokenAfterSub) != null
            if (!nextIsDifferentUnit && subVal != null && subVal >= 0.0 && subVal < 100.0) {
                val fraction = if (hasLeadingZero && subVal < 10.0) {
                    subVal / 100.0
                } else if (subTokens.size == 1 && subTokens[0].length == 1 && subTokens[0].all { it.isDigit() }) {
                    subVal / 10.0
                } else {
                    subVal / 100.0
                }
                finalValue = baseValue + fraction
                idx = subIdx
                finalUnit = Unit.METER
            }
        }

        val meters = roundMeters(finalValue * finalUnit.factorToMeters)
        if (meters <= 0.0 || meters > 1000.0) {
            return null
        }

        return ParsedDimensionValue(
            field = DimensionField.HAUTEUR,
            meters = meters,
            originalValue = roundMeters(finalValue),
            unitLabel = finalUnit.displayLabel
        ) to idx
    }

    private fun advancePastPostDecimalNoise(tokens: List<Token>, startIdx: Int): Int {
        var look = startIdx
        var skipped = 0
        while (look < tokens.size && skipped < 2 && tokens[look].norm in postDecimalNoiseWords) {
            look++
            skipped++
        }
        return if (skipped > 0 && look < tokens.size && FrenchNumberParser.isNumberToken(tokens[look].norm)) {
            look
        } else {
            startIdx
        }
    }

    private fun isCompoundSubMeterStart(tokens: List<Token>, idx: Int): Boolean {
        val norm = tokens[idx].norm
        if (norm == "un" || norm == "une") return false
        return FrenchNumberParser.isNumberToken(norm)
    }

    private fun roundMeters(value: Double): Double = round(value * 1000.0) / 1000.0

    private fun buildConfirmationSpeech(
        values: List<ParsedDimensionValue>,
        nomChantier: String?,
        prixAuM2Eur: Double?
    ): String {
        val parts = mutableListOf<String>()

        if (!nomChantier.isNullOrBlank()) {
            parts.add("chantier $nomChantier")
        }

        values.forEach { item ->
            val metersSpeech = FrenchFormatters.formatMetersForSpeech(item.meters)
            val fieldName = item.field.labelFr.lowercase()
            val metersWord = if (item.meters < 2.0) "mètre" else "mètres"
            if (item.unitLabel != "m") {
                val origSpeech = FrenchFormatters.formatMetersForSpeech(item.originalValue)
                val isOrigSingular = item.originalValue < 2.0
                val unitWord = when (item.unitLabel) {
                    "cm" -> if (isOrigSingular) "centimètre" else "centimètres"
                    "mm" -> if (isOrigSingular) "millimètre" else "millimètres"
                    "dm" -> if (isOrigSingular) "décimètre" else "décimètres"
                    else -> if (isOrigSingular) "mètre" else "mètres"
                }
                parts.add("$fieldName de $origSpeech $unitWord enregistrée à $metersSpeech $metersWord")
            } else {
                parts.add("$fieldName à $metersSpeech $metersWord")
            }
        }

        if (prixAuM2Eur != null) {
            val prixSpeech = FrenchFormatters.formatMetersForSpeech(prixAuM2Eur)
            val euroWord = if (prixAuM2Eur < 2.0) "euro" else "euros"
            parts.add("prix à $prixSpeech $euroWord par mètre carré")
        }

        val joined = when (parts.size) {
            1 -> parts[0]
            2 -> "${parts[0]}, et ${parts[1]}"
            else -> parts.dropLast(1).joinToString(", ") + ", et " + parts.last()
        }
        return "Bien compris : $joined."
    }

    private fun notUnderstood(): DimensionParseResult {
        return DimensionParseResult(
            understood = false,
            confirmationSpeechFr = "Je n'ai pas compris. Veuillez dicter le chantier, les dimensions ou le prix en euros par mètre carré."
        )
    }
}
