# NeedBridge — Architecture

How the pieces fit, what each layer owns, and how a need becomes a verified delivery.

---

## 1. System diagram

```
            Browser (Vercel)
  ┌───────────────────────────────────────────┐
  │ React + Vite + Tailwind                   │
  │  pages ── dashboards ── components        │
  │  AuthContext   RealtimeContext            │
  │  api.js (Axios)      realtime.js (STOMP)  │
  └───────┬───────────────────────┬───────────┘
          │ HTTPS / REST          │ WSS / SockJS
          ▼                       ▼
  ┌───────────────────────────────────────────┐
  │ Spring Boot 3.3 (Render)                  │
  │  SecurityConfig · JwtFilter · AdminAuth   │
  │  controllers → services → repositories    │
  │  RealtimePublisher → STOMP broker (/ws)   │
  │  WebSocketAuthHandler (CONNECT + ACL)     │
  │  Scheduling: unfulfilled need scan        │
  └───────┬───────────────────────┬───────────┘
          │                       │ HTTP
          ▼                       ▼
  ┌──────────────────┐   ┌──────────────────────┐
  │ MongoDB Atlas    │   │ FastAPI AI service   │
  │ 10 collections   │   │ rules + Gemini       │
  └──────────────────┘   └──────────────────────┘
```

## 2. Responsibilities

| Layer | Owns | Never does |
| --- | --- | --- |
| React | Display, forms, subscriptions, reconnect UI | Decide authorization, invent data |
| Spring controllers | HTTP status, ownership checks, request shape | Business rules |
| Spring services | Priority, allocation, inventory, fulfilment, notifications | Trust the client |
| Repositories | Mongo access, indexes | Business rules |
| RealtimePublisher | Destinations and event envelope | Roll back a saved write |
| FastAPI | Text understanding, confidence, review hints | Approve, allocate, persist |

## 3. Data model

| Collection | Key fields |
| --- | --- |
| `users` | username, email, password (BCrypt), roles, verified, verificationStatus, providerProfile |
| `requests` | requesterId, title, description, category, priority, priorityScore, status, verificationStatus, requirements[] (id, itemName, requiredQuantity, fulfilledQuantity), location (GeoJSON) |
| `resources` | providerId, category, itemName, total/available/reserved/dispatched/verifiedDelivered quantity, unit, expiryDate, status, verified, location (GeoJSON) |
| `allocations` | requestId, requirementId, resourceId, providerId, volunteerId, quantity, unit, status, timestamps |
| `fulfilments` | requestId, requirementId, allocationId, providerId, deliveredQuantity, status, confirmedBy |
| `notifications` | userId, type, title, message, referenceId, referenceType, read, createdAt |
| `incidents` | code, type, status, location |
| `escalations` | requestId, level, status, escalateReason, expiresAt |
| `audit_logs` | userId, username, action, resourceType, resourceId, details, outcome, createdAt |
| `duplicate_groups` | requestIds, status, review decision |

Geo fields use 2dsphere indexes created at start by `MongoIndexInitializer`.

## 4. Request lifecycle

```
PENDING ──verify──> ACTIVE ──allocation──> IN_PROGRESS
   │                  │                        │
   │                  │                   verified delivery
   │                  │                        ▼
   └──cancel──> CANCELLED          PARTIALLY_FULFILLED ──> FULFILLED
```

A request is `FULFILLED` only when every requirement's verified quantity reaches the required quantity.

## 5. Allocation lifecycle

```
create (atomic reserve)  PENDING
   ├── accept (volunteer) ──> ACCEPTED ── dispatch ──> DISPATCHED ── complete ──> COMPLETED
   └── reject (provider) ──> REJECTED  (reservation released)
```

Reservation is a single `findAndModify` with `availableQuantity >= quantity`, so two providers cannot take the same stock. Inventory never drops below zero because the update only applies when enough stock exists.

## 6. Fulfilment lifecycle

```
COMPLETED allocation → fulfilment PENDING_DELIVERY → confirm → DELIVERED
                                                        ↓
                       requirement.fulfilledQuantity = sum(verified)
                       resource.verifiedDeliveredQuantity += quantity
```

Completing a delivery does **not** reduce the need. Only a verified delivery does. The outstanding quantity is `required − verified`.

## 7. Unfulfilled need intelligence

Every scan (default 10 minutes):

1. Find open requests and their requirements.
2. Sum verified deliveries per requirement.
3. Compute outstanding = required − verified.
4. Classify urgency (critical overdue, high urgency, significant gap, moderate).
5. If an open `LEVEL_2` escalation already exists for the request, stop (cooldown).
6. Otherwise save a new escalation record, save an admin notification, publish `UNFULFILLED_NEED_ALERT`.

No AI decides that a need is resolved. The arithmetic uses verified deliveries only.

## 8. Real-time flow

```
business action → repository.save → RealtimePublisher.send
   → /topic/admin/events        (admins)
   → /topic/role/{ROLE}         (provider, volunteer)
   → /topic/user/{username}     (owner, provider, volunteer)
   → /topic/public/updates      (safe summary)
client → de-duplicate by eventId → dashboards refetch REST
```

- CONNECT carries the JWT; the handler stores `sessionId → User`.
- SUBSCRIBE is checked by `isAllowed`: admin topic for admins, user topic for that user, role topic for that role, public for any signed-in user.
- A socket error is logged and swallowed. The save stays committed.
- After a reconnect the client resubscribes once and each dashboard refetches REST data.

## 9. Role-based access

| Capability | Requester | Provider | Volunteer | Admin |
| --- | --- | --- | --- | --- |
| Create request | yes | no | yes | yes |
| Read own request | yes | party only | party only | all |
| Create allocation | no | own stock | no | yes |
| Accept delivery | no | no | self | yes |
| Dispatch | no | own allocation | yes | yes |
| Verify delivery | no | no | yes | yes |
| Verify request or user | no | no | no | yes |
| Read another user's notifications | no | no | no | read-all |

## 10. AI workflow

```
text → preprocessing → rule extraction (incident, location, population,
requirements, quantities, units, urgency) → confidence → missing fields
     → optional Gemini refinement (when configured and healthy)
     → Pydantic validation → response with requires_human_review
```

The Spring backend stores only the confidence and explanation on the request. It applies its own priority rules. Gemini output is never treated as an approval.

## 11. Known architectural limits

- Single-instance in-memory STOMP broker. Multiple instances need a broker relay.
- No multi-document transaction across collections; events follow the last save.
- The frontend refetches instead of applying deltas, so a burst of events causes several REST calls.
- AI extraction is rule-based in this environment (`spacy_model_loaded: false`).
