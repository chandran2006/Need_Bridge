from app.services.pipeline import extract_text


def test_food_requirement():
    result = extract_text("We urgently need 100 food packets.")
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert food
    assert food[0].quantity == 100
    assert food[0].unit == "packets"


def test_water_requirement():
    result = extract_text("We need 50 water bottles.")
    water = [item for item in result.requirements if item.category == "WATER"]
    assert water
    assert water[0].quantity == 50
    assert water[0].unit == "bottles"


def test_medicine_requirement():
    result = extract_text("Need 5 medical kits and medicines.")
    medicine = [item for item in result.requirements if item.category == "MEDICINE"]
    assert medicine
    kits = [item for item in medicine if item.quantity == 5]
    assert kits
    assert kits[0].unit == "kits"


def test_multiple_requirements():
    result = extract_text("We need 100 food packets and 50 water bottles.")
    categories = {item.category for item in result.requirements}
    assert "FOOD" in categories
    assert "WATER" in categories
    assert len(result.requirements) == 2


def test_affected_families_are_not_resource_quantity():
    result = extract_text("50 families need 100 food packets.")
    assert result.affected_population.families == 50
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert food
    assert food[0].quantity == 100
    assert food[0].quantity != 50


def test_missing_quantity_is_not_invented():
    result = extract_text("We need food and water.")
    assert len(result.requirements) >= 2
    assert all(item.quantity is None for item in result.requirements)


def test_missing_location():
    result = extract_text("We need 10 food packets.")
    assert result.incident_details.location is None
    assert "location" in result.missing_information


def test_urgency_extraction():
    result = extract_text("Urgent! People are trapped and injured.")
    assert result.urgency in ("HIGH", "CRITICAL")
    assert result.urgency_indicators


def test_empty_input():
    result = extract_text("")
    assert result.requirements == []
    assert result.requires_human_review is True
    assert result.confidence == 0.0


def test_ambiguous_input():
    result = extract_text("We need help.")
    assert result.requirements == []
    assert "resource_details" in result.missing_information


def test_no_invented_quantity_for_blankets():
    result = extract_text("We need blankets for the children.")
    blankets = [item for item in result.requirements if item.category == "SHELTER"]
    assert blankets
    assert blankets[0].quantity is None


def test_tamil_food_requirement():
    result = extract_text("100 உணவுப் பொட்டலங்கள் தேவை")
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert food, result.requirements
    assert food[0].quantity == 100


def test_mixed_tamil_english():
    result = extract_text("Flood in Chennai. 100 food packets and 50 தண்ணீர் பாட்டில்கள்.")
    assert result.language == "mixed"
    categories = {item.category for item in result.requirements}
    assert "FOOD" in categories
    assert "WATER" in categories


def test_long_description():
    text = "We need 100 food packets and 50 water bottles. " * 200
    result = extract_text(text)
    assert len(result.requirements) >= 2
    assert len(result.requirements) <= 20


def test_duplicate_requirements_are_removed():
    result = extract_text("100 food packets and 100 food packets")
    food = [item for item in result.requirements if item.category == "FOOD"]
    assert len(food) == 1


def test_location_is_extracted_only_when_explicit():
    result = extract_text("Flood in Chennai. We need 10 food packets.")
    assert result.incident_details.location == "Chennai"

    no_location = extract_text("We need 10 food packets.")
    assert no_location.incident_details.location is None
