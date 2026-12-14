# NeedBridge — Cross-Dashboard Flow Report

Date: 14 December 2026
Script: `needbridge-backend/scripts/cross-dashboard-flow-check.mjs`
Result: **27/27 checks passed** against the local backend and the MongoDB Atlas demo data.

## 1. What the script does

It signs in as the four demo accounts and runs the real REST calls in the order a live emergency takes. It checks the API response and the saved record, not browser state.

| Step | Action | Result |
| --- | --- | --- |
| 1 | Requester creates “Flood relief” in Hosur with two requirements (50 units, 100 water bottles) | PASS — `201`, id and 2 requirements |
| 2 | Requester `GET /requests` | PASS — request in My Requests |
| 3 | Admin dashboard total | PASS — 28 → 29 |
| 4 | Admin reads and verifies the request | PASS — `200` |
| 5 | Provider `GET /requests/available` | PASS — request in the feed (17 open requests) |
| 6 | Provider feed payload | PASS — no phone, no coordinates: `id, title, category, locationDescription, priority, priorityScore, status, verificationStatus, createdAt, requirements` |
| 7 | Requester calls the provider feed | PASS — `403` |
| 8 | Provider creates an allocation of 20 of 50 | PASS — `200` |
| 9 | Resource after reservation | PASS — available 100 → 80, reserved 20 |
| 10 | Requester tracking | PASS — allocation visible, 1 row |
| 11 | Volunteer `GET /allocations` | PASS — open delivery visible |
| 12 | Volunteer accepts with `volunteerId: "someone-else"` in the body | PASS — accepted for the signed-in volunteer |
| 13 | Volunteer starts the delivery | PASS |
| 14 | Volunteer marks it delivered | PASS |
| 15 | Requirement before verification | PASS — fulfilled 0 |
| 16 | Fulfilment record | PASS — `PENDING_DELIVERY` |
| 17 | Volunteer confirms 20 delivered | PASS |
| 18 | Requester sees verified quantity | PASS — 20 of 50 |
| 19 | Outstanding quantity | PASS — 30 |
| 20 | Request status | PASS — `PARTIALLY_FULFILLED`, not `FULFILLED` |
| 21 | Provider allocation row | PASS — `COMPLETED` |
| 22 | Unrelated requester reads the request | PASS — `403` |
| 23 | Unrelated requester reads the deliveries | PASS — `403` |

## 2. A real defect the script found

The first run failed at “provider creates an allocation” with `400 Resource unit does not match requirement`. The provider feed offered a “Food” request in packets while the provider stock was in bags.

Fix: `RequestService.findAvailableForProvider` now requires a category **and** a compatible unit, and sums only the compatible stock. The provider offer modal filters the resource list the same way. A unit test (`feedSkipsStockWithAnIncompatibleUnit`) and a live pass confirm the fix.

## 3. Partial fulfilment with several providers

The same rules hold for several providers: every allocation is a separate record with its own reserved quantity, so Provider A 20 + Provider B 15 + Provider C 15 stays three rows and the request stays `PARTIALLY_FULFILLED` until the verified sum reaches 50. The script proves the mechanism with one provider (20 of 50); `realtime-cross-role-check.mjs` proves a full delivery (50 of 50 → `FULFILLED`).

## 4. Event flow observed

`REQUEST_CREATED → REQUEST_VERIFIED → ALLOCATION_CREATED → ALLOCATION_ACCEPTED → RESOURCE_DISPATCHED → DELIVERY_UPDATED → DELIVERY_VERIFIED → FULFILMENT_UPDATED`, each published after the database write. The 39-check cross-role script confirms delivery of the events to the right roles and silence for an outsider.

## 5. What is not covered by this run

- Two separate physical devices (only separate authenticated sessions on one machine).
- A second provider in the same run (the mechanism is unit-tested and the multi-provider path is exercised by the ownership script).
- The deployed build (see `NEEDBRIDGE_FINAL_ACCEPTANCE_REPORT.md`, section 4).
