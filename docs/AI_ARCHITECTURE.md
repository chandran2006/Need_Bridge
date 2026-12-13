# NeedBridge AI Architecture

This document describes the AI architecture in the NeedBridge AI service.

## 1. Overview

The AI service is a FastAPI application that helps NeedBridge understand emergency requests. It does not approve requests. It does not allocate resources. It recommends, extracts, classifies, and detects duplicate candidates.

Its job is to turn messy human text into structured information that the Spring Boot backend can validate.

## 2. Pipeline

The extraction pipeline is modular:

```
Emergency Request Text
       |
       v
Language Detection
       |
       v
Text Normalization
       |
       v
spaCy Preprocessing (when available)
       |
       v
Trained NER (when available)
       |
       v
Gemini Structured Extraction (when configured)
       |
       v
Deterministic Validation
       |
       v
Category Normalization
       |
       v
Duplicate Candidate Detection
       |
       v
Human Review if Required
       |
       v
Spring Boot Business Validation
       |
       v
Resource Matching
```

Not every request goes through every stage. The service degrades gracefully.

## 3. Gemini integration

Gemini is the optional primary extraction engine. It is used when:

- `GEMINI_API_KEY` is configured
- the configured model is reachable
- the response can be parsed and validated

The current default model is `gemini-3.5-flash-lite`.

The Gemini client:

- uses a shared `httpx` client
- enforces timeouts
- enforces basic rate limiting
- retries only a limited number of times
- never logs the API key
- treats 401, 403, 429, and 5xx responses distinctly

Gemini replies are validated with Pydantic through `GeminiExtractionRequestPayload`. If the reply is malformed or does not match the expected schema, the service falls back to deterministic extraction. It does not fabricate fields.

The health probe sends a tiny plain-text prompt and checks that the reply is usable. It does not assert more than a single successful exchange.

## 4. spaCy

spaCy is optional. When it is installed and configured, the service can load a trained model.

The configured model is `en_core_web_sm`.

This model provides:

- sentence segmentation
- trained English NER

It does not provide Tamil or Hindi NER. That limitation is documented in the AI status response and in the project audit.

If the trained model is missing, spaCy falls back to a blank English pipeline with a sentencizer only. In that state, NER is not reported as available.

## 5. Deterministic extraction

When Gemini is unavailable or the reply is unusable, the service falls back to deterministic rule-based extraction.

This backend:

- detects incident type from keywords
- extracts quantities, units, and resource categories from lexical patterns
- detects urgency from keyword lists
- detects affected families and people from numeric patterns
- detects explicit locations only when they are clearly stated
- reports missing information honestly

It never invents quantities, locations, or incident types that are not present in the text.

## 6. Multilingual support

The service supports English, Tamil, and Hindi.

Language detection is based on script ranges:

- Tamil script
- Devanagari script
- Latin script

When more than one script is present, the text is treated as mixed.

For Tamil and Hindi:

- Gemini structured extraction is the optional primary engine.
- Deterministic rules are the fallback.
- Human review is recommended more aggressively because extraction confidence is lower.

## 7. Duplicate detection

Duplicate detection is real, not a stub.

It can use:

- Sentence Transformers with `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2`
- A lexical Jaccard/containment fallback when the embedding model is not loaded

It compares one request text against backend-supplied candidates. It returns similarity scores, explanations, and a recommendation to review. It never merges or deletes requests.

## 8. Classification

Resource classification uses a hybrid approach:

1. Gemini structured classification when configured
2. Deterministic keyword matching
3. Semantic category hints when the embedding model is loaded
4. Human review for ambiguous cases

Unknown text is not randomly assigned to a category.

## 9. Health and status

The service exposes:

- `GET /health`
- `GET /ai/status`
- `GET /ai/capabilities`
- `POST /ai/test-connection`

The status endpoint reports:

- FastAPI status
- Gemini configuration
- Gemini connectivity
- Actual inference availability
- spaCy availability
- spaCy model name
- spaCy NER availability
- Sentence Transformer availability
- Active fallback modules
- Supported languages

It does not claim Gemini is connected just because a key exists. It does not claim NER is active when only a sentencizer is loaded.

## 10. Configuration

Key environment variables:

```
GEMINI_API_KEY=
GEMINI_MODEL=gemini-3.5-flash-lite
GEMINI_TIMEOUT_SECONDS=30
GEMINI_MAX_INPUT_CHARS=4000
GEMINI_MAX_RETRIES=2
AI_SPACY_ENABLED=true
AI_SPACY_MODEL=en_core_web_sm
AI_SEMANTIC_ENABLED=true
AI_SEMANTIC_MODEL=sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2
AI_DUPLICATE_THRESHOLD=0.55
```

## 11. Deployment note

The Dockerfile installs the spaCy model at build time with `python -m spacy download en_core_web_sm`. That step is required. Without it, the trained model is not available, and the service falls back to a blank pipeline with no NER.
