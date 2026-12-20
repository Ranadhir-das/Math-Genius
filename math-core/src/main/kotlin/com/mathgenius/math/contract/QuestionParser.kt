package com.mathgenius.math.contract

import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.ParsedQuestion

/**
 * Lexing, normalization, and syntax-tree preparation contract for math expressions.
 *
 * ## Phase 2 Integration Contract
 * - Accepts raw or canonical text from [com.mathgenius.math.model.MathExpressionInput]
 *   or Phase 3 OCR output.
 * - Normalizes operator variants, implicit multiplication (e.g., `2(x+1)`), and classifies
 *   the probable [com.mathgenius.math.model.MathCategory].
 * - Returns [Result.failure] with syntax diagnostics if the expression is malformed.
 */
interface QuestionParser {
    suspend fun parse(request: MathProblemRequest): Result<ParsedQuestion>
}
