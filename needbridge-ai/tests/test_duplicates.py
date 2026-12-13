from app.schemas.extraction import DuplicateCandidateInput, DuplicateCheckRequest
from app.services.duplicate_matcher import check_duplicates


def _candidate(request_id, text, category=None, location=None):
    return DuplicateCandidateInput(
        request_id=request_id,
        text=text,
        category=category,
        location=location,
    )


def test_no_candidates_makes_no_comparison():
    response = check_duplicates(
        DuplicateCheckRequest(request_text="We need 100 food packets.")
    )
    assert response.candidates == []
    assert response.model_used == "none"
    assert "backend" in response.explanation.lower()


def test_identical_request_is_a_candidate():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="We need 100 food packets in Chennai.",
            candidates=[
                _candidate("req-1", "We need 100 food packets in Chennai."),
            ],
        )
    )
    assert response.candidates
    candidate = response.candidates[0]
    assert candidate.request_id == "req-1"
    assert candidate.similarity_score >= 0.55
    assert candidate.review_recommendation == "review"
    assert candidate.review_recommendation != "merge"
    assert candidate.confidence in ("low", "medium", "high")


def test_unrelated_request_is_not_a_candidate():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="We need 100 food packets.",
            candidates=[
                _candidate("req-2", "The weather is sunny today."),
            ],
        )
    )
    assert response.candidates == []


def test_similar_wording_is_a_candidate():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="Urgent need for drinking water and food packets.",
            candidates=[
                _candidate(
                    "req-3",
                    "Urgent need for drinking water and food packets.",
                ),
            ],
        )
    )
    assert response.candidates
    assert response.candidates[0].review_recommendation == "review"


def test_multilingual_paraphrase_uses_semantic_model_when_loaded():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="We need food and water.",
            candidates=[
                _candidate("req-4", "हमें भोजन और पानी चाहिए।"),
            ],
        )
    )
    assert response.explanation
    assert "never merges" in response.explanation.lower()
    if response.model_used == "sentence-transformers":
        assert response.candidates, response.explanation


def test_threshold_filters_low_scores():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="We need 100 food packets.",
            candidates=[
                _candidate("req-5", "We need clean water."),
            ],
            threshold=0.99,
        )
    )
    assert response.threshold == 0.99
    assert response.candidates == []


def test_category_and_location_are_reported():
    response = check_duplicates(
        DuplicateCheckRequest(
            request_text="We need 100 food packets in Chennai.",
            category="FOOD",
            location="Chennai",
            candidates=[
                _candidate(
                    "req-6",
                    "We need 100 food packets in Chennai.",
                    category="FOOD",
                    location="Chennai",
                ),
            ],
        )
    )
    assert response.candidates
    explanation = response.candidates[0].similarity_explanation
    assert "Same category" in explanation
    assert "Same location" in explanation
