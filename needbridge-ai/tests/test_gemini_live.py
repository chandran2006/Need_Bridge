"""
Live LLM tests. Do not import these by default on a headless check.
Use:
    .venv/Scripts/python.exe -m pytest tests/test_gemini_live.py -q
"""
import os
import pytest

from app.services.gemini_service import gemini_service


@pytest.fixture(autouse=True)
def _require_key():
    key = os.getenv("GEMINI_API_KEY")
    if not key:
        pytest.skip("GEMINI_API_KEY not set")
    if len(key) < 10:
        pytest.skip("GEMINI_API_KEY looks invalid")


@pytest.fixture(autouse=True)
def _require_live_connection():
    ok, detail = gemini_service.health()
    if not ok:
        pytest.skip(f"Gemini not reachable: {detail}")


def test_gemini_service_is_configured():
    assert gemini_service.configured
    assert gemini_service.model_name
    assert gemini_service.model_name == "gemini-3.5-flash-lite"
    assert gemini_service.model_name != "gemini-3.8-flash"


def test_gemini_health_probe():
    ok, detail = gemini_service.health()
    assert ok, detail
    assert detail is None


def test_gemini_comprehension_short():
    text = "We urgently need 100 food packets and 50 drinking water bottles."
    result = gemini_service.comprehend(text)
    assert result.model_used == "gemini"
    assert result.structured_valid
    assert result.structured is not None
    data = result.structured
    assert data.get("requirements")
    reqs = data["requirements"]
    assert len(reqs) >= 1
    categories = {r.get("category") for r in reqs if r.get("category")}
    assert "FOOD" in categories or "WATER" in categories
    assert "location" in (data.get("missing_information") or [])
    assert result.explanatory_text
    assert result.latency_ms >= 0


def test_gemini_multilingual_hindi():
    text = "हमें 100 खाद्य किट और 50 पानी की बोतलें चाहिए।"
    result = gemini_service.comprehend(text)
    assert result.model_used == "gemini"
    assert result.structured_valid
    data = result.structured
    assert data.get("requirements")
    reqs = data["requirements"]
    categories = {r.get("category") for r in reqs if r.get("category")}
    assert "FOOD" in categories or "WATER" in categories


def test_gemini_multilingual_tamil():
    text = "வெள்ளம். 50 குடும்பங்களுக்கு 100 உணவுப் பொட்டலங்கள் தேவை."
    result = gemini_service.comprehend(text)
    assert result.model_used == "gemini"
    assert result.structured_valid
    data = result.structured
    assert data.get("requirements")
    reqs = data["requirements"]
    categories = {r.get("category") for r in reqs if r.get("category")}
    assert "FOOD" in categories


def test_gemini_missing_location():
    text = "We need 100 food packets."
    result = gemini_service.comprehend(text)
    assert result.model_used == "gemini"
    data = result.structured
    assert data.get("location") is None
    miss = data.get("missing_information") or []
    assert "location" in miss


def test_gemini_missing_quantity():
    text = "We need food and water."
    result = gemini_service.comprehend(text)
    assert result.model_used == "gemini"
    data = result.structured
    reqs = data.get("requirements") or []
    assert all(
        r.get("quantity") is None for r in reqs if r.get("category") in ("FOOD", "WATER")
    )


def test_gemini_extraction_endpoint_uses_live_key():
    from fastapi.testclient import TestClient
    from app.main import app
    client = TestClient(app)
    response = client.post(
        "/ai/extract/gemini",
        json={"text": "Heavy rainfall has affected 35 families. We urgently need 100 food packets and 50 drinking water bottles."},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["model_used"] in ("gemini", "rules")
    assert body["confidence"] > 0
    assert body["explanation"]
    inc = body["incident"]
    assert inc["type"] == "FLOOD" or inc["type"] is None
