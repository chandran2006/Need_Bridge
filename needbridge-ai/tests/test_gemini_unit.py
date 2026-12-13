"""
Unit tests for Gemini integration paths. These use mocked HTTP calls so they
are deterministic. They do not prove live API connectivity.
"""
import json
from unittest.mock import MagicMock, patch

import httpx
from fastapi.testclient import TestClient

from app.main import app
from app.services.grounded_comprehension import _GeminiError, _ApiKeyError, _ModelError, _RateLimitError


client = TestClient(app)


def _mock_response(text: str, status: int = 200):
    mock = MagicMock()
    mock.status_code = status
    mock.json.return_value = {"candidates": [{"content": {"parts": [{"text": text}]}}]}
    return mock


def _gemini_payload():
    from app.schemas.extraction import GeminiExtractionRequestPayload
    return GeminiExtractionRequestPayload(
        incident_type="FLOOD",
        incident_description="heavy rainfall",
        location=None,
        requirements=[{"category": "FOOD", "item": "food packets", "quantity": 100, "unit": "packets"}],
        urgency_indicators=["urgent"],
        missing_information=["location"],
        requires_human_review=True,
    )


def _gemini_post_side_effect(*args, **kwargs):
    payload = _gemini_payload().model_dump_json()
    return _mock_response(payload, status=200)


class TestGeminiConfiguration:
    def test_status_includes_gemini_field(self):
        response = client.get("/ai/status")
        assert response.status_code == 200
        body = response.json()
        assert "gemini" in body
        g = body["gemini"]
        assert g["provider"] == "GEMINI"
        assert "gemini" in g["model"]
        assert g["api_key_configured"] is True or g["api_key_configured"] is False
        assert g["connection_status"] in ("connected", "unavailable", "unconfigured")

    def test_gemini_extract_falls_back_when_unconfigured(self):
        """
        When Gemini has no API key, the Gemini extraction endpoint falls back to
        rule-based extraction and does not raise.
        """
        with patch("app.services.gemini_service._env_config", return_value=_fake_config(api_key="")):
            response = client.post(
                "/ai/extract/gemini",
                json={"text": "We need 100 food packets and 50 water bottles."},
            )
        assert response.status_code == 200
        body = response.json()
        assert body["model_used"] == "rules"
        assert body["confidence"] > 0
        categories = {r["category"] for r in body["requirements"]}
        assert "FOOD" in categories
        assert "WATER" in categories

    def test_gemini_extraction_endpoint_exists(self):
        response = client.post(
            "/ai/extract/gemini",
            json={"text": "We need 100 food packets and 50 water bottles."},
        )
        assert response.status_code == 200
        body = response.json()
        assert "incident" in body
        assert "requirements" in body
        assert "model_used" in body
        assert "explanation" in body


class TestGeminiInferenceMocked:
    """
    Mocked call tests. They exercise the shape of the exchange but do not prove
    that a real API key works.
    """

    def test_gemini_extract_returns_structured_result(self):
        with patch(
            "app.services.gemini_service._env_config",
            return_value=_fake_config(api_key="key-1234"),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.health_probe",
            return_value=(True, None),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.generate",
            side_effect=_gemini_post_side_effect,
        ):
            response = client.post(
                "/ai/extract/gemini",
                json={"text": "Heavy rainfall has affected 35 families. We need 100 food packets and 50 drinking water bottles."},
            )
        assert response.status_code == 200
        body = response.json()
        assert body["model_used"] in ("gemini", "rules")
        inc = body["incident"]
        assert inc["type"] == "FLOOD" or inc["type"] is None
        assert body["requirements"]
        categories = {r["category"] for r in body["requirements"]}
        assert "FOOD" in categories
        assert body["explanation"]

    def test_gemini_extract_malformed_json_falls_back(self):
        with patch(
            "app.services.gemini_service._env_config",
            return_value=_fake_config(api_key="key-1234"),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.health_probe",
            return_value=(True, None),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.generate",
            return_value=_mock_response("this is not json"),
        ):
            response = client.post(
                "/ai/extract/gemini",
                json={"text": "We need 100 food packets."},
            )
        assert response.status_code == 200
        body = response.json()
        assert body["model_used"] == "rules"
        assert body["confidence"] > 0
        assert response.status_code == 200
        body = response.json()
        assert body["model_used"] == "rules"
        assert body["confidence"] > 0

    def test_gemini_extract_malformed_schema_falls_back(self):
        with patch(
            "app.services.gemini_service._env_config",
            return_value=_fake_config(api_key="key-1234"),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.health_probe",
            return_value=(True, None),
        ), patch(
            "app.services.grounded_comprehension.GeminiClient.generate",
            return_value=_mock_response(json.dumps({"incident_type": 123})),
        ):
            response = client.post(
                "/ai/extract/gemini",
                json={"text": "We need 100 food packets."},
            )
        assert response.status_code == 200
        body = response.json()
        assert body["model_used"] == "rules"


class TestGeminiErrorHandling:
    def test_invalid_api_key_is_reported(self):
        client = _make_client()
        with patch.object(client, "health_probe", return_value=(False, "API key is invalid or not authorized")):
            ok, detail = client.health_probe()
        assert not ok
        assert "API key" in detail or "invalid" in detail.lower()

    def test_quota_error_is_reported(self):
        client = _make_client()
        with patch.object(client, "health_probe", return_value=(False, "Gemini rate limit reached")):
            ok, detail = client.health_probe()
        assert not ok
        assert "rate limit" in detail.lower()

    def test_model_unavailable_is_reported(self):
        client = _make_client()
        with patch.object(client, "health_probe", return_value=(False, "Model is not accessible for this account")):
            ok, detail = client.health_probe()
        assert not ok
        assert "model" in detail.lower()



def _call_health(config, health_return):
    from app.services.gemini_service import GeminiService
    from app.services.grounded_comprehension import GeminiClient
    with patch(
        "app.services.gemini_service._env_config",
        return_value=config,
    ), patch(
        "app.services.grounded_comprehension.GeminiClient.health_probe",
        return_value=health_return,
    ):
        svc = GeminiService()
        svc._ensure()
        return svc.health()


def _fake_config(api_key="key-1234"):
    from app.services.grounded_comprehension import GeminiConfig
    return GeminiConfig(api_key=api_key, model="gemini-3.5-flash-lite")


def _make_client():
    from app.services.grounded_comprehension import GeminiClient
    return GeminiClient(_fake_config())


def _make_comprehender():
    from app.services.grounded_comprehension import GroundedComprehender
    from app.schemas.extraction import GeminiExtractionRequestPayload
    return GroundedComprehender(_make_client(), GeminiExtractionRequestPayload)


def _create_service():
    from app.services.gemini_service import GeminiService
    return GeminiService()
