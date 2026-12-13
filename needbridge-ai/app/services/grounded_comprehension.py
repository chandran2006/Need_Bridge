import json
import logging
import os
import threading
import time
import traceback
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Sequence, Tuple

import httpx
from pydantic import BaseModel, ValidationError

try:
    from dotenv import load_dotenv
    load_dotenv()
except ImportError:
    pass

logger = logging.getLogger(__name__)


class GeminiConfig(BaseModel):
    api_key: str
    model: str = "gemini-3.8-flash"
    timeout: float = 30.0
    max_input_chars: int = 4000
    max_rps: int = 5
    max_retries: int = 2
    max_output_tokens: int = 512


def _env_config() -> GeminiConfig:
    return GeminiConfig(
        api_key=os.getenv("GEMINI_API_KEY", ""),
        model=os.getenv("GEMINI_MODEL", "gemini-3.8-flash"),
        timeout=float(os.getenv("GEMINI_TIMEOUT_SECONDS", "30")),
        max_input_chars=int(os.getenv("GEMINI_MAX_INPUT_CHARS", "4000")),
        max_rps=int(os.getenv("GEMINI_MAX_RPS", "5")),
        max_retries=int(os.getenv("GEMINI_MAX_RETRIES", "2")),
        max_output_tokens=int(os.getenv("GROUNDING_KEEP_MAX", "10")),
    )


class GeminiClient:
    """
    Minimal client that talks to the Gemini REST API with a single shared
    httpx client, basic rate limiting, timeouts and limited retries.

    It intentionally does not keep any API key in logs.
    """

    def __init__(self, config: GeminiConfig) -> None:
        self._config = config
        self._client = httpx.Client(
            base_url="https://generativelanguage.googleapis.com/v1beta",
            timeout=httpx.Timeout(config.timeout, connect=10.0),
            limits=httpx.Limits(max_connections=10, max_keepalive_connections=5),
            follow_redirects=True,
        )
        self._sem = threading.BoundedSemaphore(int(max(1, config.max_rps)))
        self._last_request: float = 0.0
        self._lock = threading.Lock()

    def _acquire(self) -> None:
        self._sem.acquire()
        with self._lock:
            now = time.monotonic()
            delay = max(0.0, 1.0 / self._config.max_rps - (now - self._last_request))
            if delay > 0:
                time.sleep(delay)
            self._last_request = time.monotonic()

    def _release(self) -> None:
        try:
            self._sem.release()
        except ValueError:
            pass

    def is_configured(self) -> bool:
        return bool(self._config.api_key and len(self._config.api_key) > 8)

    def health_probe(self) -> Tuple[bool, Optional[str]]:
        """
        Lightweight probe that sends a harmless prompt and checks that the
        response is usable. This does not assert model availability beyond
        this single exchange.
        """
        if not self.is_configured():
            return False, "No Gemini API key configured"
        try:
            resp = self.generate(
                model=self._config.model,
                contents=[{"role": "user", "parts": [{"text": "Reply with exactly one word: ok"}]}],
                generation_config={
                    "temperature": 0.0,
                    "maxOutputTokens": 256,
                    },
                timeout_seconds=self._config.timeout,
            )
            if resp is None:
                return False, "Gemini returned no response"
            first = _first_json_value(resp, "ok", "ok.", "ok!", "ok?", "ok ")
            if first is False:
                return False, f"Unexpected probe reply: {resp.strip()[:120]!r}"
            return True, None
        except Exception as exc:
            return False, _public_error(exc)

    def generate(
        self,
        model: str,
        contents: Sequence[Dict[str, Any]],
        generation_config: Optional[Dict[str, Any]] = None,
        timeout_seconds: Optional[float] = None,
    ) -> Optional[str]:
        """
        Send a single generateContent request and return the text from the
        first candidate, or None if the response is unusable.
        """
        self._acquire()
        try:
            url = f"/models/{model}:generateContent"
            request_body: Dict[str, Any] = {"contents": list(contents)}
            if generation_config is not None:
                request_body["generationConfig"] = generation_config

            t = timeout_seconds if timeout_seconds is not None else self._config.timeout
            response = self._client.post(
                url,
                json=request_body,
                params={"key": self._config.api_key},
                timeout=httpx.Timeout(t),
            )
            if response.status_code == 401:
                raise _ApiKeyError("API key is invalid or not authorized")
            if response.status_code == 403:
                raise _ModelError("Model is not accessible for this account")
            if response.status_code == 429:
                raise _RateLimitError("Gemini rate limit reached")
            if response.status_code >= 500:
                raise _TransientError(f"Gemini server error {response.status_code}")
            body = response.json()
            candidate = _first_text_candidate(body)
            if candidate is None:
                return None
            return candidate
        finally:
            self._release()

    def close(self) -> None:
        try:
            self._client.close()
        except Exception:
            pass


def _first_text_candidate(body: Dict[str, Any]) -> Optional[str]:
    try:
        candidates = body.get("candidates") or []
        for candidate in candidates:
            parts = (candidate.get("content") or {}).get("parts") or []
            for part in parts:
                text = part.get("text")
                if isinstance(text, str) and text.strip():
                    return text
        usage = body.get("usageMetadata")
        if usage:
            logger.debug("Gemini usage: %s", usage)
        return None
    except Exception as exc:
        logger.debug("Failed to read Gemini candidate: %s", exc)
        return None


def _first_json_value(text: str, *expected: str) -> Any:
    """
    Safely extract the first JSON value from a string that may contain more
    text after it. This is used by the health probe, not by the structured
    comprehension path.
    """
    try:
        stripped = text.strip()
        if not stripped:
            return None
        if stripped[0] == "{":
            parsed = json.loads(stripped)
            return parsed
        if stripped[0] == '"':
            parsed = json.loads(stripped)
            return parsed
        if stripped[0].isdigit() or stripped[0] in "-":
            return json.loads(stripped)
        return stripped
    except Exception:
        return None


def _public_error(exc: BaseException) -> str:
    name = type(exc).__name__
    msg = str(exc).strip()
    safe = msg
    for token in ("api_key=", "key=", "Authorization", "Bearer "):
        safe = safe.replace(token, "[redacted]")
    if len(safe) > 240:
        safe = safe[:240]
    return f"{name}: {safe}"


class _GeminiError(Exception):
    pass


class _ApiKeyError(_GeminiError):
    pass


class _ModelError(_GeminiError):
    pass


class _RateLimitError(_GeminiError):
    pass


class _TransientError(_GeminiError):
    pass


class GeminiResponseUnavailable(_GeminiError):
    pass


@dataclass
class GroundedComprehendResult:
    raw: Optional[str] = None
    structured: Optional[Dict[str, Any]] = None
    structured_model: Optional[BaseModel] = None
    structured_valid: bool = False
    explanatory_text: Optional[str] = None
    fallback_used: bool = False
    model_used: str = "gemini"
    error: Optional[str] = None
    latency_ms: int = 0
    probe_ok: bool = False
    insufficient_text: bool = False
    truncated: bool = False


class GroundedComprehender:
    """
    Sends a well-structured comprehension prompt to Gemini, receives JSON,
    validates it against a Pydantic model, and returns a stable result object
    that the rest of the service can trust.

    Rules:
    - Never talks to Gemini for empty or clearly insufficient text.
    - Never merges or deletes requests.
    - Never fabricates missing fields; missing stays missing.
    - Wants reliable JSON; extracts a Pydantic model from that JSON.
    """

    def __init__(self, client: GeminiClient, structured_model: type[BaseModel]) -> None:
        self._client = client
        self._model = structured_model

    def run(self, text: str) -> GroundedComprehendResult:
        if not text.strip():
            return _empty_result()

        cfg = _env_config()
        if not cfg.api_key or len(cfg.api_key) < 10:
            return _unconfigured_result()

        if len(text) > cfg.max_input_chars:
            return _truncated_result()

        result = GroundedComprehendResult(model_used="gemini")
        result.raw, result.latency_ms = _timed(lambda: self._client.generate(
            model=self._client._config.model,
            contents=[{"role": "user", "parts": [{"text": _comprehension_prompt(text)}]}],
            generation_config=_comprehension_generation_config(),
            timeout_seconds=self._client._config.timeout,
        ))

        if result.raw is None:
            result.error = "Gemini returned no usable response"
            result.fallback_used = True
            return result

        return self._validate_result(result)

    def _validate_result(self, result: GroundedComprehendResult) -> GroundedComprehendResult:
        parsed = _safe_json(result.raw)
        if parsed is None:
            result.error = "Gemini response was not JSON"
            result.fallback_used = True
            return result

        try:
            model_instance = self._model.model_validate(parsed)
            result.structured_model = model_instance
            result.structured = model_instance.model_dump(mode="json")
            result.structured_valid = True
            result.explanatory_text = structured_explanatory_text(model_instance)
            return result
        except ValidationError as exc:
            result.error = _validation_error_explanatory(exc, parsed, result.raw)
            result.fallback_used = True
            return result


def _timed(fn) -> Tuple[Any, int]:
    start = time.monotonic()
    try:
        value = fn()
        return value, int((time.monotonic() - start) * 1000)
    except Exception as exc:
        raise exc


def _comprehension_generation_config() -> Dict[str, Any]:
    cfg = _env_config()
    max_output = max(8, int(cfg.max_output_tokens))
    return {
        "temperature": 0.0,
        "maxOutputTokens": max_output,
        "responseMimeType": "application/json",
    }


def _comprehension_prompt(text: str) -> str:
    example = (
        "{\"incident_type\":\"FLOOD\",\"incident_description\":\"Heavy rainfall\","
        "\"location\":null,\"affected_families\":35,\"affected_people\":null,"
        "\"requirements\":[{\"category\":\"FOOD\",\"item\":\"food packets\","
        "\"quantity\":100,\"unit\":\"packets\"},{\"category\":\"WATER\","
        "\"item\":\"drinking water\",\"quantity\":50,\"unit\":\"bottles\"}],"
        "\"urgency_indicators\":[\"urgently\"],\"missing_information\":[\"location\"],"
        "\"requires_human_review\":true}"
    )
    return (
        "Exact output example for a similar request:\n"
        + example
        + "\nNow produce ONLY a raw JSON object with the SAME keys and SAME null/integer/number rules for this request: "
        + text
    )


def structured_explanatory_text(model_instance: BaseModel) -> str:
    data = model_instance.model_dump(mode="json")
    lines: List[str] = []
    if data.get("incident_type"):
        lines.append(f"Incident: {data['incident_type']}.")
    else:
        lines.append("Incident type not clear.")
    if data.get("incident_description"):
        lines.append(f"Incident description: {data['incident_description']}.")
    if data.get("location"):
        lines.append(f"Location: {data['location']}.")
    if data.get("affected_families") is not None:
        lines.append(f"Affected families: {data['affected_families']}.")
    if data.get("affected_people") is not None:
        lines.append(f"Affected people: {data['affected_people']}.")
    if data.get("requirements"):
        described = []
        for r in data["requirements"]:
            if r.get("quantity") is not None:
                described.append(f"{r['quantity']:g} {r.get('unit') or ''} {r['category']}".strip())
            else:
                described.append(f"{r['category']} (quantity not stated)")
        lines.append("Requirements: " + "; ".join(described) + ".")
    else:
        lines.append("No resource requirement detected.")
    if data.get("urgency_indicators"):
        lines.append("Indicators: " + ", ".join(data["urgency_indicators"]) + ".")
    if data.get("missing_information"):
        lines.append("Missing: " + ", ".join(data["missing_information"]) + ".")
    if data.get("requires_human_review"):
        lines.append("Human review recommended.")
    return " ".join(lines)[:600]


def _validation_error_explanatory(
    exc: ValidationError, parsed: Any, raw: str
) -> str:
    messages = []
    for err in exc.errors():
        loc = ".".join(str(p) for p in err.get("loc", []))
        msg = err.get("msg", "invalid")
        messages.append(f"{loc}: {msg}")
    if len(messages) > 6:
        messages = messages[:6]
    snippet = raw.strip()
    if len(snippet) > 120:
        snippet = snippet[:120] + "..."
    return (
        "Gemini response was valid JSON but did not match the expected schema. "
        "Errors: " + "; ".join(messages) + f". Reply snippet: {snippet!r}"
    )


def _empty_result() -> GroundedComprehendResult:
    return GroundedComprehendResult(
        explanatory_text="Insufficient text for extraction.",
        insufficient_text=True,
        model_used="rules",
    )


def _unconfigured_result() -> GroundedComprehendResult:
    return GroundedComprehendResult(
        explanatory_text="Gemini API key is not configured. Rule-based extraction is used instead.",
        fallback_used=True,
        model_used="rules",
    )


def _truncated_result() -> GroundedComprehendResult:
    return GroundedComprehendResult(
        explanatory_text="Request text is too long for Gemini inference.",
        fallback_used=True,
        model_used="rules",
        truncated=True,
    )


def _safe_json(text: str) -> Optional[Any]:
    """Extract and parse the first complete JSON object from text."""
    start = text.find("{")
    if start == -1:
        return None
    depth = 0
    in_str = False
    escape = False
    for i, ch in enumerate(text[start:], start):
        if escape:
            escape = False
            continue
        if ch == "\\" and in_str:
            escape = True
            continue
        if ch == '"':
            in_str = not in_str
            continue
        if in_str:
            continue
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                try:
                    return json.loads(text[start:i + 1])
                except Exception:
                    return None
    return None
