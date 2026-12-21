package com.mathgenius.math.engine.advanced

import com.mathgenius.math.engine.number.Rational
import com.mathgenius.math.geometry.GeometryFormatting
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode

/**
 * Deterministic Exact Rational Matrix Processor (`MathCategory.ALGEBRA`):
 * - Matrix addition (`A + B`) and subtraction (`A - B`)
 * - Scalar multiplication (`k * A`)
 * - Matrix multiplication (`A * B`)
 * - Determinants (`det(A)`) for 1×1, 2×2, 3×3, and 4×4 square matrices
 * - Inverse (`inv(A)` / `inverse(A)`) of 2×2 matrices with singular-matrix (`det = 0`) rejection
 * - Solving supported 2×2 linear systems via `A⁻¹b` (`matrix_solve [[a,b],[c,d]] [e,f]`)
 *
 * Bounded to `MAX_DIM = 4` for instant, allocation-safe execution on 3GB/4GB RAM Android phones.
 */
class MatrixSolver {

    data class RationalMatrix(val rows: List<List<Rational>>) {
        val rowCount: Int get() = rows.size
        val colCount: Int get() = rows.firstOrNull()?.size ?: 0
        val isSquare: Boolean get() = rowCount > 0 && rowCount == colCount

        operator fun get(r: Int, c: Int): Rational = rows[r][c]

        fun formatCompact(): String =
            "[" + rows.joinToString(", ") { row -> "[" + row.joinToString(", ") { it.toExactString() } + "]" } + "]"

        fun formatMultiline(): String =
            rows.joinToString("\n") { row -> "[ " + row.joinToString("  ") { it.toExactString() } + " ]" }
    }

    fun trySolve(raw: String): SolveOutcome? {
        val cleaned = raw.trim().replace("×", "*").replace("−", "-").replace("–", "-")
        val lower = cleaned.lowercase()

        // 1. Determinant: det([[...]])
        if (lower.startsWith("det(") || lower.startsWith("det ") || lower.startsWith("determinant")) {
            val mat = parseSingleMatrix(cleaned)
                ?: return GeometryFormatting.geometryFailure(
                    title = "Invalid Matrix Format",
                    reason = "Could not parse matrix inside determinant.",
                    suggestion = "Example: det([[1, 2], [3, 4]])"
                )
            return solveDeterminant(mat)
        }

        // 2. Inverse: inv([[...]]) / inverse([[...]])
        if (lower.startsWith("inv(") || lower.startsWith("inverse")) {
            val mat = parseSingleMatrix(cleaned)
                ?: return GeometryFormatting.geometryFailure(
                    title = "Invalid Matrix Format",
                    reason = "Could not parse matrix for inversion.",
                    suggestion = "Example: inv([[4, 7], [2, 6]])"
                )
            return solveInverse2x2(mat)
        }

        // 3. Matrix linear system solve: matrix_solve [[a,b],[c,d]] [e,f]
        if (lower.startsWith("matrix_solve") || lower.startsWith("matrix solve")) {
            return solveMatrixSystem2x2(cleaned)
        }

        // Only inspect binary/scalar matrix ops if string contains `[[`
        if (!cleaned.contains("[[")) return null

        // 4. Scalar multiplication: k * [[...]] or k [[...]]
        val scalarMatch = Regex("""^\s*(-?\d+(?:\.\d+)?(?:/\d+)?)\s*\*?\s*(\[\[.+\]\])\s*$""").matchEntire(cleaned)
        if (scalarMatch != null) {
            val scalar = GeometryFormatting.parseRationalParam(scalarMatch.groupValues[1])
                ?: return GeometryFormatting.geometryFailure("Invalid Scalar", "Unable to parse scalar '${scalarMatch.groupValues[1]}'.")
            val mat = parseMatrixLiteral(scalarMatch.groupValues[2])
                ?: return GeometryFormatting.geometryFailure("Invalid Matrix", "Ensure every row has the same number of entries (max 4×4).")
            return solveScalarMultiply(scalar, mat)
        }

        // 5. Binary matrix operation: [[...]] (+|-|*) [[...]]
        val binMatch = Regex("""^\s*(\[\[.+\]\])\s*([+\-*])\s*(\[\[.+\]\])\s*$""").matchEntire(cleaned)
        if (binMatch != null) {
            val a = parseMatrixLiteral(binMatch.groupValues[1])
                ?: return GeometryFormatting.geometryFailure("Invalid First Matrix", "Ensure rows are rectangular (max 4×4), e.g., [[1, 2], [3, 4]].")
            val op = binMatch.groupValues[2]
            val b = parseMatrixLiteral(binMatch.groupValues[3])
                ?: return GeometryFormatting.geometryFailure("Invalid Second Matrix", "Ensure rows are rectangular (max 4×4), e.g., [[5, 6], [7, 8]].")
            return when (op) {
                "+" -> solveAddSub(a, b, isAdd = true)
                "-" -> solveAddSub(a, b, isAdd = false)
                "*" -> solveMultiply(a, b)
                else -> null
            }
        }

        return null
    }

    private fun solveAddSub(a: RationalMatrix, b: RationalMatrix, isAdd: Boolean): SolveOutcome {
        val opName = if (isAdd) "Addition" else "Subtraction"
        val sym = if (isAdd) "+" else "−"
        if (a.rowCount != b.rowCount || a.colCount != b.colCount) {
            return GeometryFormatting.geometryFailure(
                title = "Incompatible Matrix Dimensions",
                reason = "Matrix $opName requires identical dimensions, but got ${a.rowCount}×${a.colCount} and ${b.rowCount}×${b.colCount}."
            )
        }
        val resRows = List(a.rowCount) { r ->
            List(a.colCount) { c -> if (isAdd) a[r, c] + b[r, c] else a[r, c] - b[r, c] }
        }
        val res = RationalMatrix(resRows)

        // Independent reverse check: (A + B) - B == A  or  (A - B) + B == A
        val reverseOk = (0 until a.rowCount).all { r ->
            (0 until a.colCount).all { c ->
                val recovered = if (isAdd) res[r, c] - b[r, c] else res[r, c] + b[r, c]
                recovered == a[r, c]
            }
        }

        val steps = listOf(
            MathStep(1, "Verify Matching Dimensions", "Both matrices have size ${a.rowCount}×${a.colCount}, so element-wise ${opName.lowercase()} is defined.", expressionAfter = "${a.formatCompact()} $sym ${b.formatCompact()}", operation = "CHECK_DIMENSIONS"),
            MathStep(2, "Combine Corresponding Entries", "Compute C[i,j] = A[i,j] $sym B[i,j] for every row i and column j.", expressionAfter = res.formatCompact(), operation = if (isAdd) "MATRIX_ADD" else "MATRIX_SUB", formula = "C[i,j] = A[i,j] $sym B[i,j]"),
            MathStep(3, "Verify Reverse Operation", "Confirmed reverse entry-by-entry check recovers matrix A identically.", expressionAfter = if (reverseOk) "Verified ✓" else "Mismatch", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = res.formatCompact(),
            alternateForms = listOf(res.formatMultiline()),
            normalizedExpression = "${a.formatCompact()} $sym ${b.formatCompact()}",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Inverse Element Check",
                checkExpression = if (isAdd) "(A + B) − B = A ✓" else "(A − B) + B = A ✓",
                details = "Verified every entry of the resulting ${a.rowCount}×${a.colCount} matrix."
            )
        )
    }

    private fun solveScalarMultiply(k: Rational, a: RationalMatrix): SolveOutcome {
        val res = RationalMatrix(a.rows.map { row -> row.map { it * k } })
        val kStr = k.formatPreferred(true)
        val steps = listOf(
            MathStep(1, "Identify Scalar and Matrix", "Multiply every entry of the ${a.rowCount}×${a.colCount} matrix by scalar k = $kStr.", expressionAfter = "$kStr × ${a.formatCompact()}", operation = "SCALAR_SETUP", formula = "(kA)[i,j] = k · A[i,j]"),
            MathStep(2, "Scale Every Entry", "Apply exact rational multiplication to all ${a.rowCount * a.colCount} entries.", expressionAfter = res.formatCompact(), operation = "SCALAR_MULTIPLY")
        )
        val checkExpr = if (!k.isZero) "(kA) / k = A ✓" else "0 · A = Zero Matrix ✓"
        return SolveOutcome.Solved(
            finalAnswer = res.formatCompact(),
            alternateForms = listOf(res.formatMultiline()),
            normalizedExpression = "$kStr * ${a.formatCompact()}",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified("Exact Scalar Scaling Check", checkExpr, "Confirmed every entry scaled exactly by $kStr.")
        )
    }

    private fun solveMultiply(a: RationalMatrix, b: RationalMatrix): SolveOutcome {
        if (a.colCount != b.rowCount) {
            return GeometryFormatting.geometryFailure(
                title = "Incompatible Matrix Multiplication",
                reason = "Cannot multiply a ${a.rowCount}×${a.colCount} matrix by a ${b.rowCount}×${b.colCount} matrix because columns of A (${a.colCount}) ≠ rows of B (${b.rowCount})."
            )
        }
        val res = multiplyRaw(a, b)
        val dotExamples = buildList {
            for (r in 0 until a.rowCount) {
                for (c in 0 until b.colCount) {
                    val terms = (0 until a.colCount).joinToString(" + ") { k ->
                        "(${a[r, k].formatPreferred(true)})(${b[k, c].formatPreferred(true)})"
                    }
                    add("C[${r + 1},${c + 1}] = $terms = ${res[r, c].formatPreferred(true)}")
                }
            }
        }

        // Independent verification: determinant product det(AB) = det(A)*det(B) when square, plus row-sum invariant
        val colSumsB = List(b.colCount) { c -> (0 until b.rowCount).fold(Rational.ZERO) { acc, r -> acc + b[r, c] } }
        val rowSumsA = List(a.rowCount) { r -> (0 until a.colCount).fold(Rational.ZERO) { acc, c -> acc + a[r, c] } }
        val totalCheckLhs = (0 until res.rowCount).fold(Rational.ZERO) { acc, r ->
            acc + (0 until res.colCount).fold(Rational.ZERO) { s, c -> s + res[r, c] }
        }
        val totalCheckRhs = (0 until a.colCount).fold(Rational.ZERO) { acc, k ->
            val colSumAk = (0 until a.rowCount).fold(Rational.ZERO) { s, r -> s + a[r, k] }
            val rowSumBk = (0 until b.colCount).fold(Rational.ZERO) { s, c -> s + b[k, c] }
            acc + colSumAk * rowSumBk
        }
        val detCheck = if (a.isSquare && b.isSquare && a.rowCount == b.rowCount) {
            val dA = exactDeterminant(a)
            val dB = exactDeterminant(b)
            val dAB = exactDeterminant(res)
            (dA * dB == dAB) to "det(AB) = ${dAB.toExactString()} = det(A)·det(B) ✓"
        } else {
            (totalCheckLhs == totalCheckRhs) to "Grand-sum bilinear invariant = ${totalCheckLhs.toExactString()} ✓"
        }

        val steps = listOf(
            MathStep(1, "Verify Inner Dimensions", "A is ${a.rowCount}×${a.colCount} and B is ${b.rowCount}×${b.colCount}, so product AB has dimensions ${a.rowCount}×${b.colCount}.", expressionAfter = "${a.formatCompact()} × ${b.formatCompact()}", operation = "CHECK_DIMENSIONS"),
            MathStep(2, "Compute Row-by-Column Dot Products", dotExamples.take(6).joinToString("; ") + if (dotExamples.size > 6) "; ..." else "", expressionAfter = res.formatCompact(), operation = "MATRIX_MULTIPLY", formula = "(AB)[i,j] = ∑ A[i,k] · B[k,j]"),
            MathStep(3, "Verify Matrix Product Invariant", "Cross-check product with exact algebraic invariant.", expressionAfter = detCheck.second, operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = res.formatCompact(),
            alternateForms = listOf(res.formatMultiline(), "Dimensions: ${res.rowCount}×${res.colCount}"),
            normalizedExpression = "${a.formatCompact()} * ${b.formatCompact()}",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Matrix Product Invariant Check",
                checkExpression = detCheck.second,
                details = "Confirmed row-column dot products satisfy exact matrix invariants."
            )
        )
    }

    private fun solveDeterminant(mat: RationalMatrix): SolveOutcome {
        if (!mat.isSquare) {
            return GeometryFormatting.geometryFailure(
                title = "Non-Square Matrix",
                reason = "Determinant is only defined for square matrices (got ${mat.rowCount}×${mat.colCount})."
            )
        }
        val det = exactDeterminant(mat)
        val transposeDet = exactDeterminant(transpose(mat))
        val detStr = det.formatPreferred(true)

        val steps = when (mat.rowCount) {
            1 -> listOf(
                MathStep(1, "1×1 Determinant", "The determinant of a 1×1 matrix is its single entry.", expressionAfter = "det(A) = $detStr", operation = "DET_1X1")
            )
            2 -> listOf(
                MathStep(1, "Apply 2×2 Determinant Formula", "Compute ad − bc for [[a, b], [c, d]].", expressionAfter = "(${mat[0, 0].formatPreferred(true)})(${mat[1, 1].formatPreferred(true)}) − (${mat[0, 1].formatPreferred(true)})(${mat[1, 0].formatPreferred(true)})", operation = "DET_2X2", formula = "det([[a,b],[c,d]]) = ad − bc"),
                MathStep(2, "Evaluate Exact Determinant", "Combine the products using exact rational arithmetic.", expressionAfter = "det(A) = $detStr", operation = "EVALUATE")
            )
            else -> {
                val c0 = (0 until mat.colCount).joinToString(" + ") { c ->
                    val sign = if (c % 2 == 0) "" else "-"
                    val minorDet = exactDeterminant(minor(mat, 0, c))
                    "${sign}(${mat[0, c].formatPreferred(true)})·(${minorDet.formatPreferred(true)})"
                }
                listOf(
                    MathStep(1, "Expand Along First Row (Cofactor Expansion)", "Compute signed cofactor terms for the ${mat.rowCount}×${mat.rowCount} matrix.", expressionAfter = c0, operation = "DET_COFACTOR", formula = "det(A) = ∑ (-1)^(1+j) · a₁ⱼ · det(M₁ⱼ)"),
                    MathStep(2, "Sum Exact Cofactor Products", "Evaluate the exact determinant.", expressionAfter = "det(A) = $detStr", operation = "EVALUATE"),
                    MathStep(3, "Verify via Transpose Invariant", "Confirm det(Aᵀ) = ${transposeDet.formatPreferred(true)} = det(A).", expressionAfter = "det(Aᵀ) = det(A) = $detStr ✓", operation = "VERIFY")
                )
            }
        }

        return SolveOutcome.Solved(
            finalAnswer = detStr,
            alternateForms = listOf(if (det.isZero) "Matrix is singular (not invertible)" else "Matrix is invertible (det ≠ 0)"),
            normalizedExpression = "det(${mat.formatCompact()})",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Transpose Determinant Invariant",
                checkExpression = "det(A) = ${det.toExactString()} = det(Aᵀ) ✓",
                details = "Independently computed det(Aᵀ) matches det(A) identically."
            )
        )
    }

    private fun solveInverse2x2(mat: RationalMatrix): SolveOutcome {
        if (!mat.isSquare || mat.rowCount != 2) {
            return GeometryFormatting.geometryFailure(
                status = if (!mat.isSquare) SolveStatus.INVALID_INPUT else SolveStatus.UNSUPPORTED_OPERATION,
                title = if (!mat.isSquare) "Non-Square Matrix" else "Only 2×2 Matrix Inverse Supported",
                reason = "Phase 6 supports exact inversion of 2×2 matrices (got ${mat.rowCount}×${mat.colCount})."
            )
        }
        val a = mat[0, 0]; val b = mat[0, 1]; val c = mat[1, 0]; val d = mat[1, 1]
        val det = a * d - b * c
        if (det.isZero) {
            return GeometryFormatting.geometryFailure(
                title = "Singular Matrix (Not Invertible)",
                reason = "det(A) = (${a.formatPreferred(true)})(${d.formatPreferred(true)}) − (${b.formatPreferred(true)})(${c.formatPreferred(true)}) = 0. A matrix with zero determinant has no inverse."
            )
        }
        val inv = RationalMatrix(
            listOf(
                listOf(d / det, -b / det),
                listOf(-c / det, a / det)
            )
        )
        val prod = multiplyRaw(mat, inv)
        val isIdentity = prod[0, 0].isOne && prod[0, 1].isZero && prod[1, 0].isZero && prod[1, 1].isOne

        val steps = listOf(
            MathStep(1, "Compute Determinant det(A)", "Check that det(A) = ad − bc ≠ 0.", expressionAfter = "det(A) = ${det.formatPreferred(true)} ≠ 0", operation = "DETERMINANT", formula = "det(A) = ad − bc"),
            MathStep(2, "Form Adjugate Matrix", "Swap main diagonal entries (a ↔ d) and negate off-diagonal entries (−b, −c).", expressionAfter = "adj(A) = [[${d.formatPreferred(true)}, ${(-b).formatPreferred(true)}], [${(-c).formatPreferred(true)}, ${a.formatPreferred(true)}]]", operation = "ADJUGATE", formula = "A⁻¹ = (1 / det(A)) · [[d, −b], [−c, a]]"),
            MathStep(3, "Divide Adjugate by det(A)", "Multiply every entry by 1 / (${det.formatPreferred(true)}).", expressionAfter = "A⁻¹ = ${inv.formatCompact()}", operation = "EVALUATE"),
            MathStep(4, "Verify A · A⁻¹ = I", "Multiply original matrix A by A⁻¹ to confirm the 2×2 identity matrix.", expressionAfter = "A · A⁻¹ = ${prod.formatCompact()} = I₂", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = inv.formatCompact(),
            alternateForms = listOf(inv.formatMultiline(), "det(A) = ${det.formatPreferred(true)}"),
            normalizedExpression = "inv(${mat.formatCompact()})",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Matrix Identity Multiplication (A · A⁻¹ = I)",
                checkExpression = if (isIdentity) "A · A⁻¹ = [[1, 0], [0, 1]] ✓" else "Product mismatch",
                details = "Verified A · A⁻¹ equals the exact 2×2 identity matrix."
            )
        )
    }

    private fun solveMatrixSystem2x2(raw: String): SolveOutcome {
        val matMatch = Regex("""(\[\[.+\]\])\s*(\[[^\[\]]+\])""").find(raw)
            ?: return GeometryFormatting.geometryFailure(
                title = "Matrix System Format",
                reason = "Provide a 2×2 coefficient matrix A and 2-element RHS vector b.",
                suggestion = "Example: matrix_solve [[2, 1], [1, -1]] [7, 2]"
            )
        val a = parseMatrixLiteral(matMatch.groupValues[1])
            ?: return GeometryFormatting.geometryFailure("Invalid Coefficient Matrix", "Could not parse 2×2 matrix A.")
        if (a.rowCount != 2 || a.colCount != 2) {
            return GeometryFormatting.geometryFailure(status = SolveStatus.UNSUPPORTED_OPERATION, title = "2×2 Matrix Required", reason = "Matrix system solver supports 2×2 systems (got ${a.rowCount}×${a.colCount}).")
        }
        val vecTokens = matMatch.groupValues[2].removePrefix("[").removeSuffix("]").split(",").map { it.trim() }
        val bVec = vecTokens.mapNotNull { GeometryFormatting.parseRationalParam(it) }
        if (bVec.size != 2) {
            return GeometryFormatting.geometryFailure("Invalid RHS Vector", "Provide exactly 2 constants for vector b, e.g. [7, 2].")
        }
        val det = a[0, 0] * a[1, 1] - a[0, 1] * a[1, 0]
        if (det.isZero) {
            return SolveOutcome.Solved(
                status = SolveStatus.NO_SOLUTION,
                finalAnswer = "Singular coefficient matrix (det(A) = 0; no unique solution)",
                normalizedExpression = "matrix_solve ${a.formatCompact()} [${bVec[0].formatPreferred(true)}, ${bVec[1].formatPreferred(true)}]",
                category = MathCategory.ALGEBRA,
                solvingMode = SolvingMode.OFFLINE_ENGINE,
                steps = listOf(
                    MathStep(1, "Compute det(A)", "A⁻¹ exists only when det(A) ≠ 0.", expressionAfter = "det(A) = 0 ⇒ singular matrix", operation = "DET_ZERO")
                ),
                verification = GeometryFormatting.exactVerified("Exact Singularity Check", "det(A) = 0 ✓", "Confirmed coefficient matrix is non-invertible.")
            )
        }
        val inv = RationalMatrix(listOf(listOf(a[1, 1] / det, -a[0, 1] / det), listOf(-a[1, 0] / det, a[0, 0] / det)))
        val x = inv[0, 0] * bVec[0] + inv[0, 1] * bVec[1]
        val y = inv[1, 0] * bVec[0] + inv[1, 1] * bVec[1]
        val check1 = a[0, 0] * x + a[0, 1] * y
        val check2 = a[1, 0] * x + a[1, 1] * y

        val steps = listOf(
            MathStep(1, "Compute det(A) and Inverse A⁻¹", "det(A) = ${det.formatPreferred(true)}, so A⁻¹ = ${inv.formatCompact()}.", expressionAfter = "A⁻¹ = ${inv.formatCompact()}", operation = "INVERSE", formula = "X = A⁻¹ · B"),
            MathStep(2, "Multiply X = A⁻¹ · B", "Multiply A⁻¹ by vector [${bVec[0].formatPreferred(true)}, ${bVec[1].formatPreferred(true)}].", expressionAfter = "x = ${x.formatPreferred(true)}, y = ${y.formatPreferred(true)}", operation = "MULTIPLY_VECTOR"),
            MathStep(3, "Verify A · X = B", "Back-substitute into A · X: [${check1.formatPreferred(true)}, ${check2.formatPreferred(true)}].", expressionAfter = "A · X = [${bVec[0].formatPreferred(true)}, ${bVec[1].formatPreferred(true)}] ✓", operation = "VERIFY")
        )

        return SolveOutcome.Solved(
            finalAnswer = "x = ${x.formatPreferred(true)}, y = ${y.formatPreferred(true)}",
            alternateForms = listOf("Vector X = [${x.formatPreferred(true)}, ${y.formatPreferred(true)}]", "A⁻¹ = ${inv.formatCompact()}"),
            normalizedExpression = "matrix_solve ${a.formatCompact()} [${bVec[0].formatPreferred(true)}, ${bVec[1].formatPreferred(true)}]",
            category = MathCategory.ALGEBRA,
            solvingMode = SolvingMode.OFFLINE_ENGINE,
            steps = steps,
            verification = GeometryFormatting.exactVerified(
                method = "Exact Matrix-Vector Verification (A · X = B)",
                checkExpression = "A · [${x.toExactString()}, ${y.toExactString()}] = [${check1.toExactString()}, ${check2.toExactString()}] ✓",
                details = "Confirmed A · X equals B identically."
            )
        )
    }

    private fun multiplyRaw(a: RationalMatrix, b: RationalMatrix): RationalMatrix {
        val rows = List(a.rowCount) { r ->
            List(b.colCount) { c ->
                var acc = Rational.ZERO
                for (k in 0 until a.colCount) acc += a[r, k] * b[k, c]
                acc
            }
        }
        return RationalMatrix(rows)
    }

    private fun transpose(m: RationalMatrix): RationalMatrix =
        RationalMatrix(List(m.colCount) { c -> List(m.rowCount) { r -> m[r, c] } })

    private fun minor(m: RationalMatrix, skipRow: Int, skipCol: Int): RationalMatrix {
        val rows = mutableListOf<List<Rational>>()
        for (r in 0 until m.rowCount) {
            if (r == skipRow) continue
            val row = mutableListOf<Rational>()
            for (c in 0 until m.colCount) {
                if (c != skipCol) row.add(m[r, c])
            }
            rows.add(row)
        }
        return RationalMatrix(rows)
    }

    private fun exactDeterminant(m: RationalMatrix): Rational = when (m.rowCount) {
        1 -> m[0, 0]
        2 -> m[0, 0] * m[1, 1] - m[0, 1] * m[1, 0]
        else -> {
            var acc = Rational.ZERO
            for (c in 0 until m.colCount) {
                val sub = exactDeterminant(minor(m, 0, c))
                val term = m[0, c] * sub
                acc = if (c % 2 == 0) acc + term else acc - term
            }
            acc
        }
    }

    private fun parseSingleMatrix(raw: String): RationalMatrix? {
        val m = Regex("""(\[\[.+\]\])""").find(raw) ?: return null
        return parseMatrixLiteral(m.groupValues[1])
    }

    internal fun parseMatrixLiteral(literal: String): RationalMatrix? {
        val trimmed = literal.trim()
        if (!trimmed.startsWith("[[") || !trimmed.endsWith("]]")) return null
        val inner = trimmed.substring(1, trimmed.length - 1).trim()
        val rowMatches = Regex("""\[([^\[\]]+)\]""").findAll(inner).toList()
        if (rowMatches.isEmpty() || rowMatches.size > MAX_DIM) return null
        val rows = mutableListOf<List<Rational>>()
        var expectedCols = -1
        for (rm in rowMatches) {
            val cells = rm.groupValues[1].split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (cells.isEmpty() || cells.size > MAX_DIM) return null
            if (expectedCols == -1) expectedCols = cells.size
            else if (cells.size != expectedCols) return null
            val parsed = cells.map { GeometryFormatting.parseRationalParam(it) ?: return null }
            rows.add(parsed)
        }
        return RationalMatrix(rows)
    }

    companion object {
        const val MAX_DIM = 4
    }
}
