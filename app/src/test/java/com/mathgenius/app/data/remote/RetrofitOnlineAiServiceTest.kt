package com.mathgenius.app.data.remote

import com.mathgenius.app.domain.contract.AiExplanationType
import com.mathgenius.app.domain.contract.ExplainSolutionRequest
import com.mathgenius.app.domain.contract.InterpretOcrRequest
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.contract.UnderstandQuestionRequest
import com.mathgenius.app.domain.contract.WordProblemRequest
import com.mathgenius.math.model.VerificationStatus
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RetrofitOnlineAiServiceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun createService(
        baseUrl: String = server.url("/").toString(),
        enforceHttps: Boolean = false,
        readTimeoutSeconds: Long = 2L
    ): RetrofitOnlineAiService = RetrofitOnlineAiService(
        baseUrlProvider = { baseUrl },
        enforceHttps = enforceHttps,
        connectTimeoutSeconds = 2L,
        readTimeoutSeconds = readTimeoutSeconds,
        writeTimeoutSeconds = 2L
    )

    @Test
    fun healthAndAllFourAiEndpointsSerializeAndDeserializeCleanly() = runBlocking {
        val service = createService()

        // 1. Health
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "status":"ok",
                  "service":"math-genius-ai-backend",
                  "version":"0.4.0-phase4",
                  "api_version":"v1",
                  "ai_provider":"gemini",
                  "ai_model":"gemini-4-hydrogen",
                  "ai_configured":true,
                  "timestamp":"2026-12-20T00:00:00Z"
                }
                """.trimIndent()
            )
        )
        val healthRes = service.checkHealth() as OnlineAiResult.Success
        assertEquals("ok", healthRes.data.status)
        assertEquals("gemini", healthRes.data.aiProvider)
        assertTrue(healthRes.data.aiConfigured)
        assertEquals("/api/v1/health/", server.takeRequest().path)

        // 2. Understand question
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "request_id":"req_1",
                  "recognized_question":"What is 20 percent of 500?",
                  "mathematical_intent":"percentage_calculation",
                  "structured_expression":"20% of 500",
                  "variables":[],
                  "given_values":[{"name":"rate","value":"20%"},{"name":"base","value":"500"}],
                  "required_output":"Numeric result",
                  "ambiguities":[],
                  "proposed_solution_strategy":"Multiply 0.20 by 500.",
                  "explanation":"20 percent means 20 out of 100.",
                  "confidence":0.96,
                  "requires_human_confirmation":false,
                  "local_verification_possible":true,
                  "unsupported_reason":null,
                  "provider_tag":"gemini:gemini-4-hydrogen",
                  "latency_ms":240,
                  "estimated_cost_usd":"0.001100"
                }
                """.trimIndent()
            )
        )
        val uRes = service.understandQuestion(UnderstandQuestionRequest("What is 20 percent of 500?")) as OnlineAiResult.Success
        assertEquals("20% of 500", uRes.data.structuredExpression)
        assertTrue(uRes.data.localVerificationPossible)
        assertEquals("/api/v1/ai/understand-question/", server.takeRequest().path)

        // 3. Word problem
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "request_id":"req_2",
                  "recognized_question":"Shopkeeper price increase",
                  "mathematical_intent":"percentage_increase",
                  "given_values":[{"name":"original","value":"200"}],
                  "unknown_variables":["new_price"],
                  "formulated_expression":"15% increase of 200",
                  "structured_expression":"15% increase of 200",
                  "step_plan":["Find 15% of 200","Add to 200"],
                  "explanation":"Increase 200 by 15%.",
                  "ambiguities":[],
                  "confidence":0.93,
                  "requires_human_confirmation":false,
                  "local_verification_possible":true,
                  "unsupported_reason":null,
                  "provider_tag":"gemini:gemini-4-hydrogen",
                  "latency_ms":310,
                  "estimated_cost_usd":"0.001450"
                }
                """.trimIndent()
            )
        )
        val wpRes = service.interpretWordProblem(
            WordProblemRequest("A shopkeeper increases the price by 15% from 200.")
        ) as OnlineAiResult.Success
        assertEquals("15% increase of 200", wpRes.data.formulatedExpression)
        assertEquals("/api/v1/ai/word-problem/", server.takeRequest().path)

        // 4. Explain solution
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "request_id":"req_3",
                  "request_type":"EXPLAIN_STEP",
                  "title":"Why subtract 7?",
                  "explanation":"Subtracting 7 isolates 3x while keeping both sides equal.",
                  "key_takeaway":"Keep equations balanced.",
                  "follow_up_hint":"Now divide by 3.",
                  "worked_example":null,
                  "verification_disclaimer":"Educational explanation generated by AI.",
                  "deterministic_authority_preserved":true,
                  "provider_tag":"gemini:gemini-4-hydrogen",
                  "latency_ms":190,
                  "estimated_cost_usd":"0.000900"
                }
                """.trimIndent()
            )
        )
        val exRes = service.explainSolution(
            ExplainSolutionRequest(
                question = "3x + 7 = 22",
                normalizedExpression = "3*x+7=22",
                finalAnswer = "x = 5",
                verificationStatus = VerificationStatus.VERIFIED,
                steps = emptyList(),
                requestType = AiExplanationType.EXPLAIN_STEP,
                targetStepNumber = 2
            )
        ) as OnlineAiResult.Success
        assertTrue(exRes.data.deterministicAuthorityPreserved)
        assertEquals("Why subtract 7?", exRes.data.title)
        assertEquals("/api/v1/ai/explain-solution/", server.takeRequest().path)

        // 5. Interpret OCR (verify text-only payload, always requiresHumanConfirmation=true)
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "request_id":"req_4",
                  "original_ocr_text":"x2 - 5x + 6 = 0",
                  "interpreted_question":"x^2 - 5x + 6 = 0",
                  "mathematical_intent":"quadratic_equation",
                  "proposed_expression":"x^2 - 5x + 6 = 0",
                  "alternatives":["2x - 5x + 6 = 0"],
                  "detected_ambiguities":["x2 likely represents x squared"],
                  "explanation":"Confirm exponent before solving.",
                  "confidence":0.85,
                  "requires_human_confirmation":false,
                  "local_verification_possible":true,
                  "unsupported_reason":null,
                  "provider_tag":"gemini:gemini-4-hydrogen",
                  "latency_ms":210,
                  "estimated_cost_usd":"0.001000"
                }
                """.trimIndent()
            )
        )
        val ocrRes = service.interpretOcr(
            InterpretOcrRequest(recognizedText = "x2 - 5x + 6 = 0", ocrWarnings = listOf("LOW_CONFIDENCE"))
        ) as OnlineAiResult.Success
        assertEquals("x^2 - 5x + 6 = 0", ocrRes.data.proposedExpression)
        // Even if server ever sent false, client enforces human confirmation for OCR!
        assertTrue(ocrRes.data.requiresHumanConfirmation)
        val recordedOcr = server.takeRequest()
        assertEquals("/api/v1/ai/interpret-ocr/", recordedOcr.path)
        assertFalse(recordedOcr.body.readUtf8().contains("imageBytes", ignoreCase = true))
    }

    @Test
    fun mapsHttpErrorsMalformedJsonTimeoutHttpsGuardAndCancellationCleanly() = runBlocking {
        // 1. Release HTTPS guard rejects cleartext http://
        val httpsOnly = createService(baseUrl = "http://insecure.example.com/", enforceHttps = true)
        assertTrue(httpsOnly.checkHealth() is OnlineAiResult.NotConfigured)

        // 2. Empty URL returns NotConfigured
        val emptyUrl = createService(baseUrl = "")
        assertTrue(emptyUrl.checkHealth() is OnlineAiResult.NotConfigured)

        val service = createService(readTimeoutSeconds = 1L)

        // 3. HTTP 429 RateLimited
        server.enqueue(
            MockResponse().setResponseCode(429).setBody(
                """{"request_id":"r1","error_code":"RATE_LIMITED","message":"Slow down","retry_after_seconds":30}"""
            )
        )
        val rateLimited = service.understandQuestion(UnderstandQuestionRequest("What is 2+2?"))
        assertTrue(rateLimited is OnlineAiResult.RateLimited)
        assertEquals(30, (rateLimited as OnlineAiResult.RateLimited).retryAfterSeconds)

        // 4. HTTP 503 NotConfigured
        server.enqueue(
            MockResponse().setResponseCode(503).setBody(
                """{"request_id":"r2","error_code":"AI_PROVIDER_NOT_CONFIGURED","message":"Missing key"}"""
            )
        )
        assertTrue(service.understandQuestion(UnderstandQuestionRequest("What is 2+2?")) is OnlineAiResult.NotConfigured)

        // 5. Malformed JSON response -> InvalidResponse
        server.enqueue(MockResponse().setResponseCode(200).setBody("NOT_VALID_JSON{{{"))
        assertTrue(service.checkHealth() is OnlineAiResult.InvalidResponse)

        // 6. Socket read timeout -> Timeout
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("{}").setBodyDelay(3, TimeUnit.SECONDS)
        )
        assertTrue(service.checkHealth() is OnlineAiResult.Timeout)

        // 7. Coroutine cancellation propagates CancellationException cleanly
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("{}").setBodyDelay(5, TimeUnit.SECONDS)
        )
        val longService = createService(readTimeoutSeconds = 10L)
        val deferred = async { longService.checkHealth() }
        delay(100)
        deferred.cancel()
        var cancelled = false
        try {
            deferred.await()
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }
}
