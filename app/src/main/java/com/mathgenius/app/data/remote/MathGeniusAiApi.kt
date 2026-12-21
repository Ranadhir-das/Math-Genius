package com.mathgenius.app.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * Retrofit contract for Math Genius Django REST API (`/api/v1/`).
 * Android communicates exclusively with the Math Genius backend — never directly with LLM vendors.
 */
interface MathGeniusAiApi {

    @GET("api/v1/health/")
    suspend fun getHealth(): Response<HealthResponseDto>

    @POST("api/v1/ai/understand-question/")
    suspend fun understandQuestion(
        @Body request: UnderstandQuestionRequestDto
    ): Response<UnderstandQuestionResponseDto>

    @POST("api/v1/ai/word-problem/")
    suspend fun interpretWordProblem(
        @Body request: WordProblemRequestDto
    ): Response<WordProblemResponseDto>

    @POST("api/v1/ai/explain-solution/")
    suspend fun explainSolution(
        @Body request: ExplainSolutionRequestDto
    ): Response<ExplainSolutionResponseDto>

    @POST("api/v1/ai/interpret-ocr/")
    suspend fun interpretOcr(
        @Body request: InterpretOcrRequestDto
    ): Response<InterpretOcrResponseDto>
}
