import re
from typing import List, Optional

from app.schemas.extraction import IncidentInfo
from app.services.preprocessing import PreprocessedText

INCIDENT_KEYWORDS = {
    "FLOOD": ["flood", "flooding", "floods", "waterlogging", "water rise", "rising water", "heavy rain", "heavy rainfall", "rainfall", "வெள்ளம்", "வெள்ளப்பெருக்கு", "बाढ़", "बाढ", "भारी बारिश", "बारिश"],
    "FIRE": ["fire", "burning", "blaze", "flames", "wildfire", "தீ", "आग", "दहन"],
    "EARTHQUAKE": ["earthquake", "quake", "tremor", "seismic", "நிலநடுக்கம்", "भूकंप"],
    "STORM": ["storm", "cyclone", "hurricane", "typhoon", "tornado", "புயல்", "तूफान", "चक्रवात"],
    "DROUGHT": ["drought", "dry spell", "வறட்சி", "सूखा"],
    "CONFLICT": ["conflict", "war", "fighting", "armed", "bombing", "attack", "போர்", "மோதல்", "युद्ध", "संघर्ष", "हमला"],
    "DISPLACEMENT": ["displaced", "evacuated", "homeless", "இடம்பெயர்ந்த", "विस्थापित", "बेघर"],
    "HEALTH_EMERGENCY": ["disease outbreak", "epidemic", "pandemic", "outbreak", "நோய்", "தொற்று", "महामारी", "बीमारी", "प्रकोप"],
    "ACCIDENT": ["accident", "crash", "collision", "விபத்து", "दुर्घटना", "हादसा"],
}

LOCATION_SUFFIXES = r"(?:district|village|city|town|area|street|road|state|province|region|மாவட்டம்|ஊர்|நகரம்|பகுதி|தெரு|जिला|गांव|शहर|क्षेत्र|सड़क|राज्य)"

LOCATION_STOPWORDS = {
    "need", "needs", "urgent", "urgently", "help", "food", "water", "medicine",
    "shelter", "people", "families", "family", "affected", "relief", "emergency",
    "please", "we", "they", "our", "us", "the", "a", "an",
    "मदद", "जरूरत", "भोजन", "पानी", "दवा", "आश्रय", "लोग", "परिवार",
}

DATETIME_PATTERNS = [
    r"\b(?:today|yesterday|tomorrow|last night|this morning|this evening|tonight)\b",
    r"\b(?:since|from)\s+(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b",
    r"\b\d{1,2}[:.]\d{2}\s*(?:am|pm)?\b",
    r"\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b",
    r"\b(?:january|february|march|april|may|june|july|august|september|october|november|december)\s+\d{1,2}\b",
    r"(?:இன்று|நேற்று|நாளை|காலை|மாலை|இரவு)",
    r"(?:आज|कल|सुबह|शाम|रात|पिछली रात)",
]


def extract_location(text: str) -> Optional[str]:
    # Conservative: only explicit patterns. Never infer a location.
    for match in re.finditer(
        r"\b(?:in|at|near|from)\s+([A-Z][A-Za-z]+(?:\s+[A-Z][A-Za-z]+){0,2})\b",
        text,
    ):
        candidate = match.group(1).strip()
        if not _has_stopword(candidate):
            return candidate

    for match in re.finditer(
        r"\b([A-Za-z][A-Za-z]+(?:\s+[A-Za-z][A-Za-z]+){0,2})\s+" + LOCATION_SUFFIXES + r"\b",
        text,
        flags=re.IGNORECASE,
    ):
        candidate = match.group(1).strip()
        if not _has_stopword(candidate):
            return candidate

    for match in re.finditer(
        r"([\u0B80-\u0BFF]+(?:\s+[\u0B80-\u0BFF]+){0,2})\s*(?:மாவட்டம்|ஊர்|நகரம்|பகுதி|தெரு)",
        text,
    ):
        return match.group(1).strip()

    for match in re.finditer(
        r"([\u0900-\u0963\u0966-\u097F]+(?:\s+[\u0900-\u0963\u0966-\u097F]+){0,2})\s*(?:जिला|गांव|शहर|क्षेत्र|सड़क|राज्य)",
        text,
    ):
        return match.group(1).strip()

    return None


def extract_datetime(text: str) -> Optional[str]:
    for pattern in DATETIME_PATTERNS:
        match = re.search(pattern, text, flags=re.IGNORECASE)
        if match:
            return match.group(0).strip()
    return None


def extract_incident(pre: PreprocessedText) -> IncidentInfo:
    detected_type = "UNKNOWN"
    evidence: List[str] = []
    description = None

    for incident_type, keywords in INCIDENT_KEYWORDS.items():
        for keyword in keywords:
            if keyword.lower() in pre.lower:
                detected_type = incident_type
                evidence.append(keyword)
                for sentence in pre.sentences:
                    if keyword.lower() in sentence.lower():
                        description = sentence[:240]
                        break
                break
        if detected_type != "UNKNOWN":
            break

    if description is None and pre.sentences:
        description = pre.sentences[0][:240]

    location = extract_location(pre.normalized)
    date_time = extract_datetime(pre.normalized)
    confidence = 0.6 if detected_type != "UNKNOWN" else (0.2 if pre.normalized else 0.0)

    return IncidentInfo(
        type=detected_type,
        description=description,
        location=location,
        date_time=date_time,
        confidence=confidence,
        evidence=evidence,
    )


def _has_stopword(candidate: str) -> bool:
    return any(word.lower() in LOCATION_STOPWORDS for word in candidate.split())
