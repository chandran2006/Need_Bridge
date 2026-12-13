from typing import List

from app.schemas.extraction import (
    AffectedPopulation,
    ClassificationResponse,
    ExtractionResponse,
    IncidentInfo,
    MessageExtractionRequest,
    ResourceRequirement,
)
from app.services.incident_extractor import extract_incident
from app.services.population_extractor import extract_population
from app.services.preprocessing import preprocess
from app.services.resource_extractor import ResourceMatch, extract_requirements
from app.services.semantic import semantic_category_hint
from app.services.urgency_extractor import extract_urgency


def extract_from_request(request: MessageExtractionRequest) -> ExtractionResponse:
    # `category` is a metadata label, not free text. Do not turn it into a
    # resource requirement when the Spring client sends it.
    parts = [
        request.text,
        request.title,
        request.description,
        request.requirements_text,
    ]
    text = " ".join(part.strip() for part in parts if part and part.strip())
    return extract_text(text)


def extract_text(text: str) -> ExtractionResponse:
    pre = preprocess(text or "")
    if len(pre.normalized) < 3:
        return _empty_response(pre.language)

    incident = extract_incident(pre)
    population = extract_population(pre.normalized)
    matches = extract_requirements(pre.normalized, pre.clauses)
    requirements = [_to_requirement(match) for match in matches]
    model_used = "rules"

    # The embedding model is optional and only used when rules find no
    # requirement. A semantic suggestion is always marked for review.
    if not requirements:
        hint, score = semantic_category_hint(pre.normalized)
        if hint is not None:
            requirements = [
                ResourceRequirement(
                    category=hint,
                    item=hint.lower(),
                    quantity=None,
                    unit=None,
                    details="Semantic suggestion. Verify this category manually.",
                    confidence=round(min(0.45, score or 0.0), 2),
                    requires_review=True,
                    evidence=pre.normalized[:240],
                )
            ]
            model_used = "rules+semantic"

    urgency_level, urgency_indicators = extract_urgency(pre.normalized)
    missing = _missing_information(incident, population, requirements)
    confidence = _overall_confidence(incident, population, requirements, urgency_level)
    review = _requires_review(pre.language, incident, requirements, missing, urgency_level, confidence)
    explanation = _build_explanation(
        incident, population, requirements, urgency_level, urgency_indicators, missing
    )

    return ExtractionResponse(
        incident=incident.type if incident.type != "UNKNOWN" else None,
        affected_people=population.people,
        location=incident.location,
        confidence=confidence,
        explanation=explanation,
        needs_review=review,
        language=pre.language,
        incident_details=incident,
        affected_population=population,
        requirements=requirements,
        urgency=urgency_level,
        urgency_indicators=urgency_indicators,
        missing_information=missing,
        requires_human_review=review,
        model_used=model_used,
    )


def classify_text(text: str) -> ClassificationResponse:
    pre = preprocess(text or "")
    if len(pre.normalized) < 3:
        return ClassificationResponse(
            category="OTHER",
            confidence=0.0,
            explanation="Insufficient text for classification.",
            requires_review=True,
            model_used="rules",
        )

    matches = extract_requirements(pre.normalized, pre.clauses)
    if matches:
        best = max(matches, key=lambda match: match.confidence)
        return ClassificationResponse(
            category=best.category,
            confidence=best.confidence,
            explanation=f"Classified as {best.category} from '{best.item}'.",
            requires_review=best.requires_review,
            model_used="rules",
        )

    hint, score = semantic_category_hint(pre.normalized)
    if hint is not None:
        return ClassificationResponse(
            category=hint,
            confidence=round(min(0.4, score or 0.0), 2),
            explanation="Semantic suggestion. Verify this category manually.",
            requires_review=True,
            model_used="rules+semantic",
        )

    return ClassificationResponse(
        category="OTHER",
        confidence=0.2,
        explanation="No resource category keyword was found.",
        requires_review=True,
        model_used="rules",
    )


def _to_requirement(match: ResourceMatch) -> ResourceRequirement:
    return ResourceRequirement(
        category=match.category,
        item=match.item,
        quantity=match.quantity,
        unit=match.unit,
        confidence=match.confidence,
        requires_review=match.requires_review,
        evidence=match.evidence,
    )


def _empty_response(language: str) -> ExtractionResponse:
    return ExtractionResponse(
        incident=None,
        affected_people=None,
        location=None,
        confidence=0.0,
        explanation="Insufficient text for extraction.",
        needs_review=True,
        language=language,
        incident_details=IncidentInfo(type="UNKNOWN"),
        affected_population=AffectedPopulation(),
        requirements=[],
        urgency="UNKNOWN",
        urgency_indicators=[],
        missing_information=[
            "location",
            "resource_details",
            "quantity",
            "incident_type",
            "affected_population",
        ],
        requires_human_review=True,
        model_used="rules",
    )


def _missing_information(
    incident: IncidentInfo,
    population: AffectedPopulation,
    requirements: List[ResourceRequirement],
) -> List[str]:
    missing = []
    if incident.location is None:
        missing.append("location")
    if not requirements:
        missing.append("resource_details")
    if any(item.quantity is None for item in requirements):
        missing.append("quantity")
    if any(item.unit is None for item in requirements):
        missing.append("unit")
    if any(item.requires_review and item.quantity is not None for item in requirements):
        missing.append("ambiguous_requirements")
    if incident.type == "UNKNOWN":
        missing.append("incident_type")
    if population.families is None and population.people is None:
        missing.append("affected_population")
    return list(dict.fromkeys(missing))


def _overall_confidence(
    incident: IncidentInfo,
    population: AffectedPopulation,
    requirements: List[ResourceRequirement],
    urgency: str,
) -> float:
    scores = [incident.confidence if incident.type != "UNKNOWN" else 0.2]
    if requirements:
        scores.extend(item.confidence for item in requirements)
    if incident.location:
        scores.append(0.6)
    if population.families is not None or population.people is not None:
        scores.append(0.6)
    if urgency in ("CRITICAL", "HIGH"):
        scores.append(0.7)
    return round(min(0.9, sum(scores) / len(scores)), 2)


def _requires_review(
    language: str,
    incident: IncidentInfo,
    requirements: List[ResourceRequirement],
    missing: List[str],
    urgency: str,
    confidence: float,
) -> bool:
    if language in ("ta", "hi", "mixed"):
        return True
    if missing:
        return True
    if not requirements:
        return True
    if any(item.requires_review for item in requirements):
        return True
    if urgency == "UNKNOWN":
        return True
    if incident.type == "UNKNOWN":
        return True
    return confidence < 0.6


def _build_explanation(
    incident: IncidentInfo,
    population: AffectedPopulation,
    requirements: List[ResourceRequirement],
    urgency: str,
    indicators: List[str],
    missing: List[str],
) -> str:
    parts = []
    parts.append(f"Incident: {incident.type}." if incident.type != "UNKNOWN" else "Incident type not clear.")
    if incident.location:
        parts.append(f"Location: {incident.location}.")
    if population.families is not None:
        parts.append(f"Affected families: {population.families}.")
    if population.people is not None:
        parts.append(f"Affected people: {population.people}.")

    if requirements:
        described = []
        for item in requirements:
            if item.quantity is not None:
                described.append(f"{item.quantity:g} {item.unit or ''} {item.category}".strip())
            else:
                described.append(f"{item.category} (quantity not stated)")
        parts.append("Requirements: " + "; ".join(described) + ".")
    else:
        parts.append("No resource requirement detected.")

    parts.append(f"Urgency: {urgency}.")
    if indicators:
        parts.append("Indicators: " + ", ".join(indicators) + ".")
    if missing:
        parts.append("Missing: " + ", ".join(missing) + ".")
    return " ".join(parts)[:600]
