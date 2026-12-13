# NeedBridge System Architecture

## Overview

NeedBridge is an intelligent emergency resource coordination platform with three main components:

1. **Frontend** - React + Vite SPA
2. **Backend** - Spring Boot REST API
3. **AI Service** - FastAPI Python service

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                      Frontend (React)                        │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────┐  │
│  │ Public Page │  │ Dashboards  │  │  Authentication      │  │
│  └─────────────┘  └─────────────┘  └─────────────────────┘  │
│                            │                                 │
│                     Axios API Calls                          │
└────────────────────────────┼────────────────────────────────┘
                             │
                    REST API + WebSocket
                             │
┌────────────────────────────┼────────────────────────────────┐
│                    Backend (Spring Boot)                    │
│  ┌──────────┐  ┌──────────┐  ┌──────────────────────────┐  │
│  │  Auth    │  │ Requests │  │  Resources & Matching     │  │
│  └──────────┘  └──────────┘  └──────────────────────────┘  │
│  ┌──────────┐  ┌──────────┐  ┌──────────────────────────┐  │
│  │Fulfilment│  │  Admin   │  │  WebSocket + Notifications│  │
│  └──────────┘  └──────────┘  └──────────────────────────┘  │
│                            │                                 │
│                     MongoDB (2dsphere indexes)              │
└────────────────────────────┼────────────────────────────────┘
                             │
                    HTTP/REST
                             │
┌────────────────────────────┼────────────────────────────────┐
│                    AI Service (FastAPI)                     │
│  ┌──────────┐  ┌──────────┐  ┌──────────────────────────┐  │
│  │ Extract  │  │Classify  │  │  Duplicate Detection      │  │
│  └──────────┘  └──────────┘  └──────────────────────────┘  │
│                            │                                 │
│                    Rule-based NLP                            │
└─────────────────────────────────────────────────────────────┘
```

## Component Details

### Frontend

**Tech Stack:**
- React 19
- Vite 8
- Tailwind CSS 4
- React Router DOM 7
- Axios
- Lucide React
- Leaflet + React Leaflet
- Recharts

**Pages:**
- Public landing page
- Login/Register
- Requester Dashboard
- Provider Dashboard
- Volunteer Dashboard
- Admin Dashboard

**State Management:**
- React Context (AuthContext)
- Local component state
- API service layer

### Backend

**Tech Stack:**
- Java 17
- Spring Boot 3.3
- Spring Security
- Spring Data MongoDB
- JWT (JJWT 0.12)
- Spring WebSocket + STOMP
- Bean Validation
- Lombok
- Maven

**Layers:**
- Controllers (REST endpoints)
- Services (business logic)
- Repositories (MongoDB access)
- Models (domain entities)
- DTOs (request/response)
- Security (JWT, BCrypt)
- Configuration (MongoDB, WebSocket, CORS)

**Collections:**
- users
- incidents
- requests
- resources
- allocations
- fulfilments
- duplicate_groups
- notifications
- audit_logs
- escalation_records

**Indexes:**
- 2dsphere geospatial indexes on location fields
- Regular indexes on status, priority, requesterId, etc.

### AI Service

**Tech Stack:**
- Python 3.11
- FastAPI
- Pydantic
- Rule-based NLP
- Optional: spaCy, sentence-transformers

**Endpoints:**
- POST /ai/extract - Message extraction
- POST /ai/classify - Category classification
- POST /ai/check-duplicates - Duplicate detection
- GET /health - Health check
- GET /ai/status - Service status

## Data Flow

### Request Submission
1. User submits request form → POST /api/v1/requests
2. Backend validates input
3. PriorityAssessmentService calculates priority score
4. DuplicateDetectionService checks for duplicates
5. Request saved to MongoDB
6. Notification created
7. WebSocket event broadcast

### Resource Matching
1. Provider views matching requests
2. POST /api/v1/matching/run/{requestId}
3. ResourceMatchingService finds candidates
4. Provider accepts allocation → PATCH /api/v1/allocations/{id}/accept
5. Inventory atomically reserved
6. WebSocket event broadcast

### Delivery Fulfillment
1. Volunteer dispatches → PATCH /api/v1/allocations/{id}/dispatch
2. Volunteer completes → PATCH /api/v1/allocations/{id}/complete
3. Fulfilment recorded → POST /api/v1/fulfilments/{id}/confirm
4. Request requirement fulfilled quantity updated
5. If fully fulfilled → status updated
6. UnfulfilledNeedService recalculates outstanding needs

### Unfulfilled Need Detection
1. UnfulfilledNeedService scans open requests
2. Calculates: MAX(0, required - verified_delivered)
3. If unfulfilled > 0 and overdue → escalation
4. EscalationService creates escalation record
5. Admin notified via WebSocket + notification

## Security

- JWT tokens for authentication
- BCrypt password hashing
- Role-based access control (never trust frontend role)
- Admin secret key for admin registration
- Input validation on all endpoints
- CORS configured for frontend origin
- WebSocket authentication
