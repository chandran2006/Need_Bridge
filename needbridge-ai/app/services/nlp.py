import importlib.util
import logging
import os
import threading
from typing import List, Optional

try:
    from dotenv import load_dotenv

    load_dotenv()
except ImportError:
    pass

logger = logging.getLogger(__name__)


class SpacyPipeline:
    """
    Optional spaCy pipeline.

    A full trained model is used when it is installed. If the model is missing,
    a blank English pipeline is used only for sentence segmentation. If spaCy
    itself is missing, the caller keeps its regex fallback.

    NER is only reported as available when a trained model with a ner component
    is actually loaded. Tamil and Hindi NER are not provided by the English
    en_core_web_sm model.
    """

    def __init__(self) -> None:
        self.model_name = os.getenv("AI_SPACY_MODEL", "en_core_web_sm")
        self.enabled = os.getenv("AI_SPACY_ENABLED", "true").lower() in (
            "1", "true", "yes", "on",
        )
        self._nlp = None
        self._mode = "rules"
        self._attempted = False
        self._error: Optional[str] = None
        self._available: Optional[bool] = None
        self._ner_available: bool = False
        self._lock = threading.Lock()

    @property
    def available(self) -> bool:
        if self._available is None:
            try:
                self._available = importlib.util.find_spec("spacy") is not None
            except Exception:
                self._available = False
        return self._available

    @property
    def loaded(self) -> bool:
        return self._nlp is not None

    @property
    def mode(self) -> str:
        return self._mode

    @property
    def error(self) -> Optional[str]:
        return self._error

    @property
    def ner_available(self) -> bool:
        return self._ner_available

    def ensure_loaded(self) -> bool:
        if not self.enabled:
            return False
        if self._nlp is not None:
            return True
        if self._attempted:
            return False

        with self._lock:
            if self._attempted:
                return self._nlp is not None
            self._attempted = True
            try:
                import spacy

                try:
                    self._nlp = spacy.load(self.model_name)
                    self._mode = f"spacy:{self.model_name}"
                    self._ner_available = "ner" in self._nlp.pipe_names
                    logger.info(
                        "Loaded spaCy model %s; NER %s.",
                        self.model_name,
                        "available" if self._ner_available else "not available",
                    )
                except Exception as model_error:
                    # A blank pipeline provides only sentence segmentation, not
                    # real NER. NER must not be reported as active when the
                    # trained model is missing. Tamil and Hindi NER are not
                    # provided by the English en_core_web_sm model.
                    self._nlp = spacy.blank("en")
                    self._nlp.add_pipe("sentencizer")
                    self._mode = "spacy:blank-en"
                    self._ner_available = False
                    logger.warning(
                        "spaCy model %s unavailable (%s). Using blank English pipeline.",
                        self.model_name,
                        model_error,
                    )
            except Exception as exc:
                self._error = str(exc)
                self._mode = "rules"
                self._ner_available = False
                logger.warning("spaCy unavailable: %s", exc)
        return self._nlp is not None

    def segment_sentences(self, text: str) -> Optional[List[str]]:
        if not text.strip() or not self.ensure_loaded():
            return None
        try:
            doc = self._nlp(text)
            sentences = [sentence.text.strip() for sentence in doc.sents if sentence.text.strip()]
            return sentences or None
        except Exception as exc:
            self._error = str(exc)
            logger.warning("spaCy sentence segmentation failed: %s", exc)
            return None


spacy_pipeline = SpacyPipeline()
