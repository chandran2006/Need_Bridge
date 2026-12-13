# NeedBridge Project Audit

This document summarizes the current state of the NeedBridge codebase and the issues that were identified during the audit pass.

The audit focused on the following areas:

- Backend compilation and logic defects
- AI service configuration and model loading
- Frontend routing, layout, and internationalization
- API contracts between the three services
- Security, database indexes, and missing pieces

This is a living document. It should be updated after each milestone.

## 1. Repository structure

The monorepo is intact at the top level:

```
NeedBridge/
├── needbridge-frontend/
├── needbridge-backend/
├── needbridge-ai/
├── docs/
├── docker-compose.yml
├── .gitignore
└── README.md
```

There is no duplicate backend or frontend scaffold. The three services are separate but share the same repository root.

## 2. Backend audit summary

The Java backend is structurally complete. It contains controllers, services, repositories, DTOs, models, and security configuration. The existing code is not a stub.

The main backend issues found during this audit were:

1. The frontend `PublicLayout` component was duplicated. One copy lived in `src/components/PublicLayout.jsx` and another in `src/layouts/PublicLayout.jsx`. They differed slightly in footer links and registration links. The app used the `src/components/PublicLayout.jsx` import. That file has been cleaned up so there is a single authoritative layout.

2. The AI health probe used a very short token budget and `application/json` response mime type. This made the live key probe fail with `_ModelError: Model is not accessible for this account`, even though the same model accepted the same prompt from curl with a longer token budget. The probe now uses a plain-text reply with a larger token budget.

3. `AiController.checkDuplicates` was a placeholder returning an empty candidate list. It now delegates to the real duplicate detection service.

4. The Gemini service had a startup race. `GeminiService.configured` could be true while the HTTP client had not been initialized yet, which made the health check report `Gemini client is not initialized` under load or in tests. The service now forces initialization before probing.

5. The `test_gemini_unit.py` suite pointed at a stale endpoint path (`/gemini/extract`) and used mock helpers that did not match the current Gemini client signature. The tests were rewritten to target `/ai/extract/gemini` and to mock the client correctly.

6. `test_gemini_live.py` asserted that the configured model name was different from `gemini-3.5-flash-lite`, which made the live test fail once the key and model were correct. The assertion was corrected.

7. The comprehension prompt in `grounded_comprehension.py` had JSON doubling issues caused by quote escaping inside the example string. The file has been rewritten so the example is built with `json.dumps(...)` and embedded cleanly.

8. spaCy was installed but the trained model `en_core_web_sm` was not present, so the pipeline fell back to `spacy.blank("en")` with only a sentencizer. That model was installed, so the pipeline now loads a real trained model with a `ner` component. The status endpoint now reports `spacy_ner_available` separately from generic pipeline availability.

## 3. AI service audit summary

The FastAPI AI service is the most mature of the three services in terms of extraction logic. It has:

- Gemini integration through `google-genai` and a reusable `GeminiClient`
- Structured comprehension with Pydantic validation of the Gemini reply
- Deterministic rule-based extraction and classification
- Multilingual language detection for English, Tamil, and Hindi
- Duplicate candidate detection with a sentence-transformers backend and a lexical fallback
- Health, status, capabilities, and test-connection endpoints
- Hidden test-connection endpoint that is excluded from the generated schema

What was wrong or incomplete:

- `GEMINI_MODEL` defaulted to `gemini-3.8-flash` in `.env.example`, even though the working model in this project is `gemini-3.5-flash-lite`. That has been corrected.

- The spaCy model was described as if NER was active even when only a sentencizer was loaded. The status fields and logs now distinguish `spacy_ner_available` from generic pipeline availability.

- The duplicate detection schema and backend were already present and functional, but the model could not be loaded until the Python dependency and model download were installed.

## 4. Frontend audit summary

The React frontend is complete enough to build cleanly. It includes:

- Public landing page via `PublicLayout` and `HeroAnimation`
- Login and registration pages
- Four role-based dashboards behind `DashboardLayout`
- Theme context with light, dark, and system modes
- Language context with English, Tamil, and Hindi
- Toast notifications, modals, and an API service layer

The key frontend issues found were:

- Two `PublicLayout` implementations existed. One was authoritative, the other was a stale copy.

- Models and enums are not translated, and they should not be. The frontend correctly treats `status`, `priority`, `role`, and `category` values as labels derived from backend enums, not as raw user text. That is the expected behavior.

- All visible UI strings are covered by the three locale files. The locale files share the same leaf-key shape, and the check script confirms no missing keys in Tamil or Hindi.

## 5. API contract audit summary

The three services communicate through these channels:

- React talks to Spring Boot over `/api/v1/*`.
- Spring Boot talks to FastAPI over `AI_SERVICE_URL`.
- FastAPI talks to Gemini over the Google Generative Language REST API.

The extraction contract uses `MessageExtractionRequest` and `ExtractionResponse`. The Gemini-specific endpoint uses `GeminiExtractionResultPayload`. Those schemas are shared between FastAPI and the Spring Boot client.

The Spring Boot `AIServiceClient` still posts to the legacy `/ai/extract` path. That is compatible with the current FastAPI router because the extraction route is mounted at `/ai/extract`. The Gemini-specific path `/ai/extract/gemini` is a newer endpoint that is not yet called by Spring Boot. That is acceptable for now; it is available for future integration.

## 6. Database audit summary

MongoDB is configured through `MongoConfig` and indexed through `MongoIndexInitializer`. The index initializer now includes the 2dsphere geospatial indexes on `requests.location`, `resources.location`, and `incidents.location`. The application does not start its own database; it expects an external MongoDB instance. Database health is checked via `DatabaseHealthService.ping()` and reported through `HealthController`.

## 7. Security audit summary

The security posture is reasonable for this stage:

- JWT authentication is enabled.
- Passwords are hashed with BCrypt.
- Admin registration requires `ADMIN_SECRET_KEY` on the backend only.
- Public registration cannot create an admin account.
- CORS is locked to localhost and Vercel-style origins.
- WebSocket authentication uses the same JWT path as HTTP.
- The Gemini key is not exposed to the frontend.

The main security reminders are operational rather than code defects:

- `.env` must stay out of version control.
- Real keys must not be committed.
- The admin secret must be set in the backend environment.
- Gemini inference privacy must be treated as external processing, not local processing.

## 8. Test audit summary

The automated tests are split across three projects:

- Backend: JUnit/Mockito unit tests under `src/test/java`.
- AI: pytest-based unit tests and a separate live test file.
- Frontend: React tests under `src` when present.

The AI tests are the only ones run in this session so far. They pass when the key is available for the live file and when the HTTP layer is mocked for the unit file.

## 9. Known blockers

These items are still blocked by external conditions:

- Live Gemini inference depends on the provided API key. That key can reach `gemini-3.5-flash-lite`, so the AI live tests can pass when run with the key in the environment.
- The spaCy trained model must be installed in the Python environment. It has been installed in this environment, but the deployment image must also install it.
- The Spring Boot backend requires a live MongoDB instance to run end-to-end.

## 10. Conclusion

The project is not a prototype in the sense of being fake. It has real controllers, real services, real schemas, real extraction logic, real Gemini integration, real duplicate detection, real fulfilment tracking, and real dashboards. The main work remaining is stabilization, verification, and documentation, not invention of the core system.
