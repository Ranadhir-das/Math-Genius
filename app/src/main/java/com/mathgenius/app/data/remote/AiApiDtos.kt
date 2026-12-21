package com.mathgenius.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GivenValueDto(
    val name: String,
    val value: String
)

@Serializable
data class SolutionStepInputDto(
    @SerialName("step_number") val stepNumber: Int,
    val title: String = "",
    val expression: String = "",
    val explanation: String = ""
)

@Serializable
data class ApiErrorDto(
    @SerialName("request_id") val requestId: String? = null,
    @SerialName("error_code") val errorCode: String? = null,
    val message: String? = null,
    @SerialName("retry_after_seconds") val retryAfterSeconds: Int? = null
)

@Serializable
data class HealthResponseDto(
    val status: String,
    val service: String,
    val version: String,
    @SerialName("api_version") val apiVersion: String,
    @SerialName("ai_provider") val aiProvider: String,
    @SerialName("ai_model") val aiModel: String = "",
    @SerialName("ai_configured") val aiConfigured: Boolean,
    val timestamp: String = ""
)

@Serializable
data class UnderstandQuestionRequestDto(
    val question: String,
    @SerialName("language_code") val languageCode: String = "en",
    @SerialName("category_hint") val categoryHint: String? = null
)

@Serializable
data class UnderstandQuestionResponseDto(
    @SerialName("request_id") val requestId: String,
    @SerialName("recognized_question") val recognizedQuestion: String,
    @SerialName("mathematical_intent") val mathematicalIntent: String,
    @SerialName("structured_expression") val structuredExpression: String? = null,
    val variables: List<String> = emptyList(),
    @SerialName("given_values") val givenValues: List<GivenValueDto> = emptyList(),
    @SerialName("required_output") val requiredOutput: String = "",
    val ambiguities: List<String> = emptyList(),
    @SerialName("proposed_solution_strategy") val proposedSolutionStrategy: String = "",
    val explanation: String = "",
    val confidence: Float? = null,
    @SerialName("requires_human_confirmation") val requiresHumanConfirmation: Boolean = true,
    @SerialName("local_verification_possible") val localVerificationPossible: Boolean = false,
    @SerialName("unsupported_reason") val unsupportedReason: String? = null,
    @SerialName("provider_tag") val providerTag: String = "",
    @SerialName("latency_ms") val latencyMs: Int = 0,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: String = "0.000000"
)

@Serializable
data class WordProblemRequestDto(
    @SerialName("problem_text") val problemText: String,
    @SerialName("language_code") val languageCode: String = "en"
)

@Serializable
data class WordProblemResponseDto(
    @SerialName("request_id") val requestId: String,
    @SerialName("recognized_question") val recognizedQuestion: String,
    @SerialName("mathematical_intent") val mathematicalIntent: String,
    @SerialName("given_values") val givenValues: List<GivenValueDto> = emptyList(),
    @SerialName("unknown_variables") val unknownVariables: List<String> = emptyList(),
    @SerialName("formulated_expression") val formulatedExpression: String? = null,
    @SerialName("structured_expression") val structuredExpression: String? = null,
    @SerialName("step_plan") val stepPlan: List<String> = emptyList(),
    val explanation: String = "",
    val ambiguities: List<String> = emptyList(),
    val confidence: Float? = null,
    @SerialName("requires_human_confirmation") val requiresHumanConfirmation: Boolean = true,
    @SerialName("local_verification_possible") val localVerificationPossible: Boolean = false,
    @SerialName("unsupported_reason") val unsupportedReason: String? = null,
    @SerialName("provider_tag") val providerTag: String = "",
    @SerialName("latency_ms") val latencyMs: Int = 0,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: String = "0.000000"
)

@Serializable
data class ExplainSolutionRequestDto(
    val question: String,
    @SerialName("normalized_expression") val normalizedExpression: String = "",
    @SerialName("final_answer") val finalAnswer: String = "",
    @SerialName("verification_status") val verificationStatus: String = "UNABLE_TO_VERIFY",
    val steps: List<SolutionStepInputDto> = emptyList(),
    @SerialName("request_type") val requestType: String,
    @SerialName("target_step_number") val targetStepNumber: Int? = null,
    @SerialName("student_attempt") val studentAttempt: String? = null,
    @SerialName("language_code") val languageCode: String = "en"
)

@Serializable
data class ExplainSolutionResponseDto(
    @SerialName("request_id") val requestId: String,
    @SerialName("request_type") val requestType: String,
    val title: String,
    val explanation: String,
    @SerialName("key_takeaway") val keyTakeaway: String = "",
    @SerialName("follow_up_hint") val followUpHint: String? = null,
    @SerialName("worked_example") val workedExample: String? = null,
    @SerialName("verification_disclaimer") val verificationDisclaimer: String = "",
    @SerialName("deterministic_authority_preserved") val deterministicAuthorityPreserved: Boolean = true,
    @SerialName("provider_tag") val providerTag: String = "",
    @SerialName("latency_ms") val latencyMs: Int = 0,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: String = "0.000000"
)

@Serializable
data class InterpretOcrRequestDto(
    @SerialName("recognized_text") val recognizedText: String,
    @SerialName("candidate_lines") val candidateLines: List<String> = emptyList(),
    @SerialName("ocr_warnings") val ocrWarnings: List<String> = emptyList(),
    @SerialName("language_code") val languageCode: String = "en"
)

@Serializable
data class InterpretOcrResponseDto(
    @SerialName("request_id") val requestId: String,
    @SerialName("original_ocr_text") val originalOcrText: String,
    @SerialName("interpreted_question") val interpretedQuestion: String,
    @SerialName("mathematical_intent") val mathematicalIntent: String,
    @SerialName("proposed_expression") val proposedExpression: String? = null,
    val alternatives: List<String> = emptyList(),
    @SerialName("detected_ambiguities") val detectedAmbiguities: List<String> = emptyList(),
    val explanation: String = "",
    val confidence: Float? = null,
    @SerialName("requires_human_confirmation") val requiresHumanConfirmation: Boolean = true,
    @SerialName("local_verification_possible") val localVerificationPossible: Boolean = false,
    @SerialName("unsupported_reason") val unsupportedReason: String? = null,
    @SerialName("provider_tag") val providerTag: String = "",
    @SerialName("latency_ms") val latencyMs: Int = 0,
    @SerialName("estimated_cost_usd") val estimatedCostUsd: String = "0.000000"
)
