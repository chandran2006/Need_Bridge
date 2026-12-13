import logging
import os
import threading
from typing import Dict, Optional, Tuple

try:
    from dotenv import load_dotenv
    load_dotenv()
except ImportError:
    pass

from app.services.grounded_comprehension import (
    GeminiClient,
    GeminiConfig,
    GroundedComprehendResult,
    GroundedComprehender,
    _env_config,
    _safe_json,
)

logger = logging.getLogger(__name__)


class GeminiServiceError(Exception):
    pass


class GeminiService:
    """
    Thin shared wrapper for the Gemini client and comprehender.

    Initialized once on first use. Reuses the same client.
    Does not store the API key in logs or responses.
    """

    def __init__(self) -> None:
        self._config: Optional[GeminiConfig] = None
        self._client: Optional[GeminiClient] = None
        self._comprehender: Optional[GroundedComprehender] = None
        self._lock = threading.Lock()
        self._last_error: Optional[str] = None

    @property
    def available(self) -> bool:
        return bool(self._client is not None)

    @property
    def configured(self) -> bool:
        if self._config is None:
            self._config = _env_config()
        return bool(self._config) and self._config.api_key and len(self._config.api_key) > 8

    @property
    def model_name(self) -> str:
        if self._config is None:
            return _env_config().model
        return self._config.model

    @property
    def error(self) -> Optional[str]:
        return self._last_error

    def _ensure(self) -> None:
        if self._client is not None:
            return
        with self._lock:
            if self._client is not None:
                return
            self._config = _env_config()
            if not self.configured:
                self._last_error = "Gemini API key is not configured"
                return
            try:
                self._client = GeminiClient(self._config)
                self._comprehender = GroundedComprehender(self._client, _structured_model())
                logger.info("Gemini service initialized for model %s", self._config.model)
            except Exception as exc:
                self._last_error = str(exc)
                logger.warning("Gemini service initialization failed: %s", exc)

    def health(self) -> Tuple[bool, Optional[str]]:
        """
        Reach Gemini with a tiny prompt and check the reply.
        """
        if not self.configured:
            return False, "Gemini API key is not configured"
        if self._client is None:
            try:
                self._ensure()
            except Exception as exc:
                self._last_error = str(exc)
                return False, str(exc)
        if self._client is None:
            return False, "Gemini client is not initialized"
        ok, detail = self._client.health_probe()
        if not ok:
            self._last_error = detail
            return False, detail
        return True, None

    def comprehend(self, text: str) -> GroundedComprehendResult:
        """
        Run comprehension with Gemini, falling back to structured failure
        when the API is unavailable or the reply is unusable.
        """
        self._ensure()
        if self._client is None:
            return self._client_not_ready_result()
        try:
            result = self._comprehender.run(text)
            if result.error:
                self._last_error = result.error
            return result
        except Exception as exc:
            logger.exception("Gemini inference failed")
            self._last_error = str(exc)
            return self._client_not_ready_result()

    def _client_not_ready_result(self) -> GroundedComprehendResult:
        msg = self._last_error or "Gemini service is not available"
        return GroundedComprehendResult(
            explanatory_text=msg,
            fallback_used=True,
            model_used="rules",
            error=msg,
        )


def _structured_model():
    from app.schemas.extraction import GeminiExtractionRequestPayload
    return GeminiExtractionRequestPayload


gemini_service = GeminiService()
