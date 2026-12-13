from typing import List, Tuple

CRITICAL_PHRASES = [
    "life threatening", "life-threatening", "dying", "unconscious", "not breathing",
    "heart attack", "stroke", "bleeding", "critical condition", "trapped", "no water",
    "no food", "no medicine", "உயிர்", "மூச்சு",
    "जान का खतरा", "बेहोश", "सांस नहीं", "फंसे हुए", "कोई पानी नहीं", "कोई खाना नहीं",
    "कोई दवा नहीं",
]

HIGH_PHRASES = [
    "urgent", "urgently", "emergency", "immediately", "asap", "right now",
    "need help now", "desperate", "stranded", "rescue", "evacuate",
    "since yesterday", "for two days", "உடனடி", "அவசரம்",
    "तुरंत", "आपातकाल", "आपात", "जल्दी", "फंस गए", "बचाव", "निकासी",
]

MEDIUM_PHRASES = [
    "need", "needs", "require", "requires", "request", "requesting", "please help",
    "தேவை", "உதவி", "चाहिए", "जरूरत", "मदद", "अनुरोध",
]

MEDICAL_INDICATORS = [
    "injured", "injury", "bleeding", "unconscious", "heart attack", "stroke",
    "breathing", "oxygen", "insulin", "pregnant", "labour", "fever", "infection",
    "घायल", "चोट", "खून", "बुखार", "गर्भवती", "ऑक्सीजन", "इंसुलिन", "बेहोश",
]

VULNERABLE_INDICATORS = [
    "children", "child", "infants", "infant", "babies", "baby", "elderly",
    "senior", "pregnant", "disabled", "sick", "alone", "குழந்தை", "முதியவர்",
    "கர்ப்பிணி", "बच्चे", "बच्चा", "शिशु", "बुजुर्ग", "वृद्ध", "बीमार", "विकलांग",
]

SHORTAGE_INDICATORS = [
    "shortage", "running out", "no food", "no water", "no medicine", "lack of",
    "empty", "depleted", "பற்றாக்குறை", "कमी", "खत्म", "समाप्त",
]


def extract_urgency(text: str) -> Tuple[str, List[str]]:
    lower = text.lower()
    indicators: List[str] = []
    level = "UNKNOWN"

    for phrase in CRITICAL_PHRASES:
        if phrase in lower:
            _add(indicators, phrase)
            level = "CRITICAL"

    for phrase in HIGH_PHRASES:
        if phrase in lower:
            _add(indicators, phrase)
            if level == "UNKNOWN":
                level = "HIGH"

    for phrase in MEDIUM_PHRASES:
        if phrase in lower:
            _add(indicators, phrase)
            if level == "UNKNOWN":
                level = "MEDIUM"

    for phrase in MEDICAL_INDICATORS:
        if phrase in lower:
            _add(indicators, phrase)
            if level in ("UNKNOWN", "MEDIUM"):
                level = "HIGH"

    for phrase in VULNERABLE_INDICATORS:
        if phrase in lower:
            _add(indicators, phrase)
            if level == "UNKNOWN":
                level = "MEDIUM"

    for phrase in SHORTAGE_INDICATORS:
        if phrase in lower:
            _add(indicators, phrase)
            if level in ("UNKNOWN", "MEDIUM"):
                level = "HIGH"

    if level in ("CRITICAL", "HIGH"):
        strong = (
            set(CRITICAL_PHRASES)
            | set(HIGH_PHRASES)
            | set(MEDICAL_INDICATORS)
            | set(VULNERABLE_INDICATORS)
            | set(SHORTAGE_INDICATORS)
        )
        indicators = [item for item in indicators if item in strong]

    return level, _dedupe_substrings(indicators)[:15]


def _add(indicators: List[str], phrase: str) -> None:
    if phrase not in indicators:
        indicators.append(phrase)


def _dedupe_substrings(indicators: List[str]) -> List[str]:
    result: List[str] = []
    for item in sorted(indicators, key=len, reverse=True):
        if not any(item in other for other in result):
            result.append(item)
    return result
