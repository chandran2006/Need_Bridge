# NeedBridge — Test Report

Date: 14 December 2026
Every result below was produced by a command run in this repository. Nothing is assumed.

---

## 1. Summary

| Suite | Command | Result |
| --- | --- | --- |
| Backend build + all tests | `mvn -q test` | **PASS** — 82 tests, 0 failures, 0 errors |
| Frontend build | `npx vite build` | **PASS** |
| Real-time cross-role run | `node scripts/realtime-cross-role-check.mjs` | **PASS** — 39/39 checks |
| Ownership and role run | `node scripts/security-ownership-check.mjs` | **PASS** — 15/15 checks |
| Cross-dashboard flow | `node scripts/cross-dashboard-flow-check.mjs` | **PASS** — 27/27 checks |
| AI service tests (5 files, one at a time) | `.venv/Scripts/python.exe -m pytest -q tests/<file>` | **PASS** — 53 tests |
| AI service, whole folder in one run | same, `tests/` | **NOT COMPLETED** — the run did not finish within 295 s and was stopped |
| Frontend unit tests | — | **NOT IMPLEMENTED** — no test runner in `package.json` |

## 2. Backend tests (82)

| Test class | Tests | Area |
| --- | --- | --- |
| `RequestAvailabilityTest` | 7 | Provider feed: category and unit match, covered requirement, empty stock |
| `OwnershipRulesTest` | 19 | Allocation, resource, fulfilment and request ownership rules that the provider and volunteer dashboards use |
| `AdminApiSecurityTest` | 5 | Admin API authorization |
| `AdminAuthControllerTest` | 9 | Admin sign-up key, rate limit, duplicate admin |
| `AuthControllerTest` | 3 | Registration roles, login |
| `AuthorizationTest` | 5 | Protected endpoints |
| `WebSocketAuthHandlerTest` | 9 | CONNECT auth, topic ACL |
| `DuplicateDetectionServiceTest` | 1 | Advisory duplicate flag |
| `FulfilmentServiceTest` | 2 | Verified quantity, negative quantity |
| `PriorityAssessmentServiceTest` | 3 | Priority rules |
| `RequestServiceTest` | 8 | Save-then-publish, failed save publishes nothing, update, cancel, outstanding quantity, partial providers |
| `ResourceMatchingServiceTest` | 6 | Atomic reservation failure, category mismatch, requirement id |
| `ResourceServiceTest` | 2 | Publish after save, invalid status |
| `UnfulfilledNeedServiceTest` | 3 | Alert created, cooldown, fresh request silent |

## 3. Real-time cross-role run (39 checks, PASS)

Four independent authenticated STOMP sessions (requester, provider, volunteer, admin), one outsider session and one session reopened after a disconnect, against the real MongoDB Atlas cluster.

Covered:

- `REQUEST_CREATED` to admin, provider role, volunteer role, owner and public topic; safe payload.
- Event envelope: `eventId`, `entityType`, `version`, `timestamp`.
- `REQUEST_VERIFIED` to owner.
- `ALLOCATION_CREATED` to owner and provider; second allocation refused with `400 Insufficient resource quantity available`.
- `ALLOCATION_ACCEPTED` to owner and volunteer.
- `RESOURCE_DISPATCHED` to owner; `VOLUNTEER_ASSIGNED` to volunteer.
- Completion creates a `PENDING_DELIVERY` fulfilment and does not change the fulfilled quantity.
- Verification sets fulfilled = 50 of 50 and status `FULFILLED`; admin gets `DELIVERY_VERIFIED`, owner and provider get `FULFILMENT_UPDATED`.
- Requester notifications saved: accept, dispatch, verified delivery.
- `REQUEST_UPDATED` on edit, `REQUEST_CANCELLED` on cancel.
- `RESOURCE_AVAILABILITY_CHANGED` to admin.
- Outsider session received 0 events.
- Reconnected admin session received a new event exactly once.

## 4. Ownership run (15 checks, PASS)

See `NEEDBRIDGE_SECURITY_REPORT.md` section 2 for the list. All 15 returned the expected status. The last three checks were added after the dashboards moved to `GET /allocations`: a volunteer can list its delivery work, the list hides other volunteers' deliveries, and the provider resource list shows only own stock.

## 4a. Dashboard browser check (14 December 2026)

| Check | Result |
| --- | --- |
| Provider dashboard, 1440 px | PASS — 6 resources, 5 KPI cards on one row, all requests `200` |
| Provider dashboard, 390 px | PASS — 2 KPI columns, filters stacked, no element past 390 |
| Volunteer dashboard, 1440 px | PASS — 3 KPI cards, 1 completed delivery in the list |
| Volunteer dashboard, 390 px | PASS — no element past 390, task card readable |
| `GET /api/v1/allocations` as volunteer | PASS — `200`, one own delivery |
| Console errors during the check | none |

Note: this check runs the local backend against the demo MongoDB data. It does not touch production.

## 5. AI service

| Check | Result |
| --- | --- |
| `tests/test_api.py` | 10 passed |
| `tests/test_extraction.py` | 16 passed |
| `tests/test_duplicates.py` | 7 passed |
| `tests/test_gemini_unit.py` | 9 passed |
| `tests/test_multilingual.py` | 11 passed |
| `tests/test_gemini_live.py` | NOT RUN — needs a live Gemini key and network |
| `/health` | `200`, `nlp_available: true`, `spacy_model_loaded: false`, `sentence_transformers_available: true`, `semantic_model_loaded: false` |
| `/ai/extract` English | PASS — incident FLOOD, location Hosur, 30 families, FOOD + MEDICINE + WATER, urgency HIGH, confidence 0.61, missing quantity and unit, `requires_human_review: true`, `model_used: "rules"` |
| `/ai/extract` Tamil | PARTIAL — language `ta`, incident FLOOD, 30 families, FOOD and WATER found; location not found |
| `/ai/status` | FAIL — no response within 30 s in this environment |

Note: the first Tamil attempt sent a broken byte stream from the Windows shell and returned `UNKNOWN`. Re-sent as UTF-8 from a file, the result above was produced. The failure was in the test call, not in the service.

## 6. Browser checks

| Check | Result |
| --- | --- |
| Provider dashboard at 1440 px | PASS — sidebar 0–256, main starts at 256, no element past 1440 |
| Provider dashboard at 390 px | PASS — main starts at 0, filters fit, no sideways scroll |
| Volunteer dashboard at 1440 px | PASS — three KPI columns, no overflow |
| Volunteer dashboard at 390 px | PASS — two KPI columns, no overflow |
| Admin counters update without reload | PASS — total requests 23 → 24 while a separate session created a request |
| Admin request table shows the new request | PASS |
| Notification click opens the related request | PASS |
| Cancelled request page shows `Cancelled` | PASS |
| Console errors during these checks | none |
| Screenshots | not saved — the capture scaled the page and would mislead |

Accessibility: focus styles, labels and `aria-*` attributes exist in the shared components. A full audit with an accessibility tool was **NOT IMPLEMENTED**.

## 7. Production checks

| Check | Result |
| --- | --- |
| Deployed frontend loads | PASS — `200` |
| Bundle API URL | PASS — `https://need-bridge.onrender.com/api/v1` |
| Bundle WS URL | PASS — `https://need-bridge.onrender.com/ws` |
| `localhost` in deployed bundle | PASS — 0 matches |
| Deployed backend `GET /api/v1/public/stats` | PASS — `200`, 58 s cold start |
| CORS preflight from the Vercel origin | PASS |
| Deployed `/ws/info` | PASS — `200`, `websocket: true` |
| Deployed backend runs this change set | **BLOCKED** — needs a redeploy |
| Cross-device production workflow | **BLOCKED** — needs the redeploy and two devices |

## 8. Coverage gaps stated plainly

- No performance or load test.
- No real network-drop test; a clean socket close and reopen was used.
- No Safari, Firefox or real phone test.
- No multi-instance broker test.
- Frontend logic is covered by browser checks, not unit tests.
