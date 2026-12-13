# NeedBridge Deployment Guide

This guide covers deployment of the three NeedBridge services.

## 1. General notes

- The frontend is deployed to Vercel.
- The Spring Boot backend is deployed to Render.
- The FastAPI AI service is deployed to Render.
- MongoDB is hosted on MongoDB Atlas.
- Each service has its own environment variables.
- Real secrets must not be committed.

## 2. Frontend

### Build

```bash
cd needbridge-frontend
npm install
npm run build
```

A successful build produces `dist/index.html` and bundled assets.

### Environment variables

- `VITE_API_BASE_URL`
- `VITE_WS_URL` (the STOMP/SockJS endpoint, for example `https://needbridge-api.onrender.com/ws`)
- `VITE_AI_BASE_URL`
- `VITE_SHOW_DEMO_LOGIN` (`false` hides the demo buttons; default is shown)

`VITE_WS_URL` must use `wss://` when the page is served over HTTPS. If it is
not set, the app uses `${VITE_API_BASE_URL}/ws`.

### Production API base URL

Set `VITE_API_BASE_URL` to the deployed backend origin, without a trailing slash.

### CORS

The backend CORS configuration must allow the deployed frontend origin. For Vercel, that usually means allowing the project's `*.vercel.app` domain.

### SPA routing

Because this is a single-page application, the hosting platform must redirect unknown paths to `index.html`.

## 3. Spring Boot backend

### Java version

Java 17 is required.

### Build

```bash
cd needbridge-backend
./mvnw clean package -DskipTests
```

Or run directly with:

```bash
./mvnw spring-boot:run
```

### Dockerfile

The backend Dockerfile must be verified against the deployed Java runtime.

### Environment variables

- `MONGO_URI`
- `JWT_SECRET`
- `ADMIN_SECRET_KEY`
- `AI_SERVICE_URL`
- `FRONTEND_URL`
- `SERVER_PORT` (Render sets `PORT`; the backend reads both)
- `CORS_ALLOWED_ORIGIN_PATTERNS` (comma separated; defaults include localhost and `https://*.vercel.app`)

### Demo accounts

Demo accounts are seeded only when the operator opts in. Existing accounts are
never changed unless demo seeding is on.

- `SEED_DEMO_USERS=true` creates `demo.requester`, `demo.provider`,
  `demo.volunteer` and `demo.admin` (and refreshes their password from the
  environment on each start).
- `SEED_DEMO_ADMIN=true` with `DEMO_ADMIN_USERNAME` / `DEMO_ADMIN_PASSWORD`
  creates one administrator.
- Optional overrides: `DEMO_REQUESTER_USERNAME`, `DEMO_REQUESTER_PASSWORD`,
  `DEMO_PROVIDER_USERNAME`, `DEMO_PROVIDER_PASSWORD`,
  `DEMO_VOLUNTEER_USERNAME`, `DEMO_VOLUNTEER_PASSWORD`.

Turn demo seeding off for a real deployment (`SEED_DEMO_USERS=false`, the
default) and unset the demo passwords.

### WebSocket in production

- The STOMP endpoint is `/ws` (SockJS). Render serves WebSockets on the same
  port, so no extra proxy is needed.
- The frontend must use `wss://` for `VITE_WS_URL`.
- The backend authorizes every SUBSCRIBE frame in `WebSocketAuthHandler`, so a
  user can read only their own topics, their role topics, and (for admins) the
  admin topic.
- The STOMP broker is in memory. With more than one backend instance, events
  published on one instance do not reach clients on another. A shared broker
  (for example RabbitMQ with the STOMP relay) is required before scaling out.
  This has not been implemented or tested.
- Load balancers must allow WebSocket upgrades and long idle connections;
  heartbeats are sent every 10 seconds.

### Render notes

- Render sets the `PORT` environment variable. The backend must listen on that port.
- The health endpoint should return a successful response when the backend is ready.
- MongoDB Atlas must be reachable from the Render runtime.

### Startup behavior

- If MongoDB is unreachable, the backend logs the failure but may still start, depending on configuration.
- Critical configuration errors should cause a clear startup failure, not silent broken behavior.

## 4. FastAPI AI service

### Python dependencies

```bash
cd needbridge-ai
pip install -r requirements.txt
```

### spaCy model

The trained model must be installed. In Dockerfile, that is done with:

```bash
python -m spacy download en_core_web_sm
```

Do not rely on runtime download alone for production. Install it at build time.

### Gemini configuration

- `GEMINI_API_KEY`
- `GEMINI_MODEL`
- `GEMINI_TIMEOUT_SECONDS`
- `GEMINI_MAX_INPUT_CHARS`
- `GEMINI_MAX_RETRIES`

### Environment variables

- `AI_SERVICE_URL` is not needed by the AI service itself. It is used by Spring Boot.
- The AI service itself needs Gemini and spaCy configuration.

### Health and status

The following endpoints should be verified after deployment:

- `GET /health`
- `GET /ai/status`
- `POST /ai/test-connection`

`/ai/test-connection` is hidden from the generated schema because it is intended for developers.

### Deployment notes

- The AI service is a private service. It should not be exposed publicly unless that is intentional and protected.
- Spring Boot calls it over an internal network path.
- Gemini is an external service and must be reachable from the Render runtime.

## 5. MongoDB Atlas

### Connection

- Use a MongoDB Atlas connection string in `MONGO_URI`.
- Enable TLS.
- Restrict network access to the deployed backend's IP ranges.

### Database name

Use a dedicated database name. Do not reuse a generic database for multiple unrelated projects.

### Indexes

The backend creates indexes on startup through `MongoIndexInitializer`. The important indexes are:

- `users.username` unique
- `users.email` unique
- `requests.requesterId`
- `requests.category`
- `requests.priority`
- `requests.status`
- `requests.createdAt`
- `requests.location` 2dsphere
- `resources.providerId`
- `resources.category`
- `resources.location` 2dsphere
- `incidents.location` 2dsphere

Indexes should be verified against a live database, not just application startup.

### Connection pooling

Use appropriate connection pooling settings for the backend.

## 6. Docker Compose

The repository includes a `docker-compose.yml`. It is configured, but it needs working backend and database endpoints to be useful locally.

## 7. Verification checklist

Before calling a deployment ready:

- Frontend build succeeds
- Backend compiles and starts
- AI service starts and loads the spaCy model
- Gemini health probe succeeds with the configured key
- MongoDB ping succeeds
- Database indexes are present
- CORS allows the deployed frontend
- Admin registration works only with the admin secret
- Public registration cannot create an admin account
- JWT authentication protects authenticated endpoints
- WebSocket authentication works for subscriptions
- File upload limits are configured

## 8. Security reminders

- Never commit `.env`.
- Never commit real keys.
- Never expose `ADMIN_SECRET_KEY` to the frontend.
- Never expose `GEMINI_API_KEY` to the frontend.
- Never share MongoDB credentials in logs or commits.
- Treat Gemini inference as external processing.
- Do not present NeedBridge as a replacement for official emergency services or professional medical triage.
