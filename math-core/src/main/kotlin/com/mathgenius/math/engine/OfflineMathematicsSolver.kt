package com.mathgenius.math.engine

import com.mathgenius.math.contract.MathematicsSolver
import com.mathgenius.math.engine.evaluator.NumericEvaluator
import com.mathgenius.math.engine.evaluator.NumericValue
import com.mathgenius.math.engine.formatter.SolutionFormatter
import com.mathgenius.math.engine.number.MathLimitExceededException
import com.mathgenius.math.engine.number.RadicalSimplifier
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.MathParseException
import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.solver.EquationSolver
import com.mathgenius.math.engine.solver.FractionOperationSolver
import com.mathgenius.math.engine.solver.PercentageSolver
import com.mathgenius.math.engine.steps.OfflineStepGenerator
import com.mathgenius.math.engine.symbolic.SymbolicAlgebraProcessor
import com.mathgenius.math.engine.verification.OfflineAnswerVerifier
import com.mathgenius.math.model.MathCategory
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.SolveOutcome
import com.mathgenius.math.model.SolveStatus
import com.mathgenius.math.model.SolvingMode

/**
 * Primary Phase 2 offline mathematics engine implementing [MathematicsSolver].
 *
 * Orchestrates:
 * 1. [OfflineQuestionParser] (tokenization, AST parsing, topic classification)
 * 2. Dedicated exact topic solvers ([NumericEvaluator], [FractionOperationSolver],
 *    [PercentageSolver], [SymbolicAlgebraProcessor], [EquationSolver])
 * 3. [OfflineStepGenerator] (ordered operation-level steps)
 * 4. [OfflineAnswerVerifier] (independent recomputation, back-substitution, and equivalence verification)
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
    private val answerVerifier: OfflineAnswerVerifier = OfflineAnswerVerifier(questionParser)
) : MathematicsSolver {

    /**
     * Honestly reflects only the Phase 2 implemented categories.
     * Geometry, Trigonometry, Calculus, Statistics, and Probability are not claimed yet.
     */
    override val supportedCategories: Set<MathCategory> = setOf(
        MathCategory.ARITHMETIC,
        MathCategory.FRACTIONS,
        MathCategory.ALGEBRA
    )

    override suspend fun solve(request: MathProblemRequest): SolveOutcome {
        return try {
            val detailed = questionParser.parseDetailed(request)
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
}
