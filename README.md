# NeedBridge

**Intelligent Emergency Resource Matching and Fulfilment Platform**

NeedBridge connects people in crisis with the resources they need — matching urgent requests to available aid in real time.

**Tagline:** Bridging Needs. Delivering Hope.

---

## Current Implementation Status

### Working Components

✅ **Frontend** - Complete React + Vite + Tailwind CSS application
- Public landing page with hero, categories, impact stats, map preview
- Login and registration pages
- All four dashboards (Requester, Provider, Volunteer, Admin)
- JWT authentication and auth context
- API service layer with Axios
- Toast notifications
- Modal components
- Responsive design (mobile to desktop)
- Builds successfully

✅ **AI Service** - Complete FastAPI application
- Rule-based message extraction
- Rule-based classification
- Health endpoints
- Duplicate detection placeholder

✅ **Backend Structure** - Spring Boot application with all components
- Models, repositories, services, controllers
- JWT security configuration
- WebSocket configuration
- MongoDB configuration
- CORS configuration

⚠️ **Backend Compilation** - Needs fixes (see below)

---

## Technology Stack

| Layer    | Technology                              |
|----------|-----------------------------------------|
| Frontend | React 19, Vite 8, Tailwind CSS 4        |
| Backend  | Java 17, Spring Boot 3.3, MongoDB       |
| AI       | Python 3.11, FastAPI                    |
| Database | MongoDB 7                               |
| Maps     | Leaflet, OpenStreetMap                  |
| Infra    | Docker, Docker Compose                  |

---

## Features

- Emergency request submission with multiple requirements
- Multiple requests per requester
- AI-powered message extraction and classification
- Explainable priority assessment (weighted scoring)
- Intelligent resource matching
- Atomic inventory management
- Allocation workflow (pending → accepted → dispatched → completed)
- Delivery tracking with voluntary confirmation
- Verified delivery fulfilment
- Unfulfilled need intelligence and calculation
- Escalation for overdue critical needs
- Real-time WebSocket notifications
- Admin dashboard with analytics
- Audit logging
- Role-based access control (4 roles)

---

## Folder Structure

```
NEEDBRIDGE/
├── needbridge-frontend/   # React + Vite SPA (COMPLETE)
│   ├── src/
│   │   ├── components/   # Reusable UI components
│   │   ├── context/      # React contexts (Auth)
│   │   ├── layouts/      # Page layouts
│   │   ├── pages/        # Page components
│   │   ├── routes/       # Route configuration
│   │   ├── services/     # API client
│   │   └── utils/        # Helpers
│   ├── public/          # Static assets
│   ├── package.json
│   └── vite.config.js
├── needbridge-backend/    # Spring Boot REST API (NEEDS FIXES)
│   ├── src/main/java/com/needbridge/backend/
│   │   ├── config/      # Security, MongoDB, WebSocket, CORS
│   │   ├── controller/  # REST endpoints
│   │   ├── dto/         # Request/response DTOs
│   │   ├── model/       # Domain entities
│   │   ├── repository/  # MongoDB repositories
│   │   ├── security/    # JWT, authentication
│   │   └── service/     # Business logic
│   ├── src/main/resources/
│   │   └── application.properties
│   ├── pom.xml
│   └── Dockerfile
├── needbridge-ai/         # FastAPI AI Service (COMPLETE)
│   ├── app/
│   │   ├── main.py      # FastAPI application
│   │   ├── models/      # Pydantic models
│   │   ├── routes/      # API routes
│   │   ├── schemas/     # Request/response schemas
│   │   ├── services/    # AI services
│   │   └── utils/       # Utilities
│   ├── requirements.txt
│   └── Dockerfile
├── docs/                  # Documentation
│   ├── SYSTEM_ARCHITECTURE.md
│   └── IMPLEMENTATION_STATUS.md
├── docker-compose.yml
├── .gitignore
└── README.md
```

---

## Prerequisites

- Node.js 20+
- Java 17+
- Maven 3.9+
- Python 3.11+
- MongoDB (local or Atlas)

---

## Environment Variables

### Backend (.env)

```bash
MONGO_URI="mongodb+srv://<user>:<password>@<cluster>.mongodb.net/needbridge?retryWrites=true&w=majority"
MONGO_DATABASE=needbridge
JWT_SECRET="your-secret-key-at-least-32-characters"
ADMIN_SIGNUP_KEY="your-admin-signup-key"   # first admin only, see docs/ADMIN_SETUP_GUIDE.md
ADMIN_SECRET_KEY="your-admin-secret-key"   # legacy fallback
AI_SERVICE_API_KEY="your-ai-service-key"
AI_SERVICE_URL="http://127.0.0.1:8000"
FRONTEND_URL="http://localhost:5173"
# Built-in demo administrator (optional). Set to false in production.
SEED_DEMO_ADMIN="true"
DEMO_ADMIN_USERNAME="admin-needbridge"
DEMO_ADMIN_PASSWORD="Admin2026"
```

Keep values quoted so the file can be loaded with `set -a; . ./.env; set +a`.
The built-in admin is created only while `SEED_DEMO_ADMIN` is true. Change the
password or disable the seeder before any public deployment.

### Frontend (.env)

```bash
VITE_API_BASE_URL=http://localhost:8080
VITE_AI_BASE_URL=http://localhost:8000
```

### AI Service (.env)

```bash
MONGO_URI=mongodb://localhost:27017/needbridge
BACKEND_URL=http://localhost:8080
```

---

## Local Development

### Frontend

```bash
cd needbridge-frontend
npm install
npm run dev
# Runs on http://localhost:5173
```

✅ **Frontend builds and runs successfully**

### Backend

```bash
cd needbridge-backend
./mvnw spring-boot:run
# Runs on http://localhost:8080
```

⚠️ **Backend currently has compilation errors that need to be fixed**

### AI Service

```bash
cd needbridge-ai
python -m venv .venv
source .venv/bin/activate    # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
# Runs on http://localhost:8000
```

✅ **AI service runs successfully**

### Docker Compose

```bash
docker-compose up --build
```

---

## API Endpoints

### Authentication
- POST /api/v1/auth/register - Register new user
- POST /api/v1/auth/admin-register - Admin registration (secret key required)
- POST /api/v1/auth/login - Login
- POST /api/v1/auth/logout - Logout
- GET /api/v1/auth/me - Get current user
- PUT /api/v1/auth/profile - Update profile

### Requests
- POST /api/v1/requests - Create request
- GET /api/v1/requests - List requests (paginated)
- GET /api/v1/requests/{id} - Get request
- PUT /api/v1/requests/{id} - Update request
- PATCH /api/v1/requests/{id}/status - Update status
- GET /api/v1/requests/urgent - Urgent requests (admin)
- GET /api/v1/requests/unfulfilled - Unfulfilled requests (admin)
- GET /api/v1/requests/{id}/history - Request history

### Resources
- POST /api/v1/resources - Create resource
- GET /api/v1/resources - List resources
- GET /api/v1/resources/{id} - Get resource
- PUT /api/v1/resources/{id} - Update resource
- PATCH /api/v1/resources/{id}/availability - Update availability
- GET /api/v1/resources/nearby - Nearby resources
- GET /api/v1/resources/available - Available resources

### Matching & Allocations
- POST /api/v1/matching/run/{requestId} - Run matching
- GET /api/v1/matching/{requestId}/candidates - Get candidates
- POST /api/v1/matching/allocations - Create allocation
- GET /api/v1/allocations/{id} - Get allocation
- PATCH /api/v1/allocations/{id}/accept - Accept allocation
- PATCH /api/v1/allocations/{id}/reject - Reject allocation
- PATCH /api/v1/allocations/{id}/dispatch - Dispatch
- PATCH /api/v1/allocations/{id}/complete - Complete

### Fulfilments
- GET /api/v1/fulfilments - List fulfilments
- GET /api/v1/fulfilments/unfulfilled - Unfulfilled
- GET /api/v1/fulfilments/overdue - Overdue
- POST /api/v1/fulfilments/{id}/confirm - Confirm delivery

### Admin
- GET /api/v1/admin/dashboard - Dashboard stats
- GET /api/v1/admin/users - User management
- GET /api/v1/admin/incidents - Incidents
- GET /api/v1/admin/requests - Request management
- GET /api/v1/admin/resources - Resource management
- GET /api/v1/admin/analytics - Analytics
- GET /api/v1/admin/audit-logs - Audit logs
- GET /api/v1/admin/escalations - Escalations
- PATCH /api/v1/admin/requests/{id}/verify - Verify/reject request
- PATCH /api/v1/admin/duplicates/{id}/review - Review duplicate

### Notifications
- GET /api/v1/notifications - List notifications
- PATCH /api/v1/notifications/{id}/read - Mark as read
- GET /api/v1/notifications/unread-count - Unread count

### Incidents
- POST /api/v1/incidents - Create incident
- GET /api/v1/incidents/{id} - Get incident
- GET /api/v1/incidents - List incidents
- PATCH /api/v1/incidents/{id}/status - Update status

### AI Service
- POST /ai/extract - Extract message info
- POST /ai/classify - Classify category
- POST /ai/check-duplicates - Check duplicates
- GET /health - Health check
- GET /ai/status - Service status

### WebSocket
- Endpoint: /ws
- Topics:
  - /topic/requests - Request events
  - /topic/allocations - Allocation events
  - /topic/fulfilments - Fulfilment events
  - /topic/resources - Resource events
  - /topic/notifications - User notifications
  - /topic/admin/escalations - Admin escalation alerts
  - /queue/notifications - User-specific notifications

---

## Database Collections

| Collection | Purpose |
|------------|---------|
| users | User accounts with roles |
| incidents | Emergency incidents |
| requests | Emergency requests with requirements |
| resources | Resource inventory |
| allocations | Resource allocations |
| fulfilments | Delivery confirmations |
| duplicate_groups | Duplicate request groups |
| notifications | User notifications |
| audit_logs | Audit trail |
| escalation_records | Escalation records |

## Key Models

### Request
```json
{
  "id": "string",
  "requesterId": "string",
  "title": "string",
  "description": "string",
  "requirements": [{ "category": "Food", "itemName": "string", "requiredQuantity": 10, "unit": "kits" }],
  "category": "Food",
  "locationDescription": "string",
  "location": { "type": "Point", "coordinates": [longitude, latitude] },
  "priority": "CRITICAL|HIGH|MEDIUM|LOW",
  "priorityScore": 85.5,
  "priorityExplanation": "string",
  "status": "PENDING|ACTIVE|IN_PROGRESS|PARTIALLY_FULFILLED|FULFILLED|CANCELLED",
  "verificationStatus": "PENDING|VERIFIED|REJECTED",
  "createdAt": "ISO8601",
  "updatedAt": "ISO8601"
}
```

### Resource
```json
{
  "id": "string",
  "providerId": "string",
  "category": "Food",
  "itemName": "string",
  "totalQuantity": 100,
  "availableQuantity": 80,
  "reservedQuantity": 10,
  "dispatchedQuantity": 5,
  "verifiedDeliveredQuantity": 5,
  "unit": "kits",
  "expiryDate": "ISO8601",
  "location": { "type": "Point", "coordinates": [longitude, latitude] },
  "status": "AVAILABLE|RESERVED|DISPATCHED|OUT_OF_STOCK|DEACTIVATED",
  "verified": true
}
```

### Allocation
```json
{
  "id": "string",
  "requestId": "string",
  "requirementId": "string",
  "resourceId": "string",
  "providerId": "string",
  "volunteerId": "string",
  "quantity": 10,
  "unit": "kits",
  "status": "PENDING|ACCEPTED|REJECTED|DISPATCHED|COMPLETED|CANCELLED",
  "acceptedAt": "ISO8601",
  "rejectedAt": "ISO8601",
  "dispatchedAt": "ISO8601",
  "completedAt": "ISO8601"
}
```

### Fulfilment
```json
{
  "id": "string",
  "requestId": "string",
  "requirementId": "string",
  "allocationId": "string",
  "providerId": "string",
  "deliveredQuantity": 10,
  "unit": "kits",
  "status": "PENDING_DELIVERY|DELIVERED|CONFIRMED|DISPUTED",
  "proofUrl": "string",
  "confirmedBy": "string",
  "confirmationTimestamp": "ISO8601"
}
```

---

## Priority Assessment

The priority score is calculated using weighted factors:

```
P = 0.35 × Medical + 0.20 × Vulnerability + 0.15 × Affected + 0.15 × Waiting + 0.15 × Scarcity
```

**Priority Levels:**
- 80-100: CRITICAL
- 60-79: HIGH
- 35-59: MEDIUM
- 0-34: LOW

**Factors:**
- Medical urgency (35%): Medical keywords, medicine needs
- Vulnerability (20%): Children, elderly, disabled, pregnant
- Affected people (15%): Total quantity needed
- Waiting time (15%): Time since request creation
- Resource scarcity (15%): Category scarcity

All factors normalized to 0-100. These are prototype parameters, not validated emergency triage standards.

---

## Unfulfilled Need Calculation

```
Unfulfilled Quantity = MAX(0, Required Quantity - Verified Delivered Quantity)
```

**Important:** Only verified delivery confirmation reduces outstanding need.
- Suggested allocation ≠ delivery
- Accepted allocation ≠ delivery
- Dispatched quantity ≠ verified delivery

The UnfulfilledNeedService continuously monitors:
- Open requests
- Partially fulfilled requests
- Missing quantities
- Overdue deliveries
- Critical outstanding needs

---

## AI Service

### Message Extraction

Extracts structured info from free-text requests:
- Incident type (flood, fire, earthquake, etc.)
- Resource requirements
- Affected people count
- Urgency indicators
- Confidence score

### Classification

Categorizes requests into:
- Food
- Water
- Medicine
- Shelter
- Transportation
- Other

### Duplicate Detection

Uses semantic similarity (when sentence-transformers available) or text-based similarity to identify potential duplicates. Returns:
- Candidate request IDs
- Similarity scores
- Review recommendations
- Confidence information

---

## Deployment

### Frontend (Vercel)
1. Push to GitHub
2. Connect to Vercel
3. Set environment variables:
   - VITE_API_BASE_URL = https://your-backend.onrender.com
4. Deploy

### Backend (Render)
1. Push to GitHub
2. Create new Web Service on Render
3. Build command: `./mvnw package -DskipTests`
4. Start command: `java -jar target/*.jar`
5. Set environment variables:
   - MONGO_URI
   - JWT_SECRET
   - ADMIN_SECRET_KEY
   - AI_SERVICE_URL
   - FRONTEND_URL
6. Deploy

### AI Service (Render)
1. Push to GitHub
2. Create new Web Service on Render
3. Build command: `pip install -r requirements.txt`
4. Start command: `uvicorn app.main:app --host 0.0.0.0 --port 8000`
5. Set environment variables:
   - MONGO_URI
   - BACKEND_URL
6. Deploy

### Database (MongoDB Atlas)
1. Create cluster at mongodb.com
2. Create database user
3. Whitelist your IP or allow all IPs (0.0.0.0/0) for development
4. Get connection string
5. Set MONGO_URI environment variable

---

## Test E2E Scenario: Flood Incident

1. Create affected requester (REQUESTER role)
2. Submit request for 20 food kits + 10 water bottles
3. AI extracts: incident=Flood, food=20, water=10
4. Priority calculated: HIGH or CRITICAL based on factors
5. Provider accepts partial allocation: 15 food kits
6. Volunteer assigned, delivery dispatched
7. Delivery confirmed: 10 food kits + 10 water bottles
8. System detects: 5 food kits still unfulfilled
9. Administrator notified
10. Alternative provider found for remaining 5 food kits
11. Remaining delivery completed
12. Request marked fully fulfilled

**Key verification:** Request is NOT marked fulfilled before verified delivery is complete.

---

## Security Notes

- Never trust role from frontend - always resolve from backend identity
- Admin registration requires secret key (not exposed to frontend)
- JWT tokens have expiration
- BCrypt for password hashing
- Input validation on all endpoints
- CORS restricted to frontend origin
- WebSocket requires authentication
- Sensitive location data protected

---

## Limitations

1. Backend compilation needs fixes (Lombok, imports, type mismatches)
2. AI service uses rule-based extraction (not trained ML models)
3. Duplicate detection falls back to text similarity when ML unavailable
4. Email/SMS notifications are stubbed (need external service integration)
5. Geocoding service not integrated (using manual coordinates)
6. File upload not fully implemented
7. Tests not yet run (backend issues)

---

## License

MIT License - See LICENSE file for details.
"# Need_Bridge" 
