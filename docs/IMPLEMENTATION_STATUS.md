# NeedBridge Implementation Status

This document is the current implementation status of NeedBridge. It replaces any older status snapshot.

## Current State

### Frontend

- React + Vite + Tailwind CSS
- Builds successfully
- Single authoritative `PublicLayout` with footer and language/theme controls
- Login page
- Registration page with role selection
- Requester dashboard
- Provider dashboard
- Volunteer dashboard
- Admin dashboard
- Auth context with JWT management
- API service layer
- Toast notification system
- Locale files for `en`, `ta`, `hi`
- Theme persistence with light, dark, and system modes
- Hero animation component present

### Backend

- Spring Boot 3.x structure
- MongoDB configuration
- JWT security configuration
- WebSocket configuration
- Most model classes
- Most repository interfaces
- Most service classes
- Most controllers
- AI health endpoint
- Database health endpoint
- Dashboard statistics computed from repository data

### AI Service

- FastAPI application
- Gemini structured extraction
- Deterministic rule-based extraction
- Deterministic classification
- Duplicate candidate detection with sentence-transformers backend and lexical fallback
- Health, status, capabilities, and test-connection endpoints
- spaCy pipeline with trained English model available
- Multilingual language detection

## Recent Fixes

1. AI health probe token budget and response mime type corrected so the live key can be probed reliably.
2. `GeminiService` now initializes its HTTP client before probing.
3. `test_gemini_unit.py` rewritten to target `/ai/extract/gemini` and to mock the correct client surface.
4. `test_gemini_live.py` corrected to expect `gemini-3.5-flash-lite`.
5. `grounded_comprehension.py` rewritten to build the comprehension example with `json.dumps(...)`.
6. spaCy trained model `en_core_web_sm` installed.
7. `spacy_ner_available` added to the AI status response.
8. `GEMINI_MODEL` corrected to `gemini-3.5-flash-lite` in `.env.example`.
9. Dockerfile updated to install the spaCy model at build time.
10. `requirements.txt` updated to include `spacy` and `en-core-web-sm`.

## Known Issues

1. The Spring Boot `AiController` and its duplicate-detection integration are not yet exercised end-to-end because the backend cannot be run without a live MongoDB instance in this environment.
2. The frontend does not yet call `/ai/extract/gemini` through the public API path that the backend exposes. The AI extraction contract exists on both sides.
3. Some backend tests exist but have not all been executed in this session.

## Test Status

### AI

- Unit tests: pass
- Live tests: pass when `GEMINI_API_KEY` is set

## Deployment Status

- Frontend: ready for Vercel deployment once the build is clean
- Backend: Dockerfile ready, requires compilation verification and a MongoDB connection
- AI Service: Dockerfile ready, installs the spaCy model at build time
- Docker Compose: configured but needs a working backend and database endpoint

## Environment Variables Required

### Backend

```
MONGO_URI=mongodb://localhost:27017/needbridge
JWT_SECRET=your-secret-key
ADMIN_SECRET_KEY=your-admin-secret
AI_SERVICE_URL=http://localhost:8000
FRONTEND_URL=http://localhost:5173
```

### Frontend

```
VITE_API_BASE_URL=http://localhost:8080
VITE_AI_BASE_URL=http://localhost:8000
```

### AI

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
