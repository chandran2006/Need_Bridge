from app.services.pipeline import extract_text


def test_hindi_food_requirement():
    result = extract_text("हमें 100 खाद्य किट चाहिए।")
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert food, result.requirements
    assert food[0].quantity == 100


def test_hindi_water_requirement():
    result = extract_text("हमें 50 पानी की बोतलें चाहिए।")
    water = [item for item in result.requirements if item.category == "WATER"]
    assert water, result.requirements
    assert water[0].quantity == 50


def test_hindi_multiple_requirements():
    result = extract_text("हमें 50 पानी की बोतलें और 20 खाद्य किट चाहिए।")
    categories = {item.category for item in result.requirements}
    assert "WATER" in categories
    assert "FOOD" in categories
    assert len(result.requirements) == 2


def test_hindi_medicine_requirement():
    result = extract_text("हमें 20 दवाइयाँ चाहिए।")
    medicine = [item for item in result.requirements if item.category == "MEDICINE"]
    assert medicine, result.requirements
    assert medicine[0].quantity == 20


def test_hindi_missing_quantity_is_not_invented():
    result = extract_text("हमें भोजन और पानी चाहिए।")
    assert len(result.requirements) >= 2
    assert all(item.quantity is None for item in result.requirements)


def test_hindi_language_detection():
    result = extract_text("हमें 10 खाद्य किट चाहिए।")
    assert result.language == "hi"
    assert result.requires_human_review is True


def test_hindi_incident_and_urgency():
    result = extract_text("बाढ़ में लोग फंसे हैं, तुरंत मदद चाहिए।")
    assert result.incident == "FLOOD"
    assert result.urgency in ("HIGH", "CRITICAL")
    assert result.urgency_indicators


def test_hindi_incident_location():
    result = extract_text("पटना जिला में बाढ़ है, 20 खाद्य किट चाहिए।")
    assert result.incident_details.location == "पटना"


def test_hindi_location_after_sentence_break():
    result = extract_text("तुरंत मदद चाहिए। पटना जिला में बाढ़ है।")
    assert result.incident_details.location == "पटना"


def test_hindi_population_is_not_resource_quantity():
    result = extract_text("50 परिवारों को 100 खाद्य किट चाहिए।")
    assert result.affected_population.families == 50
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert food
    assert food[0].quantity == 100


def test_tamil_incident_and_language():
    result = extract_text("வெள்ளம். 50 குடும்பங்களுக்கு 100 உணவுப் பொட்டலங்கள் தேவை.")
    assert result.incident == "FLOOD"
    assert result.affected_population.families == 50
    assert result.language == "ta"
