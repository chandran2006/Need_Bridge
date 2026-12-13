import re
from dataclasses import dataclass
from typing import List, Optional, Tuple

CATEGORY_KEYWORDS = {
    "FOOD": [
        "food packets", "packed food", "cooked food", "baby food", "food", "meals",
        "meal", "rice", "bread", "rations", "groceries", "milk powder",
        "உணவுப் பொட்டலங்கள்", "உணவு", "அரிசி", "மாவு",
        "खाना", "भोजन", "चावल", "रोटी", "खाद्य सामग्री", "खाद्य किट", "दूध",
    ],
    "WATER": [
        "drinking water", "water bottles", "bottled water", "clean water", "water",
        "குடிநீர்", "தண்ணீர் பாட்டில்கள்", "தண்ணீர்",
        "पीने का पानी", "पानी की बोतलें", "साफ पानी", "पानी",
    ],
    "MEDICINE": [
        "medical kits", "medical kit", "first aid", "medicines", "medicine",
        "medication", "tablets", "tablet", "pills", "insulin", "oxygen",
        "மருந்து", "மாத்திரை",
        "दवा", "दवाइयाँ", "दवाई", "गोली", "चिकित्सा किट", "ऑक्सीजन", "इंसुलिन",
    ],
    "SHELTER": [
        "sleeping bags", "temporary shelter", "shelter", "tents", "tent",
        "blankets", "blanket", "bedding", "mats", "mat", "roof", "accommodation",
        "தங்குமிடம்", "கூடாரம்", "போர்வை",
        "आश्रय", "तंबू", "कंबल", "चादर", "बिस्तर",
    ],
    "TRANSPORTATION": [
        "transportation", "transport", "vehicle", "truck", "van", "bus", "car",
        "boat", "ambulance", "pickup", "evacuation",
        "வாகனம்", "பேருந்து", "ஆம்புலன்ஸ்",
        "परिवहन", "वाहन", "ट्रक", "बस", "नाव", "एम्बुलेंस", "निकासी",
    ],
    "OTHER": [
        "baby supplies", "sanitary", "hygiene", "diapers", "clothes", "clothing",
        "soap", "cooking", "stove", "fuel", "generator", "flashlight", "torch",
        "rope", "tools", "துணி", "சோப்பு", "டயப்பர்",
        "कपड़े", "साबुन", "स्वच्छता", "डायपर", "रसोई", "टॉर्च", "रस्सी", "औजार",
    ],
}

KEYWORD_INDEX = sorted(
    [(keyword.lower(), category) for category, keywords in CATEGORY_KEYWORDS.items() for keyword in keywords],
    key=lambda pair: len(pair[0]),
    reverse=True,
)

POPULATION_UNITS = {
    "family", "families", "household", "households", "people", "person", "persons",
    "individuals", "residents", "children", "women", "men", "குடும்பங்கள்", "மக்கள்", "பேர்",
    "परिवार", "परिवारों", "लोग", "व्यक्ति", "व्यक्तियों", "निवासी", "बच्चे",
    "महिलाएं", "पुरुष",
}

NON_RESOURCE_GAP_WORDS = POPULATION_UNITS | {
    "need", "needs", "needed", "require", "requires", "required", "want", "wants",
    "request", "requesting", "affected", "displaced", "evacuated", "trapped",
    "stranded", "urgent", "urgently", "help", "assistance", "தேவை", "தேவையான",
    "உள்ள", "உள்ளனர்",
    "चाहिए", "जरूरत", "आवश्यक", "मदद", "प्रभावित", "विस्थापित", "फंसे",
    "तुरंत", "अनुरोध",
}

UNIT_WORDS = {
    "packet", "packets", "pack", "packs", "bottle", "bottles", "litre", "litres",
    "liter", "liters", "l", "kg", "kgs", "kilogram", "kilograms", "kit", "kits",
    "blanket", "blankets", "tent", "tents", "meal", "meals", "bag", "bags", "box",
    "boxes", "container", "containers", "unit", "units", "tablet", "tablets",
    "dose", "doses", "bed", "beds", "room", "rooms", "piece", "pieces", "set",
    "sets", "can", "cans", "sachet", "sachets", "பொட்டலங்கள்", "பாட்டில்கள்",
    "லிட்டர்", "கிலோ", "கிட்",
    "पैकेट", "बोतल", "बोतलें", "लीटर", "किलो", "किट", "कंबल", "तंबू", "थैला",
    "बॉक्स", "डिब्बा", "गोली", "खुराक", "सेट", "पीस",
}


@dataclass
class ResourceMatch:
    category: str
    item: str
    quantity: Optional[float]
    unit: Optional[str]
    evidence: str
    confidence: float
    requires_review: bool


def extract_requirements(text: str, clauses: Optional[List[str]] = None) -> List[ResourceMatch]:
    clauses = clauses or [text]
    seen = {}
    for clause in clauses:
        for match in extract_from_clause(clause):
            key = (match.category, match.item.lower())
            existing = seen.get(key)
            if existing is None:
                seen[key] = match
                continue
            conflict = (
                existing.quantity is not None
                and match.quantity is not None
                and existing.quantity != match.quantity
            )
            if _better(match, existing):
                match.requires_review = match.requires_review or existing.requires_review or conflict
                seen[key] = match
            else:
                existing.requires_review = existing.requires_review or conflict
    results = list(seen.values())
    results.sort(key=lambda item: (item.category, item.item.lower()))
    return results[:20]


def extract_from_clause(clause: str) -> List[ResourceMatch]:
    lower = clause.lower()
    selected = []
    occupied: List[Tuple[int, int]] = []

    for keyword, category in KEYWORD_INDEX:
        for span in _find_spans(lower, keyword):
            if any(_overlaps(span, other) for other in occupied):
                continue
            occupied.append(span)
            selected.append((span, keyword, category))

    results = []
    for (start, end), _, category in selected:
        quantity, unit = _find_quantity_near(clause, start, end)
        item = clause[start:end].strip()

        confidence = 0.55
        if quantity is not None:
            confidence += 0.15
        if unit is not None:
            confidence += 0.05
        if len(item.split()) > 1:
            confidence += 0.05
        confidence = round(min(0.85, confidence), 2)
        requires_review = quantity is None or confidence < 0.6

        results.append(
            ResourceMatch(
                category=category,
                item=item,
                quantity=quantity,
                unit=unit,
                evidence=clause[:240],
                confidence=confidence,
                requires_review=requires_review,
            )
        )
    return results


def _find_quantity_near(clause: str, keyword_start: int, keyword_end: int) -> Tuple[Optional[float], Optional[str]]:
    candidates = []

    for match in re.finditer(r"(?<![\w.])(\d+(?:\.\d+)?)(?![\w.])", clause):
        number_start, number_end = match.span()
        value = float(match.group(1))

        if number_start >= keyword_start:
            gap = clause[keyword_end:number_start]
            gap_words = _words(gap)
            if any(word in NON_RESOURCE_GAP_WORDS for word in gap_words):
                continue
            if len(gap_words) > 3:
                continue
            unit = _resolve_unit(gap_words, clause, number_end, clause[keyword_start:keyword_end])
            distance = number_start - keyword_end
        else:
            gap = clause[number_end:keyword_start]
            gap_words = _words(gap)
            if gap_words and gap_words[0] in POPULATION_UNITS:
                continue
            if any(word in NON_RESOURCE_GAP_WORDS for word in gap_words):
                continue
            if len(gap_words) > 3:
                continue
            unit = _resolve_unit(gap_words, clause, number_end, clause[keyword_start:keyword_end])
            distance = keyword_start - number_end

        candidates.append((distance, value, unit))

    if not candidates:
        return None, _unit_from_keyword(clause[keyword_start:keyword_end])

    candidates.sort(key=lambda candidate: candidate[0])
    _, value, unit = candidates[0]
    return value, unit


def _resolve_unit(
    gap_words: List[str],
    clause: str,
    number_end: int,
    keyword: str,
) -> Optional[str]:
    if gap_words and gap_words[0] in UNIT_WORDS:
        return gap_words[0]
    after = _word_after(clause, number_end)
    if after in UNIT_WORDS:
        return after
    return _unit_from_keyword(keyword)


def _unit_from_keyword(keyword: str) -> Optional[str]:
    words = _words(keyword)
    if words and words[-1] in UNIT_WORDS:
        return words[-1]
    return None


def _word_after(text: str, position: int) -> Optional[str]:
    match = re.match(r"\s*([A-Za-z\u0B80-\u0BFF\u0900-\u097F]+)", text[position:])
    return match.group(1).lower() if match else None


def _words(text: str) -> List[str]:
    return re.findall(r"[A-Za-z\u0B80-\u0BFF\u0900-\u097F]+", text.lower())


def _find_spans(text_lower: str, keyword: str) -> List[Tuple[int, int]]:
    spans = []
    start = 0
    while True:
        index = text_lower.find(keyword, start)
        if index == -1:
            break
        spans.append((index, index + len(keyword)))
        start = index + len(keyword)
    return spans


def _overlaps(first: Tuple[int, int], second: Tuple[int, int]) -> bool:
    return first[0] < second[1] and second[0] < first[1]


def _better(candidate: ResourceMatch, existing: ResourceMatch) -> bool:
    if (candidate.quantity is None) != (existing.quantity is None):
        return candidate.quantity is not None
    return candidate.confidence > existing.confidence
