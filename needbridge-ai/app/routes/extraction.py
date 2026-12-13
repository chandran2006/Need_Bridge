from fastapi import APIRouter

from app.schemas.extraction import (
    ClassificationRequest,
    ClassificationResponse,
    ExtractionResponse,
    MessageExtractionRequest,
    GeminiExtractionResultPayload,
)
from app.services.gemini_service import gemini_service
from app.services.pipeline import classify_text, extract_from_request, extract_text

router = APIRouter(prefix="/ai", tags=["ai"])


@router.post("/extract", response_model=ExtractionResponse)
def extract(request: MessageExtractionRequest) -> ExtractionResponse:
    return extract_from_request(request)


@router.post("/classify", response_model=ClassificationResponse)
def classify(request: ClassificationRequest) -> ClassificationResponse:
    return classify_text(request.text)


@router.post("/extract/gemini", response_model=GeminiExtractionResultPayload)
def extract_gemini(request: MessageExtractionRequest):
    """
    Gemini-powered extraction.

    Falls back to deterministic rule-based extraction when Gemini is
    unavailable, misconfigured or returns an unusable response.
    """
    text = _extract_text(request)
    if not text or len(text.strip()) < 3:
        return _empty_gemini_response(text)

    result = gemini_service.comprehend(text)
    return _to_gemini_response(result, text)


def _extract_text(request: MessageExtractionRequest) -> str:
    parts = [
        request.text,
        request.title,
        request.description,
        request.requirements_text,
    ]
    return " ".join(part.strip() for part in parts if part and part.strip())


def _to_gemini_response(result, text):
    from app.schemas.extraction import GeminiExtractionResultPayload, ResourceRequirement
    from app.services.pipeline import extract_text as rule_extract

    gemini = result.structured_model
    if gemini is None:
        # Fallback to rules when Gemini did not return usable JSON.
        rule_result = rule_extract(text)
        return _from_rule_result(rule_result, "rules")

    if not result.structured_valid:
        rule_result = rule_extract(text)
        return _from_rule_result(rule_result, "rules")

    inc = gemini.incident_type or "UNKNOWN"
    loc = gemini.location
    fam = gemini.affected_families
    people = gemini.affected_people
    reqs = gemini.requirements or []
    urg = gemini.urgency_indicators or []
    miss = gemini.missing_information or []
    review = bool(gemini.requires_human_review) or _cherry_review(text, gemini)

    requirements = []
    for r in reqs:
        requirements.append(ResourceRequirement(
            category=r.get("category") or "OTHER",
            item=r.get("item") or "",
            quantity=r.get("quantity"),
            unit=r.get("unit"),
            confidence=float(r.get("confidence", 0.7)),
            requires_review=review,
            evidence=text[:240],
        ))

    explanation = result.explanatory_text or rule_extract(text).explanation

    return GeminiExtractionResultPayload(
        incident={
            "type": inc if inc != "UNKNOWN" else None,
            "description": gemini.incident_description,
            "location": loc,
        },
        affected_population={
            "families": fam,
            "people": people,
        },
        requirements=[
            {
                "category": r.get("category") or "OTHER",
                "item": r.get("item") or "",
                "quantity": r.get("quantity"),
                "unit": r.get("unit"),
                "requiresReview": review,
                "confidence": float(r.get("confidence", 0.7)),
            }
            for r in reqs
        ],
        urgency_indicators=urg,
        missing_information=miss,
        requires_human_review=review,
        model_used="gemini" if result.model_used == "gemini" else "rules",
        explanation=explanation,
        confidence=result.latency_ms if result.model_used == "gemini" else 0.0,
        needs_review=review,
    )


def _from_rule_result(rule_result, backend: str):
    from app.schemas.extraction import GeminiExtractionResultPayload, ResourceRequirement
    requirements = []
    for item in rule_result.requirements:
        requirements.append({
            "category": item.category,
            "item": item.item,
            "quantity": item.quantity,
            "unit": item.unit,
            "requiresReview": item.requires_review,
            "confidence": item.confidence,
        })
    return GeminiExtractionResultPayload(
        incident={
            "type": rule_result.incident if rule_result.incident != "UNKNOWN" else None,
            "description": rule_result.incident_details.description,
            "location": rule_result.location,
        },
        affected_population={
            "families": rule_result.affected_population.families,
            "people": rule_result.affected_population.people,
        },
        requirements=requirements,
        urgency_indicators=rule_result.urgency_indicators,
        missing_information=rule_result.missing_information,
        requires_human_review=rule_result.requires_human_review,
        model_used=backend,
        explanation=rule_result.explanation,
        confidence=rule_result.confidence,
        needs_review=rule_result.needs_review,
    )


def _cherry_review(text: str, gemini) -> bool:
    # Extra conservative review for Hindi/Tamil even when Gemini says ok.
    from app.services.preprocessing import detect_language
    lang = detect_language(text)
    if lang in ("ta", "hi", "mixed"):
        return True
    return False


def _empty_gemini_response(text: str):
    return GeminiExtractionResultPayload(
        incident={"type": None, "description": None, "location": None},
        affected_population={"families": None, "people": None},
        requirements=[],
        urgency_indicators=[],
        missing_information=["location", "resource_details", "quantity", "incident_type", "affected_population"],
        requires_human_review=True,
        model_used="rules",
        explanation="Insufficient text for extraction.",
        confidence=0.0,
        needs_review=True,
    )
