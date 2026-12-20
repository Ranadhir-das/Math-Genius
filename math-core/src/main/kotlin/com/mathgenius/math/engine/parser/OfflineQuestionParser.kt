package com.mathgenius.math.engine.parser

import com.mathgenius.math.contract.QuestionParser
import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.ParsedQuestion
import com.mathgenius.math.model.SolveStatus

/**
 * Full parse artifact linking the public [ParsedQuestion] contract with the typed
 * [ParsedCommand] AST used by the offline solver, step generator, and verifier.
 */
data class DetailedParseResult(
    val parsedQuestion: ParsedQuestion,
    val command: ParsedCommand
)

/**
 * Offline implementation of [QuestionParser].
 *
 * Classifies arithmetic, fractions, percentages, algebraic expressions (simplify/expand/factor/substitute),
 * equations (linear/quadratic), and powers/roots cleanly with structured error handling.
 */
class OfflineQuestionParser : QuestionParser {

    override suspend fun parse(request: MathProblemRequest): Result<ParsedQuestion> {
        return try {
            Result.success(parseDetailed(request).parsedQuestion)
        } catch (e: MathParseException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(
                MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Parse Error",
                    message = e.message ?: "Unable to parse expression."
                )
            )
        }
    }

    fun parseDetailed(request: MathProblemRequest): DetailedParseResult {
        val raw = request.rawInput.trim()
        if (raw.isEmpty()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Empty Expression",
                message = "Enter a mathematical expression or equation to solve.",
                position = 0
            )
        }
        if (raw.length > MathTokenizer.MAX_INPUT_LENGTH) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Expression Too Long",
                message = "Input exceeds the offline safety limit of ${MathTokenizer.MAX_INPUT_LENGTH} characters."
            )
        }

        // 1. Check natural percentage phrases first (e.g. "20% of 150", "10% increase of 200")
        tryParsePercentagePhrase(raw)?.let { cmd ->
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = cmd.normalizedText,
                detectedCategory = MathCategory.ARITHMETIC,
                tokens = cmd.normalizedText.split(" "),
                metadata = mapOf("commandType" to "percentage", "percentageKind" to cmd.kind.name)
            )
            return DetailedParseResult(parsed, cmd)
        }

        // 2. Check fraction conversion / equivalence phrases
        tryParseFractionPhrase(raw)?.let { cmd ->
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = cmd.normalizedText,
                detectedCategory = MathCategory.FRACTIONS,
                tokens = cmd.normalizedText.split(" "),
                metadata = mapOf("commandType" to "fraction_operation", "fractionIntent" to cmd.intent.name)
            )
            return DetailedParseResult(parsed, cmd)
        }

        // 3. Check algebraic substitution phrases (e.g., "2x + 3, x = 5" or "evaluate 3x^2 - 1 for x = 2")
        tryParseSubstitutionPhrase(raw)?.let { cmd ->
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = cmd.normalizedText,
                detectedCategory = MathCategory.ALGEBRA,
                tokens = MathTokenizer.tokenize(cmd.normalizedText).dropLast(1).map { it.text },
                metadata = mapOf("commandType" to "algebra", "algebraIntent" to AlgebraIntent.SUBSTITUTE.name)
            )
            return DetailedParseResult(parsed, cmd)
        }

        // 4. Check explicit algebra command prefixes: expand / factor / simplify / solve
        tryParsePrefixedCommand(raw)?.let { return it }

        // 5. Standalone percentage value (e.g. "25%")
        val standalonePct = STANDALONE_PERCENT_REGEX.matchEntire(raw)
        if (standalonePct != null) {
            val pct = Rational.parseDecimal(standalonePct.groupValues[1])
            val cmd = ParsedCommand.Percentage(
                kind = PercentageKind.PERCENTAGE_VALUE,
                percent = pct,
                value = null,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}%"
            )
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = cmd.normalizedText,
                detectedCategory = MathCategory.ARITHMETIC,
                tokens = listOf(pct.toExactString(), "%"),
                metadata = mapOf("commandType" to "percentage", "percentageKind" to cmd.kind.name)
            )
            return DetailedParseResult(parsed, cmd)
        }

        // 6. Standard mathematical expression or equation
        val normalized = MathTokenizer.normalizeSymbols(raw)
        val tokens = MathTokenizer.tokenize(normalized)
        val ast = MathExpressionParser(tokens).parseTopLevel()
        return classifyAst(ast = ast, raw = raw, normalized = normalized, tokens = tokens, forcedIntent = null)
    }

    private fun tryParsePrefixedCommand(raw: String): DetailedParseResult? {
        val match = PREFIX_COMMAND_REGEX.matchEntire(raw) ?: return null
        val keyword = match.groupValues[1].lowercase()
        val body = match.groupValues[2].trim()
        if (body.isEmpty()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Missing Expression",
                message = "Please provide an expression after '$keyword'."
            )
        }
        val normalized = MathTokenizer.normalizeSymbols(body)
        val tokens = MathTokenizer.tokenize(normalized)
        val ast = MathExpressionParser(tokens).parseTopLevel()
        return when (keyword) {
            "expand" -> classifyAst(ast, raw, normalized, tokens, AlgebraIntent.EXPAND)
            "factor", "factorize", "factorise" -> classifyAst(ast, raw, normalized, tokens, AlgebraIntent.FACTOR)
            "simplify" -> {
                if (MathAstUtils.collectVariables(ast).isEmpty() && ast is MathExpr.BinaryOpNode && ast.op == BinaryOp.DIVIDE) {
                    val cmd = ParsedCommand.FractionOperation(
                        intent = FractionIntent.SIMPLIFY,
                        expr = ast,
                        originalText = raw,
                        normalizedText = normalized
                    )
                    DetailedParseResult(
                        ParsedQuestion(
                            originalInput = raw,
                            normalizedExpression = normalized,
                            detectedCategory = MathCategory.FRACTIONS,
                            tokens = tokens.dropLast(1).map { it.text },
                            metadata = mapOf("commandType" to "fraction_operation", "fractionIntent" to "SIMPLIFY")
                        ),
                        cmd
                    )
                } else {
                    classifyAst(ast, raw, normalized, tokens, AlgebraIntent.SIMPLIFY)
                }
            }
            "solve" -> classifyAst(ast, raw, normalized, tokens, null)
            else -> null
        }
    }

    private fun classifyAst(
        ast: MathExpr,
        raw: String,
        normalized: String,
        tokens: List<MathToken>,
        forcedIntent: AlgebraIntent?
    ): DetailedParseResult {
        val tokenStrings = tokens.dropLast(1).map { it.text }
        val hasDecimal = MathAstUtils.hasDecimalLiteral(ast)
        val vars = MathAstUtils.collectVariables(ast)

        if (ast is MathExpr.EquationNode) {
            val cmd = ParsedCommand.Equation(
                equation = ast,
                originalText = raw,
                normalizedText = normalized,
                hasDecimalLiteral = hasDecimal
            )
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = normalized,
                detectedCategory = MathCategory.ALGEBRA,
                tokens = tokenStrings,
                metadata = mapOf("commandType" to "equation", "variables" to vars.joinToString(","))
            )
            return DetailedParseResult(parsed, cmd)
        }

        if (vars.isNotEmpty()) {
            val intent = forcedIntent ?: if (MathAstUtils.hasExplicitParenthesizedProductOrPower(ast)) {
                AlgebraIntent.EXPAND
            } else {
                AlgebraIntent.SIMPLIFY
            }
            val cmd = ParsedCommand.Algebra(
                intent = intent,
                expr = ast,
                originalText = raw,
                normalizedText = normalized,
                hasDecimalLiteral = hasDecimal
            )
            val parsed = ParsedQuestion(
                originalInput = raw,
                normalizedExpression = normalized,
                detectedCategory = MathCategory.ALGEBRA,
                tokens = tokenStrings,
                metadata = mapOf("commandType" to "algebra", "algebraIntent" to intent.name)
            )
            return DetailedParseResult(parsed, cmd)
        }

        val hasMixed = MathAstUtils.hasMixedFraction(ast)
        val hasDivision = MathAstUtils.hasDivision(ast)
        val hasPowerOrRoot = MathAstUtils.hasPowerOrRoot(ast)
        val category = when {
            hasMixed || (hasDivision && !hasDecimal && !hasPowerOrRoot) -> MathCategory.FRACTIONS
            else -> MathCategory.ARITHMETIC
        }
        val cmd = ParsedCommand.NumericExpression(
            expr = ast,
            originalText = raw,
            normalizedText = normalized,
            hasDecimalLiteral = hasDecimal,
            hasFractionExpression = hasDivision,
            hasMixedFraction = hasMixed,
            hasPowerOrRoot = hasPowerOrRoot
        )
        val parsed = ParsedQuestion(
            originalInput = raw,
            normalizedExpression = normalized,
            detectedCategory = category,
            tokens = tokenStrings,
            metadata = mapOf(
                "commandType" to "numeric",
                "hasPowerOrRoot" to hasPowerOrRoot.toString(),
                "hasFraction" to (hasDivision || hasMixed).toString()
            )
        )
        return DetailedParseResult(parsed, cmd)
    }

    private fun tryParsePercentagePhrase(raw: String): ParsedCommand.Percentage? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")

        // "20% of 150"
        PERCENT_OF_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            val value = Rational.parseDecimal(m.groupValues[2])
            return ParsedCommand.Percentage(
                kind = PercentageKind.PERCENT_OF,
                percent = pct,
                value = value,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}% of ${value.formatPreferred(true)}"
            )
        }

        // "10% increase of 200" / "increase 200 by 10%"
        PERCENT_INCREASE_A_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            val value = Rational.parseDecimal(m.groupValues[2])
            return ParsedCommand.Percentage(
                kind = PercentageKind.PERCENT_INCREASE,
                percent = pct,
                value = value,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}% increase of ${value.formatPreferred(true)}"
            )
        }
        PERCENT_INCREASE_B_REGEX.matchEntire(cleaned)?.let { m ->
            val value = Rational.parseDecimal(m.groupValues[1])
            val pct = Rational.parseDecimal(m.groupValues[2])
            return ParsedCommand.Percentage(
                kind = PercentageKind.PERCENT_INCREASE,
                percent = pct,
                value = value,
                originalText = raw,
                normalizedText = "increase ${value.formatPreferred(true)} by ${pct.formatPreferred(true)}%"
            )
        }

        // "15% decrease of 200" / "decrease 200 by 15%"
        PERCENT_DECREASE_A_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            val value = Rational.parseDecimal(m.groupValues[2])
            return ParsedCommand.Percentage(
                kind = PercentageKind.PERCENT_DECREASE,
                percent = pct,
                value = value,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}% decrease of ${value.formatPreferred(true)}"
            )
        }
        PERCENT_DECREASE_B_REGEX.matchEntire(cleaned)?.let { m ->
            val value = Rational.parseDecimal(m.groupValues[1])
            val pct = Rational.parseDecimal(m.groupValues[2])
            return ParsedCommand.Percentage(
                kind = PercentageKind.PERCENT_DECREASE,
                percent = pct,
                value = value,
                originalText = raw,
                normalizedText = "decrease ${value.formatPreferred(true)} by ${pct.formatPreferred(true)}%"
            )
        }

        // "original value after 20% increase to 240" or "original value of 240 after 20% increase"
        ORIGINAL_VALUE_A_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            val dir = m.groupValues[2].lowercase()
            val finalVal = Rational.parseDecimal(m.groupValues[3])
            val kind = if (dir.startsWith("inc")) {
                PercentageKind.FIND_ORIGINAL_AFTER_INCREASE
            } else {
                PercentageKind.FIND_ORIGINAL_AFTER_DECREASE
            }
            return ParsedCommand.Percentage(
                kind = kind,
                percent = pct,
                value = finalVal,
                originalText = raw,
                normalizedText = "original value after ${pct.formatPreferred(true)}% $dir to ${finalVal.formatPreferred(true)}"
            )
        }
        ORIGINAL_VALUE_B_REGEX.matchEntire(cleaned)?.let { m ->
            val finalVal = Rational.parseDecimal(m.groupValues[1])
            val pct = Rational.parseDecimal(m.groupValues[2])
            val dir = m.groupValues[3].lowercase()
            val kind = if (dir.startsWith("inc")) {
                PercentageKind.FIND_ORIGINAL_AFTER_INCREASE
            } else {
                PercentageKind.FIND_ORIGINAL_AFTER_DECREASE
            }
            return ParsedCommand.Percentage(
                kind = kind,
                percent = pct,
                value = finalVal,
                originalText = raw,
                normalizedText = "original value of ${finalVal.formatPreferred(true)} after ${pct.formatPreferred(true)}% $dir"
            )
        }

        // "convert 25% to fraction" / "25% as fraction" / "convert 25% to decimal"
        PERCENT_TO_FRACTION_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            return ParsedCommand.Percentage(
                kind = PercentageKind.CONVERT_TO_FRACTION,
                percent = pct,
                value = null,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}% to fraction"
            )
        }
        PERCENT_TO_DECIMAL_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = Rational.parseDecimal(m.groupValues[1])
            return ParsedCommand.Percentage(
                kind = PercentageKind.CONVERT_TO_DECIMAL,
                percent = pct,
                value = null,
                originalText = raw,
                normalizedText = "${pct.formatPreferred(true)}% to decimal"
            )
        }

        return null
    }

    private fun tryParseFractionPhrase(raw: String): ParsedCommand.FractionOperation? {
        val cleaned = raw.trim()

        CONVERT_TO_FRACTION_REGEX.matchEntire(cleaned)?.let { m ->
            val body = MathTokenizer.normalizeSymbols(m.groupValues[1].trim())
            val expr = MathExpressionParser.parseExpressionOnly(body)
            return ParsedCommand.FractionOperation(
                intent = FractionIntent.TO_FRACTION,
                expr = expr,
                originalText = raw,
                normalizedText = "$body to fraction"
            )
        }

        CONVERT_TO_DECIMAL_REGEX.matchEntire(cleaned)?.let { m ->
            val body = MathTokenizer.normalizeSymbols(m.groupValues[1].trim())
            val expr = MathExpressionParser.parseExpressionOnly(body)
            return ParsedCommand.FractionOperation(
                intent = FractionIntent.TO_DECIMAL,
                expr = expr,
                originalText = raw,
                normalizedText = "$body to decimal"
            )
        }

        EQUIVALENT_FRACTIONS_REGEX.matchEntire(cleaned)?.let { m ->
            val body = MathTokenizer.normalizeSymbols(m.groupValues[1].trim())
            val expr = MathExpressionParser.parseExpressionOnly(body)
            return ParsedCommand.FractionOperation(
                intent = FractionIntent.EQUIVALENT_FRACTIONS,
                expr = expr,
                originalText = raw,
                normalizedText = "equivalent fractions of $body"
            )
        }

        return null
    }

    private fun tryParseSubstitutionPhrase(raw: String): ParsedCommand.Algebra? {
        val cleaned = raw.trim()
        val match = SUBSTITUTION_FOR_REGEX.matchEntire(cleaned)
            ?: SUBSTITUTION_COMMA_REGEX.matchEntire(cleaned)
            ?: return null

        val exprText = MathTokenizer.normalizeSymbols(match.groupValues[1].trim())
        val assignText = match.groupValues[2].trim()
        if (exprText.isEmpty() || assignText.isEmpty()) return null

        val expr = MathExpressionParser.parseExpressionOnly(exprText)
        val assignments = linkedMapOf<String, MathExpr>()
        val parts = assignText.split(Regex("""[,;]|(?:\band\b)""", RegexOption.IGNORE_CASE))
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val eqParts = trimmed.split("=")
            if (eqParts.size != 2) return null
            val varName = eqParts[0].trim().lowercase()
            if (varName.length != 1 || !varName[0].isLetter()) return null
            val valExpr = MathExpressionParser.parseExpressionOnly(MathTokenizer.normalizeSymbols(eqParts[1].trim()))
            assignments[varName] = valExpr
        }
        if (assignments.isEmpty()) return null

        return ParsedCommand.Algebra(
            intent = AlgebraIntent.SUBSTITUTE,
            expr = expr,
            substitutions = assignments,
            originalText = raw,
            normalizedText = exprText,
            hasDecimalLiteral = MathAstUtils.hasDecimalLiteral(expr) ||
                assignments.values.any { MathAstUtils.hasDecimalLiteral(it) }
        )
    }

    companion object {
        private const val NUM = """(-?\d+(?:\.\d+)?)"""

        private val STANDALONE_PERCENT_REGEX = Regex("""^\s*$NUM\s*%\s*$""")
        private val PERCENT_OF_REGEX = Regex("""(?i)^\s*$NUM\s*%\s+of\s+$NUM\s*$""")
        private val PERCENT_INCREASE_A_REGEX = Regex("""(?i)^\s*$NUM\s*%\s+increase\s+(?:of|on|in)\s+$NUM\s*$""")
        private val PERCENT_INCREASE_B_REGEX = Regex("""(?i)^\s*increase\s+$NUM\s+by\s+$NUM\s*%\s*$""")
        private val PERCENT_DECREASE_A_REGEX = Regex("""(?i)^\s*$NUM\s*%\s+decrease\s+(?:of|on|in)\s+$NUM\s*$""")
        private val PERCENT_DECREASE_B_REGEX = Regex("""(?i)^\s*decrease\s+$NUM\s+by\s+$NUM\s*%\s*$""")
        private val ORIGINAL_VALUE_A_REGEX = Regex(
            """(?i)^\s*(?:find\s+)?original\s+value\s+after\s+$NUM\s*%\s+(increase|decrease)\s+(?:to|is|=)\s+$NUM\s*$"""
        )
        private val ORIGINAL_VALUE_B_REGEX = Regex(
            """(?i)^\s*(?:find\s+)?original\s+value\s+(?:of\s+)?$NUM\s+after\s+(?:a\s+)?$NUM\s*%\s+(increase|decrease)\s*$"""
        )
        private val PERCENT_TO_FRACTION_REGEX = Regex("""(?i)^\s*(?:convert\s+)?$NUM\s*%\s+(?:to|as)\s+(?:a\s+)?fraction\s*$""")
        private val PERCENT_TO_DECIMAL_REGEX = Regex("""(?i)^\s*(?:convert\s+)?$NUM\s*%\s+(?:to|as)\s+(?:a\s+)?decimal\s*$""")

        private val CONVERT_TO_FRACTION_REGEX = Regex("""(?i)^\s*(?:convert\s+)?([^%]+?)\s+(?:to|as)\s+(?:a\s+)?fraction\s*$""")
        private val CONVERT_TO_DECIMAL_REGEX = Regex("""(?i)^\s*(?:convert\s+)?([^%]+?)\s+(?:to|as)\s+(?:a\s+)?decimal\s*$""")
        private val EQUIVALENT_FRACTIONS_REGEX = Regex("""(?i)^\s*equivalent\s+fractions?\s+(?:of|for)\s+(.+?)\s*$""")

        private val PREFIX_COMMAND_REGEX = Regex("""(?i)^\s*(simplify|expand|factor|factorize|factorise|solve)\s+(.+)$""")
        private val SUBSTITUTION_FOR_REGEX = Regex("""(?i)^\s*(?:evaluate|substitute)?\s*(.+?)\s+(?:for|when|where|given)\s+(.+)$""")
        private val SUBSTITUTION_COMMA_REGEX = Regex("""(?i)^\s*([^=]+?)\s*[,;]\s*([a-zA-Z]\s*=.+)$""")
    }
}
