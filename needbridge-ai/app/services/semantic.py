import importlib.util
import logging
import os
import threading
from typing import Dict, List, Optional, Sequence, Tuple

try:
    from dotenv import load_dotenv

    load_dotenv()
except ImportError:
    pass

logger = logging.getLogger(__name__)

CATEGORY_PROTOTYPES: Dict[str, List[str]] = {
    "FOOD": ["food, meals, rice, bread, rations, food packets, cooked food"],
    "WATER": ["drinking water, clean water, water bottles, litres of water"],
    "MEDICINE": ["medicine, tablets, medical kits, insulin, oxygen, first aid"],
    "SHELTER": ["shelter, tents, blankets, bedding, accommodation"],
    "TRANSPORTATION": ["transport, vehicle, truck, bus, ambulance, boat, evacuation"],
    "OTHER": ["clothes, soap, hygiene items, cooking supplies, tools"],
}


class SemanticMatcher:
    """
    Optional multilingual embedding matcher.

    The model is loaded once, on first explicit use. Extraction never blocks
    on a model download. Duplicate checks and `/ai/semantic/load` may load it.
    If the package or model is not available, callers use a lexical fallback.
    """

    def __init__(self) -> None:
        self.model_name = os.getenv(
            "AI_SEMANTIC_MODEL",
            "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",
        )
        self.enabled = os.getenv("AI_SEMANTIC_ENABLED", "true").lower() in (
            "1", "true", "yes", "on",
        )
        self.auto_load = os.getenv("AI_SEMANTIC_AUTO_LOAD", "false").lower() in (
            "1", "true", "yes", "on",
        )
        self._model = None
        self._attempted = False
        self._error: Optional[str] = None
        self._available: Optional[bool] = None
        self._lock = threading.Lock()

    @property
    def available(self) -> bool:
        if self._available is None:
            try:
                self._available = importlib.util.find_spec("sentence_transformers") is not None
            except Exception:
                self._available = False
        return self._available

    @property
    def loaded(self) -> bool:
        return self._model is not None

    @property
    def error(self) -> Optional[str]:
        return self._error

    @property
    def backend(self) -> str:
        return "sentence-transformers" if self.loaded else "rules-lexical"

    def ensure_loaded(self) -> bool:
        if not self.enabled:
            return False
        if self._model is not None:
            return True
        if self._attempted:
            return False

        with self._lock:
            if self._attempted:
                return self._model is not None
            self._attempted = True
            try:
                from sentence_transformers import SentenceTransformer

                self._model = SentenceTransformer(self.model_name)
                logger.info("Loaded semantic model %s", self.model_name)
            except Exception as exc:
                self._error = str(exc)
                logger.warning("Semantic model unavailable: %s", exc)
        return self._model is not None

    def encode(self, texts: Sequence[str]) -> Optional[List[List[float]]]:
        if not texts:
            return []
        if not self.ensure_loaded():
            return None
        try:
            embeddings = self._model.encode(
                list(texts),
                convert_to_numpy=True,
                normalize_embeddings=True,
            )
            return embeddings.tolist()
        except Exception as exc:
            self._error = str(exc)
            logger.warning("Semantic encoding failed: %s", exc)
            return None

    def similarity_scores(self, text: str, candidates: Sequence[str]) -> Optional[List[float]]:
        """Cosine similarity of one text against a candidate list."""
        if not text.strip() or not candidates:
            return []
        vectors = self.encode([text, *candidates])
        if vectors is None or len(vectors) < 2:
            return None
        base = vectors[0]
        scores = []
        for vector in vectors[1:]:
            score = sum(left * right for left, right in zip(base, vector))
            scores.append(round(float(score), 4))
        return scores

    def similarity(self, text: str, prototypes: List[str]) -> Optional[List[float]]:
        return self.similarity_scores(text, prototypes)


semantic_matcher = SemanticMatcher()


def semantic_category_hint(
    text: str,
    allow_load: bool = False,
) -> Tuple[Optional[str], Optional[float]]:
    """
    Return a category suggestion from embeddings, or (None, None) when the
    optional model is disabled or unavailable. This is never presented as a
    rule-based match.
    """
    if not text.strip():
        return None, None
    if not semantic_matcher.loaded:
        if not (allow_load or semantic_matcher.auto_load):
            return None, None
        if not semantic_matcher.ensure_loaded():
            return None, None

    best_category = None
    best_score = 0.0
    for category, prototypes in CATEGORY_PROTOTYPES.items():
        scores = semantic_matcher.similarity_scores(text, prototypes)
        if scores:
            score = max(scores)
            if score > best_score:
                best_score = score
                best_category = category

    if best_category is not None and best_score >= 0.45:
        return best_category, round(best_score, 3)
    return None, round(best_score, 3) if best_category is not None else None
