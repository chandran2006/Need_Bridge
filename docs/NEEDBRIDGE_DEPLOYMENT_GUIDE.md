# NeedBridge — Deployment Guide

Frontend on Vercel, backend on Render, database on MongoDB Atlas, AI service on Render (optional).
No secret value belongs in this file or in the repository.

---

## 1. Services

| Service | URL |
| --- | --- |
| Frontend | https://needbridge-frontend-puce.vercel.app |
| Backend | https://need-bridge.onrender.com |
| AI service | your own Render URL, for example `https://needbridge-ai.onrender.com` |
| Database | MongoDB Atlas cluster `needbridge` |

## 2. Backend (Render)

Build: `mvn -q clean package -DskipTests` inside `needbridge-backend`, start: `java -jar target/needbridge-backend-0.0.1-SNAPSHOT.jar`.

The app binds `PORT` from the environment (fixed in this round). Render injects `PORT`.

Environment variables the code reads:

| Name | Required | Purpose |
| --- | --- | --- |
| `PORT` | set by Render | HTTP port |
| `MONGO_URI` | yes | Atlas connection string with the database name |
| `JWT_SECRET` | yes | Long random string, at least 32 bytes |
| `ADMIN_SIGNUP_KEY` or `ADMIN_SECRET_KEY` | yes | Key needed to create the first administrator |
| `AI_SERVICE_URL` | optional | FastAPI base URL; AI extraction is skipped when offline |
| `APP_CORS_ALLOWEDORIGINPATTERNS` | optional | Overrides the default origin list for REST and STOMP |
| `UNFULFILLED_SCAN_ENABLED`, `UNFULFILLED_SCAN_INTERVAL_MS` | optional | Background need scan, default every 10 minutes |
| `SEED_DEMO_USERS`, `DEMO_*_USERNAME`, `DEMO_*_PASSWORD` | demo only | Seed the four demo accounts |

`FRONTEND_URL` is not read by the current code; CORS comes from `app.cors.allowed-origin-patterns`.

Health checks after deploy:

```bash
curl -i https://need-bridge.onrender.com/api/v1/public/stats      # 200 with counters
curl -i https://need-bridge.onrender.com/api/v1/health/db         # 200 when Atlas answers
curl -i "https://need-bridge.onrender.com/ws/info?t=1"            # 200, "websocket": true
```

Free Render instances sleep. The first request can take about 58 seconds. Warm the service before a demo.

## 3. Frontend (Vercel)

Build command `npm run build`, output `dist`, root directory `needbridge-frontend`.

Environment variables:

| Name | Example |
| --- | --- |
| `VITE_API_BASE_URL` | `https://need-bridge.onrender.com` |
| `VITE_WS_URL` | `https://need-bridge.onrender.com/ws` |
| `VITE_SHOW_DEMO_LOGIN` | `true` for the demo, `false` to hide demo buttons |

The SockJS client uses `https://` and negotiates a secure WebSocket. No API key is placed in the frontend.

Note: `needbridge-frontend/.env.example` is template-protected; add `VITE_WS_URL` to it by hand.

## 4. AI service (Render)

Start command: `uvicorn app.main:app --host 0.0.0.0 --port $PORT`.
Set the Gemini key only in the Render environment, never in the repository.

```bash
curl -i https://<ai-host>/health            # 200
curl -i -X POST https://<ai-host>/ai/extract -H "Content-Type: application/json" \
  -d '{"text":"Flood affected 30 families near Hosur. Need drinking water and food packets urgently."}'
```

`spacy_model_loaded: false` means the rule engine is active. That is expected on a small instance and is not an error.

## 5. MongoDB Atlas

- Create the `needbridge` database and a database user for the backend only.
- Allow Render egress. 2dsphere indexes are created at start by `MongoIndexInitializer`.
- Do not reset collections during a deploy.
- Rotate any password that was ever shared in a chat, then update `MONGO_URI` in Render only.

## 6. Deploy order for this change set

1. Backend: push the commit, let Render rebuild, wait for `/api/v1/public/stats` to answer.
2. Confirm `MONGO_URI`, `JWT_SECRET` and the admin key are present in Render.
3. Frontend: redeploy so the new bundle is served; confirm the asset hash changed.
4. Set `VITE_API_BASE_URL` and `VITE_WS_URL` as listed above.
5. Run both verification scripts against the deployed URLs (change `BASE` and `WS` at the top of each file):

```bash
node scripts/realtime-cross-role-check.mjs
node scripts/security-ownership-check.mjs
```

6. Run the demo workflow in `NEEDBRIDGE_HACKATHON_DEMO_GUIDE.md` on two devices.
7. Watch Render logs for `Blocked STOMP subscription`: a line there means the ACL refused a subscription as designed.

## 7. Rollback

Render keeps previous deploys; roll back from the dashboard. Vercel keeps previous deployments; promote an older one. No database migration is needed for this change set.

## 8. Known deployment limits

- Single backend instance with an in-memory STOMP broker. Two instances would not share events.
- Cold starts break an open socket; the client reconnects and refetches.
- Free Atlas and Render tiers throttle long idle periods.
