from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_endpoint():
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "ok"
    assert body["service"] == "needbridge-ai"


def test_status_endpoint():
    response = client.get("/ai/status")
    assert response.status_code == 200
    body = response.json()
    assert "semantic_model_loaded" in body
    assert "spacy_model_loaded" in body
    assert "duplicate_detection_backend" in body
    assert "features" in body
    assert {"en", "ta", "hi"}.issubset(set(body["language_support"]))


def test_capabilities_endpoint():
    response = client.get("/ai/capabilities")
    assert response.status_code == 200
    assert "FOOD" in response.json()["categories"]


def test_extract_endpoint_accepts_text_field():
    response = client.post(
        "/ai/extract",
        json={"text": "We need 100 food packets and 50 water bottles."},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["confidence"] > 0
    assert body["explanation"]
    categories = {item["category"] for item in body["requirements"]}
    assert "FOOD" in categories
    assert "WATER" in categories


def test_extract_endpoint_keeps_spring_payload():
    response = client.post(
        "/ai/extract",
        json={
            "title": "Flood relief",
            "description": "We need 100 food packets.",
            "category": "FOOD",
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert "confidence" in body
    assert "explanation" in body


def test_classify_endpoint():
    response = client.post("/ai/classify", json={"text": "We need drinking water."})
    assert response.status_code == 200
    assert response.json()["category"] == "WATER"


def test_duplicate_endpoint_without_candidates():
    response = client.post(
        "/ai/check-duplicates",
        json={"request_text": "We need food."},
    )
    assert response.status_code == 200
    body = response.json()
    assert body["candidates"] == []
    assert body["model_used"] == "none"
    assert "backend" in body["explanation"].lower()


def test_duplicate_endpoint_with_candidates():
    response = client.post(
        "/ai/check-duplicates",
        json={
            "request_text": "We need 100 food packets.",
            "candidates": [
                {"request_id": "req-1", "text": "We need 100 food packets."}
            ],
        },
    )
    assert response.status_code == 200
    body = response.json()
    assert body["candidates"]
    assert body["candidates"][0]["request_id"] == "req-1"
    assert body["candidates"][0]["review_recommendation"] == "review"


def test_invalid_payload_is_rejected():
    response = client.post("/ai/extract", json={"title": {"bad": "object"}})
    assert response.status_code == 422


def test_missing_body_is_rejected():
    response = client.post("/ai/extract")
    assert response.status_code == 422
