"""Strict DRF request & response serializers for versioned `/api/v1/` endpoints."""

from rest_framework import serializers

from solution_explainer.services import SUPPORTED_EXPLANATION_TYPES


class GivenValueSerializer(serializers.Serializer):
    name = serializers.CharField(max_length=80)
    value = serializers.CharField(max_length=120)


class SolutionStepInputSerializer(serializers.Serializer):
    step_number = serializers.IntegerField(min_value=1, max_value=100)
    title = serializers.CharField(max_length=160, allow_blank=True, required=False, default="")
    expression = serializers.CharField(max_length=500, allow_blank=True, required=False, default="")
    explanation = serializers.CharField(max_length=600, allow_blank=True, required=False, default="")


class UnderstandQuestionRequestSerializer(serializers.Serializer):
    question = serializers.CharField(min_length=2, max_length=1200, trim_whitespace=True)
    language_code = serializers.CharField(max_length=12, required=False, default="en")
    category_hint = serializers.CharField(
        max_length=40, required=False, allow_blank=True, allow_null=True, default=None
    )

    def validate_question(self, value: str) -> str:
        if not value.strip():
            raise serializers.ValidationError("Question cannot be blank.")
        return value.strip()


class WordProblemRequestSerializer(serializers.Serializer):
    problem_text = serializers.CharField(min_length=5, max_length=2000, trim_whitespace=True)
    language_code = serializers.CharField(max_length=12, required=False, default="en")

    def validate_problem_text(self, value: str) -> str:
        if not value.strip():
            raise serializers.ValidationError("Word problem text cannot be blank.")
        return value.strip()


class ExplainSolutionRequestSerializer(serializers.Serializer):
    question = serializers.CharField(min_length=1, max_length=1200, trim_whitespace=True)
    normalized_expression = serializers.CharField(
        max_length=500, required=False, allow_blank=True, default=""
    )
    final_answer = serializers.CharField(
        max_length=300, required=False, allow_blank=True, default=""
    )
    verification_status = serializers.ChoiceField(
        choices=["VERIFIED", "APPROXIMATELY_VERIFIED", "NOT_VERIFIED", "UNABLE_TO_VERIFY"],
        required=False,
        default="UNABLE_TO_VERIFY",
    )
    steps = SolutionStepInputSerializer(many=True, required=False, default=list)
    request_type = serializers.ChoiceField(choices=sorted(SUPPORTED_EXPLANATION_TYPES))
    target_step_number = serializers.IntegerField(
        min_value=1, max_value=100, required=False, allow_null=True, default=None
    )
    student_attempt = serializers.CharField(
        max_length=1000, required=False, allow_blank=True, allow_null=True, default=None
    )
    language_code = serializers.CharField(max_length=12, required=False, default="en")

    def validate(self, attrs):
        if attrs["request_type"] == "EXPLAIN_MISTAKE" and not (attrs.get("student_attempt") or "").strip():
            raise serializers.ValidationError(
                {"student_attempt": "Provide your approach or attempt when requesting EXPLAIN_MISTAKE."}
            )
        if len(attrs.get("steps") or []) > 25:
            raise serializers.ValidationError({"steps": "Maximum 25 steps may be supplied."})
        return attrs


class InterpretOcrRequestSerializer(serializers.Serializer):
    recognized_text = serializers.CharField(min_length=1, max_length=1200, trim_whitespace=True)
    candidate_lines = serializers.ListField(
        child=serializers.CharField(max_length=400),
        max_length=12,
        required=False,
        default=list,
    )
    ocr_warnings = serializers.ListField(
        child=serializers.CharField(max_length=300),
        max_length=12,
        required=False,
        default=list,
    )
    language_code = serializers.CharField(max_length=12, required=False, default="en")

    def validate(self, attrs):
        # Explicitly reject raw base64 image payloads to enforce text-only OCR privacy
        text = attrs.get("recognized_text", "")
        if "data:image/" in text.lower():
            raise serializers.ValidationError(
                {"recognized_text": "Image uploads are not accepted; send extracted OCR text only."}
            )
        return attrs


class HealthResponseSerializer(serializers.Serializer):
    status = serializers.CharField()
    service = serializers.CharField()
    version = serializers.CharField()
    api_version = serializers.CharField()
    ai_provider = serializers.CharField()
    ai_model = serializers.CharField()
    ai_configured = serializers.BooleanField()
    timestamp = serializers.CharField()


class UnderstandQuestionResponseSerializer(serializers.Serializer):
    request_id = serializers.CharField()
    recognized_question = serializers.CharField()
    mathematical_intent = serializers.CharField()
    structured_expression = serializers.CharField(allow_null=True, allow_blank=True)
    variables = serializers.ListField(child=serializers.CharField())
    given_values = GivenValueSerializer(many=True)
    required_output = serializers.CharField()
    ambiguities = serializers.ListField(child=serializers.CharField())
    proposed_solution_strategy = serializers.CharField()
    explanation = serializers.CharField()
    confidence = serializers.FloatField(allow_null=True)
    requires_human_confirmation = serializers.BooleanField()
    local_verification_possible = serializers.BooleanField()
    unsupported_reason = serializers.CharField(allow_null=True, required=False)
    provider_tag = serializers.CharField()
    latency_ms = serializers.IntegerField()
    estimated_cost_usd = serializers.CharField()


class WordProblemResponseSerializer(serializers.Serializer):
    request_id = serializers.CharField()
    recognized_question = serializers.CharField()
    mathematical_intent = serializers.CharField()
    given_values = GivenValueSerializer(many=True)
    unknown_variables = serializers.ListField(child=serializers.CharField())
    formulated_expression = serializers.CharField(allow_null=True, allow_blank=True)
    structured_expression = serializers.CharField(allow_null=True, allow_blank=True)
    step_plan = serializers.ListField(child=serializers.CharField())
    explanation = serializers.CharField()
    ambiguities = serializers.ListField(child=serializers.CharField())
    confidence = serializers.FloatField(allow_null=True)
    requires_human_confirmation = serializers.BooleanField()
    local_verification_possible = serializers.BooleanField()
    unsupported_reason = serializers.CharField(allow_null=True, required=False)
    provider_tag = serializers.CharField()
    latency_ms = serializers.IntegerField()
    estimated_cost_usd = serializers.CharField()


class ExplainSolutionResponseSerializer(serializers.Serializer):
    request_id = serializers.CharField()
    request_type = serializers.CharField()
    title = serializers.CharField()
    explanation = serializers.CharField()
    key_takeaway = serializers.CharField()
    follow_up_hint = serializers.CharField(allow_null=True)
    worked_example = serializers.CharField(allow_null=True)
    verification_disclaimer = serializers.CharField()
    deterministic_authority_preserved = serializers.BooleanField()
    provider_tag = serializers.CharField()
    latency_ms = serializers.IntegerField()
    estimated_cost_usd = serializers.CharField()


class InterpretOcrResponseSerializer(serializers.Serializer):
    request_id = serializers.CharField()
    original_ocr_text = serializers.CharField()
    interpreted_question = serializers.CharField()
    mathematical_intent = serializers.CharField()
    proposed_expression = serializers.CharField(allow_null=True, allow_blank=True)
    alternatives = serializers.ListField(child=serializers.CharField())
    detected_ambiguities = serializers.ListField(child=serializers.CharField())
    explanation = serializers.CharField()
    confidence = serializers.FloatField(allow_null=True)
    requires_human_confirmation = serializers.BooleanField()
    local_verification_possible = serializers.BooleanField()
    unsupported_reason = serializers.CharField(allow_null=True, required=False)
    provider_tag = serializers.CharField()
    latency_ms = serializers.IntegerField()
    estimated_cost_usd = serializers.CharField()
