# NeedBridge — Hackathon Demo Guide

A 7-minute demonstration that shows the real system, not slides.

---

## 1. Before you start

1. Warm the backend: open `https://need-bridge.onrender.com/api/v1/public/stats` in a tab. Wait for it (about 60 s on a sleeping free instance).
2. Open the frontend: https://needbridge-frontend-puce.vercel.app
3. Have two windows ready: Window A and Window B. Use two browser profiles or one normal window and one private window, so the sessions are truly separate.
4. Demo sign-in is one click on the login page when `VITE_SHOW_DEMO_LOGIN` is not `false`.

Demo accounts (seeded only when `SEED_DEMO_USERS=true`):

| Role | Username | Password |
| --- | --- | --- |
| Requester | `demo.requester` | `DemoRequester123!` |
| Provider | `demo.provider` | `DemoProvider123!` |
| Volunteer | `demo.volunteer` | `DemoVolunteer123!` |
| Admin | `demo.admin` | `DemoAdmin123!` |

These accounts and their records are **demo data**. Say so out loud. Do not present them as real beneficiaries.

## 2. The 7-minute script

**0:00 — Problem (20 s)**
"During a flood, requests arrive in many channels and nobody knows what has actually been delivered. NeedBridge tracks the gap between requested and verified."

**0:20 — Requester creates a need (Window A, 60 s)**
Sign in as requester, create "50 food packets, Hosur". Point at the request id, status `Pending` and the outstanding quantity.

**1:20 — Admin sees it live (Window B, 60 s)**
Sign in as admin. The request count and the request table update without a refresh. Verify the request. The requester tab updates its status at once.

**2:20 — Provider matches and reserves (Window B, 60 s)**
Sign in as provider in a third tab (or switch accounts). Show the matching request, create an allocation for 30 of the 50. Show available and reserved quantity; the stock moved from available to reserved and cannot be double-booked (try a second allocation of 40 — it is refused).

**3:20 — Volunteer delivers (60 s)**
Accept the allocation as volunteer, dispatch, complete. The requester sees the delivery progress live.

**4:20 — The important part: verified fulfilment (90 s)**
Show that the requirement still reads 30 delivered but **0 verified** until confirmation. Confirm the delivery. Now fulfilled = 30 of 50, outstanding = 20, status `Partially Fulfilled`.

Say the line: "Accepted is not delivered. Delivered is not verified. Only verified quantity counts."

**5:50 — Unfulfilled need intelligence (40 s)**
Open the admin escalations or wait for the scan. The alert shows the shortfall with the request reference. This is the feature that makes NeedBridge different.

**6:30 — Security and real-time proof (30 s)**
Open the request URL while signed in as a stranger: `403`. Show the `Live` badge in the header. Disconnect the network for a few seconds; the badge goes to `Reconnecting`, then `Live` and the data refreshes.

## 3. What to say about the AI

- "The AI reads free text and proposes incident, location, families, requirements and urgency, with a confidence score and missing fields."
- "It is advisory. Priority, allocation, inventory and fulfilment are decided by the backend rules."
- In this environment the rule engine handles it (`model_used: "rules"`) because the spaCy model is not loaded. Do not claim Gemini is active unless `/ai/status` answers and shows it.

## 4. Questions you should expect

| Question | Answer |
| --- | --- |
| What if the socket drops? | "The actions still work through REST. On reconnect the dashboards refetch and the badge returns to Live." |
| Can a provider steal another provider's stock? | "No. The API checks ownership; a second allocation beyond stock returns 400." |
| Can a stranger read a request? | "No. Owner, admin or an allocation party only; verified live." |
| What happens with two providers for one need? | "Partial fulfilment: each allocation is reserved separately, and verified quantities add up." |
| Is this production ready? | "The workflow and security checks pass locally and against Atlas. Production still needs this build deployed and one real two-device run." |

## 5. Honest limits to state

- One backend instance only; a shared broker is needed to scale out.
- Frontend has no unit test suite; browser and scripted end-to-end checks are the evidence.
- Unfulfilled alerts start after the scan interval, not instantly.
