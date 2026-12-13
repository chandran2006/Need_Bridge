import re
from dataclasses import dataclass
from typing import List

from app.services.nlp import spacy_pipeline

TAMIL_RANGE = re.compile(r"[\u0B80-\u0BFF]")
DEVANAGARI_RANGE = re.compile(r"[\u0900-\u097F]")
LATIN_RANGE = re.compile(r"[A-Za-z]")
WHITESPACE = re.compile(r"\s+")


@dataclass
class PreprocessedText:
    original: str
    normalized: str
    lower: str
    language: str
    sentences: List[str]
    clauses: List[str]


def detect_language(text: str) -> str:
    has_tamil = bool(TAMIL_RANGE.search(text))
    has_devanagari = bool(DEVANAGARI_RANGE.search(text))
    has_latin = bool(LATIN_RANGE.search(text))

    scripts = sum([has_tamil, has_devanagari, has_latin])
    if scripts > 1:
        return "mixed"
    if has_tamil:
        return "ta"
    if has_devanagari:
        return "hi"
    return "en"


def normalize(text: str) -> str:
    return WHITESPACE.sub(" ", text or "").strip()


def split_sentences(text: str) -> List[str]:
    # Supports English punctuation and the Devanagari danda.
    parts = re.split(r"(?<=[.!?।॥])\s+|\n+", text)
    return [part.strip() for part in parts if part.strip()]


def split_clauses(text: str) -> List[str]:
    # Do not split decimals such as "5.5 kg".
    parts = re.split(
        r"[,;!?।]\s*|(?<!\d)\.(?!\d)\s*|\s+(?:and|மற்றும்|और|तथा)\s+",
        text,
        flags=re.IGNORECASE,
    )
    return [part.strip() for part in parts if part.strip()]


def preprocess(text: str) -> PreprocessedText:
    original = text or ""
    normalized = normalize(original)
    sentences = spacy_pipeline.segment_sentences(normalized) or split_sentences(normalized)
    return PreprocessedText(
        original=original,
        normalized=normalized,
        lower=normalized.lower(),
        language=detect_language(normalized),
        sentences=sentences,
        clauses=split_clauses(normalized),
    )
