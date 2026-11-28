package com.example.domain.nlu

import kotlin.math.round

/**
 * Offline French NLU interpreter for construction site dimension dictation.
 * Handles numeric and spoken French numbers, unit conversions (cm, mm, dm, m),
 * compound meter expressions ("2 mètres 50"), and common STT typos ("longeur", "centi-mètres", "à").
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

    private val fillerWords = setOf(
        "de", "du", "d", "a", "est", "fait", "faire", "environ", "egal", "egale",
        "mesure", "mesurant", "sous", "pour", "avec", "et", "une", "un", "la", "le", "les", "l"
    )

    private val clearKeywords = setOf("effacer", "efface", "reinitialiser", "reinitialise", "vider", "vide")

    fun interpret(transcript: String): DimensionParseResult {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) {
            return notUnderstood()
        }

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty()) {
            return notUnderstood()
        }

        // Check if explicit clear command without dimensions
        if (tokens.any { it.norm in clearKeywords } &&
            tokens.none { detectField(it.norm) != null }
        ) {
            return DimensionParseResult(
                clearRequested = true,
                understood = true,
                confirmationSpeechFr = "D'accord, les dimensions ont été effacées."
            )
        }

        val extracted = linkedMapOf<DimensionField, ParsedDimensionValue>()
        var i = 0
        while (i < tokens.size) {
            val field = detectField(tokens[i].norm)
            if (field != null) {
                val parsed = parseQuantityAfterField(tokens, i + 1)
                if (parsed != null) {
                    val (quantity, nextIndex) = parsed
                    extracted[field] = quantity.copy(field = field)
                    i = nextIndex
                    continue
                }
            } else if (isQuantityStart(tokens, i)) {
                // Support "4 mètres de longueur" (quantity before field keyword)
                val parsed = parseQuantityAt(tokens, i)
                if (parsed != null) {
                    val (quantity, afterQtyIdx) = parsed
                    var look = afterQtyIdx
                    while (look < tokens.size && look < afterQtyIdx + 3 && tokens[look].norm in fillerWords) {
                        look++
                    }
                    if (look < tokens.size) {
                        val trailingField = detectField(tokens[look].norm)
                        if (trailingField != null && trailingField !in extracted) {
                            extracted[trailingField] = quantity.copy(field = trailingField)
                            i = look + 1
                            continue
                        }
                    }
                }
            }
            i++
        }

        if (extracted.isEmpty()) {
            return notUnderstood()
        }

        val hauteur = extracted[DimensionField.HAUTEUR]?.meters
        val largeur = extracted[DimensionField.LARGEUR]?.meters
        val longueur = extracted[DimensionField.LONGUEUR]?.meters

        val confirmation = buildConfirmationSpeech(extracted.values.toList())
        return DimensionParseResult(
            hauteurMeters = hauteur,
            largeurMeters = largeur,
            longueurMeters = longueur,
            extractedFields = extracted.values.toList(),
            understood = true,
            confirmationSpeechFr = confirmation
        )
    }

    private fun tokenize(input: String): List<Token> = tokenizePreservingDecimalCommas(input)

    private fun tokenizePreservingDecimalCommas(input: String): List<Token> {
        var prepared = FrenchNumberParser.normalizeAscii(input)
        // Protect decimal commas/dots inside numbers like "2,5" or "2.5"
        prepared = prepared.replace(Regex("(\\d),(\\d)"), "$1__DEC__$2")
        prepared = prepared.replace(Regex("(\\d)\\.(\\d)"), "$1__DEC__$2")

        // Normalize "2m50" -> "2 m 50" and attached units "2,5m" -> "2,5 m"
        prepared = prepared.replace(Regex("(\\d+)\\s*m\\s*(\\d{1,2})\\b"), "$1 m $2")
        prepared = prepared.replace(
            Regex("(\\d+(?:__DEC__\\d+)?)\\s*(centi[-\\s]?metres?|milli[-\\s]?metres?|deci[-\\s]?metres?|metres?|cm|mm|dm|m)\\b"),
            "$1 $2"
        )

        prepared = prepared.replace(Regex("\\bcenti[-\\s]+metres?\\b"), "centimetres")
        prepared = prepared.replace(Regex("\\bmilli[-\\s]+metres?\\b"), "millimetres")
        prepared = prepared.replace(Regex("\\bdeci[-\\s]+metres?\\b"), "decimetres")
        prepared = prepared.replace(Regex("\\bsous[-\\s]+plafond\\b"), "plafond")

        prepared = prepared.replace(Regex("[,.;:!?()\"'’/]"), " ")
        prepared = prepared.replace("__DEC__", ".")

        return prepared
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { raw ->
                Token(raw = raw, norm = raw)
            }
    }

    private fun detectField(norm: String): DimensionField? = when (norm) {
        in hauteurAliases -> DimensionField.HAUTEUR
        in largeurAliases -> DimensionField.LARGEUR
        in longueurAliases -> DimensionField.LONGUEUR
        else -> null
    }

    private fun detectUnit(norm: String): Unit? = when (norm) {
        "m", "metre", "metres" -> Unit.METER
        "cm", "centimetre", "centimetres" -> Unit.CENTIMETER
        "mm", "millimetre", "millimetres" -> Unit.MILLIMETER
        "dm", "decimetre", "decimetres" -> Unit.DECIMETER
        else -> null
    }

    private fun parseQuantityAfterField(tokens: List<Token>, startIdx: Int): Pair<ParsedDimensionValue, Int>? {
        var idx = startIdx
        // Skip up to 4 connector/filler words ("de", "est", "a", "fait", "environ")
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
        // Avoid treating lone "un"/"une" filler as number unless followed by unit or number word
        if (norm == "un" || norm == "une") {
            val next = tokens.getOrNull(idx + 1)?.norm
            return next != null && (detectUnit(next) != null || next == "virgule" || next == "point")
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
                idx++
            } else if (norm == "et" && numberTokens.isNotEmpty() && idx + 1 < tokens.size && FrenchNumberParser.isNumberToken(tokens[idx + 1].norm)) {
                numberTokens.add(norm)
                idx++
            } else if (FrenchNumberParser.isNumberToken(norm)) {
                // Stop if we already collected a digit number and see another digit number without separator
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

        // Check compound meter expression: "2 mètres 50" or "deux mètres cinquante" or "2 mètres zéro cinq"
        var finalValue = baseValue
        var finalUnit = unit ?: Unit.METER
        if (unit == Unit.METER && idx < tokens.size && isCompoundSubMeterStart(tokens, idx)) {
            val subTokens = mutableListOf<String>()
            var subIdx = idx
            val hasLeadingZero = tokens[subIdx].norm == "zero" || tokens[subIdx].norm == "0"
            while (subIdx < tokens.size && (FrenchNumberParser.isNumberToken(tokens[subIdx].norm) || (tokens[subIdx].norm == "et" && subTokens.isNotEmpty()))) {
                // Do not consume if followed by another field keyword that uses this number? Wait: in "2 mètres 50 largeur 3 mètres",
                // subTokens stops before "largeur" because "largeur" is not a number token!
                subTokens.add(tokens[subIdx].norm)
                subIdx++
            }
            val subVal = FrenchNumberParser.parseTokens(subTokens)
            // Ensure next token isn't a unit for a DIFFERENT field (e.g. "2 mètres 3 mètres de largeur")
            val tokenAfterSub = tokens.getOrNull(subIdx)?.norm
            val nextIsDifferentUnit = tokenAfterSub != null && detectUnit(tokenAfterSub) != null
            if (!nextIsDifferentUnit && subVal != null && subVal >= 0.0 && subVal < 100.0) {
                val fraction = if (hasLeadingZero && subVal < 10.0) {
                    subVal / 100.0
                } else if (subTokens.size == 1 && subTokens[0].length == 1 && subTokens[0].all { it.isDigit() }) {
                    // "2 m 5" -> 2.5 m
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
            field = DimensionField.HAUTEUR, // placeholder, overwritten by caller
            meters = meters,
            originalValue = roundMeters(finalValue),
            unitLabel = finalUnit.displayLabel
        ) to idx
    }

    private fun isCompoundSubMeterStart(tokens: List<Token>, idx: Int): Boolean {
        val norm = tokens[idx].norm
        if (norm == "un" || norm == "une") return false
        return FrenchNumberParser.isNumberToken(norm)
    }

    private fun roundMeters(value: Double): Double = round(value * 1000.0) / 1000.0

    private fun buildConfirmationSpeech(values: List<ParsedDimensionValue>): String {
        val parts = values.map { item ->
            val metersSpeech = FrenchFormatters.formatMetersForSpeech(item.meters)
            val fieldName = item.field.labelFr.lowercase()
            if (item.unitLabel != "m") {
                val origSpeech = FrenchFormatters.formatMetersForSpeech(item.originalValue)
                val unitWord = when (item.unitLabel) {
                    "cm" -> "centimètres"
                    "mm" -> "millimètres"
                    "dm" -> "décimètres"
                    else -> "mètres"
                }
                "$fieldName de $origSpeech $unitWord enregistrée à $metersSpeech mètres"
            } else {
                "$fieldName à $metersSpeech mètres"
            }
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
            confirmationSpeechFr = "Je n'ai pas compris les dimensions. Veuillez dicter la hauteur, la largeur ou la longueur en mètres ou en centimètres."
        )
    }
}
