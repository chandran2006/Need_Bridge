import logging
import os
import re
from typing import List, Optional, Sequence, Set, Tuple

from app.schemas.extraction import (
    DuplicateCandidate,
    DuplicateCandidateInput,
    DuplicateCheckRequest,
    DuplicateCheckResponse,
)
from app.services.semantic import semantic_matcher

logger = logging.getLogger(__name__)

WORD_PATTERN = re.compile(r"[A-Za-z\u0B80-\u0BFF\u0900-\u097F]+")

STOPWORDS: Set[str] = {
    "the", "and", "for", "with", "need", "needs", "needed", "require", "requires",
    "required", "please", "help", "urgent", "urgently", "emergency", "we", "our",
    "they", "their", "this", "that", "from", "have", "has", "are", "was", "were",
    "will", "can", "you", "your", "people", "family", "families",
    "தேவை", "உதவி", "நமக்கு", "எங்களுக்கு",
    "चाहिए", "जरूरत", "मदद", "हमें", "हमारे", "लोग", "परिवार",
}


def _tokens(text: str) -> Set[str]:
    return {
        token
        for token in WORD_PATTERN.findall((text or "").lower())
        if len(token) > 2 and token not in STOPWORDS
    }


def _candidate_text(candidate: DuplicateCandidateInput) -> str:
    parts = [candidate.text, candidate.title, candidate.description]
    return " ".join(part.strip() for part in parts if part and part.strip())


def _lexical_similarity(left: str, right: str) -> Tuple[float, List[str]]:
    left_tokens = _tokens(left)
    right_tokens = _tokens(right)
    if not left_tokens or not right_tokens:
        return 0.0, []

    overlap = left_tokens & right_tokens
    union = left_tokens | right_tokens
    jaccard = len(overlap) / len(union)
    containment = len(overlap) / min(len(left_tokens), len(right_tokens))
    score = max(jaccard, containment * 0.9)
    return round(min(1.0, score), 4), sorted(overlap)[:6]


def _confidence_label(score: float) -> str:
    if score >= 0.8:
        return "high"
    if score >= 0.65:
        return "medium"
    return "low"


def check_duplicates(request: DuplicateCheckRequest) -> DuplicateCheckResponse:
    threshold = request.threshold
    if threshold is None:
        threshold = float(os.getenv("AI_DUPLICATE_THRESHOLD", "0.55"))
    threshold = max(0.0, min(1.0, float(threshold)))

    if not request.candidates:
        return DuplicateCheckResponse(
            candidates=[],
            explanation=(
                "No candidate requests were supplied. The backend must send "
                "candidate requests for comparison. The AI service never "
                "searches or merges requests by itself."
            ),
            threshold=threshold,
            model_used="none",
            semantic_model_loaded=semantic_matcher.loaded,
            fallback_used=False,
        )

    candidate_texts = [_candidate_text(candidate) for candidate in request.candidates]
    semantic_scores: Optional[List[float]] = None
    if semantic_matcher.enabled:
        semantic_scores = semantic_matcher.similarity_scores(
            request.request_text, candidate_texts
        )
    semantic_used = semantic_scores is not None

    matches: List[DuplicateCandidate] = []
    for index, candidate in enumerate(request.candidates):
        text = candidate_texts[index]
        if not text:
            continue

        if semantic_used and semantic_scores is not None:
            score = semantic_scores[index]
            explanation = f"Semantic cosine similarity: {score:.2f}."
            overlap: List[str] = []
        else:
            score, overlap = _lexical_similarity(request.request_text, text)
            explanation = f"Lexical similarity (no embedding model): {score:.2f}."
            if overlap:
                explanation += " Shared terms: " + ", ".join(overlap) + "."

        category_match = bool(
            request.category
            and candidate.category
            and request.category.strip().lower() == candidate.category.strip().lower()
        )
        location_match = bool(
            request.location
            and candidate.location
            and request.location.strip().lower() == candidate.location.strip().lower()
        )

        if category_match:
            explanation += " Same category."
        if location_match:
            explanation += " Same location."

        boosted = score
        if category_match:
            boosted = min(1.0, boosted + 0.05)
        if location_match:
            boosted = min(1.0, boosted + 0.05)
        boosted = round(boosted, 4)

        if boosted < threshold:
            continue

        matches.append(
            DuplicateCandidate(
                request_id=candidate.request_id,
                similarity_score=boosted,
                similarity_explanation=explanation,
                review_recommendation="review",
                confidence=_confidence_label(boosted),
            )
        )

    matches.sort(key=lambda item: item.similarity_score, reverse=True)

    if semantic_used:
        model_used = "sentence-transformers"
    else:
        model_used = "lexical-fallback"

    explanation = (
        f"Compared the request with {len(request.candidates)} backend-supplied "
        f"candidate(s) using {model_used}. "
        f"{len(matches)} candidate(s) reached the {threshold:.2f} threshold. "
        "This endpoint only recommends review. It never merges requests."
    )

    return DuplicateCheckResponse(
        candidates=matches,
        explanation=explanation,
        threshold=threshold,
        model_used=model_used,
        semantic_model_loaded=semantic_matcher.loaded,
        fallback_used=not semantic_used,
    )
