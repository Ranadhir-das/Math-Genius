package com.mathgenius.math.engine

import com.mathgenius.math.calculus.CalculusEngine
import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.advanced.InequalitySolver
import com.mathgenius.math.engine.advanced.LinearSystemSolver
import com.mathgenius.math.engine.advanced.LogExpSolver
import com.mathgenius.math.engine.advanced.MatrixSolver
import com.mathgenius.math.engine.advanced.SequenceSeriesSolver
import com.mathgenius.math.engine.advanced.StatisticsProbabilitySolver
import com.mathgenius.math.engine.advanced.TrigonometrySolver
import com.mathgenius.math.engine.evaluator.NumericEvaluator
import com.mathgenius.math.engine.evaluator.NumericValue
import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.MathLimitExceededException
import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.MathTokenizer
import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.solver.EquationSolver
import com.mathgenius.math.engine.solver.FractionOperationSolver
import com.mathgenius.math.engine.solver.PercentageSolver
import com.mathgenius.math.engine.steps.OfflineStepGenerator
import com.mathgenius.math.engine.symbolic.SymbolicAlgebraProcessor
import com.mathgenius.math.engine.verification.OfflineAnswerVerifier
import com.mathgenius.math.geometry.GeometryEngine
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode

/**
 * Primary offline deterministic mathematics engine implementing [MathematicsSolver].
 *
 * Orchestrates modular, independently verified topic processors:
 * - Phase 2 Core: Arithmetic, Fractions, Percentages, Algebra, Linear & Quadratic Equations, Powers & Roots
 * - Phase 6 Geometry: Angles & Lines, Triangles (Pythagoras, Heron, Law of Cosines, Similarity, Congruence),
 *   Quadrilaterals & Polygons, Circles (Arc, Sector, Chord, Tangent), and Coordinate Geometry — with structured
 *   step-linked [com.mathgenius.math.geometry.GeometryDiagramData].
 * - Phase 6 Advanced Mathematics: Trigonometry, 2-Variable Linear Systems, Linear & Compound Inequalities
 *   (with Number Line data), Logarithms & Exponential Equations, Exact Matrices (up to 4×4),
 *   Arithmetic/Geometric Sequences & Series, and Statistics & Probability.
 *
 * Runs 100% offline in pure JVM Kotlin with zero Android, UI, network, or cloud AI dependencies.
 */
class OfflineMathematicsSolver(
    private val questionParser: OfflineQuestionParser = OfflineQuestionParser(),
    private val numericEvaluator: NumericEvaluator = NumericEvaluator(),
    private val percentageSolver: PercentageSolver = PercentageSolver(),
    private val fractionSolver: FractionOperationSolver = FractionOperationSolver(numericEvaluator),
    private val algebraProcessor: SymbolicAlgebraProcessor = SymbolicAlgebraProcessor(numericEvaluator),
    private val equationSolver: EquationSolver = EquationSolver(algebraProcessor),
    private val stepGenerator: OfflineStepGenerator = OfflineStepGenerator(
        parser = questionParser,
        numericEvaluator = numericEvaluator,
        percentageSolver = percentageSolver,
        fractionSolver = fractionSolver,
        algebraProcessor = algebraProcessor,
        equationSolver = equationSolver
    ),
    private val answerVerifier: OfflineAnswerVerifier = OfflineAnswerVerifier(questionParser),
    private val geometryEngine: GeometryEngine = GeometryEngine(),
    private val trigonometrySolver: TrigonometrySolver = TrigonometrySolver(),
    private val linearSystemSolver: LinearSystemSolver = LinearSystemSolver(),
    private val inequalitySolver: InequalitySolver = InequalitySolver(),
    private val logExpSolver: LogExpSolver = LogExpSolver(),
    private val matrixSolver: MatrixSolver = MatrixSolver(),
    private val sequenceSeriesSolver: SequenceSeriesSolver = SequenceSeriesSolver(),
    private val statsProbSolver: StatisticsProbabilitySolver = StatisticsProbabilitySolver(),
    private val calculusEngine: CalculusEngine = CalculusEngine()
) : MathematicsSolver {

    /**
     * Honestly reflects implemented and tested offline categories across Phases 2, 6, and 7.
     */
    override val supportedCategories: Set<MathCategory> = setOf(
        MathCategory.ARITHMETIC,
        MathCategory.FRACTIONS,
        MathCategory.ALGEBRA,
        MathCategory.GEOMETRY,
        MathCategory.TRIGONOMETRY,
        MathCategory.CALCULUS,
        MathCategory.STATISTICS,
        MathCategory.PROBABILITY
    )

    override suspend fun solve(request: MathProblemRequest): SolveOutcome {
        return try {
            val rawTrimmed = request.rawInput.trim()
            if (rawTrimmed.isEmpty()) {
                return SolveOutcome.Failure(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Empty Expression",
                    reason = "Enter a mathematical expression, equation, or geometry problem to solve.",
                    position = 0
                )
            }
            if (rawTrimmed.length > MathTokenizer.MAX_INPUT_LENGTH) {
                return SolveOutcome.Failure(
                    status = SolveStatus.INVALID_INPUT,
                    title = "Expression Too Long",
                    reason = "Input exceeds the offline safety limit of ${MathTokenizer.MAX_INPUT_LENGTH} characters."
                )
            }

            // Strip trailing '=' or '= ?' from textbook/OCR expressions (e.g. "5 - √(3^2 + 4^2) = ?")
            // strictly when there is a single '=' at the very end so equations & invalid "1=2=3" stay intact.
            val raw = TRAILING_EQUALS_REGEX.matchEntire(rawTrimmed)?.groupValues?.get(1)?.trim()
                ?: rawTrimmed
            val effectiveRequest = if (raw == rawTrimmed) request else request.copy(rawInput = raw)

            // Route to modular Phase 6/7 Calculus, Geometry & Advanced topic processors when syntax matches cleanly.
            // Standard Phase 2 expressions fall straight through untouched.
            calculusEngine.trySolve(raw)?.let { return normalizeOutcome(it) }
            geometryEngine.trySolve(raw)?.let { return normalizeOutcome(it) }
            matrixSolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            sequenceSeriesSolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            statsProbSolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            trigonometrySolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            logExpSolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            linearSystemSolver.trySolve(raw)?.let { return normalizeOutcome(it) }
            inequalitySolver.trySolve(raw)?.let { return normalizeOutcome(it) }

            // Phase 2 Core Parser & Solvers (Arithmetic, Fractions, Percentages, Algebra, Linear/Quadratic Equations)
            val detailed = questionParser.parseDetailed(effectiveRequest)
            val parsed = detailed.parsedQuestion

            when (val cmd = detailed.command) {
                is ParsedCommand.NumericExpression -> {
                    val evalResult = numericEvaluator.evaluate(
                        expr = cmd.expr,
                        originalDisplay = MathAstUtils.formatExpr(cmd.expr),
                        preferDecimal = cmd.hasDecimalLiteral
                    )
                    val (answer, alternates) = when (val v = evalResult.value) {
                        is NumericValue.ExactRational ->
                            SolutionFormatter.formatRationalAnswer(v.value, cmd.hasDecimalLiteral)
                        is NumericValue.ExactRadical ->
                            SolutionFormatter.formatRadicalAnswer(v.radical, cmd.hasDecimalLiteral)
                        is NumericValue.ApproximateReal ->
                            "≈ ${RadicalSimplifier.formatDecimalApprox(v.value, 6)}" to emptyList()
                    }
                    val verification = answerVerifier.verifyNumeric(cmd.expr, evalResult.value)
                    SolveOutcome.Solved(
                        status = SolveStatus.SUCCESS,
                        finalAnswer = answer,
                        alternateForms = alternates,
                        normalizedExpression = parsed.normalizedExpression,
                        category = parsed.detectedCategory,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = stepGenerator.normalizeSteps(evalResult.steps),
                        verification = verification
                    )
                }

                is ParsedCommand.Percentage -> {
                    val res = percentageSolver.solve(cmd)
                    val verification = answerVerifier.verifyPercentage(cmd, res.exactRational)
                    SolveOutcome.Solved(
                        status = SolveStatus.SUCCESS,
                        finalAnswer = res.finalAnswer,
                        alternateForms = res.alternateForms,
                        normalizedExpression = parsed.normalizedExpression,
                        category = MathCategory.ARITHMETIC,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = stepGenerator.normalizeSteps(res.steps),
                        verification = verification
                    )
                }

                is ParsedCommand.FractionOperation -> {
                    val res = fractionSolver.solve(cmd)
                    val verification = answerVerifier.verifyNumeric(
                        cmd.expr,
                        NumericValue.ExactRational(res.exactRational)
                    )
                    SolveOutcome.Solved(
                        status = SolveStatus.SUCCESS,
                        finalAnswer = res.finalAnswer,
                        alternateForms = res.alternateForms,
                        normalizedExpression = parsed.normalizedExpression,
                        category = MathCategory.FRACTIONS,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = stepGenerator.normalizeSteps(res.steps),
                        verification = verification
                    )
                }

                is ParsedCommand.Algebra -> {
                    val res = algebraProcessor.process(cmd)
                    val verification = answerVerifier.verifyAlgebraExpression(
                        originalExpr = cmd.expr,
                        candidateAnswer = res.finalAnswer,
                        substitutions = cmd.substitutions
                    )
                    SolveOutcome.Solved(
                        status = SolveStatus.SUCCESS,
                        finalAnswer = res.finalAnswer,
                        alternateForms = res.alternateForms,
                        normalizedExpression = parsed.normalizedExpression,
                        category = MathCategory.ALGEBRA,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = stepGenerator.normalizeSteps(res.steps),
                        verification = verification
                    )
                }

                is ParsedCommand.Equation -> {
                    val res = equationSolver.solve(cmd)
                    val verification = answerVerifier.verifyEquationResult(cmd.equation, res)
                    SolveOutcome.Solved(
                        status = res.status,
                        finalAnswer = res.finalAnswer,
                        alternateForms = res.alternateForms,
                        normalizedExpression = parsed.normalizedExpression,
                        category = MathCategory.ALGEBRA,
                        solvingMode = SolvingMode.OFFLINE_ENGINE,
                        steps = stepGenerator.normalizeSteps(res.steps),
                        verification = verification,
                        structuredRoots = res.structuredRoots
                    )
                }
            }
        } catch (e: MathParseException) {
            SolveOutcome.Failure(
                status = e.status,
                title = e.title,
                reason = e.message,
                position = e.position,
                suggestion = e.suggestion
            )
        } catch (e: MathLimitExceededException) {
            SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Calculation Limit Reached",
                reason = e.message ?: "Expression exceeds safe offline calculation limits.",
                suggestion = "Try using smaller exponents or breaking the problem into parts."
            )
        } catch (e: ArithmeticException) {
            SolveOutcome.Failure(
                status = SolveStatus.INVALID_INPUT,
                title = "Mathematical Error",
                reason = e.message ?: "Undefined mathematical operation encountered."
            )
        } catch (e: Exception) {
            SolveOutcome.Failure(
                status = SolveStatus.INTERNAL_ERROR,
                title = "Engine Error",
                reason = e.message ?: "An unexpected error occurred while solving offline."
            )
        }
    }

    private fun normalizeOutcome(outcome: SolveOutcome): SolveOutcome = when (outcome) {
        is SolveOutcome.Solved -> outcome.copy(steps = stepGenerator.normalizeSteps(outcome.steps))
        else -> outcome
    }

    companion object {
        private val TRAILING_EQUALS_REGEX = Regex("""^([^=]+?)\s*=\s*\??$""")
    }
}
