# NeedBridge Backend API Contract

Base URL: `http://<host>:8080`

All protected endpoints need this header:

```
Authorization: Bearer <JWT>
```

Roles: `ADMIN`, `REQUESTER`, `RESOURCE_PROVIDER`, `VOLUNTEER`.

Public paths (no JWT): `/api/v1/auth/**`, `/api/v1/public/**`, `/api/v1/health/**`, `/health`, `/swagger-ui/**`, `/api-docs/**`.
No controller currently implements `/api/v1/public/**`.

Error shape: `{ "error": "<message>" }`.

---

## 1. Auth – `/api/v1/auth`

| Method | Endpoint | Role | Request body | Response |
|---|---|---|---|---|
| POST | `/register` | Public | `{username, password, email, role}` | `{token, username, email, role, verificationStatus}` |
| POST | `/admin-register` | Public + admin secret | `{username, password, email, adminSecretKey}` | `{token, username, email, role, verificationStatus}` |
| POST | `/login` | Public | `{username, password}` | `{token, username, email, role, verificationStatus}` |
| GET | `/me` | Authenticated | – | `{id, username, email, role, verificationStatus, verified, providerProfile, volunteerProfile}` |
| PUT | `/profile` | Authenticated | `{email?, phone?}` | Profile response |
| POST | `/logout` | Authenticated | – | `{status: "logged_out"}` |

Validation and rules:

- `username` non-blank; `password` minimum 8 characters; `email` valid.
- Public registration with role `ADMIN` returns **403**.
- Admin registration (POST `/api/v1/admin-auth/register`) compares `adminSecretKey` with `ADMIN_SIGNUP_KEY` (`ADMIN_SECRET_KEY` is the legacy fallback). Wrong key returns **403**. Missing configuration returns **503**. When an administrator already exists it returns **409**. Too many attempts return **429**.
- Administrator sign-in (POST `/api/v1/admin-auth/login`) uses email and password, then checks the `ADMIN` role. Wrong password or unknown email returns **401**; a non-admin account returns **403**.
- Passwords are stored with `BCryptPasswordEncoder`.
- JWT is issued on registration and login.

---

## 2. Requests – `/api/v1/requests`

| Method | Endpoint | Role | Request body / query | Response |
|---|---|---|---|---|
| POST | `/` | REQUESTER, ADMIN, VOLUNTEER | `{title, description, requirements[], incidentId, locationDescription, longitude, latitude, category, contactPhone, source, notes}` | 201 Request response |
| GET | `/` | Authenticated | `page, size, status, sort` | Paginated request list |
| GET | `/{id}` | ADMIN or owner | – | Request response |
| PUT | `/{id}` | REQUESTER, ADMIN; owner or ADMIN | `{title, description, requirements[{id, category, itemName, requiredQuantity, unit, location, notes}], locationDescription, longitude, latitude}` | Request response |
| PATCH | `/{id}/status` | REQUESTER, ADMIN; owner or ADMIN | `{status}` | Request response |
| GET | `/urgent` | ADMIN | `page, size` | Paginated request list |
| GET | `/unfulfilled` | ADMIN | `page, size` | Paginated unfulfilled list |
| GET | `/{id}/history` | ADMIN or owner | – | `{id, statusHistory:[{status, updatedAt}]}` |

Validation and rules:

- `title` non-blank; `requirements` not null; `category` non-blank.
- Each requirement: `category` non-blank, `requiredQuantity` positive, `unit` non-blank.
- On create, each requirement gets a generated UUID.
- On update, a requirement `id` must belong to the request. Unknown IDs return **400** and the message `Requirement not found: <id>`. Existing IDs and fulfilled quantities are preserved.
- A requirement without an `id` is added as a new requirement.
- The request list response uses `content, page, size, totalElements, totalPages, first, last` (camelCase). Other controllers use `total_elements` and `total_pages`.

Request status values: `PENDING`, `ACTIVE`, `IN_PROGRESS`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`.

Priority values: `CRITICAL`, `HIGH`, `MEDIUM`, `LOW`.

---

## 3. Resources – `/api/v1/resources`

| Method | Endpoint | Role | Request body / query | Response |
|---|---|---|---|---|
| POST | `/` | Authenticated + active provider profile | `{category, itemName, totalQuantity, unit, expiryDate, locationDescription, longitude, latitude}` | Resource response |
| GET | `/` | Authenticated | `page, size, category, status` | Paginated resource list |
| GET | `/nearby` | Authenticated | `longitude, latitude, maxDistanceMeters, page, size` | Paginated `{resource, distanceMeters}` |
| GET | `/{id}` | Authenticated | – | Resource response |
| PUT | `/{id}` | ADMIN or owning provider | `{itemName, totalQuantity, expiryDate, locationDescription, longitude, latitude}` | Resource response |
| PATCH | `/{id}/availability` | RESOURCE_PROVIDER, ADMIN | `{status}` | Resource response |
| GET | `/available` | Authenticated | `page, size, category` | Paginated resource list |

Validation and rules:

- `category`, `itemName`, `unit` non-blank; `totalQuantity` positive.
- Resource status values: `AVAILABLE`, `RESERVED`, `DISPATCHED`, `OUT_OF_STOCK`, `DEACTIVATED`.
- Resource quantity fields: `totalQuantity`, `availableQuantity`, `reservedQuantity`, `dispatchedQuantity`, `verifiedDeliveredQuantity`.

---

## 4. Matching and allocations – `/api/v1/matching`

| Method | Endpoint | Role | Request body / query | Response |
|---|---|---|---|---|
| POST | `/run/{requestId}` | Authenticated | `{requirementId}` | `{requirementId, candidates[], explanation}` |
| GET | `/{requestId}/candidates` | Authenticated | `requirementId` (optional), `page, size` | `{requirementId, candidates[], explanation}` |
| POST | `/allocations` | Authenticated | `{requestId, requirementId, resourceId, quantity, volunteerId, deliveryInstructions, pickupAddress, deliveryAddress}` | Allocation response |
| GET | `/allocations` | RESOURCE_PROVIDER, ADMIN | `page, size` | Paginated allocation list |

Matching rules:

- The requirement ID must belong to the request. Unknown IDs return **400**.
- If `requirementId` is omitted on the GET endpoint, the first requirement of the request is used.
- A request with no requirements returns **400**.
- Candidates are filtered by category, unit, availability and positive quantity.
- Partial candidates are included and marked `(partial; combine providers)`.
- Score uses category, availability, verification, expiry and location.

Allocation rules:

- `quantity` must be positive.
- The requirement must belong to the request.
- The resource category and unit must match the requirement.
- Reservation is atomic: it succeeds only when `availableQuantity >= quantity`, and it prevents over-allocation.
- Allocation status flow: `PENDING` → `ACCEPTED` → `DISPATCHED` → `COMPLETED`, or `PENDING` → `REJECTED`.

---

## 5. Allocation actions – `/api/v1/allocations`

| Method | Endpoint | Role | Request body | Response |
|---|---|---|---|---|
| GET | `/{id}` | Authenticated | – | Allocation response |
| PATCH | `/{id}/accept` | Authenticated | `{volunteerId?}` | Allocation response |
| PATCH | `/{id}/reject` | RESOURCE_PROVIDER, ADMIN | `{rejectionReason}` | Allocation response |
| PATCH | `/{id}/dispatch` | VOLUNTEER, RESOURCE_PROVIDER, ADMIN | – | Allocation response |
| PATCH | `/{id}/complete` | VOLUNTEER, ADMIN | – | Allocation response |

Rules:

- Accept and reject require status `PENDING`.
- Dispatch requires status `ACCEPTED`.
- Complete requires status `DISPATCHED`.
- Reject releases reserved quantity.
- Dispatch moves reserved quantity to dispatched quantity.

Known limitation: `GET /allocations/{id}` is authenticated only. It does not check that the caller is the provider, volunteer, requester or admin.

---

## 6. Fulfilments – `/api/v1/fulfilments`

| Method | Endpoint | Role | Request body / query | Response |
|---|---|---|---|---|
| GET | `/` | Authenticated | `requestId, page, size` | Paginated fulfilment list |
| GET | `/unfulfilled` | Authenticated | – | `{content:[...]}` |
| GET | `/overdue` | Authenticated | – | `{content:[...]}` |
| POST | `/{id}/confirm` | VOLUNTEER, RESOURCE_PROVIDER, ADMIN, REQUESTER | `{deliveredQuantity, proofUrl, notes}` | Fulfilment response |
| GET | `/{id}` | Authenticated | – | **404** (not implemented) |

Rules:

- `deliveredQuantity` must not be negative.
- Confirmation sets status `DELIVERED` and records `confirmedBy` and `confirmationTimestamp`.
- Only `DELIVERED` and `CONFIRMED` fulfilments count as verified delivery.
- `PENDING_DELIVERY` and `DISPUTED` fulfilments do not reduce the outstanding quantity.
- Verified delivery increases the resource `verifiedDeliveredQuantity`.
- The requirement `fulfilledQuantity` is recomputed from verified fulfilments.
- Outstanding quantity = `max(0, requiredQuantity - verifiedDeliveredQuantity)`.
- Status becomes `PARTIALLY_FULFILLED` when some quantity is verified, and `FULFILLED` when all requirements are met.

---

## 7. Admin – `/api/v1/admin` (ADMIN only)

| Method | Endpoint | Query / body | Response |
|---|---|---|---|
| GET | `/dashboard` | – | Dashboard counts |
| GET | `/users` | `page, size, role, verificationStatus` | Paginated user summaries |
| GET | `/incidents` | `page, size, status` | Paginated incident summaries |
| GET | `/requests` | `page, size, status, priority, sortBy` | Paginated request entities |
| GET | `/resources` | `page, size, category, status` | Paginated resource entities |
| GET | `/analytics` | – | Analytics response |
| GET | `/audit-logs` | `page, size, resourceType` | Paginated audit logs |
| GET | `/escalations` | – | `{content:[...]}` |
| PATCH | `/requests/{id}/verify` | `{verified: boolean}` | `{id, status, verificationStatus, verified}` |
| PATCH | `/duplicates/{id}/review` | `{decision, notes}` | `{id, status, reviewedBy, reviewDecision, reviewNotes}` |

---

## 8. Notifications – `/api/v1/notifications`

| Method | Endpoint | Role | Query | Response |
|---|---|---|---|---|
| GET | `/` | Authenticated | `page, size` | `{content, page, size, total_elements, total_pages, unread_count}` |
| PATCH | `/{id}/read` | Authenticated | – | `{status: "read"}` |
| GET | `/unread-count` | Authenticated | – | `{unread_count}` |

A user can mark only their own notification as read.

---

## 9. Incidents – `/api/v1/incidents`

| Method | Endpoint | Role | Request body | Response |
|---|---|---|---|---|
| POST | `/` | Authenticated | `{title, description, type, longitude, latitude}` | `{id, code, title, type, status}` |
| GET | `/{id}` | Authenticated | – | Incident detail or 404 |
| GET | `/` | Authenticated | – | Incident list |
| PATCH | `/{id}/status` | Authenticated | `{status}` | `{id, status}` |

`title` and `type` are required on create.

---

## 10. AI helper – `/api/v1/ai`

| Method | Endpoint | Role | Request body | Response |
|---|---|---|---|---|
| POST | `/check-duplicates` | Authenticated | Arbitrary JSON | `{candidates: [], explanation}` |

This endpoint is a stub. It does not call the FastAPI AI service.

---

## 11. Health – `/api/v1/health`

| Method | Endpoint | Role | Response |
|---|---|---|---|
| GET | `/db` | Public | 200 `{ok, database, message}` or 503 with the same fields |

The health check uses a MongoDB `ping` command. It never returns the connection string, username or password.

---

## Remaining authorization notes

- `GET /api/v1/allocations/{id}` is authenticated only; it does not check ownership.
- `POST /api/v1/matching/allocations` is authenticated only; it does not restrict the caller role.
- `GET /api/v1/requests/urgent` and `GET /api/v1/requests/unfulfilled` are ADMIN only.
- `GET /api/v1/fulfilments/{id}` is not implemented and returns 404.
- `/api/v1/public/**` is permitted by security but no controller implements it.
