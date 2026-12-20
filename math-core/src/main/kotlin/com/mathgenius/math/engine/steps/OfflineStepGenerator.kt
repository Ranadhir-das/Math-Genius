package com.mathgenius.math.engine.steps

import com.mathgenius.math.contract.StepGenerator
import com.mathgenius.math.engine.evaluator.NumericEvaluator
import com.mathgenius.math.engine.parser.MathAstUtils
import com.mathgenius.math.engine.parser.OfflineQuestionParser
import com.mathgenius.math.engine.parser.ParsedCommand
import com.mathgenius.math.engine.solver.EquationSolver
import com.mathgenius.math.engine.solver.FractionOperationSolver
import com.mathgenius.math.engine.solver.PercentageSolver
import com.mathgenius.math.engine.symbolic.SymbolicAlgebraProcessor
import com.mathgenius.math.model.MathProblemRequest
import com.mathgenius.math.model.MathStep
import com.mathgenius.math.model.ParsedQuestion

/**
 * Pedagogical [StepGenerator] implementation backed by real mathematical operations.
 *
 * Ensures every returned [MathStep] is sequentially numbered and derived from actual
 * algebraic, numeric, fraction, percentage, or equation transformations.
 */
class OfflineStepGenerator(
    private val parser: OfflineQuestionParser = OfflineQuestionParser(),
    private val numericEvaluator: NumericEvaluator = NumericEvaluator(),
    private val percentageSolver: PercentageSolver = PercentageSolver(),
    private val fractionSolver: FractionOperationSolver = FractionOperationSolver(numericEvaluator),
    private val algebraProcessor: SymbolicAlgebraProcessor = SymbolicAlgebraProcessor(numericEvaluator),
    private val equationSolver: EquationSolver = EquationSolver(algebraProcessor)
) : StepGenerator {

    override suspend fun generateSteps(
        parsedQuestion: ParsedQuestion,
        finalAnswer: String
    ): List<MathStep> {
        val detailed = parser.parseDetailed(
            MathProblemRequest(
                rawInput = parsedQuestion.originalInput,
                normalizedExpression = parsedQuestion.normalizedExpression
            )
        )
        val rawSteps = when (val cmd = detailed.command) {
            is ParsedCommand.NumericExpression -> numericEvaluator.evaluate(
                expr = cmd.expr,
                originalDisplay = MathAstUtils.formatExpr(cmd.expr),
                preferDecimal = cmd.hasDecimalLiteral
            ).steps
            is ParsedCommand.Percentage -> percentageSolver.solve(cmd).steps
            is ParsedCommand.FractionOperation -> fractionSolver.solve(cmd).steps
            is ParsedCommand.Algebra -> algebraProcessor.process(cmd).steps
            is ParsedCommand.Equation -> equationSolver.solve(cmd).steps
        }
        return normalizeSteps(rawSteps)
    }

    fun normalizeSteps(steps: List<MathStep>): List<MathStep> {
        return steps.mapIndexed { index, step ->
            step.copy(stepNumber = index + 1)
        }
    }
}
