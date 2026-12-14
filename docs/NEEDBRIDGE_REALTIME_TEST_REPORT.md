# NeedBridge — Real-Time Test Report

Date: 14 December 2026
Script: `needbridge-backend/scripts/realtime-cross-role-check.mjs`
Result: **39/39 checks passed** against the local backend (STOMP over SockJS, `ws://127.0.0.1:8080/ws/websocket`).

## 1. What is verified

| Area | Check | Result |
| --- | --- | --- |
| CONNECT authentication | JWT is required on STOMP CONNECT | PASS |
| Subscription authorization | `/topic/user/alice` is refused to an anonymous session | PASS (unit test and live log) |
| Admin feed | Admin receives request, allocation, dispatch, delivery and resource events | PASS |
| Owner feed | Requester receives events for its own request, and only those | PASS |
| Provider feed | Provider receives events for its own allocation | PASS |
| Volunteer feed | Volunteer receives `VOLUNTEER_ASSIGNED` and delivery events | PASS |
| Outsider | A session with no role on the request receives 0 events | PASS |
| Reconnect | A reopened admin session receives a new event exactly once | PASS |
| Payload safety | Events carry display-safe fields only: no phone, no coordinates, no password, no token | PASS |
| Save before publish | Every event is sent after `repository.save` | PASS (service tests and live run) |

## 2. New dashboards and real-time

The three new module sets subscribe through the existing `useRealtimeEvent` hook:

| Module | Refreshes on |
| --- | --- |
| Provider · Available Requests | `REQUEST_CREATED`, `REQUEST_VERIFIED`, `REQUEST_UPDATED`, `ALLOCATION_CREATED`, `FULFILMENT_UPDATED` |
| Provider · Allocations | `ALLOCATION_ACCEPTED`, `ALLOCATION_REJECTED`, `RESOURCE_DISPATCHED`, `DELIVERY_UPDATED`, `DELIVERY_VERIFIED`, `FULFILMENT_UPDATED` |
| Volunteer · Assignments and History | `ALLOCATION_CREATED`, `ALLOCATION_ACCEPTED`, `VOLUNTEER_ASSIGNED`, `RESOURCE_DISPATCHED`, `DELIVERY_UPDATED`, `DELIVERY_VERIFIED` |
| Requester · Tracking | Refetches on every event for the selected request through `RequestDetailPage` and the tracking reload |

Every dashboard also refetches its REST data after a reconnect, so a missed event cannot leave stale numbers.

## 3. Browser evidence

- Volunteer session showed a live notification badge (`2`) while the flow script created allocations.
- Provider Available Requests refreshed without a manual reload after the flow script created a new request.
- Connection indicator showed `Live` in the header on every checked page.
- REST stays authoritative: the dashboards refetch instead of applying deltas, so an out-of-order event is harmless.

## 4. Limitations

- Two physical devices were not used; the check uses independent authenticated sessions in one process.
- A deployed (Render) run was not made: the deployed backend still runs the previous build.
- Chat or push notifications outside the browser are not part of the product.
