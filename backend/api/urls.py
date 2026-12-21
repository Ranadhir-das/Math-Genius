from django.urls import path

from api.views import (
    ExplainSolutionView,
    HealthView,
    InterpretOcrView,
    UnderstandQuestionView,
    WordProblemView,
)

urlpatterns = [
    path("health/", HealthView.as_view(), name="api-health"),
    path("ai/understand-question/", UnderstandQuestionView.as_view(), name="ai-understand-question"),
    path("ai/word-problem/", WordProblemView.as_view(), name="ai-word-problem"),
    path("ai/explain-solution/", ExplainSolutionView.as_view(), name="ai-explain-solution"),
    path("ai/interpret-ocr/", InterpretOcrView.as_view(), name="ai-interpret-ocr"),
]
