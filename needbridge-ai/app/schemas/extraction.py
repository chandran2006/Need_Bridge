from typing import Dict, List, Optional

from pydantic import BaseModel, Field

# ---------------------------------------------------------------------------
# Request/response schemas shared with the Spring Boot AIServiceClient
# ---------------------------------------------------------------------------

class MessageExtractionRequest(BaseModel):
    # `text` supports the Phase 1 contract. The other fields keep the existing
    # Spring Boot AIServiceClient payload working.
    text: Optional[str] = None
    title: Optional[str] = None
    description: Optional[str] = None
    category: Optional[str] = None
    requirements_text: Optional[str] = None


class IncidentInfo(BaseModel):
    type: str = "UNKNOWN"
    description: Optional[str] = None
    location: Optional[str] = None
    date_time: Optional[str] = None
    confidence: float = 0.4
    evidence: List[str] = Field(default_factory=list)


class AffectedPopulation(BaseModel):
    families: Optional[int] = None
    people: Optional[int] = None
    evidence: List[str] = Field(default_factory=list)


class ResourceRequirement(BaseModel):
    category: str
    item: str
    quantity: Optional[float] = None
    unit: Optional[str] = None
    details: Optional[str] = None
    confidence: float = 0.0
    requires_review: bool = True
    evidence: Optional[str] = None


class ExtractionResponse(BaseModel):
    # Compatibility fields used by the Spring Boot AIServiceClient.
    incident: Optional[str] = None
    affected_people: Optional[int] = None
    location: Optional[str] = None
    confidence: float = 0.0
    explanation: str = ""
    needs_review: bool = True
    language: str = "en"

    # Structured Phase 1 fields.
    incident_details: IncidentInfo = Field(default_factory=IncidentInfo)
    affected_population: AffectedPopulation = Field(default_factory=AffectedPopulation)
    requirements: List[ResourceRequirement] = Field(default_factory=list)
    urgency: str = "UNKNOWN"
    urgency_indicators: List[str] = Field(default_factory=list)
    missing_information: List[str] = Field(default_factory=list)
    requires_human_review: bool = True
    model_used: str = "rules"


# Backward-compatible alias for the old model name in app.main.
MessageExtractionResponse = ExtractionResponse


class ClassificationRequest(BaseModel):
    text: str


class ClassificationResponse(BaseModel):
    category: str
    confidence: float
    explanation: str
    requires_review: bool = True
    model_used: str = "rules"


# ---------------------------------------------------------------------------
# Duplicate detection schemas
# ---------------------------------------------------------------------------

class DuplicateCandidateInput(BaseModel):
    """A backend-supplied request candidate for comparison."""

    request_id: str
    text: Optional[str] = None
    title: Optional[str] = None
    description: Optional[str] = None
    category: Optional[str] = None
    location: Optional[str] = None


class DuplicateCheckRequest(BaseModel):
    request_text: str
    category: Optional[str] = None
    location: Optional[str] = None
    requester_id: Optional[str] = None
    candidates: List[DuplicateCandidateInput] = Field(default_factory=list)
    threshold: Optional[float] = None


class DuplicateCandidate(BaseModel):
    request_id: str
    similarity_score: float
    similarity_explanation: str
    review_recommendation: str
    confidence: str


class DuplicateCheckResponse(BaseModel):
    candidates: List[DuplicateCandidate] = Field(default_factory=list)
    explanation: str = ""
    threshold: float = 0.5
    model_used: str = "none"
    semantic_model_loaded: bool = False
    fallback_used: bool = False


class HealthResponse(BaseModel):
    status: str
    service: str
    version: str
    nlp_available: bool
    spacy_model_loaded: bool = False
    sentence_transformers_available: bool
    semantic_model_loaded: bool


class StatusResponse(BaseModel):
    status: str
    service: str
    version: str
    models_loaded: bool
    semantic_enabled: bool
    semantic_model_loaded: bool
    semantic_model_name: str
    semantic_error: Optional[str] = None
    language_support: List[str] = Field(default_factory=list)
    nlp_available: bool = False
    spacy_available: bool = False
    spacy_model_loaded: bool = False
    spacy_model_name: str = "en_core_web_sm"
    spacy_mode: str = "rules"
    spacy_error: Optional[str] = None
    spacy_ner_available: bool = False
    sentence_transformers_available: bool = False
    spacy_model_has_ner: bool = False
    extraction_backend: str = "rules"
    duplicate_detection_backend: str = "lexical-fallback"
    features: Dict[str, str] = Field(default_factory=dict)
    fallback: str = "deterministic rule-based extraction"
    ai_provider: str = "rules"
    gemini: Optional[Dict[str, object]] = None
    gemini_health_ok: bool = False
    config_model: str = "gemini-3.5-flash-lite"


class CapabilitiesResponse(BaseModel):
    version: str
    languages: List[str]
    categories: List[str]
    extraction: List[str]
    semantic_enabled: bool
    semantic_model: str
    semantic_model_loaded: bool
    human_review: str


# ---------------------------------------------------------------------------
# Gemini extruction request/response payloads
# ---------------------------------------------------------------------------

class GeminiExtractionRequestPayload(BaseModel):
    """
    The JSON object expected from Gemini for a single comprehension run.

    This is validated by Pydantic so that a malformed reply is rejected and
    treated as a fallback, not as a fabricated result.
    """

    incident_type: Optional[str] = None
    incident_description: Optional[str] = None
    location: Optional[str] = None
    affected_families: Optional[int] = None
    affected_people: Optional[int] = None
    requirements: List[Dict[str, object]] = Field(default_factory=list)
    urgency_indicators: List[str] = Field(default_factory=list)
    missing_information: List[str] = Field(default_factory=list)
    requires_human_review: bool = True


class GeminiExtractionResultPayload(BaseModel):
    """
    The object returned by the Gemini extraction endpoint.

    This matches the illustrative contract from the requirements. It keeps the
    same field names and types as Phase 6 so the Spring Boot client contract
    is not broken.
    """

    incident: Dict[str, Optional[str]] = Field(default_factory=dict)
    affected_population: Dict[str, Optional[int]] = Field(default_factory=dict)
    requirements: List[Dict[str, object]] = Field(default_factory=list)
    urgency_indicators: List[str] = Field(default_factory=list)
    missing_information: List[str] = Field(default_factory=list)
    requires_human_review: bool = True
    model_used: str = "gemini"
    explanation: str = ""
    confidence: float = 0.0
    needs_review: bool = True
