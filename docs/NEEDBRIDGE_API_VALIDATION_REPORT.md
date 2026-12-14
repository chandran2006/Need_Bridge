# NeedBridge — API Validation Report

Date: 14 December 2026
Every endpoint below was called against the running backend. Status words: PASS, PARTIAL, FAIL, NOT IMPLEMENTED, BLOCKED.

## 1. Endpoints used by the dashboards

| Screen | Endpoint | Status |
| --- | --- | --- |
| Requester · My Requests | `GET /requests` | PASS — own requests only |
| Requester · New Request | `POST /requests` | PASS — multi-requirement body |
| Requester · Tracking (new) | `GET /requests/{id}/deliveries` | PASS — allocations, requirements, fulfilments |
| Requester · History (new) | `GET /requests/{id}/history` | PASS — audit entries |
| Requester · Profile (new) | `GET /auth/me`, `PUT /auth/profile` | PASS |
| Provider · My Resources | `GET /resources`, `POST /resources`, `PUT /resources/{id}`, `PATCH /resources/{id}/availability` | PASS |
| Provider · Available Requests (new) | `GET /requests/available` | PASS |
| Provider · Allocations (new) | `GET /matching/allocations`, `POST /matching/allocations`, `PATCH /allocations/{id}/{reject,dispatch,complete}` | PASS |
| Provider · Inventory (new) | `GET /resources` | PASS — five quantities per item |
| Provider · History (new) | `GET /matching/allocations` | PASS |
| Volunteer · Overview and Assignments (new) | `GET /allocations`, `PATCH /allocations/{id}/{accept,dispatch,complete}` | PASS |
| Volunteer · History (new) | `GET /allocations` | PASS |
| Admin · Overview | `GET /admin/dashboard` | PASS |
| Admin · Requests | `GET /admin/requests`, `PATCH /admin/requests/{id}/verify` | PASS |
| Admin · Users | `GET /admin/users`, `PATCH /admin/users/{id}/verification` | PASS |
| Admin · Resources, Incidents, Escalations, Analytics, Audit, Map | `GET /admin/{resources,incidents,escalations,analytics,audit-logs}`, `GET /requests`, `GET /resources` | PASS |
| Notifications (all roles) | `GET /notifications`, `PATCH /notifications/{id}/read`, `PATCH /notifications/read-all` | PASS |

## 2. Contract mismatches found and fixed

| Mismatch | Fix |
| --- | --- |
| `VolunteerDashboard` called `allocationAPI.getProviderAllocations` (no such method) | `allocationAPI.getMine` → `GET /allocations` |
| Volunteer list endpoint was provider-only (`403`) | New role-scoped `GET /allocations` |
| `/dashboard/profile` had no profile screen | New `ProfilePage` using `/auth/me` and `/auth/profile` |
| Provider had no endpoint to discover open requests | New `GET /requests/available` |
| Requester had no way to see allocations for its request | New `GET /requests/{id}/deliveries` |
| Provider allocation offer could pick a resource with the wrong unit | Feed and offer modal require category and unit to match |

## 3. Response shapes used by the new screens

`GET /requests/available`:
```json
{ "content": [ { "id": "...", "title": "...", "category": "Food", "locationDescription": "Hosur",
  "priority": "HIGH", "priorityScore": 70, "status": "ACTIVE", "verificationStatus": "VERIFIED",
  "createdAt": "...", "requirements": [ { "requirementId": "...", "category": "Food",
  "itemName": "Rice bags", "requiredQuantity": 50, "fulfilledQuantity": 20,
  "remainingQuantity": 30, "unit": "bags", "yourAvailableQuantity": 80 } ] } ],
  "total_elements": 1 }
```

`GET /requests/{id}/deliveries`:
```json
{ "requestId": "...", "status": "PARTIALLY_FULFILLED",
  "requirements": [ ... ], 
  "allocations": [ { "id": "...", "providerId": "...", "volunteerId": "...", "quantity": 20,
    "unit": "bags", "status": "COMPLETED", "acceptedAt": "...", "dispatchedAt": "...",
    "completedAt": "...", "pickupAddress": "...", "deliveryAddress": "...",
    "deliveryInstructions": "..." } ],
  "fulfilments": [ { "id": "...", "deliveredQuantity": 20, "status": "DELIVERED",
    "confirmedBy": "...", "confirmationTimestamp": "..." } ] }
```

## 4. Validation and error handling

- Validation stays on the DTOs (`@NotBlank`, `@Positive`) and returns `400` with `{ "error": "..." }`.
- Unauthorized calls return `403`; a missing record returns `404`; a missing token returns `401`.
- No stack trace or secret is returned in an error body.
- The AI outage path is unchanged: a failed extraction is logged and the request is still created.

## 5. Not covered

- Admin tabs for allocations, fulfilments, duplicates and unfulfilled needs (API exists for some, no UI).
- Export endpoints (not implemented).
- Production API run against the deployed build (BLOCKED, see final acceptance report).
