package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.engine.parser.BinaryOp
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathExpr
import com.mathgenius.math.engine.parser.MathExpressionParser
import com.mathgenius.math.engine.parser.MathTokenizer
import com.mathgenius.math.engine.parser.UnaryOp
import com.mathgenius.math.engine.verification.IndependentAstEvaluator
import com.mathgenius.math.geometry.CoordinateGeometrySolver
import com.mathgenius.math.geometry.DiagramPoint
import com.mathgenius.math.geometry.DiagramSegment
import com.mathgenius.math.geometry.GeometryDiagramData
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.geometry.Point2D
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode

/**
 * Deterministic 2-Variable Linear System Solver (`MathCategory.ALGEBRA`):
 * - Supports Substitution, Elimination, and Matrix (Cramer's rule / A⁻¹b) methods
 * - Uses 100% exact [Rational] arithmetic
 * - Handles unique solution, no solution (inconsistent/parallel), and infinitely many solutions (dependent)
 * - Generates a coordinate-plane diagram of both lines and independently back-substitutes
 *   into BOTH original unsimplified AST equations!
 */
class LinearSystemSolver {

    enum class SystemMethod(val displayName: String) {
        ELIMINATION("Elimination"),
        SUBSTITUTION("Substitution"),
        MATRIX("Matrix / Determinant")
    }

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("−", "-").replace("–", "-")
        var method = SystemMethod.ELIMINATION
        var body = cleaned

        val prefixMatch = Regex("""(?i)^(?:system|solve\s+system)\s*(?:\((elimination|substitution|matrix)\)|by\s+(elimination|substitution|matrix))?\s*:?\s*(.+)$""").matchEntire(cleaned)
        if (prefixMatch != null) {
            val mName = (prefixMatch.groupValues[1].ifBlank { prefixMatch.groupValues[2] }).lowercase()
            method = when (mName) {
                "substitution" -> SystemMethod.SUBSTITUTION
                "matrix" -> SystemMethod.MATRIX
                else -> SystemMethod.ELIMINATION
            }
            body = prefixMatch.groupValues[3].trim()
        }

        // Must have two equations separated by `;`, newline, or ` and `
        val rawParts = body.split(Regex("""[;\n]|(?i:\s+and\s+)"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawParts.size != 2 || !rawParts.all { it.contains("=") }) {
            return null
        }

        val eq1 = runCatching { MathExpressionParser.parse(MathTokenizer.normalizeSymbols(rawParts[0])) as? MathExpr.EquationNode }.getOrNull() ?: return null
        val eq2 = runCatching { MathExpressionParser.parse(MathTokenizer.normalizeSymbols(rawParts[1])) as? MathExpr.EquationNode }.getOrNull() ?: return null

        val allVars = (MathAstUtils.collectVariables(eq1) + MathAstUtils.collectVariables(eq2)).sorted()
        if (allVars.size != 2) {
            return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Only 2-Variable Linear Systems Supported",
                reason = "Found ${allVars.size} variables (${allVars.joinToString(", ")}). Phase 6 supports 2-variable linear systems.",
                suggestion = "Example: 2x + y = 7; x - y = 2"
            )
        }
        val v1 = allVars[0]
        val v2 = allVars[1]

        val lin1 = extractLinearForm(eq1, v1, v2)
            ?: return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Non-Linear Equation in System",
                reason = "Equation '${rawParts[0]}' is not linear in $v1 and $v2. Only linear 2-variable systems are supported."
            )
        val lin2 = extractLinearForm(eq2, v1, v2)
            ?: return GeometryFormatting.geometryFailure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Non-Linear Equation in System",
                reason = "Equation '${rawParts[1]}' is not linear in $v1 and $v2. Only linear 2-variable systems are supported."
            )

        val (a1, b1, c1) = lin1
        val (a2, b2, c2) = lin2
        val det = a1 * b2 - a2 * b1
        val detX = c1 * b2 - c2 * b1
        val detY = a1 * c2 - a2 * c1

        val std1 = formatLinearEq(a1, b1, c1, v1, v2)
        val std2 = formatLinearEq(a2, b2, c2, v1, v2)

        if (det.isZero) {
            return if (detX.isZero && detY.isZero) {
                val steps = listOf(
                    MathStep(1, "Write in Standard Form", "Arrange both equations as a·$v1 + b·$v2 = c.", expressionAfter = "$std1  and  $std2", operation = "STANDARD_FORM"),
                    MathStep(2, "Compute System Determinant", "Evaluate D = a₁b₂ − a₂b₁ and numerator determinants D_$v1, D_$v2.", expressionAfter = "D = 0, D_$v1 = 0, D_$v2 = 0", operation = "DETERMINANT", formula = "D = a₁b₂ − a₂b₁"),
                    MathStep(3, "Conclude Infinitely Many Solutions", "Both equations represent the exact same line (dependent system).", expressionAfter = "Infinitely many solutions along $std1", operation = "DEPENDENT_SYSTEM")
                )
                SolveOutcome.Solved(
                    status = SolveStatus.INFINITE_SOLUTIONS,
                    finalAnswer = "Infinitely many solutions (dependent system: $std1)",
                    normalizedExpression = "$std1; $std2",
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = steps,
                    verification = GeometryFormatting.exactVerified(
                        method = "Exact Determinant & Dependence Check",
                        checkExpression = "D = 0, D_$v1 = 0, D_$v2 = 0 ✓",
                        details = "Confirmed equations are exact scalar multiples representing one line."
                    ),
                    geometryDiagram = buildSystemDiagram(a1, b1, c1, a2, b2, c2, null, v1, v2, std1, std2)
                )
            } else {
                val steps = listOf(
                    MathStep(1, "Write in Standard Form", "Arrange both equations as a·$v1 + b·$v2 = c.", expressionAfter = "$std1  and  $std2", operation = "STANDARD_FORM"),
                    MathStep(2, "Compute System Determinant", "Evaluate D = a₁b₂ − a₂b₁ = 0 while constants are inconsistent (D_$v1 = ${detX.formatPreferred(true)}, D_$v2 = ${detY.formatPreferred(true)}).", expressionAfter = "D = 0 with inconsistent constants", operation = "DETERMINANT"),
                    MathStep(3, "Conclude No Solution", "The two equations represent parallel lines that never intersect.", expressionAfter = "No solution (inconsistent system)", operation = "INCONSISTENT_SYSTEM")
                )
                SolveOutcome.Solved(
                    status = SolveStatus.NO_SOLUTION,
                    finalAnswer = "No solution (parallel inconsistent system)",
                    normalizedExpression = "$std1; $std2",
                    category = MathCategory.ALGEBRA,
                    solvingMode = SolvingMode.OFFLINE_ENGINE,
                    steps = steps,
                    verification = GeometryFormatting.exactVerified(
                        method = "Exact Inconsistency Determinant Check",
                        checkExpression = "D = 0 and (D_$v1, D_$v2) ≠ (0, 0) ✓",
                        details = "Confirmed parallel inconsistent lines have zero intersection."
                    ),
                    geometryDiagram = buildSystemDiagram(a1, b1, c1, a2, b2, c2, null, v1, v2, std1, std2)
                )
            }
        }

        val sol1 = detX / det
        val sol2 = detY / det

        val steps = buildSteps(method, a1, b1, c1, a2, b2, c2, det, detX, detY, sol1, sol2, v1, v2, std1, std2)

        // Independent back-substitution into BOTH original unsimplified AST equations!
        val env = mapOf(v1 to sol1, v2 to sol2)
        val lhs1 = IndependentAstEvaluator.evalRational(eq1.left, env)
        val rhs1 = IndependentAstEvaluator.evalRational(eq1.right, env)
        val lhs2 = IndependentAstEvaluator.evalRational(eq2.left, env)
        val rhs2 = IndependentAstEvaluator.evalRational(eq2.right, env)
        val ok1 = lhs1 != null && rhs1 != null && lhs1 == rhs1
        val ok2 = lhs2 != null && rhs2 != null && lhs2 == rhs2

        val verification = if (ok1 && ok2) {
            GeometryFormatting.exactVerified(
                method = "Exact Dual-Equation Back-Substitution",
                checkExpression = "Eq1: ${lhs1!!.toExactString()} = ${rhs1!!.toExactString()} ✓; Eq2: ${lhs2!!.toExactString()} = ${rhs2!!.toExactString()} ✓",
                details = "($v1, $v2) = (${sol1.toExactString()}, ${sol2.toExactString()}) satisfies both original equations identically."
            )
        } else {
            com.mathgenius.math.model.VerificationResult(
                status = com.mathgenius.math.model.VerificationStatus.NOT_VERIFIED,
                method = "Dual-Equation Back-Substitution",
                details = "Back-substitution failed to match one or both original equations."
            )
        }

        val diagram = if (v1 == "x" && v2 == "y") {
            buildSystemDiagram(a1, b1, c1, a2, b2, c2, sol1 to sol2, v1, v2, std1, std2)
        } else {
            null
        }

        val hasDecimal = MathAstUtils.hasDecimalLiteral(eq1) || MathAstUtils.hasDecimalLiteral(eq2)
        val sol1Str = sol1.formatPreferred(hasDecimal)
        val sol2Str = sol2.formatPreferred(hasDecimal)
        return SolveOutcome.Solved(
            status = SolveStatus.SUCCESS,
            finalAnswer = "$v1 = $sol1Str, $v2 = $sol2Str",
            alternateForms = buildList {
                add("Ordered pair: ($sol1Str, $sol2Str)")
                if (!sol1.isInteger || !sol2.isInteger) {
                    add("Decimal: $v1 = ${sol1.toDecimalDisplay(6)}, $v2 = ${sol2.toDecimalDisplay(6)}")
                }
                add("Method: ${method.displayName}")
            },
            normalizedExpression = "$std1; $std2",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = verification,
            geometryDiagram = diagram,
            givenSummary = listOf("Eq 1: $std1", "Eq 2: $std2"),
            unknownSummary = "($v1, $v2) = ($sol1Str, $sol2Str)"
        )
    }

    private fun buildSteps(
        method: SystemMethod,
        a1: Rational, b1: Rational, c1: Rational,
        a2: Rational, b2: Rational, c2: Rational,
        det: Rational, detX: Rational, detY: Rational,
        sol1: Rational, sol2: Rational,
        v1: String, v2: String,
        std1: String, std2: String
    ): List<MathStep> = when (method) {
        SystemMethod.MATRIX -> listOf(
            MathStep(1, "Write Matrix Equation A·X = B", "Extract coefficient matrix A = [[${a1.formatPreferred(true)}, ${b1.formatPreferred(true)}], [${a2.formatPreferred(true)}, ${b2.formatPreferred(true)}]] and B = [${c1.formatPreferred(true)}, ${c2.formatPreferred(true)}].", expressionAfter = "$std1; $std2", operation = "MATRIX_FORM"),
            MathStep(2, "Compute Determinants (Cramer's Rule)", "Compute D = a₁b₂ − a₂b₁, D_$v1 = c₁b₂ − c₂b₁, D_$v2 = a₁c₂ − a₂c₁.", expressionAfter = "D = ${det.formatPreferred(true)}, D_$v1 = ${detX.formatPreferred(true)}, D_$v2 = ${detY.formatPreferred(true)}", operation = "CRAMER_DET", formula = "$v1 = D_$v1 / D,  $v2 = D_$v2 / D"),
            MathStep(3, "Compute Exact Solution", "Divide numerator determinants by D = ${det.formatPreferred(true)}.", expressionAfter = "$v1 = ${sol1.formatPreferred(true)}, $v2 = ${sol2.formatPreferred(true)}", operation = "EVALUATE"),
            MathStep(4, "Verify in Both Original Equations", "Substitute ($v1, $v2) = (${sol1.formatPreferred(true)}, ${sol2.formatPreferred(true)}) back into Eq 1 and Eq 2.", expressionAfter = "Both equations hold identically ✓", operation = "VERIFY")
        )
        SystemMethod.SUBSTITUTION -> {
            if (!a1.isZero) {
                val slopeExpr = if (b1.isZero) {
                    (c1 / a1).formatPreferred(true)
                } else {
                    "(${c1.formatPreferred(true)} − (${b1.formatPreferred(true)})$v2) / ${a1.formatPreferred(true)}"
                }
                listOf(
                    MathStep(1, "Standardize Equations", "Write the 2-variable linear system cleanly.", expressionAfter = "(1) $std1   (2) $std2", operation = "STANDARD_FORM"),
                    MathStep(2, "Isolate $v1 from Equation (1)", "Express $v1 in terms of $v2.", expressionAfter = "$v1 = $slopeExpr", operation = "ISOLATE_VAR"),
                    MathStep(3, "Substitute into Equation (2) & Solve for $v2", "Replace $v1 in (2) and solve the resulting single-variable linear equation.", expressionAfter = "$v2 = ${sol2.formatPreferred(true)}", operation = "SUBSTITUTE_SOLVE"),
                    MathStep(4, "Back-Substitute to Find $v1", "Plug $v2 = ${sol2.formatPreferred(true)} into $v1 = $slopeExpr.", expressionAfter = "$v1 = ${sol1.formatPreferred(true)}", operation = "BACK_SUBSTITUTE")
                )
            } else {
                buildSteps(SystemMethod.ELIMINATION, a1, b1, c1, a2, b2, c2, det, detX, detY, sol1, sol2, v1, v2, std1, std2)
            }
        }
        SystemMethod.ELIMINATION -> listOf(
            MathStep(1, "Align Both Equations in Standard Form", "Line up $v1, $v2, and constant terms.", expressionAfter = "(1) $std1   (2) $std2", operation = "STANDARD_FORM"),
            MathStep(2, "Eliminate $v2", "Combine (${b2.formatPreferred(true)})×(1) − (${b1.formatPreferred(true)})×(2) to cancel $v2.", expressionAfter = "(${det.formatPreferred(true)})$v1 = ${detX.formatPreferred(true)}", operation = "ELIMINATE_VAR", formula = "(a₁b₂ − a₂b₁)$v1 = c₁b₂ − c₂b₁"),
            MathStep(3, "Solve for $v1", "Divide both sides by ${det.formatPreferred(true)}.", expressionAfter = "$v1 = ${sol1.formatPreferred(true)}", operation = "SOLVE_FIRST"),
            MathStep(4, "Substitute to Find $v2", "Substitute $v1 = ${sol1.formatPreferred(true)} back into Equation (1) or (2).", expressionAfter = "$v2 = ${sol2.formatPreferred(true)}", operation = "SOLVE_SECOND")
        )
    }

    private fun buildSystemDiagram(
        a1: Rational, b1: Rational, c1: Rational,
        a2: Rational, b2: Rational, c2: Rational,
        intersection: Pair<Rational, Rational>?,
        v1: String, v2: String,
        std1: String, std2: String
    ): GeometryDiagramData {
        val anchorPts = buildList {
            intersection?.let { add(Point2D(it.first.toDouble(), it.second.toDouble())) }
            if (!b1.isZero) add(Point2D(0.0, (c1 / b1).toDouble()))
            if (!b2.isZero) add(Point2D(0.0, (c2 / b2).toDouble()))
            if (!a1.isZero) add(Point2D((c1 / a1).toDouble(), 0.0))
            if (!a2.isZero) add(Point2D((c2 / a2).toDouble(), 0.0))
        }.ifEmpty { listOf(Point2D(0.0, 0.0), Point2D(3.0, 3.0)) }

        val grid = CoordinateGeometrySolver.buildGrid(anchorPts)
        fun lineSeg(id: String, a: Rational, b: Rational, c: Rational, label: String): DiagramSegment? {
            if (!b.isZero) {
                val y1 = (c.toDouble() - a.toDouble() * grid.minX) / b.toDouble()
                val y2 = (c.toDouble() - a.toDouble() * grid.maxX) / b.toDouble()
                return DiagramSegment(id, Point2D(grid.minX, y1), Point2D(grid.maxX, y2), label = label, highlightStepIds = setOf(1, 2))
            } else if (!a.isZero) {
                val x = (c / a).toDouble()
                return DiagramSegment(id, Point2D(x, grid.minY), Point2D(x, grid.maxY), label = label, highlightStepIds = setOf(1, 2))
            }
            return null
        }

        val pts = intersection?.let {
            val lbl = "P(${it.first.formatPreferred(true)}, ${it.second.formatPreferred(true)})"
            listOf(DiagramPoint("P", lbl, it.first.toDouble(), it.second.toDouble(), isUnknown = true, highlightStepIds = setOf(3, 4)))
        }.orEmpty()

        return GeometryDiagramData(
            title = "Linear System Graph",
            subtitle = intersection?.let { "Intersection at (${it.first.formatPreferred(true)}, ${it.second.formatPreferred(true)})" } ?: "Parallel or Coincident Lines",
            givens = listOf("Line 1: $std1", "Line 2: $std2"),
            unknownLabel = intersection?.let { "$v1 = ${it.first.formatPreferred(true)}, $v2 = ${it.second.formatPreferred(true)}" } ?: "No unique intersection",
            points = pts,
            segments = listOfNotNull(lineSeg("l1", a1, b1, c1, std1), lineSeg("l2", a2, b2, c2, std2)),
            coordinateGrid = grid
        )
    }

    /**
     * Extracts exact linear coefficients `(a, b, c)` representing `a*v1 + b*v2 = c`
     * from an arbitrary linear AST equation, or returns `null` if non-linear.
     */
    private fun extractLinearForm(eq: MathExpr.EquationNode, v1: String, v2: String): Triple<Rational, Rational, Rational>? {
        val lhs = toLinearTriple(eq.left, v1, v2) ?: return null
        val rhs = toLinearTriple(eq.right, v1, v2) ?: return null
        // lhs = rhs  =>  (lhs.a - rhs.a)*v1 + (lhs.b - rhs.b)*v2 = rhs.const - lhs.const
        return Triple(lhs.first - rhs.first, lhs.second - rhs.second, rhs.third - lhs.third)
    }

    // Represents `a*v1 + b*v2 + const`
    private fun toLinearTriple(expr: MathExpr, v1: String, v2: String): Triple<Rational, Rational, Rational>? {
        return when (expr) {
            is MathExpr.NumberNode -> Triple(Rational.ZERO, Rational.ZERO, expr.value)
            is MathExpr.MixedFractionNode -> Triple(Rational.ZERO, Rational.ZERO, expr.toImproperRational())
            is MathExpr.VariableNode -> when (expr.name) {
                v1 -> Triple(Rational.ONE, Rational.ZERO, Rational.ZERO)
                v2 -> Triple(Rational.ZERO, Rational.ONE, Rational.ZERO)
                else -> null
            }
            is MathExpr.UnaryOpNode -> {
                val inner = toLinearTriple(expr.operand, v1, v2) ?: return null
                when (expr.op) {
                    UnaryOp.PLUS -> inner
                    UnaryOp.NEGATE -> Triple(-inner.first, -inner.second, -inner.third)
                    UnaryOp.PERCENT -> Triple(inner.first / Rational.HUNDRED, inner.second / Rational.HUNDRED, inner.third / Rational.HUNDRED)
                }
            }
            is MathExpr.BinaryOpNode -> {
                val l = toLinearTriple(expr.left, v1, v2) ?: return null
                val r = toLinearTriple(expr.right, v1, v2) ?: return null
                when (expr.op) {
                    BinaryOp.ADD -> Triple(l.first + r.first, l.second + r.second, l.third + r.third)
                    BinaryOp.SUBTRACT -> Triple(l.first - r.first, l.second - r.second, l.third - r.third)
                    BinaryOp.MULTIPLY -> {
                        val lConst = l.first.isZero && l.second.isZero
                        val rConst = r.first.isZero && r.second.isZero
                        when {
                            lConst -> Triple(r.first * l.third, r.second * l.third, r.third * l.third)
                            rConst -> Triple(l.first * r.third, l.second * r.third, l.third * r.third)
                            else -> null // non-linear product like x*y or x^2
                        }
                    }
                    BinaryOp.DIVIDE -> {
                        if (!r.first.isZero || !r.second.isZero || r.third.isZero) return null
                        Triple(l.first / r.third, l.second / r.third, l.third / r.third)
                    }
                    BinaryOp.POWER -> {
                        if (!r.first.isZero || !r.second.isZero) return null
                        if (r.third == Rational.ONE) l
                        else if (r.third.isZero) Triple(Rational.ZERO, Rational.ZERO, Rational.ONE)
                        else if (l.first.isZero && l.second.isZero && r.third.isInteger) {
                            Triple(Rational.ZERO, Rational.ZERO, l.third.pow(r.third.numerator.intValueExact()))
                        } else null
                    }
                }
            }
            else -> null
        }
    }

    private fun formatLinearEq(a: Rational, b: Rational, c: Rational, v1: String, v2: String): String {
        val parts = mutableListOf<String>()
        if (!a.isZero) {
            parts.add(
                when {
                    a.isOne -> v1
                    a == Rational.NEG_ONE -> "-$v1"
                    else -> "${a.formatPreferred(true)}$v1"
                }
            )
        }
        if (!b.isZero) {
            val mag = b.abs()
            val coeff = if (mag.isOne) v2 else "${mag.formatPreferred(true)}$v2"
            if (parts.isEmpty()) {
                parts.add(if (b.isNegative) "-$coeff" else coeff)
            } else {
                parts.add(if (b.isNegative) "− $coeff" else "+ $coeff")
            }
        }
        val lhs = if (parts.isEmpty()) "0" else parts.joinToString(" ")
        return "$lhs = ${c.formatPreferred(true)}"
    }
}
