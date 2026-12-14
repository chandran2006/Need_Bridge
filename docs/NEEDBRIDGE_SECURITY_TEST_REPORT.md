# NeedBridge — Security Test Report

Date: 14 December 2026
This round re-ran the ownership suite and added coverage for the new endpoints.

## 1. Suites run

| Suite | Command | Result |
| --- | --- | --- |
| Backend unit and integration tests | `mvn -q test` | PASS — 82 tests, 0 failures |
| Ownership and role run | `node scripts/security-ownership-check.mjs` | PASS — 15/15 |
| Cross-dashboard flow | `node scripts/cross-dashboard-flow-check.mjs` | PASS — 27/27 (includes 3 negative checks) |
| Real-time cross-role | `node scripts/realtime-cross-role-check.mjs` | PASS — 39/39 |

## 2. Role matrix for the new endpoints

| Endpoint | Requester | Provider | Volunteer | Admin |
| --- | --- | --- | --- | --- |
| `GET /requests/available` | `403` (checked live) | `200`, own stock only | `403` | `200` (empty feed) |
| `GET /requests/{id}/deliveries` | own request `200`, other `403` (checked) | allocation party `200` | allocation party `200` | `200` |
| `GET /allocations` | empty list | own allocations | own assignments plus open `PENDING` | all |
| `PATCH /allocations/{id}/accept` | `403` | `403` | self only; another volunteer's delivery `403` | any |
| `PATCH /allocations/{id}/dispatch` | `403` | owning allocation `200`, other `403` | assigned volunteer `200`, other `403` | any |
| `PATCH /allocations/{id}/complete` | `403` | owning allocation `200`, other `403` | assigned volunteer `200`, other `403` | any |

All of these rules are unit-tested in `OwnershipRulesTest` (19 tests) so they cannot regress silently.

## 3. Data exposed by the provider feed

`GET /requests/available` returns only `id, title, category, locationDescription, priority, priorityScore, status, verificationStatus, createdAt, requirements[requirementId, category, itemName, requiredQuantity, fulfilledQuantity, remainingQuantity, unit, yourAvailableQuantity]`.

It returns no phone number, no description body and no coordinates. The live check asserts the field list.

## 4. Inventory integrity

- Reservation is atomic (`findAndModify` with `availableQuantity >= quantity`), so stock cannot go negative.
- A provider can reserve only its own stock (`403` otherwise, live check).
- Rejecting an allocation releases the reservation.
- Verified quantity, not allocation, drives the fulfilled quantity (flow check: 20 of 50 after verification, request `PARTIALLY_FULFILLED`).

## 5. Findings fixed in this round

| Finding | Fix |
| --- | --- |
| Any volunteer could dispatch or complete any delivery | Assignment check on both endpoints |
| A volunteer could accept a delivery already assigned to another volunteer | `403` when another volunteer holds it |
| Provider feed offered stock with the wrong unit | Category and unit must both match |
| Demo provider could not add stock (no active profile) | Demo seeding sets an active provider profile; real sign-ups still wait for admin verification |

## 6. Still open (honest)

- JWT is kept in `localStorage`; an httpOnly cookie is not implemented.
- No Content-Security-Policy header.
- No general API rate limiter beyond the admin sign-in limiter.
- MongoDB credentials were shared earlier in this project and must be rotated by the owner.
