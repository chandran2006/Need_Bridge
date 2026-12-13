# NeedBridge Testing Report

This document records the test results observed during this improvement pass.

## 1. AI tests

### Unit tests

- File: `needbridge-ai/tests/test_gemini_unit.py`
- Environment: mocked HTTP layer
- Result: 9 passed, 0 failed, 0 skipped

These tests cover:

- Status endpoint includes the Gemini field
- Extraction falls back when Gemini is unconfigured
- Extraction endpoint exists
- Mocked structured extraction returns a validated Gemini result
- Malformed JSON falls back
- Malformed schema falls back
- Invalid API key is reported
- Rate limit errors are reported
- Model unavailable errors are reported

### Live tests

- File: `needbridge-ai/tests/test_gemini_live.py`
- Environment: live Gemini key in environment
- Result: 8 passed, 0 failed, 0 skipped

These tests cover:

- Gemini service configuration
- Live health probe
- Short English comprehension
- Hindi comprehension
- Tamil comprehension
- Missing location detection
- Missing quantity detection
- Extraction endpoint with live key

The live tests are skipped when the key is not set or when the health probe fails. They are not run in the default unit-test suite.

## 2. Backend tests

Backend tests exist under `needbridge-backend/src/test/java`. They include:

- `RequestServiceTest`
- `FulfilmentServiceTest`
- `PriorityAssessmentServiceTest`
- `DuplicateDetectionServiceTest`
- `ResourceMatchingServiceTest`
- Authorization tests
- Auth controller tests

In this session, the backend unit tests that were executed were:

- `RequestServiceTest`
- `FulfilmentServiceTest`

Result: 6 tests run, 0 failures, 0 skipped.

These tests verify that:

- Requirement IDs are preserved during updates
- Unknown requirement IDs are rejected
- Unfulfilled quantity counts only verified deliveries
- Multiple providers can partially fulfil one requirement

## 3. Frontend tests

Frontend tests are not a major part of this session yet. The frontend build compiles cleanly and the routes, layouts, and locale files are consistent.

## 4. Integration tests

An end-to-end emergency workflow test has not been executed yet because it requires a live MongoDB instance and running backend and AI services. The expected workflow is described in the project requirements and in `PROJECT_AUDIT.md`.

## 5. Summary

| Area   | Passed | Failed | Skipped |
|--------|--------|--------|---------|
| AI unit | 9 | 0 | 0 |
| AI live | 8 | 0 | 0 |
| Backend unit | 6 | 0 | 0 |

Notes:

- AI unit tests mock the HTTP layer. They do not prove live connectivity.
- AI live tests prove that the configured Gemini key can reach `gemini-3.5-flash-lite`.
- Backend unit tests verify request and fulfilment logic with mocked repositories.
- Full integration verification requires a running MongoDB instance.
