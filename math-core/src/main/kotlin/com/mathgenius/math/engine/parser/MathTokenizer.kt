package com.mathgenius.math.engine.parser

import com.mathgenius.math.model.SolveStatus

enum class TokenType {
    NUMBER,
    MIXED_FRACTION,
    IDENTIFIER,
    PLUS,
    MINUS,
    STAR,
    SLASH,
    CARET,
    PERCENT,
    EQUALS,
    LPAREN,
    RPAREN,
    COMMA,
    EOF
}

data class MathToken(
    val type: TokenType,
    val text: String,
    val position: Int
)

/**
 * Deterministic lexer for mathematical expressions.
 *
 * Normalizes Unicode mathematical notation, enforces input safety bounds for 3GB/4GB RAM
 * devices, detects unsupported functions/symbols early, and preserves character positions
 * for structured parsing diagnostics.
 */
object MathTokenizer {

    const val MAX_INPUT_LENGTH = 500
    const val MAX_TOKEN_COUNT = 250

    val SUPPORTED_FUNCTIONS = setOf("sqrt", "cbrt", "abs")

    val UNSUPPORTED_KEYWORDS = mapOf(
        "sin" to "Multi-term or unsupported trigonometric expressions (use sin(30°), sin(pi/6), or sin(x) = 1/2)",
        "cos" to "Multi-term or unsupported trigonometric expressions (use cos(60°), cos(pi/3), or cos(x) = 1/2)",
        "tan" to "Multi-term or unsupported trigonometric expressions (use tan(45°), tan(pi/4), or tan(x) = 1)",
        "cot" to "Reciprocal trigonometry functions (cot, sec, csc)",
        "sec" to "Reciprocal trigonometry functions (cot, sec, csc)",
        "csc" to "Reciprocal trigonometry functions (cot, sec, csc)",
        "asin" to "Standalone inverse trigonometry functions (asin, acos, atan)",
        "acos" to "Standalone inverse trigonometry functions (asin, acos, atan)",
        "atan" to "Standalone inverse trigonometry functions (asin, acos, atan)",
        "log" to "Nested or unsupported logarithm expressions (use log(100), log_2(8), or log_2(x+1)=3)",
        "ln" to "Nested or unsupported natural logarithm expressions (use ln(e^3) or ln(x-1)=0)",
        "exp" to "Exponential function exp() (use e^x = k)",
        "lim" to "Unsupported limit syntax (use limit((x^2-1)/(x-1), x -> 1) or lim(sin(x)/x, x -> 0))",
        "limit" to "Unsupported limit syntax (use limit((x^2-1)/(x-1), x -> 1))",
        "integrate" to "Unsupported integral syntax (use integrate(x^2) or integrate(2x, 0, 3))",
        "integral" to "Unsupported integral syntax (use integrate(x^2) or integrate(2x, 0, 3))",
        "derivative" to "Unsupported derivative syntax (use d/dx(x^3) or differentiate(x^2 + 3x))",
        "diff" to "Unsupported derivative syntax (use d/dx(x^3) or diff(sin(x)))",
        "partial" to "Multivariable partial derivatives",
        "matrix" to "Unsupported matrix expression (use [[a,b],[c,d]] + [[...]], det([[...]]), or inv([[...]]))",
        "det" to "Unsupported determinant syntax (use det([[1,2],[3,4]]))",
        "mean" to "Unsupported statistics syntax (use mean(2, 4, 6, 8))",
        "median" to "Unsupported statistics syntax (use median(1, 3, 5))",
        "variance" to "Unsupported variance syntax (use variance(2, 4, 6))",
        "stddev" to "Unsupported standard deviation syntax (use stddev(2, 4, 6))",
        "npr" to "Unsupported permutation syntax (use nPr(5, 2))",
        "ncr" to "Unsupported combination syntax (use nCr(5, 2))",
        "pi" to "Symbolic constant π inside general algebraic expressions (use trig/circle commands for exact π)"
    )

    private val DIVIDED_BY_REGEX = Regex("""(?i)\s+divided\s+by\s+""")
    private val MULTIPLIED_BY_REGEX = Regex("""(?i)\s+(?:multiplied\s+by|times)\s+""")
    private val SQUARE_ROOT_OF_REGEX = Regex("""(?i)\bsquare\s+root\s+of\s+""")
    private val CUBE_ROOT_OF_REGEX = Regex("""(?i)\bcube\s+root\s+of\s+""")
    private val UNICODE_SUPERSCRIPT_RUN = Regex("""[⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻]+""")
    private val SUPERSCRIPT_CHAR_MAP = mapOf(
        '⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4',
        '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9',
        '⁺' to '+', '⁻' to '-'
    )

    fun normalizeSymbols(raw: String): String {
        var s = raw.trim()
        s = s
            .replace('×', '*')
            .replace('·', '*')
            .replace('∙', '*')
            .replace('∗', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace('–', '-')
            .replace('—', '-')
            .replace("[", "(")
            .replace("]", ")")
            .replace("{", "(")
            .replace("}", ")")
        s = UNICODE_SUPERSCRIPT_RUN.replace(s) { m ->
            val mapped = m.value.map { SUPERSCRIPT_CHAR_MAP[it] ?: it }.joinToString("")
            if (mapped.length == 1 && mapped[0].isDigit()) "^$mapped" else "^($mapped)"
        }
        s = s
            .replace("√(", "sqrt(")
            .replace("∛(", "cbrt(")

        // Handle bare √25 or ∛27 without parentheses
        s = Regex("""√\s*(\d+(?:\.\d+)?)""").replace(s) { "sqrt(${it.groupValues[1]})" }
        s = Regex("""∛\s*(\d+(?:\.\d+)?)""").replace(s) { "cbrt(${it.groupValues[1]})" }
        s = s.replace("√", "sqrt").replace("∛", "cbrt")

        // Handle natural phrase "square root of X" / "cube root of X"
        s = SQUARE_ROOT_OF_REGEX.replace(s, "sqrt ")
        s = CUBE_ROOT_OF_REGEX.replace(s, "cbrt ")
        s = Regex("""(?i)\bsqrt\s+(\d+(?:\.\d+)?)""").replace(s) { "sqrt(${it.groupValues[1]})" }
        s = Regex("""(?i)\bcbrt\s+(-?\d+(?:\.\d+)?)""").replace(s) { "cbrt(${it.groupValues[1]})" }

        // Handle "A divided by B" by grouping both sides safely (e.g., "1/2 divided by 1/4" -> "(1/2)/(1/4)")
        if (DIVIDED_BY_REGEX.containsMatchIn(s) && !s.contains("=")) {
            val parts = DIVIDED_BY_REGEX.split(s)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                s = "(${parts[0].trim()})/(${parts[1].trim()})"
            }
        }
        s = MULTIPLIED_BY_REGEX.replace(s, " * ")
        return s.trim()
    }

    fun tokenize(input: String): List<MathToken> {
        if (input.isBlank()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Empty Expression",
                message = "Please enter a mathematical expression or equation.",
                position = 0
            )
        }
        if (input.length > MAX_INPUT_LENGTH) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Expression Too Long",
                message = "Input exceeds the offline maximum length of $MAX_INPUT_LENGTH characters.",
                position = MAX_INPUT_LENGTH,
                suggestion = "Break the calculation into smaller expressions."
            )
        }

        val tokens = mutableListOf<MathToken>()
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }

            if (tokens.size >= MAX_TOKEN_COUNT) {
                throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Expression Too Complex",
                    message = "Expression exceeds the maximum token limit ($MAX_TOKEN_COUNT).",
                    position = i
                )
            }

            // Number or Mixed Fraction (`whole num/den`, e.g., `1 1/2`)
            if (ch.isDigit() || ch == '.') {
                val start = i
                var dotCount = 0
                while (i < n && (input[i].isDigit() || input[i] == '.')) {
                    if (input[i] == '.') dotCount++
                    i++
                }
                val numText = input.substring(start, i)
                if (dotCount > 1 || numText == ".") {
                    throw MathParseException(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Invalid Number",
                        message = "Malformed numeric literal '$numText' at position ${start + 1}.",
                        position = start,
                        suggestion = "Check for extra decimal points."
                    )
                }

                // Check for mixed fraction pattern: integer followed by whitespace and `digits/digits`
                if (dotCount == 0 && i < n && input[i].isWhitespace()) {
                    val prevType = tokens.lastOrNull()?.type
                    val validMixedContext = prevType == null || prevType in setOf(
                        TokenType.PLUS, TokenType.MINUS, TokenType.STAR,
                        TokenType.SLASH, TokenType.LPAREN, TokenType.EQUALS, TokenType.COMMA
                    )
                    if (validMixedContext) {
                        val mixedEnd = tryMatchMixedFractionTail(input, i)
                        if (mixedEnd != null) {
                            val mixedText = input.substring(start, mixedEnd).replace(Regex("""\s+"""), " ")
                            tokens.add(MathToken(TokenType.MIXED_FRACTION, mixedText, start))
                            i = mixedEnd
                            continue
                        }
                    }
                }

                tokens.add(MathToken(TokenType.NUMBER, numText, start))
                continue
            }

            // Identifier: supported function name, unsupported keyword, or single-letter variable
            if (ch.isLetter()) {
                val start = i
                while (i < n && input[i].isLetter()) {
                    i++
                }
                val word = input.substring(start, i)
                val lower = word.lowercase()

                if (lower in SUPPORTED_FUNCTIONS) {
                    tokens.add(MathToken(TokenType.IDENTIFIER, lower, start))
                } else if (UNSUPPORTED_KEYWORDS.containsKey(lower)) {
                    val feature = UNSUPPORTED_KEYWORDS.getValue(lower)
                    throw MathParseException(
                        status = SolveStatus.UNSUPPORTED_OPERATION,
                        title = "Unsupported Operation",
                        message = "$feature are not yet supported in this form by the offline engine.",
                        position = start,
                        suggestion = "Check the Formula Library or Topic Builder for supported offline formats."
                    )
                } else if (word.length == 1) {
                    tokens.add(MathToken(TokenType.IDENTIFIER, lower, start))
                } else {
                    // Check if user wrote consecutive variables like "xy" vs unknown English word
                    if (word.length <= 3 && word.all { it.lowercaseChar() in setOf('x', 'y', 'z', 'a', 'b', 'c') }) {
                        // Split into individual single-letter variables so implicit multiplication handles `xy`
                        for (offset in word.indices) {
                            tokens.add(
                                MathToken(
                                    TokenType.IDENTIFIER,
                                    word[offset].lowercaseChar().toString(),
                                    start + offset
                                )
                            )
                        }
                    } else {
                        throw MathParseException(
                            status = SolveStatus.UNSUPPORTED_OPERATION,
                            title = "Unrecognized Term",
                            message = "Unrecognized word or function '$word' at position ${start + 1}.",
                            position = start,
                            suggestion = "Use standard symbols (+, -, *, /, ^, sqrt, cbrt) or single-letter variables like x."
                        )
                    }
                }
                continue
            }

            when (ch) {
                '+' -> tokens.add(MathToken(TokenType.PLUS, "+", i++))
                '-' -> tokens.add(MathToken(TokenType.MINUS, "-", i++))
                '*' -> tokens.add(MathToken(TokenType.STAR, "*", i++))
                '/' -> tokens.add(MathToken(TokenType.SLASH, "/", i++))
                '^' -> tokens.add(MathToken(TokenType.CARET, "^", i++))
                '%' -> tokens.add(MathToken(TokenType.PERCENT, "%", i++))
                '=' -> tokens.add(MathToken(TokenType.EQUALS, "=", i++))
                '(' -> tokens.add(MathToken(TokenType.LPAREN, "(", i++))
                ')' -> tokens.add(MathToken(TokenType.RPAREN, ")", i++))
                ',' -> tokens.add(MathToken(TokenType.COMMA, ",", i++))
                '!' -> throw MathParseException(
                    status = SolveStatus.UNSUPPORTED_OPERATION,
                    title = "Unsupported Operation",
                    message = "Factorial ('!') is not included in Phase 2 yet.",
                    position = i
                )
                '<', '>', '≤', '≥' -> throw MathParseException(
                    status = SolveStatus.UNSUPPORTED_OPERATION,
                    title = "Inequalities Not Supported Yet",
                    message = "Inequality symbol '$ch' is not supported in Phase 2. Only equations with '=' are currently supported.",
                    position = i
                )
                else -> throw MathParseException(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Unsupported Symbol",
                    message = "Unexpected character '$ch' at position ${i + 1}.",
                    position = i,
                    suggestion = "Remove unsupported symbols and check your expression syntax."
                )
            }
        }

        tokens.add(MathToken(TokenType.EOF, "", n))
        return tokens
    }

    /**
     * Checks whether `input[whitespaceStart..]` matches `<spaces><digits>/<digits>`
     * not immediately followed by another `/` or `.` or letter.
     */
    private fun tryMatchMixedFractionTail(input: String, whitespaceStart: Int): Int? {
        var idx = whitespaceStart
        val n = input.length
        while (idx < n && input[idx].isWhitespace()) idx++
        val numStart = idx
        while (idx < n && input[idx].isDigit()) idx++
        if (idx == numStart || idx >= n || input[idx] != '/') return null
        idx++ // skip '/'
        val denStart = idx
        while (idx < n && input[idx].isDigit()) idx++
        if (idx == denStart) return null
        if (idx < n && (input[idx] == '/' || input[idx] == '.' || input[idx].isLetter())) return null
        return idx
    }
}
