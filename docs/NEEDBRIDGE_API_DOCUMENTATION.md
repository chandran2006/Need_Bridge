# NeedBridge — API Documentation

Base URL (local): `http://localhost:8080` · Base URL (deployed): `https://need-bridge.onrender.com`
All REST paths start with `/api/v1`. Authentication is a JWT in `Authorization: Bearer <token>`.

Response errors use `{ "error": "message" }`. No stack trace and no secret is returned.

---

## 1. Authentication

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| POST | `/auth/register` | public | Register a requester, provider or volunteer. `ADMIN` is rejected. |
| POST | `/auth/login` | public | Sign in, returns `token`, `username`, `role`, `verificationStatus` |
| GET | `/auth/me` | signed in | Current profile |
| PUT | `/auth/profile` | signed in | Update own profile |
| POST | `/auth/logout` | signed in | Client-side token drop |
| POST | `/auth/admin-register` | public, key required | Legacy admin creation path; requires the sign-up key |
| GET | `/admin-auth/setup-status` | public | Is the first admin created? |
| POST | `/admin-auth/login` | public, rate limited | Admin sign in |
| POST | `/admin-auth/register` | public, key required | First administrator only |
| POST | `/admin-auth/administrators` | ADMIN | Add another administrator |

Ordinary registration cannot create an administrator. That is enforced in `AuthController`.

## 2. Requests

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| POST | `/requests` | REQUESTER, ADMIN, VOLUNTEER | Creates and saves, then publishes `REQUEST_CREATED` |
| GET | `/requests` | signed in | Admin sees all; others see their own. `page`, `size`, `status`, `sort` |
| GET | `/requests/{id}` | admin, owner, allocation party | Full request |
| PUT | `/requests/{id}` | owner, admin | Edit; publishes `REQUEST_UPDATED` |
| PATCH | `/requests/{id}/status` | owner, admin | Status change; `CANCELLED` publishes `REQUEST_CANCELLED` |
| GET | `/requests/{id}/history` | admin, owner, allocation party | Audit-log history, oldest first |
| GET | `/requests/urgent` | ADMIN | Critical and high priority |
| GET | `/requests/unfulfilled` | ADMIN | Outstanding quantities from verified deliveries |

Create body:

```json
{
  "title": "Food for 25 families",
  "description": "Flood relief",
  "category": "Food",
  "locationDescription": "Hosur",
  "contactPhone": "9000000001",
  "requirements": [
    { "category": "Food", "itemName": "Food packets", "requiredQuantity": 50, "unit": "packets" }
  ]
}
```

## 3. Resources

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| POST | `/resources` | active provider | Saves; publishes `RESOURCE_UPDATED` |
| GET | `/resources` | signed in | Admin sees all; a provider sees its own |
| GET | `/resources/{id}` | signed in | One resource |
| PUT | `/resources/{id}` | owner, admin | Edit |
| PATCH | `/resources/{id}/availability` | owner, admin | Saves, then publishes `RESOURCE_AVAILABILITY_CHANGED` |
| GET | `/resources/available` | signed in | Verified and available, optional `category` |
| GET | `/resources/nearby` | signed in | `longitude`, `latitude`, `maxDistanceMeters` (2dsphere) |

## 4. Matching and allocations

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| POST | `/matching/run/{requestId}` | signed in | Candidate providers for one requirement |
| GET | `/matching/{requestId}/candidates` | signed in | Same, read-only |
| POST | `/matching/allocations` | provider (own stock), admin | Atomic reservation; `400 Insufficient resource quantity available` when short |
| GET | `/matching/allocations` | provider, admin | Provider's allocations |
| GET | `/allocations` | signed in | The caller's own delivery work: admin all, provider own stock, volunteer its assignments plus open `PENDING` deliveries; other roles get an empty list. The dashboards read this |
| GET | `/allocations/{id}` | admin, provider, volunteer, request owner | One allocation |
| PATCH | `/allocations/{id}/accept` | volunteer (self), admin | `PENDING` → `ACCEPTED`; a delivery assigned to another volunteer returns `403` |
| PATCH | `/allocations/{id}/reject` | provider, admin | `PENDING` → `REJECTED`, reservation released |
| PATCH | `/allocations/{id}/dispatch` | assigned volunteer, owning provider, admin | `ACCEPTED` → `DISPATCHED`, reserved → dispatched |
| PATCH | `/allocations/{id}/complete` | assigned volunteer, owning provider, admin | `DISPATCHED` → `COMPLETED`, creates a pending fulfilment |

Allocation statuses: `PENDING`, `ACCEPTED`, `REJECTED`, `DISPATCHED`, `COMPLETED`, `CANCELLED`.

## 5. Fulfilments

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| GET | `/fulfilments?requestId=` | admin, request owner, provider of those deliveries | `403` otherwise |
| GET | `/fulfilments/{id}` | admin, owner, provider | One fulfilment |
| POST | `/fulfilments/{id}/confirm` | signed-in delivery role | Verified quantity; updates requirement and resource |
| GET | `/fulfilments/unfulfilled` | signed in | Pending or short deliveries |
| GET | `/fulfilments/overdue` | signed in | Delivered but short after 3 days |

Only `DELIVERED` and `CONFIRMED` fulfilments reduce the outstanding quantity.

## 6. Notifications

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| GET | `/notifications` | signed in | Own notifications, `page`, `size`, adds `unread_count` |
| PATCH | `/notifications/{id}/read` | owner | Mark one read |
| PATCH | `/notifications/read-all` | signed in | Mark all read |
| GET | `/notifications/unread-count` | signed in | Badge count |

## 7. Administration

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| GET | `/admin/dashboard` | ADMIN | Counters and totals |
| GET | `/admin/users` | ADMIN | `role`, `verificationStatus`, `page`, `size` |
| PATCH | `/admin/users/{id}/verification` | ADMIN | Publishes `USER_VERIFICATION_UPDATED` |
| GET | `/admin/requests` | ADMIN | `status`, `priority`, `sortBy` |
| PATCH | `/admin/requests/{id}/verify` | ADMIN | `verified`, `reason`; publishes `REQUEST_VERIFIED` / `REQUEST_REJECTED` |
| GET | `/admin/resources` | ADMIN | All resources |
| GET | `/admin/incidents` | ADMIN | Incidents |
| GET | `/admin/analytics` | ADMIN | Aggregate numbers |
| GET | `/admin/audit-logs` | ADMIN | Latest audit entries |
| GET | `/admin/escalations` | ADMIN | Open escalations |
| PATCH | `/admin/duplicates/{id}/review` | ADMIN | Decision kept as advisory |

## 8. Incidents, public and health

| Method | Path | Access | Notes |
| --- | --- | --- | --- |
| POST | `/incidents` | ADMIN | Create an incident |
| GET | `/incidents`, `/incidents/{id}` | signed in | Read |
| PATCH | `/incidents/{id}/status` | ADMIN | Status change |
| GET | `/public/stats` | public | Landing page impact numbers |
| GET | `/health/db` | public | Database ping |
| POST | `/ai/check-duplicates` | signed in | Duplicate check through the AI service |

## 9. Real-time (STOMP over SockJS)

Endpoint: `/ws` (SockJS). Native WebSocket transport: `/ws/websocket`.
CONNECT header: `Authorization: Bearer <jwt>` (the header name is case-sensitive).

| Destination | Who may subscribe | Content |
| --- | --- | --- |
| `/topic/admin/events` | ADMIN | Every operational event |
| `/topic/role/RESOURCE_PROVIDER` | providers, admin | Provider opportunities and own allocation events |
| `/topic/role/VOLUNTEER` | volunteers, admin | Delivery opportunities |
| `/topic/user/{username}` | that user, admin | Private events and notifications |
| `/topic/public/updates` | any signed-in user | Safe aggregate updates only |

Event envelope:

```json
{
  "eventId": "uuid",
  "eventType": "REQUEST_CREATED",
  "entityType": "REQUEST",
  "entityId": "request id",
  "timestamp": "2026-12-14T08:00:00Z",
  "version": 42,
  "status": "PENDING",
  "audience": "ADMIN",
  "data": { "requestId": "...", "title": "...", "category": "Food", "priority": "HIGH", "area": "Hosur", "status": "PENDING" }
}
```

Event types sent today: `REQUEST_CREATED`, `REQUEST_UPDATED`, `REQUEST_CANCELLED`, `REQUEST_VERIFIED`, `REQUEST_REJECTED`, `ALLOCATION_CREATED`, `ALLOCATION_ACCEPTED`, `ALLOCATION_REJECTED`, `VOLUNTEER_ASSIGNED`, `RESOURCE_DISPATCHED`, `RESOURCE_UPDATED`, `RESOURCE_AVAILABILITY_CHANGED`, `DELIVERY_UPDATED`, `DELIVERY_VERIFIED`, `FULFILMENT_UPDATED`, `UNFULFILLED_NEED_ALERT`, `NOTIFICATION_CREATED`, `USER_VERIFICATION_UPDATED`, `DUPLICATE_REVIEWED`.

## 10. AI service (FastAPI)

Base URL (local): `http://127.0.0.1:8000`

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/health` | Service and model state |
| POST | `/ai/extract` | Rule-based extraction |
| POST | `/ai/extract/gemini` | Gemini extraction when configured |
| POST | `/ai/check-duplicates` | Similarity check |
| GET | `/ai/status` | Provider status (slow in this environment; see test report) |
| GET | `/ai/capabilities` | What is loaded |
| POST | `/ai/semantic/load` | Load the sentence-transformer model |

Example result for "Flood affected 30 families near Hosur. Need drinking water, food packets and medicines urgently.":

```json
{
  "incident": "FLOOD",
  "location": "Hosur",
  "affected_population": { "families": 30 },
  "requirements": [ { "category": "FOOD", "item": "food packets" },
                    { "category": "MEDICINE", "item": "medicines" },
                    { "category": "WATER", "item": "drinking water" } ],
  "urgency": "HIGH",
  "confidence": 0.61,
  "missing_information": ["quantity", "unit"],
  "requires_human_review": true,
  "model_used": "rules"
}
```

The backend never accepts AI output as an approval. Priority, allocation, inventory and fulfilment stay in Java.
