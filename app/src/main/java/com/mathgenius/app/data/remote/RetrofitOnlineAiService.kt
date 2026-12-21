package com.mathgenius.app.data.remote

import com.mathgenius.app.BuildConfig
import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.AiGivenValue
import com.mathgenius.app.domain.contract.EducationalExplanationResult
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.OcrInterpretationResult
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.contract.QuestionUnderstandingResult
import com.mathgenius.app.domain.contract.UnderstandQuestionRequest
import com.mathgenius.app.domain.contract.WordProblemInterpretationResult
import com.mathgenius.app.domain.contract.WordProblemRequest
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Retrofit + OkHttp implementation of [OnlineAIService].
 *
 * Security & Resilience invariants:
 * - Zero LLM API keys exist on Android.
 * - Executes off the main thread on [ioDispatcher] with strict connect/read/write timeouts.
 * - Enforces HTTPS in release builds (debug builds allow localhost / 10.0.2.2 for local Django).
 * - Propagates coroutine cancellation cleanly without turning user cancellations into crashes.
 * - Validates and maps every server/network error into structured [OnlineAiResult] states.
 */
class RetrofitOnlineAiService(
    private val baseUrlProvider: suspend () -> String,
    private val enforceHttps: Boolean = !BuildConfig.DEBUG,
    private val connectTimeoutSeconds: Long = 10L,
    private val readTimeoutSeconds: Long = 22L,
    private val writeTimeoutSeconds: Long = 15L,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val customOkHttpClient: OkHttpClient? = null
) : OnlineAIService {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = false
    }

    private val okHttpClient: OkHttpClient by lazy {
        customOkHttpClient ?: OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    @Volatile
    private var cachedApiPair: Pair<String, MathGeniusAiApi>? = null

    override suspend fun isAvailable(): Boolean {
        return when (val health = checkHealth()) {
            is OnlineAiResult.Success -> health.data.status.equals("ok", ignoreCase = true)
            else -> false
        }
    }

    override suspend fun checkHealth(): OnlineAiResult<AiBackendHealth> =
        executeCall(
            call = { api -> api.getHealth() },
            mapper = { dto ->
                if (dto.status.isBlank() || dto.apiVersion.isBlank()) {
                    throw SerializationException("Invalid health response payload.")
                }
                AiBackendHealth(
                    status = dto.status,
                    service = dto.service,
                    version = dto.version,
                    apiVersion = dto.apiVersion,
                    aiProvider = dto.aiProvider,
                    aiModel = dto.aiModel,
                    aiConfigured = dto.aiConfigured
                )
            }
        )

    override suspend fun understandQuestion(
        request: UnderstandQuestionRequest
    ): OnlineAiResult<QuestionUnderstandingResult> {
        val trimmed = request.question.trim()
        if (trimmed.length < 2) {
            return OnlineAiResult.InvalidResponse("Please enter a math question first.")
        }
        return executeCall(
            call = { api ->
                api.understandQuestion(
                    UnderstandQuestionRequestDto(
                        question = trimmed,
                        languageCode = request.languageCode,
                        categoryHint = request.categoryHint?.storageKey
                    )
                )
            },
            mapper = { dto ->
                QuestionUnderstandingResult(
                    requestId = dto.requestId,
                    recognizedQuestion = dto.recognizedQuestion.ifBlank { trimmed },
                    mathematicalIntent = dto.mathematicalIntent,
                    structuredExpression = dto.structuredExpression?.trim()?.takeIf { it.isNotEmpty() },
                    variables = dto.variables,
                    givenValues = dto.givenValues.map { AiGivenValue(it.name, it.value) },
                    requiredOutput = dto.requiredOutput,
                    ambiguities = dto.ambiguities,
                    proposedSolutionStrategy = dto.proposedSolutionStrategy,
                    explanation = dto.explanation,
                    confidence = dto.confidence?.coerceIn(0f, 1f),
                    requiresHumanConfirmation = dto.requiresHumanConfirmation,
                    localVerificationPossible = dto.localVerificationPossible,
                    unsupportedReason = dto.unsupportedReason,
                    providerTag = dto.providerTag,
                    latencyMs = dto.latencyMs,
                    estimatedCostUsd = dto.estimatedCostUsd
                )
            }
        )
    }

    override suspend fun interpretWordProblem(
        request: WordProblemRequest
    ): OnlineAiResult<WordProblemInterpretationResult> {
        val trimmed = request.problemText.trim()
        if (trimmed.length < 5) {
            return OnlineAiResult.InvalidResponse("Please enter a complete word problem first.")
        }
        return executeCall(
            call = { api ->
                api.interpretWordProblem(
                    WordProblemRequestDto(
                        problemText = trimmed,
                        languageCode = request.languageCode
                    )
                )
            },
            mapper = { dto ->
                val expr = (dto.formulatedExpression ?: dto.structuredExpression)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                WordProblemInterpretationResult(
                    requestId = dto.requestId,
                    recognizedQuestion = dto.recognizedQuestion.ifBlank { trimmed },
                    mathematicalIntent = dto.mathematicalIntent,
                    givenValues = dto.givenValues.map { AiGivenValue(it.name, it.value) },
                    unknownVariables = dto.unknownVariables,
                    formulatedExpression = expr,
                    stepPlan = dto.stepPlan,
                    explanation = dto.explanation,
                    ambiguities = dto.ambiguities,
                    confidence = dto.confidence?.coerceIn(0f, 1f),
                    requiresHumanConfirmation = dto.requiresHumanConfirmation,
                    localVerificationPossible = dto.localVerificationPossible,
                    unsupportedReason = dto.unsupportedReason,
                    providerTag = dto.providerTag,
                    latencyMs = dto.latencyMs,
                    estimatedCostUsd = dto.estimatedCostUsd
                )
            }
        )
    }

    override suspend fun explainSolution(
        request: ExplainSolutionRequest
    ): OnlineAiResult<EducationalExplanationResult> {
        return executeCall(
            call = { api ->
                api.explainSolution(
                    ExplainSolutionRequestDto(
                        question = request.question.trim(),
                        normalizedExpression = request.normalizedExpression.trim(),
                        finalAnswer = request.finalAnswer.trim(),
                        verificationStatus = request.verificationStatus.name,
                        steps = request.steps.take(25).map { step ->
                            SolutionStepInputDto(
                                stepNumber = step.stepNumber,
                                title = step.title,
                                expression = step.expression,
                                explanation = step.explanation
                            )
                        },
                        requestType = request.requestType.apiCode,
                        targetStepNumber = request.targetStepNumber,
                        studentAttempt = request.studentAttempt?.trim()?.takeIf { it.isNotEmpty() },
                        languageCode = request.languageCode
                    )
                )
            },
            mapper = { dto ->
                val resolvedType = AiExplanationType.entries.firstOrNull {
                    it.apiCode.equals(dto.requestType, ignoreCase = true)
                } ?: request.requestType
                EducationalExplanationResult(
                    requestId = dto.requestId,
                    requestType = resolvedType,
                    title = dto.title.ifBlank { resolvedType.label },
                    explanation = dto.explanation,
                    keyTakeaway = dto.keyTakeaway,
                    followUpHint = dto.followUpHint?.takeIf { it.isNotBlank() },
                    workedExample = dto.workedExample?.takeIf { it.isNotBlank() },
                    verificationDisclaimer = dto.verificationDisclaimer.ifBlank {
                        "AI educational explanation — deterministic verification remains owned by the offline engine."
                    },
                    deterministicAuthorityPreserved = dto.deterministicAuthorityPreserved,
                    providerTag = dto.providerTag,
                    latencyMs = dto.latencyMs,
                    estimatedCostUsd = dto.estimatedCostUsd
                )
            }
        )
    }

    override suspend fun interpretOcr(
        request: InterpretOcrRequest
    ): OnlineAiResult<OcrInterpretationResult> {
        val text = request.recognizedText.trim()
        if (text.isEmpty()) {
            return OnlineAiResult.InvalidResponse("No OCR text is available to interpret.")
        }
        return executeCall(
            call = { api ->
                api.interpretOcr(
                    InterpretOcrRequestDto(
                        recognizedText = text,
                        candidateLines = request.candidateLines.take(12),
                        ocrWarnings = request.ocrWarnings.take(12),
                        languageCode = request.languageCode
                    )
                )
            },
            mapper = { dto ->
                OcrInterpretationResult(
                    requestId = dto.requestId,
                    originalOcrText = dto.originalOcrText.ifBlank { text },
                    interpretedQuestion = dto.interpretedQuestion.ifBlank { text },
                    mathematicalIntent = dto.mathematicalIntent,
                    proposedExpression = dto.proposedExpression?.trim()?.takeIf { it.isNotEmpty() },
                    alternatives = dto.alternatives,
                    detectedAmbiguities = dto.detectedAmbiguities,
                    explanation = dto.explanation,
                    confidence = dto.confidence?.coerceIn(0f, 1f),
                    // Never allow silent overwrite of student's OCR text
                    requiresHumanConfirmation = true,
                    localVerificationPossible = dto.localVerificationPossible,
                    unsupportedReason = dto.unsupportedReason,
                    providerTag = dto.providerTag,
                    latencyMs = dto.latencyMs,
                    estimatedCostUsd = dto.estimatedCostUsd
                )
            }
        )
    }

    private suspend fun <DTO, R> executeCall(
        call: suspend (MathGeniusAiApi) -> Response<DTO>,
        mapper: (DTO) -> R
    ): OnlineAiResult<R> = withContext(ioDispatcher) {
        val rawUrl = baseUrlProvider().trim()
        if (rawUrl.isEmpty()) {
            return@withContext OnlineAiResult.NotConfigured(
                "Online AI backend URL is not configured yet. Configure it in Settings or continue solving offline."
            )
        }
        val normalizedUrl = if (rawUrl.endsWith("/")) rawUrl else "$rawUrl/"
        val parsedUrl = normalizedUrl.toHttpUrlOrNull()
            ?: return@withContext OnlineAiResult.NotConfigured(
                "Invalid AI backend URL. Use a valid https:// address in Settings."
            )

        if (enforceHttps && !parsedUrl.isHttps) {
            return@withContext OnlineAiResult.NotConfigured(
                "Release builds require an HTTPS backend URL for privacy and security."
            )
        }

        val api = getOrCreateApi(normalizedUrl)
        try {
            val response = call(api)
            if (response.isSuccessful) {
                val body = response.body()
                    ?: return@withContext OnlineAiResult.InvalidResponse(
                        "Backend returned an empty response."
                    )
                OnlineAiResult.Success(mapper(body))
            } else {
                mapHttpError(response)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            OnlineAiResult.Timeout(
                "The AI backend timed out. Check your connection or solve supported math offline."
            )
        } catch (_: SerializationException) {
            OnlineAiResult.InvalidResponse(
                "The AI backend returned an unexpected response format."
            )
        } catch (_: IOException) {
            OnlineAiResult.NetworkError(
                "Unable to reach the Math Genius AI backend. You can still solve supported math offline."
            )
        } catch (_: Exception) {
            OnlineAiResult.InvalidResponse(
                "Failed to process the AI backend response."
            )
        }
    }

    private fun <T> mapHttpError(response: Response<T>): OnlineAiResult<Nothing> {
        val code = response.code()
        val errorText = try {
            response.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsed = if (!errorText.isNullOrBlank()) {
            try {
                json.decodeFromString<ApiErrorDto>(errorText)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val errorCode = parsed?.errorCode ?: "HTTP_$code"
        val message = parsed?.message?.takeIf { it.isNotBlank() } ?: when (code) {
            400 -> "The AI backend could not validate this question."
            413 -> "Question text is too large for the AI endpoint."
            429 -> "Too many AI requests right now. Please wait a moment."
            503 -> "AI provider is not configured on the backend server."
            504 -> "The AI provider timed out while responding."
            else -> "AI backend returned an error (HTTP $code)."
        }

        return when (code) {
            429 -> OnlineAiResult.RateLimited(message = message, retryAfterSeconds = parsed?.retryAfterSeconds)
            503 -> OnlineAiResult.NotConfigured(message = message)
            504 -> OnlineAiResult.Timeout(message = message)
            else -> OnlineAiResult.ServerError(errorCode = errorCode, message = message, httpCode = code)
        }
    }

    private fun getOrCreateApi(normalizedUrl: String): MathGeniusAiApi {
        val existing = cachedApiPair
        if (existing != null && existing.first == normalizedUrl) {
            return existing.second
        }
        val retrofit = Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        val created = retrofit.create(MathGeniusAiApi::class.java)
        cachedApiPair = normalizedUrl to created
        return created
    }
}
