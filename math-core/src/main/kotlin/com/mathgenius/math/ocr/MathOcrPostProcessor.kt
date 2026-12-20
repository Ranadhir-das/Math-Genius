package com.mathgenius.math.ocr

import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.model.MathProblemRequest
import kotlin.math.abs

/**
 * Pure-Kotlin mathematical OCR spatial reconstructor, normalizer, and ambiguity analyzer.
 *
 * Transforms engine-agnostic [OcrRawDocument] bounding boxes and text into editable
 * mathematical expressions while upholding two core safety guarantees:
 * 1. Never fabricates recognition confidence.
 * 2. Never silently mutates an uncertain visual ambiguity into a different math question;
 *    instead surfaces clear warnings and optional user-approved suggestions.
 */
class MathOcrPostProcessor(
    private val parser: OfflineQuestionParser = OfflineQuestionParser()
) {

    fun process(
        document: OcrRawDocument,
        extraImageWarnings: List<OcrWarning> = emptyList()
    ): MathOcrResult {
        val nonBlankLines = document.lines
            .filter { it.text.isNotBlank() }
            .sortedWith(compareBy<OcrLine> { it.box.top }.thenBy { it.box.left })

        if (nonBlankLines.isEmpty()) {
            return MathOcrResult(
                rawRecognizedText = "",
                reconstructedExpression = "",
                candidateLines = emptyList(),
                averageConfidence = null,
                requiresUserReview = true,
                warnings = extraImageWarnings + OcrWarning(
                    code = OcrWarningCode.UNPARSEABLE_EXPRESSION,
                    message = "No readable mathematical text was detected in the image.",
                    severity = OcrWarningSeverity.CAUTION
                ),
                detectedStructures = emptyList(),
                isParserReady = false
            )
        }

        val rawText = nonBlankLines.joinToString("\n") { it.text.trim() }
        val avgConfidence = computeRealAverageConfidence(nonBlankLines)
        val warnings = extraImageWarnings.toMutableList()
        val structures = mutableSetOf<String>()

        // 1. Reconstruct each individual line using symbol/element geometry (superscripts & subscripts)
        val lineEntries = nonBlankLines.map { line ->
            val reconstructed = reconstructLineGeometry(line, warnings, structures)
            LineEntry(line = line, reconstructed = reconstructed)
        }

        // 2. Detect vertically stacked fractions across lines (with or without explicit bar token/hint)
        val mergedLines = reconstructStackedFractions(
            entries = lineEntries,
            horizontalBars = document.horizontalBars,
            warnings = warnings,
            structures = structures
        )

        // 3. Normalize safe Unicode math characters per line
        val normalizedLines = mergedLines
            .map { normalizeSafeMathSymbols(it) }
            .filter { it.isNotBlank() }

        // 4. Multi-line handling
        val primaryExpression: String
        if (normalizedLines.size > 1) {
            structures.add("Multi-line expression (${normalizedLines.size} lines)")
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.MULTI_LINE_DETECTED,
                    message = "Detected ${normalizedLines.size} lines. Select the line you want to solve or edit the expression below.",
                    severity = OcrWarningSeverity.CAUTION
                )
            )
            // Pick first line that appears mathematically meaningful as default editable draft
            primaryExpression = normalizedLines.firstOrNull { it.any(Char::isDigit) || it.contains('=') }
                ?: normalizedLines.first()
        } else {
            primaryExpression = normalizedLines.firstOrNull().orEmpty()
        }

        // 5. Visual ambiguity analysis (NEVER silently alters uncertain semantics)
        analyzeVisualAmbiguities(primaryExpression, warnings)

        // 6. Real confidence threshold check
        if (avgConfidence != null && avgConfidence < LOW_CONFIDENCE_THRESHOLD) {
            val pct = (avgConfidence * 100).toInt()
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.LOW_CONFIDENCE,
                    message = "Recognition confidence is $pct%. Please review and correct before solving.",
                    severity = OcrWarningSeverity.CAUTION
                )
            )
        }

        // 7. Dry-run compatibility check against existing Phase 2 parser
        val parseOk = primaryExpression.isNotBlank() && try {
            parser.parseDetailed(MathProblemRequest(rawInput = primaryExpression))
            true
        } catch (_: Exception) {
            false
        }

        if (!parseOk && primaryExpression.isNotBlank()) {
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.UNPARSEABLE_EXPRESSION,
                    message = "The recognized text needs quick editing before the offline solver can parse it.",
                    severity = OcrWarningSeverity.CAUTION
                )
            )
        }

        val distinctWarnings = warnings.distinctBy { it.code to it.message }
        val requiresReview = !parseOk ||
            distinctWarnings.any { it.severity == OcrWarningSeverity.CAUTION } ||
            (avgConfidence != null && avgConfidence < LOW_CONFIDENCE_THRESHOLD)

        return MathOcrResult(
            rawRecognizedText = rawText,
            reconstructedExpression = primaryExpression,
            candidateLines = normalizedLines,
            averageConfidence = avgConfidence,
            requiresUserReview = requiresReview,
            warnings = distinctWarnings,
            detectedStructures = structures.toList(),
            isParserReady = parseOk
        )
    }

    /**
     * Convenience entry point for normalizing raw OCR text strings (e.g., unit tests or
     * engines without per-symbol bounding boxes).
     */
    fun normalizePlainText(rawText: String): MathOcrResult {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, text ->
                OcrLine(
                    text = text,
                    box = OcrBox(
                        left = 0f,
                        top = idx * 40f,
                        right = (text.length * 16).coerceAtLeast(20).toFloat(),
                        bottom = idx * 40f + 30f
                    )
                )
            }
        return process(OcrRawDocument(lines = lines, imageWidth = 400, imageHeight = 200))
    }

    private data class LineEntry(
        val line: OcrLine,
        val reconstructed: String
    )

    private data class GeometryUnit(
        val text: String,
        val box: OcrBox,
        val elementIndex: Int
    )

    private fun reconstructLineGeometry(
        line: OcrLine,
        warnings: MutableList<OcrWarning>,
        structures: MutableSet<String>
    ): String {
        // Flatten to finest available units while preserving element boundaries so symbols
        // within the same OCR token (e.g. "15", "25") are never split by an artificial space.
        val units: List<GeometryUnit> = when {
            line.elements.any { it.symbols.isNotEmpty() } -> {
                line.elements.flatMapIndexed { elemIdx, elem ->
                    if (elem.symbols.isNotEmpty()) {
                        elem.symbols.map { GeometryUnit(it.text, it.box, elemIdx) }
                    } else {
                        listOf(GeometryUnit(elem.text, elem.box, elemIdx))
                    }
                }
            }
            line.elements.isNotEmpty() -> line.elements.mapIndexed { idx, elem ->
                GeometryUnit(elem.text, elem.box, idx)
            }
            else -> return line.text.trim()
        }

        if (units.size < 2) return line.text.trim()

        val sorted = units.sortedBy { it.box.left }
        val sb = StringBuilder()
        var baselineBox = sorted.first().box
        var inSuperscript = false
        var inSubscript = false
        val scriptBuffer = StringBuilder()

        fun flushScript() {
            if (scriptBuffer.isEmpty()) return
            val content = scriptBuffer.toString().trim()
            if (inSuperscript) {
                if (content.length == 1 && content[0].isDigit()) {
                    sb.append("^").append(content)
                } else {
                    sb.append("^(").append(content).append(")")
                }
                structures.add("Superscript exponent")
                warnings.add(
                    OcrWarning(
                        code = OcrWarningCode.SUPERSCRIPT_RECONSTRUCTED,
                        message = "Detected raised exponent '^$content' from symbol layout — please confirm.",
                        severity = OcrWarningSeverity.INFO
                    )
                )
            } else if (inSubscript) {
                sb.append("_").append(content)
                structures.add("Subscript notation")
                warnings.add(
                    OcrWarning(
                        code = OcrWarningCode.SUBSCRIPT_DETECTED,
                        message = "Detected subscript '_$content'. Note: Phase 2 algebra solves standard variables like x without subscripts.",
                        severity = OcrWarningSeverity.CAUTION
                    )
                )
            }
            scriptBuffer.clear()
            inSuperscript = false
            inSubscript = false
        }

        sb.append(sorted.first().text)

        for (i in 1 until sorted.size) {
            val unit = sorted[i]
            val prevUnit = sorted[i - 1]
            val text = unit.text
            val box = unit.box
            val prevText = prevUnit.text
            val prevBox = prevUnit.box

            val baseH = baselineBox.height.coerceAtLeast(1f)
            val isSmaller = box.height <= baseH * 0.80f
            val isRaised = box.centerY < baselineBox.centerY - baseH * 0.22f &&
                box.bottom < baselineBox.bottom - baseH * 0.14f
            val isLowered = box.centerY > baselineBox.centerY + baseH * 0.22f &&
                box.top > baselineBox.top + baseH * 0.14f
            val horizontalGap = box.left - prevBox.right
            val isAdjacent = horizontalGap <= baseH * 1.4f
            val canAttachScript = prevText.lastOrNull()?.let { it.isLetterOrDigit() || it == ')' } == true

            val validScriptToken = text.all { it.isLetterOrDigit() || it == '-' || it == '+' }

            if (isAdjacent && isSmaller && isRaised && validScriptToken && (inSuperscript || canAttachScript)) {
                if (inSubscript) flushScript()
                inSuperscript = true
                scriptBuffer.append(text)
            } else if (isAdjacent && isSmaller && isLowered && validScriptToken && (inSubscript || canAttachScript)) {
                if (inSuperscript) flushScript()
                inSubscript = true
                scriptBuffer.append(text)
            } else {
                flushScript()
                // Preserve intentional space ONLY across distinct OCR elements, never splitting
                // multi-digit numbers or tokens grouped inside the same OCR element (e.g., "15").
                val crossesElement = unit.elementIndex != prevUnit.elementIndex
                if (crossesElement && horizontalGap > baseH * 0.30f && sb.isNotEmpty() && sb.last() != ' ') {
                    sb.append(' ')
                }
                sb.append(text)
                // Advance baseline on normal-sized tokens (avoid shifting baseline on dots/dashes)
                if (box.height >= baseH * 0.55f) {
                    baselineBox = box
                }
            }
        }
        flushScript()
        return sb.toString().trim()
    }

    private fun reconstructStackedFractions(
        entries: List<LineEntry>,
        horizontalBars: List<HorizontalBarHint>,
        warnings: MutableList<OcrWarning>,
        structures: MutableSet<String>
    ): List<String> {
        if (entries.size < 2) return entries.map { it.reconstructed }

        val consumed = BooleanArray(entries.size)
        val output = mutableListOf<String>()
        var i = 0

        while (i < entries.size) {
            if (consumed[i]) {
                i++
                continue
            }

            // Pattern A: 3 consecutive lines -> numerator / bar-only line ('-', '—', '_') / denominator
            if (i + 2 < entries.size && !consumed[i + 1] && !consumed[i + 2]) {
                val top = entries[i]
                val mid = entries[i + 1]
                val bot = entries[i + 2]
                val isBarToken = mid.reconstructed.trim().all { it in setOf('-', '−', '–', '—', '_') } &&
                    mid.reconstructed.isNotBlank()
                if (isBarToken &&
                    top.line.box.horizontalOverlapRatio(bot.line.box) >= 0.40f &&
                    !top.reconstructed.contains('=') &&
                    !bot.reconstructed.contains('=')
                ) {
                    val expr = formatFractionPair(top.reconstructed, bot.reconstructed)
                    output.add(expr)
                    consumed[i] = true
                    consumed[i + 1] = true
                    consumed[i + 2] = true
                    structures.add("Stacked fraction")
                    warnings.add(
                        OcrWarning(
                            code = OcrWarningCode.STACKED_FRACTION_RECONSTRUCTED,
                            message = "Reconstructed stacked fraction '$expr' — verify numerator and denominator.",
                            severity = OcrWarningSeverity.INFO
                        )
                    )
                    i += 3
                    continue
                }
            }

            // Pattern B: 2 vertically stacked lines separated by a detected horizontal bar in the binary image
            if (i + 1 < entries.size && !consumed[i + 1]) {
                val top = entries[i]
                val bot = entries[i + 1]
                val overlap = top.line.box.horizontalOverlapRatio(bot.line.box)
                val gap = bot.line.box.top - top.line.box.bottom
                val maxAllowedGap = maxOf(top.line.box.height, bot.line.box.height) * 1.8f

                val hasBarBetween = horizontalBars.any { bar ->
                    val barY = bar.box.centerY
                    barY >= top.line.box.bottom - top.line.box.height * 0.25f &&
                        barY <= bot.line.box.top + bot.line.box.height * 0.25f &&
                        bar.box.horizontalOverlapRatio(top.line.box) >= 0.40f &&
                        bar.box.horizontalOverlapRatio(bot.line.box) >= 0.40f
                }

                if (hasBarBetween &&
                    overlap >= 0.40f &&
                    gap >= -top.line.box.height * 0.2f &&
                    gap <= maxAllowedGap &&
                    !top.reconstructed.contains('=') &&
                    !bot.reconstructed.contains('=')
                ) {
                    val expr = formatFractionPair(top.reconstructed, bot.reconstructed)
                    output.add(expr)
                    consumed[i] = true
                    consumed[i + 1] = true
                    structures.add("Stacked fraction")
                    warnings.add(
                        OcrWarning(
                            code = OcrWarningCode.STACKED_FRACTION_RECONSTRUCTED,
                            message = "Reconstructed stacked fraction '$expr' from detected fraction bar — please confirm.",
                            severity = OcrWarningSeverity.INFO
                        )
                    )
                    i += 2
                    continue
                }
            }

            output.add(entries[i].reconstructed)
            consumed[i] = true
            i++
        }
        return output
    }

    private fun formatFractionPair(numeratorRaw: String, denominatorRaw: String): String {
        val num = numeratorRaw.trim()
        val den = denominatorRaw.trim()
        val numWrapped = if (needsParenthesesInFraction(num)) "($num)" else num
        val denWrapped = if (needsParenthesesInFraction(den)) "($den)" else den
        return "$numWrapped/$denWrapped"
    }

    private fun needsParenthesesInFraction(part: String): Boolean {
        return part.any { it in setOf('+', '-', ' ', '*', '/', '×', '÷') }
    }

    /**
     * Applies only mathematically unambiguous typographic normalizations.
     * Never silently rewrites ambiguous letters (`l`, `O`, `x`, `V`).
     */
    fun normalizeSafeMathSymbols(input: String): String {
        var s = input.trim()

        // Normalize Unicode minus/dash/multiply/divide
        s = s
            .replace('−', '-')
            .replace('–', '-')
            .replace('—', '-')
            .replace('·', '×')
            .replace('∙', '×')
            .replace('∗', '×')
            .replace('÷', '÷')

        // Normalize Unicode fraction characters
        s = s
            .replace("½", "1/2")
            .replace("⅓", "1/3")
            .replace("⅔", "2/3")
            .replace("¼", "1/4")
            .replace("¾", "3/4")
            .replace("⅕", "1/5")
            .replace("⅛", "1/8")

        // Normalize Unicode superscript sequences (e.g., x² -> x^2, 2⁻¹ -> 2^(-1))
        s = UNICODE_SUPERSCRIPT_RUN.replace(s) { match ->
            val mapped = match.value.map { SUPERSCRIPT_MAP[it] ?: it }.joinToString("")
            if (mapped.length == 1 && mapped[0].isDigit()) "^$mapped" else "^($mapped)"
        }

        // Normalize Unicode subscript sequences (e.g., x₁ -> x_1)
        s = UNICODE_SUBSCRIPT_RUN.replace(s) { match ->
            val mapped = match.value.map { SUBSCRIPT_MAP[it] ?: it }.joinToString("")
            "_$mapped"
        }

        // Normalize bare radical before numbers/parens (√25 -> √(25), ∛27 -> ∛(27))
        s = Regex("""√\s*(\d+(?:\.\d+)?)""").replace(s) { "√(${it.groupValues[1]})" }
        s = Regex("""∛\s*(-?\d+(?:\.\d+)?)""").replace(s) { "∛(${it.groupValues[1]})" }
        s = Regex("""(?i)\bsqrt\s+(\d+(?:\.\d+)?)""").replace(s) { "√(${it.groupValues[1]})" }
        s = Regex("""(?i)\bcbrt\s+(-?\d+(?:\.\d+)?)""").replace(s) { "∛(${it.groupValues[1]})" }

        // Collapse excessive internal spaces
        s = s.replace(Regex("""[ \t]{2,}"""), " ")
        return s.trim()
    }

    private fun analyzeVisualAmbiguities(
        expression: String,
        warnings: MutableList<OcrWarning>
    ) {
        if (expression.isBlank()) return

        // 1. Subscript present from Unicode normalization
        if (expression.contains('_') && warnings.none { it.code == OcrWarningCode.SUBSCRIPT_DETECTED }) {
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.SUBSCRIPT_DETECTED,
                    message = "Expression contains subscripts ('_'). Edit variable names if you want Phase 2 algebra solving.",
                    severity = OcrWarningSeverity.CAUTION
                )
            )
        }

        // 2. 'l' or 'I' near digits or operators (likely OCR misread of '1')
        if (AMBIGUOUS_ONE_REGEX.containsMatchIn(expression)) {
            val suggested = AMBIGUOUS_ONE_REGEX.replace(expression) { match ->
                match.value.replace('l', '1').replace('I', '1')
            }
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.AMBIGUOUS_ONE_VS_L,
                    message = "Letter 'l' or 'I' appears in a numeric context and may be the digit '1'.",
                    severity = OcrWarningSeverity.CAUTION,
                    suggestedReplacement = suggested.takeIf { it != expression }
                )
            )
        }

        // 3. 'O' near digits or decimal point (likely OCR misread of '0')
        if (AMBIGUOUS_ZERO_REGEX.containsMatchIn(expression)) {
            val suggested = AMBIGUOUS_ZERO_REGEX.replace(expression) { match ->
                match.value.replace('O', '0').replace('o', '0')
            }
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.AMBIGUOUS_ZERO_VS_O,
                    message = "Letter 'O' appears next to numbers and may be the digit '0'.",
                    severity = OcrWarningSeverity.CAUTION,
                    suggestedReplacement = suggested.takeIf { it != expression }
                )
            )
        }

        // 4. 'x' or 'X' between two numbers (e.g., "3 x 4" or "12x5") -> variable vs multiplication
        if (AMBIGUOUS_X_MULTIPLY_REGEX.containsMatchIn(expression)) {
            val suggested = AMBIGUOUS_X_MULTIPLY_REGEX.replace(expression) { match ->
                "${match.groupValues[1]} × ${match.groupValues[2]}"
            }
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.AMBIGUOUS_X_VS_MULTIPLY,
                    message = "'x' appears between two numbers — confirm whether it is multiplication (×) or variable x.",
                    severity = OcrWarningSeverity.CAUTION,
                    suggestedReplacement = suggested.takeIf { it != expression }
                )
            )
        }

        // 5. 'V' or 'v' before a number or '(' (common OCR misread of √ square root)
        if (SUSPECTED_RADICAL_REGEX.containsMatchIn(expression)) {
            val suggested = SUSPECTED_RADICAL_REGEX.replace(expression) { match ->
                val inner = match.groupValues[1]
                if (inner.startsWith("(")) "√$inner" else "√($inner)"
            }
            warnings.add(
                OcrWarning(
                    code = OcrWarningCode.SUSPECTED_RADICAL,
                    message = "'V' before a number or parenthesis may be a square root symbol (√). Verify before solving.",
                    severity = OcrWarningSeverity.CAUTION,
                    suggestedReplacement = suggested.takeIf { it != expression }
                )
            )
        }
    }

    private fun computeRealAverageConfidence(lines: List<OcrLine>): Float? {
        val scores = mutableListOf<Float>()
        for (line in lines) {
            val symbolScores = line.elements.flatMap { it.symbols }.mapNotNull { it.confidence }
            if (symbolScores.isNotEmpty()) {
                scores.addAll(symbolScores)
            } else {
                val elementScores = line.elements.mapNotNull { it.confidence }
                if (elementScores.isNotEmpty()) {
                    scores.addAll(elementScores)
                } else {
                    line.confidence?.let { scores.add(it) }
                }
            }
        }
        if (scores.isEmpty()) return null
        return (scores.sum() / scores.size).coerceIn(0f, 1f)
    }

    companion object {
        const val LOW_CONFIDENCE_THRESHOLD = 0.75f

        private val SUPERSCRIPT_MAP = mapOf(
            '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
            '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
            '⁺' to '+', '⁻' to '-'
        )
        private val SUBSCRIPT_MAP = mapOf(
            '₀' to '0', '₁' to '1', '₂' to '2', '₃' to '3', '₄' to '4',
            '₅' to '5', '₆' to '6', '₇' to '7', '₈' to '8', '₉' to '9'
        )
        private val UNICODE_SUPERSCRIPT_RUN = Regex("""[⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻]+""")
        private val UNICODE_SUBSCRIPT_RUN = Regex("""[₀₁₂₃₄₅₆₇₈₉]+""")

        private val AMBIGUOUS_ONE_REGEX = Regex("""(?<=[\d+\-*/=().,\s]|^)[lI](?=[\d.,])|(?<=\d)[lI](?=[\d+\-*/=().,\s]|$)""")
        private val AMBIGUOUS_ZERO_REGEX = Regex("""(?<=[\d+\-*/=().,\s]|^)[Oo](?=[\d.])|(?<=\d)[Oo](?=[\d+\-*/=().,\s]|$)""")
        private val AMBIGUOUS_X_MULTIPLY_REGEX = Regex("""(\d+(?:\.\d+)?)\s*[xX]\s*(\d+(?:\.\d+)?)""")
        private val SUSPECTED_RADICAL_REGEX = Regex("""(?<![a-zA-Z])[Vv]\s*(\([^)]+\)|\d+(?:\.\d+)?)""")
    }
}
