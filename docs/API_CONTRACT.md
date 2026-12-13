# NeedBridge API Contract

This document describes the API contract between the three NeedBridge services.

## 1. Service boundaries

- React communicates only with Spring Boot.
- Spring Boot communicates with MongoDB.
- Spring Boot communicates with the private FastAPI AI service.
- FastAPI communicates with Gemini.
- FastAPI does not directly modify critical business records.

## 2. Frontend to backend

Base path: `/api/v1`

### Authentication

- `POST /api/v1/auth/register`
- `POST /api/v1/auth/admin-register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/logout`
- `GET /api/v1/auth/me`
- `PUT /api/v1/auth/profile`

### Requests

- `POST /api/v1/requests`
- `GET /api/v1/requests`
- `GET /api/v1/requests/{id}`
- `PUT /api/v1/requests/{id}`
- `PATCH /api/v1/requests/{id}/status`
- `GET /api/v1/requests/urgent`
- `GET /api/v1/requests/unfulfilled`
- `GET /api/v1/requests/{id}/history`

### Resources

- `POST /api/v1/resources`
- `GET /api/v1/resources`
- `GET /api/v1/resources/nearby`
- `GET /api/v1/resources/{id}`
- `PUT /api/v1/resources/{id}`
- `PATCH /api/v1/resources/{id}/availability`
- `GET /api/v1/resources/available`

### Matching and allocation

- `POST /api/v1/matching/run/{requestId}`
- `GET /api/v1/matching/{requestId}/candidates`
- `POST /api/v1/matching/allocations`
- `GET /api/v1/matching/allocations`

### Allocations

- `GET /api/v1/allocations/{id}`
- `PATCH /api/v1/allocations/{id}/accept`
- `PATCH /api/v1/allocations/{id}/reject`
- `PATCH /api/v1/allocations/{id}/dispatch`
- `PATCH /api/v1/allocations/{id}/complete`

### Fulfilments

- `GET /api/v1/fulfilments`
- `GET /api/v1/fulfilments/unfulfilled`
- `GET /api/v1/fulfilments/overdue`
- `POST /api/v1/fulfilments/{id}/confirm`

### Admin

- `GET /api/v1/admin/dashboard`
- `GET /api/v1/admin/users`
- `GET /api/v1/admin/incidents`
- `GET /api/v1/admin/requests`
- `GET /api/v1/admin/resources`
- `GET /api/v1/admin/analytics`
- `GET /api/v1/admin/audit-logs`
- `GET /api/v1/admin/escalations`
- `PATCH /api/v1/admin/requests/{id}/verify`
- `PATCH /api/v1/admin/duplicates/{id}/review`

### Health

- `GET /api/v1/health/db`

### AI client contract

Spring Boot calls the AI service at `AI_SERVICE_URL`. The current client posts to:

- `/ai/extract`

This is the legacy extraction path that remains compatible with the FastAPI router.

## 3. Backend to AI service

Base path: `AI_SERVICE_URL`

### Extraction

- `POST /ai/extract`
- `POST /ai/extract/gemini`
- `POST /ai/classify`
- `POST /ai/check-duplicates`

### System

- `GET /health`
- `GET /ai/status`
- `GET /ai/capabilities`
- `POST /ai/test-connection`
- `POST /ai/semantic/load`

## 4. Key request and response shapes

### MessageExtractionRequest

```json
{
  "text": "string",
  "title": "string",
  "description": "string",
  "category": "string",
  "requirements_text": "string"
}
```

### ExtractionResponse

```json
{
  "incident": "string",
  "affected_people": 0,
  "location": "string",
  "confidence": 0.0,
  "explanation": "string",
  "needs_review": true,
  "language": "en",
  "incident_details": {
    "type": "UNKNOWN",
    "description": "string",
    "location": "string",
    "date_time": "string",
    "confidence": 0.4,
    "evidence": []
  },
  "affected_population": {
    "families": 0,
    "people": 0,
    "evidence": []
  },
  "requirements": [
    {
      "category": "FOOD",
      "item": "food packets",
      "quantity": 100,
      "unit": "packets",
      "details": "string",
      "confidence": 0.0,
      "requires_review": true,
      "evidence": "string"
    }
  ],
  "urgency": "UNKNOWN",
  "urgency_indicators": [],
  "missing_information": [],
  "requires_human_review": true,
  "model_used": "rules"
}
```

### GeminiExtractionResultPayload

```json
{
  "incident": {
    "type": "FLOOD",
    "description": "string",
    "location": "string"
  },
  "affected_population": {
    "families": 35,
    "people": null
  },
  "requirements": [
    {
      "category": "FOOD",
      "item": "food packets",
      "quantity": 100,
      "unit": "packets",
      "requiresReview": true,
      "confidence": 0.7
    }
  ],
  "urgency_indicators": ["urgently"],
  "missing_information": ["location"],
  "requires_human_review": true,
  "model_used": "gemini",
  "explanation": "string",
  "confidence": 0.0,
  "needs_review": true
}
```

### DuplicateCheckRequest

```json
{
  "request_text": "string",
  "category": "string",
  "location": "string",
  "requester_id": "string",
  "candidates": [
    {
      "request_id": "string",
      "text": "string",
      "title": "string",
      "description": "string",
      "category": "string",
      "location": "string"
    }
  ],
  "threshold": 0.55
}
```

### DuplicateCheckResponse

```json
{
  "candidates": [
    {
      "request_id": "string",
      "similarity_score": 0.72,
      "similarity_explanation": "string",
      "review_recommendation": "review",
      "confidence": "high"
    }
  ],
  "explanation": "string",
  "threshold": 0.55,
  "model_used": "sentence-transformers",
  "semantic_model_loaded": true,
  "fallback_used": false
}
```

## 5. Important rules

- Backend enum values are not translated. They are returned as stable identifiers.
- The frontend renders human-readable labels for those identifiers using its own translations.
- AI responses are treated as untrusted input and validated with Pydantic.
- The AI service never merges or deletes requests.
- The AI service never reserves inventory or approves allocations.
- Gemini is optional. The backend and frontend must continue to work when it is unavailable.
- spaCy NER is only reported as available when a trained model with a `ner` component is loaded.
