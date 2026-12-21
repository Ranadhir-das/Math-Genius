package com.mathgenius.math.calculus

import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus

/**
 * Pure-Kotlin Calculus Engine router inside `:math-core`.
 *
 * Recognizes structured symbolic calculus commands without interfering with Phase 2–6
 * Arithmetic, Algebra, Geometry, Trigonometry, Matrix, Sequence, or Statistics expressions.
 *
 * Supported command forms:
 * - Differentiation: `d/dx(expr)`, `d^2/dx^2(expr)`, `differentiate(expr[, var])`,
 *   `derivative(expr[, var])`, `diff(expr[, var])`, `second_derivative(expr[, var])`
 * - Integration: `integrate(expr[, var])`, `integrate(expr, a, b)`, `integrate(expr, var, a, b)`,
 *   `integral(...)`, `∫(expr) dx`
 * - Limits: `limit(expr, x -> a)`, `lim(expr, x -> a+)`, `limit(expr, x -> a-)`,
 *   `limit(expr, x -> inf)`, `limit(expr, x -> -inf)`, `limit(expr, x, a)`
 * - Applications: `tangent_line(expr, x0)`, `critical_points(poly)`, `extrema(poly)`,
 *   `monotonicity(poly)`, `rate_of_change(expr, x0)`, `avg_rate_of_change(expr, a, b)`
 */
class CalculusEngine(
    private val diffSolver: DifferentiationSolver = DifferentiationSolver(),
    private val intSolver: IntegrationSolver = IntegrationSolver(diffSolver),
    private val limitSolver: LimitSolver = LimitSolver(),
    private val appsSolver: CalculusApplicationsSolver = CalculusApplicationsSolver(diffSolver)
) {

    fun trySolve(rawInput: String): SolveOutcome? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()

        // Explicit rejection for unimplemented partial derivatives (never silently guess!)
        if (trimmed.contains('∂') || lower.startsWith("partial(") || lower.startsWith("partial_derivative(")) {
            return SolveOutcome.Failure(
                status = SolveStatus.UNSUPPORTED_OPERATION,
                title = "Partial Derivatives Not Supported",
                reason = "Multivariable partial derivatives (∂/∂x) are not implemented in the offline calculus engine.",
                suggestion = "Use single-variable differentiation such as d/dx(x^3 + 2x)."
            )
        }

        // 1. Second derivative: d^2/dx^2(expr) or d²/dx²(expr)
        SECOND_DERIV_PREFIX.matchEntire(trimmed)?.let { m ->
            val v1 = m.groupValues[1].lowercase()
            val v2 = m.groupValues[2].ifBlank { v1 }.lowercase()
            val body = m.groupValues[3].trim()
            if (v1 != v2) {
                return SolveOutcome.Failure(
                    status = SolveStatus.UNSUPPORTED_OPERATION,
                    title = "Mixed Partial Derivatives Not Supported",
                    reason = "Mixed derivative d²/d${v1}d${v2} is not supported offline."
                )
            }
            return diffSolver.solveSecondDerivative(trimmed, body, v1)
        }

        // 2. First derivative: d/dx(expr) or d/dt(expr)
        FIRST_DERIV_PREFIX.matchEntire(trimmed)?.let { m ->
            val v = m.groupValues[1].lowercase()
            val body = m.groupValues[2].trim()
            return diffSolver.solveFirstDerivative(trimmed, body, v)
        }

        // 3. Unicode integral sign: ∫(expr) dx  or  ∫ expr dx
        if (trimmed.startsWith("∫")) {
            val inner = trimmed.removePrefix("∫").trim()
            val dMatch = Regex("""(?i)^(.+?)\s*d([a-z])$""").matchEntire(inner)
            if (dMatch != null) {
                val body = unwrapOuterParensIfMatching(dMatch.groupValues[1].trim())
                val v = dMatch.groupValues[2].lowercase()
                return intSolver.solveIndefinite(trimmed, body, v)
            }
            return intSolver.solveIndefinite(trimmed, unwrapOuterParensIfMatching(inner), null)
        }

        // 4. Function-style commands: name(arg1, arg2, ...)
        val fnCall = parseTopLevelCommandCall(trimmed) ?: return null
        val cmdName = fnCall.first.lowercase()
        val args = fnCall.second

        return when (cmdName) {
            "differentiate", "derivative", "diff" -> {
                when (args.size) {
                    1 -> diffSolver.solveFirstDerivative(trimmed, args[0], null)
                    2 -> {
                        val v = validateVarArg(args[1]) ?: return invalidVarOutcome(args[1])
                        diffSolver.solveFirstDerivative(trimmed, args[0], v)
                    }
                    else -> argCountFailure(cmdName, "1 or 2 arguments: $cmdName(expr) or $cmdName(expr, x)")
                }
            }

            "second_derivative", "diff2" -> {
                when (args.size) {
                    1 -> diffSolver.solveSecondDerivative(trimmed, args[0], null)
                    2 -> {
                        val v = validateVarArg(args[1]) ?: return invalidVarOutcome(args[1])
                        diffSolver.solveSecondDerivative(trimmed, args[0], v)
                    }
                    else -> argCountFailure(cmdName, "1 or 2 arguments: $cmdName(expr) or $cmdName(expr, x)")
                }
            }

            "integrate", "integral", "antiderivative" -> {
                when (args.size) {
                    1 -> intSolver.solveIndefinite(trimmed, args[0], null)
                    2 -> {
                        val v = validateVarArg(args[1]) ?: return invalidVarOutcome(args[1])
                        intSolver.solveIndefinite(trimmed, args[0], v)
                    }
                    3 -> intSolver.solveDefinite(trimmed, args[0], null, args[1], args[2])
                    4 -> {
                        val v = validateVarArg(args[1]) ?: return invalidVarOutcome(args[1])
                        intSolver.solveDefinite(trimmed, args[0], v, args[2], args[3])
                    }
                    else -> argCountFailure(cmdName, "integrate(expr), integrate(expr, x), or integrate(expr, a, b)")
                }
            }

            "limit", "lim" -> handleLimitCommand(trimmed, args)

            "tangent_line", "tangent" -> {
                if (args.size != 2) {
                    return argCountFailure(cmdName, "tangent_line(expr, x0) — e.g. tangent_line(x^2 + 2x, 3)")
                }
                val pt = args[1].substringAfter("=", args[1]).trim()
                appsSolver.solveTangentLine(trimmed, args[0], pt)
            }

            "critical_points", "extrema", "monotonicity", "local_extrema" -> {
                if (args.size != 1) {
                    return argCountFailure(cmdName, "$cmdName(polynomial) — e.g. extrema(x^3 - 3x^2 - 9x + 5)")
                }
                appsSolver.solveCriticalPointsAndExtrema(trimmed, args[0], cmdName)
            }

            "rate_of_change", "instant_rate" -> {
                if (args.size != 2) {
                    return argCountFailure(cmdName, "rate_of_change(expr, x0) — e.g. rate_of_change(x^2 + 3x, 4)")
                }
                val pt = args[1].substringAfter("=", args[1]).trim()
                appsSolver.solveInstantaneousRateOfChange(trimmed, args[0], pt)
            }

            "avg_rate_of_change", "average_rate_of_change" -> {
                if (args.size != 3) {
                    return argCountFailure(cmdName, "avg_rate_of_change(expr, a, b) — e.g. avg_rate_of_change(x^2, 1, 4)")
                }
                appsSolver.solveAverageRateOfChange(trimmed, args[0], args[1], args[2])
            }

            else -> null
        }
    }

    private fun handleLimitCommand(rawInput: String, args: List<String>): SolveOutcome {
        return when (args.size) {
            1 -> SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Missing Limit Target",
                reason = "A limit requires a variable and target point, e.g. limit((x^2 - 1)/(x - 1), x -> 1).",
                suggestion = "Add ', x -> a' (or x -> a+, x -> a-, x -> inf)."
            )
            2 -> {
                val arrowSpec = args[1].replace("→", "->").trim()
                val arrowParts = arrowSpec.split("->")
                if (arrowParts.size != 2) {
                    return SolveOutcome.Failure(
                        status = SolveStatus.INVALID_INPUT,
                        title = "Invalid Limit Target Syntax",
                        reason = "Expected 'variable -> target' in second argument, got '${args[1]}'.",
                        suggestion = "Use e.g. limit(sin(x)/x, x -> 0) or limit(1/x, x -> 0+)."
                    )
                }
                val v = validateVarArg(arrowParts[0]) ?: return invalidVarOutcome(arrowParts[0])
                val (target, dir) = parseLimitTarget(arrowParts[1].trim())
                    ?: return invalidTargetOutcome(arrowParts[1])
                limitSolver.solve(rawInput, args[0], v, target, dir)
            }
            3 -> {
                val v = validateVarArg(args[1]) ?: return invalidVarOutcome(args[1])
                val (target, dir) = parseLimitTarget(args[2].trim())
                    ?: return invalidTargetOutcome(args[2])
                limitSolver.solve(rawInput, args[0], v, target, dir)
            }
            else -> argCountFailure("limit", "limit(expr, x -> a) or limit(expr, x, a)")
        }
    }

    private fun parseLimitTarget(rawTarget: String): Pair<LimitTarget, LimitDirection>? {
        val t = rawTarget.trim()
            .replace('−', '-')
            .replace('–', '-')
        if (t.isEmpty()) return null
        val lower = t.lowercase()
        if (lower in setOf("inf", "+inf", "infinity", "+infinity", "∞", "+∞")) {
            return LimitTarget.PosInfinity to LimitDirection.TWO_SIDED
        }
        if (lower in setOf("-inf", "-infinity", "-∞")) {
            return LimitTarget.NegInfinity to LimitDirection.TWO_SIDED
        }

        // Detect one-sided suffix `+` or `-` (e.g. `0+`, `0-`, `1+`, `-2-`, `0⁺`, `0⁻`)
        var dir = LimitDirection.TWO_SIDED
        var core = t
        when {
            core.endsWith("⁺") -> {
                dir = LimitDirection.FROM_RIGHT
                core = core.dropLast(1).trim()
            }
            core.endsWith("⁻") -> {
                dir = LimitDirection.FROM_LEFT
                core = core.dropLast(1).trim()
            }
            core.length >= 2 && core.endsWith("+") -> {
                dir = LimitDirection.FROM_RIGHT
                core = core.dropLast(1).trim()
            }
            core.length >= 2 && core.endsWith("-") && !core.endsWith("--") -> {
                dir = LimitDirection.FROM_LEFT
                core = core.dropLast(1).trim()
            }
        }
        if (core.isEmpty()) return null
        val expr = try {
            CalcParser.parse(core)
        } catch (_: Exception) {
            return null
        }
        val num = CalcEvaluator.evalDouble(expr) ?: return null
        val rat = CalcEvaluator.evalRational(expr)
        return LimitTarget.Finite(expr, rat, num) to dir
    }

    private fun parseTopLevelCommandCall(input: String): Pair<String, List<String>>? {
        val openIdx = input.indexOf('(')
        if (openIdx <= 0 || !input.endsWith(")")) return null
        val name = input.substring(0, openIdx).trim()
        if (!name.all { it.isLetterOrDigit() || it == '_' }) return null

        // Verify the '(' at openIdx matches the final ')' at input.lastIndex
        var depth = 0
        for (i in openIdx until input.length) {
            when (input[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0 && i != input.lastIndex) return null
                }
            }
        }
        if (depth != 0) return null

        val inside = input.substring(openIdx + 1, input.lastIndex)
        if (inside.isBlank()) {
            throw MathParseException(
                status = SolveStatus.INVALID_INPUT,
                title = "Empty Calculus Command",
                message = "Command '$name()' requires arguments inside the parentheses."
            )
        }
        val args = splitTopLevelArgs(inside)
        return name to args
    }

    private fun splitTopLevelArgs(inside: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in inside.indices) {
            when (inside[i]) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) {
                    result.add(inside.substring(start, i).trim())
                    start = i + 1
                }
            }
        }
        result.add(inside.substring(start).trim())
        return result
    }

    private fun unwrapOuterParensIfMatching(s: String): String {
        if (!s.startsWith("(") || !s.endsWith(")")) return s
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0 && i < s.lastIndex) return s
                }
            }
        }
        return s.substring(1, s.lastIndex).trim()
    }

    private fun validateVarArg(arg: String): String? {
        val s = arg.trim().lowercase()
        return if (s.length == 1 && s[0].isLetter() && s != "e") s else null
    }

    private fun invalidVarOutcome(arg: String) = SolveOutcome.Failure(
        status = SolveStatus.INVALID_INPUT,
        title = "Invalid Variable Name",
        reason = "Expected a single variable letter (like x or t), got '$arg'."
    )

    private fun invalidTargetOutcome(arg: String) = SolveOutcome.Failure(
        status = SolveStatus.INVALID_INPUT,
        title = "Invalid Limit Target",
        reason = "Could not parse limit target '$arg'. Use a number, fraction, pi, inf, or -inf (optionally with + or - for one-sided limits)."
    )

    private fun argCountFailure(cmd: String, usage: String) = SolveOutcome.Failure(
        status = SolveStatus.INVALID_INPUT,
        title = "Invalid Arguments for $cmd",
        reason = "Incorrect number of arguments for '$cmd'.",
        suggestion = "Usage: $usage"
    )

    companion object {
        private val FIRST_DERIV_PREFIX = Regex("""(?i)^d\s*/\s*d([a-z])\s*\((.+)\)$""")
        private val SECOND_DERIV_PREFIX = Regex("""(?i)^d(?:\^2|²)\s*/\s*d([a-z])(?:\^2|²)\s*\((.+)\)$|^d(?:\^2|²)\s*/\s*d([a-z])d([a-z])\s*\((.+)\)$""")
            .let { Regex("""(?i)^d(?:\^2|²)\s*/\s*d([a-z])(?:(?:\^2|²)|d([a-z]))\s*\((.+)\)$""") }
    }
}
