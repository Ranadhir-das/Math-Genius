"""Versioned Django REST Framework views for Math Genius Phase 4."""

from datetime import datetime, timezone
import logging

from django.conf import settings
from rest_framework import status
from rest_framework.response import Response
from rest_framework.views import APIView

from ai_service.base import AIProviderError
from ai_service.registry import get_ai_provider
from ai_service.usage_tracker import record_usage_metric
from api.serializers import (
    ExplainSolutionRequestSerializer,
    ExplainSolutionResponseSerializer,
    HealthResponseSerializer,
    InterpretOcrRequestSerializer,
    InterpretOcrResponseSerializer,
    UnderstandQuestionRequestSerializer,
    UnderstandQuestionResponseSerializer,
    WordProblemRequestSerializer,
    WordProblemResponseSerializer,
)
from core.logging_filters import redact_secrets
from question_parser.services import (
    OcrInterpretationService,
    QuestionUnderstandingService,
    WordProblemService,
)
from solution_explainer.services import SolutionExplainerService

logger = logging.getLogger(__name__)


class HealthView(APIView):
    """Unthrottled readiness and configuration check (never exposes secrets)."""

    throttle_classes = []

    def get(self, request):
        try:
            provider = get_ai_provider()
            provider_name = provider.provider_name
            model_name = provider.model_name
            configured = provider.is_configured()
        except AIProviderError:
            provider_name = getattr(settings, "AI_PROVIDER", "unknown")
            model_name = ""
            configured = False

        payload = {
            "status": "ok",
            "service": "math-genius-ai-backend",
            "version": getattr(settings, "AI_SERVICE_VERSION", "0.4.0-phase4"),
            "api_version": "v1",
            "ai_provider": provider_name,
            "ai_model": model_name,
            "ai_configured": configured,
            "timestamp": datetime.now(timezone.utc).isoformat(),
        }
        serializer = HealthResponseSerializer(payload)
        return Response(serializer.data, status=status.HTTP_200_OK)


class _BaseAIView(APIView):
    """Shared safe execution wrapper with privacy-preserving anonymous telemetry."""

    endpoint_name: str = ""

    def _handle_provider_error(self, request, exc: AIProviderError) -> Response:
        request_id = getattr(request, "request_id", "req_unknown")
        safe_msg = redact_secrets(str(exc))
        logger.warning(
            "AI request failed request_id=%s endpoint=%s code=%s",
            request_id,
            self.endpoint_name,
            exc.error_code,
        )
        record_usage_metric(
            request_id=request_id,
            endpoint=self.endpoint_name,
            provider=getattr(settings, "AI_PROVIDER", "unknown"),
            model_name="",
            status_code=exc.http_status,
            error_code=exc.error_code,
        )
        return Response(
            {
                "request_id": request_id,
                "error_code": exc.error_code,
                "message": safe_msg,
            },
            status=exc.http_status,
        )


class UnderstandQuestionView(_BaseAIView):
    endpoint_name = "understand-question"

    def post(self, request):
        req_ser = UnderstandQuestionRequestSerializer(data=request.data)
        req_ser.is_valid(raise_exception=True)
        request_id = getattr(request, "request_id", "req_unknown")

        try:
            payload, telemetry = QuestionUnderstandingService().understand(
                request_id=request_id,
                question=req_ser.validated_data["question"],
                language_code=req_ser.validated_data["language_code"],
                category_hint=req_ser.validated_data.get("category_hint"),
            )
        except AIProviderError as exc:
            return self._handle_provider_error(request, exc)

        resp_ser = UnderstandQuestionResponseSerializer(data=payload)
        resp_ser.is_valid(raise_exception=True)
        record_usage_metric(
            request_id=request_id,
            endpoint=self.endpoint_name,
            status_code=status.HTTP_200_OK,
            **telemetry,
        )
        return Response(resp_ser.validated_data, status=status.HTTP_200_OK)


class WordProblemView(_BaseAIView):
    endpoint_name = "word-problem"

    def post(self, request):
        req_ser = WordProblemRequestSerializer(data=request.data)
        req_ser.is_valid(raise_exception=True)
        request_id = getattr(request, "request_id", "req_unknown")

        try:
            payload, telemetry = WordProblemService().interpret(
                request_id=request_id,
                problem_text=req_ser.validated_data["problem_text"],
                language_code=req_ser.validated_data["language_code"],
            )
        except AIProviderError as exc:
            return self._handle_provider_error(request, exc)

        resp_ser = WordProblemResponseSerializer(data=payload)
        resp_ser.is_valid(raise_exception=True)
        record_usage_metric(
            request_id=request_id,
            endpoint=self.endpoint_name,
            status_code=status.HTTP_200_OK,
            **telemetry,
        )
        return Response(resp_ser.validated_data, status=status.HTTP_200_OK)


class ExplainSolutionView(_BaseAIView):
    endpoint_name = "explain-solution"

    def post(self, request):
        req_ser = ExplainSolutionRequestSerializer(data=request.data)
        req_ser.is_valid(raise_exception=True)
        request_id = getattr(request, "request_id", "req_unknown")
        vd = req_ser.validated_data

        try:
            payload, telemetry = SolutionExplainerService().explain(
                request_id=request_id,
                question=vd["question"],
                normalized_expression=vd["normalized_expression"],
                final_answer=vd["final_answer"],
                verification_status=vd["verification_status"],
                steps=vd["steps"],
                request_type=vd["request_type"],
                target_step_number=vd.get("target_step_number"),
                student_attempt=vd.get("student_attempt"),
                language_code=vd["language_code"],
            )
        except AIProviderError as exc:
            return self._handle_provider_error(request, exc)

        resp_ser = ExplainSolutionResponseSerializer(data=payload)
        resp_ser.is_valid(raise_exception=True)
        record_usage_metric(
            request_id=request_id,
            endpoint=self.endpoint_name,
            status_code=status.HTTP_200_OK,
            **telemetry,
        )
        return Response(resp_ser.validated_data, status=status.HTTP_200_OK)


class InterpretOcrView(_BaseAIView):
    endpoint_name = "interpret-ocr"

    def post(self, request):
        req_ser = InterpretOcrRequestSerializer(data=request.data)
        req_ser.is_valid(raise_exception=True)
        request_id = getattr(request, "request_id", "req_unknown")
        vd = req_ser.validated_data

        try:
            payload, telemetry = OcrInterpretationService().interpret_ocr(
                request_id=request_id,
                recognized_text=vd["recognized_text"],
                candidate_lines=vd["candidate_lines"],
                ocr_warnings=vd["ocr_warnings"],
                language_code=vd["language_code"],
            )
        except AIProviderError as exc:
            return self._handle_provider_error(request, exc)

        resp_ser = InterpretOcrResponseSerializer(data=payload)
        resp_ser.is_valid(raise_exception=True)
        record_usage_metric(
            request_id=request_id,
            endpoint=self.endpoint_name,
            status_code=status.HTTP_200_OK,
            **telemetry,
        )
        return Response(resp_ser.validated_data, status=status.HTTP_200_OK)
