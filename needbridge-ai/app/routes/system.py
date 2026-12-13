from typing import Optional

from fastapi import APIRouter
from pydantic import BaseModel

from app.schemas.extraction import CapabilitiesResponse, HealthResponse, StatusResponse
from app.services.gemini_service import GeminiService, gemini_service
from app.services.nlp import spacy_pipeline
from app.services.semantic import semantic_matcher

router = APIRouter(tags=["system"])
VERSION = "0.3.0"


def _gemini_status() -> dict:
    if gemini_service.configured:
        ok, detail = gemini_service.health()
        return {
            "provider": "GEMINI",
            "provider_configured": True,
            "api_key_configured": True,
            "api_key_valid": ok,
            "connection_status": "connected" if ok else "unavailable",
            "connection_detail": detail or None,
            "model": gemini_service.model_name,
            "model_loaded": True,
            "extract": "gemini",
        }
    if gemini_service.available:
        return {
            "provider": "GEMINI",
            "provider_configured": False,
            "api_key_configured": False,
            "api_key_valid": False,
            "connection_status": "unconfigured",
            "connection_detail": "Gemini API key is not configured",
            "model": gemini_service.model_name,
            "model_loaded": False,
            "extract": "rules",
        }
    return {
        "provider": "GEMINI",
        "provider_configured": False,
        "api_key_configured": False,
        "api_key_valid": False,
        "connection_status": "unavailable",
        "connection_detail": None,
        "model": gemini_service.model_name,
        "model_loaded": False,
        "extract": "rules",
    }


@router.get("/health", response_model=HealthResponse)
def health() -> HealthResponse:
    return HealthResponse(
        status="ok",
        service="needbridge-ai",
        version=VERSION,
        nlp_available=spacy_pipeline.available,
        spacy_model_loaded=spacy_pipeline.loaded,
        sentence_transformers_available=semantic_matcher.available,
        semantic_model_loaded=semantic_matcher.loaded,
    )


@router.get("/ai/status", response_model=StatusResponse)
def status() -> StatusResponse:
    g = _gemini_status()
    duplicate_backend = (
        "sentence-transformers" if semantic_matcher.loaded else "lexical-fallback"
    )
    extractor = g["extract"]
    config_model = gemini_service.model_name
    return StatusResponse(
        status="ok",
        service="needbridge-ai",
        version=VERSION,
        models_loaded=semantic_matcher.loaded or spacy_pipeline.loaded or g["model_loaded"],
        ai_provider="gemini" if gemini_service.configured else "rules",
        gemini=g,
        gemini_health_ok=g["api_key_valid"],
        semantic_enabled=semantic_matcher.enabled,
        semantic_model_loaded=semantic_matcher.loaded,
        semantic_model_name=semantic_matcher.model_name,
        semantic_error=semantic_matcher.error,
        language_support=["en", "ta", "hi"],
        nlp_available=spacy_pipeline.available,
        spacy_available=spacy_pipeline.available,
        spacy_model_loaded=spacy_pipeline.loaded,
        spacy_model_name=spacy_pipeline.model_name,
        spacy_mode=spacy_pipeline.mode,
        spacy_error=spacy_pipeline.error,
        spacy_ner_available=spacy_pipeline.ner_available,
        sentence_transformers_available=semantic_matcher.available,
        spacy_model_has_ner=spacy_pipeline.ner_available,
        extraction_backend=extractor,
        duplicate_detection_backend=duplicate_backend,
        features={
            "sentence_segmentation": spacy_pipeline.mode,
            "resource_extraction": "gemini or rules",
            "urgency_detection": "gemini or rules",
            "category_classification": "gemini or rules",
            "missing_information_detection": "gemini or rules",
            "human_review_recommendation": "gemini or rules",
            "duplicate_detection": duplicate_backend,
        },
        fallback="deterministic rule-based extraction when Gemini is unavailable",
        config_model=config_model,
    )


class StatusResponseGemini(BaseModel):
    provider: str = "GEMINI"
    provider_configured: bool = False
    api_key_configured: bool = False
    api_key_valid: bool = False
    connection_status: str = "unavailable"
    connection_detail: Optional[str] = None
    model: str = "gemini-3.5-flash-lite"
    model_loaded: bool = False
    extract: str = "rules"


@router.get("/ai/capabilities", response_model=CapabilitiesResponse)
def capabilities() -> CapabilitiesResponse:
    return CapabilitiesResponse(
        version=VERSION,
        languages=["en", "ta", "hi"],
        categories=["FOOD", "WATER", "MEDICINE", "SHELTER", "TRANSPORTATION", "OTHER"],
        extraction=[
            "incident type",
            "incident description",
            "explicit location",
            "explicit date/time",
            "affected families",
            "affected people",
            "resource category",
            "resource item",
            "quantity",
            "unit",
            "urgency indicators",
            "missing information",
            "human review recommendation",
            "Gemini comprehension when configured",
        ],
        semantic_enabled=semantic_matcher.enabled,
        semantic_model=semantic_matcher.model_name,
        semantic_model_loaded=semantic_matcher.loaded,
        human_review=(
            "Recommended when any field is missing, confidence is low, "
            "the text is Tamil, Hindi or mixed, or no urgency keyword is found."
        ),
    )


@router.post("/ai/semantic/load")
def load_semantic():
    semantic_loaded = semantic_matcher.ensure_loaded()
    spacy_loaded = spacy_pipeline.ensure_loaded()
    return {
        "semantic": {
            "loaded": semantic_loaded,
            "enabled": semantic_matcher.enabled,
            "model": semantic_matcher.model_name,
            "error": semantic_matcher.error,
        },
        "spacy": {
            "loaded": spacy_loaded,
            "available": spacy_pipeline.available,
            "model": spacy_pipeline.model_name,
            "mode": spacy_pipeline.mode,
            "error": spacy_pipeline.error,
        },
    }


@router.post("/ai/test-connection", include_in_schema=False)
def test_gemini_connection():
    """
    Send a small harmless prompt to Gemini and verify that the service can
    receive a usable reply.

    This endpoint is for developers. It does not affect production state.
    """
    ok, detail = gemini_service.health()
    from pydantic import BaseModel

    class TestConnectionResponse(BaseModel):
        connected: bool
        model: str
        provider: str
        detail: Optional[str] = None

    return TestConnectionResponse(
        connected=ok,
        model=gemini_service.model_name,
        provider="GEMINI",
        detail=detail or "OK",
    )
