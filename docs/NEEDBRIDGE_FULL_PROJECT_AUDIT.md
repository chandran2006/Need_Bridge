# NeedBridge — Full Project Audit

Date: 14 December 2026
Scope: whole repository — frontend, backend, AI service, database, real-time layer, security, deployment.

This audit describes the code that exists in this repository. Items are marked **Close** (fixed in this work), **Open** (still missing) or **Blocked** (needs access or a deploy).

---

## 1. What the repository contains

| Area | Reality |
| --- | --- |
| Frontend | React 19 + Vite 8, JavaScript, Tailwind 4, React Router 7, Axios, STOMP.js, SockJS, Recharts, Leaflet |
| Frontend pages | Public landing, login, register, admin login, admin setup, 4 dashboards (admin, requester, provider, volunteer), notifications, request detail |
| Backend | Java 17, Spring Boot 3.3, Spring Security, JWT, Spring Data MongoDB, WebSocket + STOMP + SockJS |
| Backend packages | controller, service, repository, model, dto, config, security, realtime |
| AI service | Python 3.13 + FastAPI (`needbridge-ai`), rule-based extraction plus optional Gemini and optional sentence-transformers |
| Database | MongoDB Atlas, collections: users, requests, resources, allocations, fulfilments, notifications, incidents, escalations, audit_logs, duplicate_groups |
| Deployment | Vercel (frontend), Render (backend), Atlas (database) |

## 2. Defects found and closed in this round

### Security and ownership (P0)

| # | Defect | Status |
| --- | --- | --- |
| S1 | `POST /matching/allocations` allowed any signed-in user, including a requester, to reserve stock | **Close** — provider or admin only; a provider must own the resource |
| S2 | `PATCH /allocations/{id}/accept` had no role check and trusted `volunteerId` from the body (impersonation) | **Close** — volunteer or admin only; a volunteer always accepts for their own account |
| S3 | `PATCH /resources/{id}/availability` let any provider change another provider's stock | **Close** — owner provider or admin only |
| S4 | `GET /fulfilments?requestId=` returned any request's deliveries to any signed-in user | **Close** — admin, request owner, or the provider of those deliveries |
| S5 | `GET /allocations/{id}` was readable by any signed-in user | **Close** — admin, provider, volunteer, or request owner |
| S6 | `GET /fulfilments/{id}` was a stub that always returned 404 | **Close** — real lookup with the same ownership rules |
| S7 | `GET /requests/{id}/history` returned a single fake entry | **Close** — reads `audit_logs` for the request |
| S8 | A provider or volunteer working on a request could not open that request (403) | **Close** — an allocation party may read it |

### Data integrity and real-time (P1)

| # | Defect | Status |
| --- | --- | --- |
| D1 | Three dead event channels (`/topic/resources`, `/topic/admin/escalations`, `/topic/duplicates`) with no subscriber | **Close** |
| D2 | Resource availability published **before** the save | **Close** |
| D3 | Missing events: request edit, user verification, unfulfilled alert, resource update | **Close** |
| D4 | No persisted notification for the requester when a provider accepts, rejects, dispatches or delivers | **Close** |
| D5 | Unfulfilled-need scan was never started | **Close** — scheduled, with an open-escalation cooldown |
| D6 | No REST refetch after a reconnect | **Close** |
| D7 | Event envelope had no `entityType` or `version` | **Close** |
| D8 | Inventory over-allocation | **Already safe** — atomic `findAndModify` guard; re-verified |
| D9 | Fulfilment counted before verification | **Already safe** — only `DELIVERED`/`CONFIRMED` count; re-verified |

### Configuration (P1)

| # | Defect | Status |
| --- | --- | --- |
| C1 | `server.port` hard-coded to 8080 while Render supplies `PORT` | **Close** — `${PORT:8080}` |
| C2 | REST CORS and STOMP CORS kept two separate origin lists | **Close** — one property |
| C3 | Deployed bundle checked for hard-coded localhost | **Verified clean** |

### UI/UX (P3)

| # | Defect | Status |
| --- | --- | --- |
| U1 | Provider filter row overflowed at 390 px | **Close** |
| U2 | Volunteer KPI row overflowed at 390 px and KPI cards could not shrink | **Close** |
| U3 | Sidebar/content gap (double offset) | **Close** (earlier round) |
| U4 | Notification click went to the generic dashboard | **Close** — opens the related request |

## 3. Gaps that remain open

| # | Gap | Why it remains |
| --- | --- | --- |
| O1 | Admin modules named in the brief — separate provider management, volunteer management, allocation management, fulfilment monitoring, duplicate review, platform settings | The admin dashboard has dashboard, requests, users, resources, incidents, escalations, analytics, audit, map and notifications. Allocation and fulfilment tables exist only as API endpoints, not as admin tabs. Not implemented in this round. |
| O2 | Export (CSV/PDF) and bulk admin operations | Not implemented |
| O3 | Multilingual AI location extraction | Tamil extraction finds incident, families and requirements, but not the location |
| O4 | Gemini live extraction | `/ai/status` did not answer within 30 s in this environment; the rules engine is the active path (`model_used: "rules"`) |
| O5 | spaCy NER | `spacy_model_loaded: false` in `/health`; rule-based extraction is used instead |
| O6 | Shared broker for multiple backend instances | In-memory STOMP broker; single instance only |
| O7 | Multi-document MongoDB transactions / outbox | Writes are sequential, events published after the last save |
| O8 | Frontend unit tests | The project has no test runner installed |
| O9 | Production redeploy of this change set | **Blocked** — needs the Render/Vercel accounts |

## 4. Duplicate code and dead code observed

- `SimpMessagingTemplate` is still injected in `AdminService`, `FulfilmentService` and `ResourceMatchingService` but the real-time path now goes through `RealtimePublisher`. Left in place to avoid a wide constructor change; safe to remove later.
- `RequestController` and `ResourceController` each carry their own pagination map builder. Small duplication, not a defect.
- Many `needbridge-ai/test_*.py` scripts at the service root are manual probes, not part of `tests/`.

## 5. Hardcoded or demo data

- Demo accounts are seeded only when `SEED_DEMO_USERS=true`; their passwords are refreshed from environment values at start.
- Dashboard numbers come from MongoDB. No mock statistics were found in the dashboards.
- The public landing page reads `/api/v1/public/stats`; when the call fails the stat cards show a placeholder, not invented numbers.

## 6. Deployment findings

- Frontend bundle uses `https://need-bridge.onrender.com/api/v1` and `/ws`; 0 `localhost` matches.
- Deployed SockJS `/ws/info` answers `200`, `websocket: true`, with the Vercel origin allowed.
- CORS preflight from the Vercel origin returns the right headers.
- Render cold start measured at 58 s for the first request.
- The deployed backend still runs the previous build, so the new events and the `PORT` fix are not live there yet.

## 7. Audit method

Direct reading of controllers, services, repositories, models, frontend pages and the AI routes, plus executed checks listed in `NEEDBRIDGE_TEST_REPORT.md`. No feature was marked working only because a file exists.
