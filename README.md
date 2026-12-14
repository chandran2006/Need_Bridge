# NeedBridge

**Bridging Needs. Delivering Hope.**
Every request matters. Every resource counts.

NeedBridge is an emergency resource coordination platform. A requester states a need. An administrator verifies it. A provider reserves real stock. A volunteer delivers it. The platform then tracks whether the need was **actually** fulfilled — not just accepted.

Live URLs: [frontend](https://needbridge-frontend-puce.vercel.app) · [backend](https://need-bridge.onrender.com)

---

## Why it is different

Most relief tools stop at "request submitted" or "provider accepted". NeedBridge tracks three separate numbers for every requirement:

```
requested = 100
allocated = 70      (reserved stock, not delivered)
verified  = 50      (confirmed at delivery)
outstanding = 50    → the request stays partially fulfilled
```

Only a verified delivery reduces the need. Unfulfilled needs raise an alert for administrators with a cooldown, so the same gap is not reported twice.

## Features

- **Four dashboards**: admin control centre, requester tracking, provider inventory, volunteer deliveries.
- **Real-time sync**: STOMP over SockJS; events are published only after the MongoDB save; JWT-authenticated socket and backend topic authorization.
- **Inventory safety**: atomic reservation, no negative stock, no double booking, release on rejection.
- **Partial fulfilment**: many providers can cover one requirement.
- **Notifications**: persisted in MongoDB, unread badge, live push, click opens the related request.
- **AI assistance**: FastAPI text understanding (incident, location, affected families, requirements, urgency, confidence, missing fields) with a deterministic rule fallback. Advisory only.
- **Maps**: Leaflet + OpenStreetMap, GeoJSON with 2dsphere indexes, nearby search.
- **Security**: JWT, BCrypt, role checks, ownership checks, admin sign-up key, audit log.
- **Languages**: English, Tamil, Hindi. **Themes**: light, dark, system.

## Stack

| Layer | Technology |
| --- | --- |
| Frontend | React 19, Vite 8, Tailwind 4, React Router 7, Axios, STOMP.js, SockJS, Recharts, Leaflet |
| Backend | Java 17, Spring Boot 3.3, Spring Security, JWT, Spring Data MongoDB, WebSocket/STOMP/SockJS |
| AI | Python 3.13, FastAPI, rule engine, optional Gemini |
| Database | MongoDB Atlas |

## Local setup

```bash
# backend
cd needbridge-backend
MONGO_URI='<your atlas uri>' \
JWT_SECRET='<32+ random chars>' \
ADMIN_SIGNUP_KEY='<your admin key>' \
AI_SERVICE_URL='http://127.0.0.1:8000' \
mvn spring-boot:run

# frontend
cd needbridge-frontend
npm install
npm run dev            # http://localhost:5173

# ai service (optional)
cd needbridge-ai
python -m venv .venv && .venv/Scripts/pip install -r requirements.txt
.venv/Scripts/python -m uvicorn app.main:app --port 8000
```

Demo accounts appear on the login page when `VITE_SHOW_DEMO_LOGIN` is not `false` and the backend runs with `SEED_DEMO_USERS=true`.

## Verification

```bash
cd needbridge-backend
mvn -q clean package                                  # 82 tests
node scripts/realtime-cross-role-check.mjs            # 39 checks, 4 accounts + outsider + reconnect
node scripts/security-ownership-check.mjs             # 12 checks
cd ../needbridge-frontend && npx vite build
```

Current evidence: backend 82/82 tests, cross-role 39/39, ownership 15/15, cross-dashboard flow 27/27, AI 53 tests, frontend build clean. Details in [NEEDBRIDGE_TEST_REPORT.md](docs/NEEDBRIDGE_TEST_REPORT.md).

## Roles at a glance

| Role | Can do |
| --- | --- |
| Requester | Create, track, edit, cancel own requests; read own deliveries |
| Provider | Manage own inventory; reserve, accept, reject, dispatch; see matching requests |
| Volunteer | Accept assigned deliveries, dispatch, confirm delivery |
| Admin | Verify requests and users, monitor everything, review duplicates, audit log |

## Documentation

| Document | Content |
| --- | --- |
| [Full project audit](docs/NEEDBRIDGE_FULL_PROJECT_AUDIT.md) | What exists, what was broken, what was fixed, what is still open |
| [Upgrade report](docs/NEEDBRIDGE_UPGRADE_REPORT.md) | This round's changes, files and results |
| [Architecture](docs/NEEDBRIDGE_ARCHITECTURE.md) | Diagrams, data model, lifecycles, real-time flow |
| [API documentation](docs/NEEDBRIDGE_API_DOCUMENTATION.md) | Every endpoint, role, body and WebSocket topic |
| [Security report](docs/NEEDBRIDGE_SECURITY_REPORT.md) | Controls, verified ownership rules, remaining risks |
| [Test report](docs/NEEDBRIDGE_TEST_REPORT.md) | Commands, counts, evidence and gaps |
| [Deployment guide](docs/NEEDBRIDGE_DEPLOYMENT_GUIDE.md) | Render, Vercel, Atlas, environment variables, checks |
| [Demo guide](docs/NEEDBRIDGE_HACKATHON_DEMO_GUIDE.md) | A 7-minute script with the real workflow |

## Known limits

- Single backend instance; the STOMP broker is in memory, so a multi-instance deploy needs a shared broker.
- No multi-document MongoDB transaction; events are published after the last save.
- The AI rule engine is active here (`spacy_model_loaded: false`); Gemini needs a key and a reachable provider.
- The deployed backend runs an earlier build until the next Render deploy.
- The frontend has no unit test runner.

## Licence and data

This repository contains no real beneficiary data. Demo accounts and records are labelled demo data.
