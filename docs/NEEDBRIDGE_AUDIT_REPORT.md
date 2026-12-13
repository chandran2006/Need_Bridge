# NeedBridge — Audit Report

Date: 2026-12-13
Repository root: `C:\Users\ganes\OneDrive\Desktop\NeedBridge`
Git: not a repository (no `.git`), so no commits and no branch history. All changes are local.

## 1. Build and runtime state at the start of this audit

| Item | State |
|---|---|
| Frontend build | passed, but the browser showed no styling |
| Backend build from source | failed (compile errors) |
| Backend jar | existed, built from older source |
| MongoDB | unreachable (no local `mongod`, no Docker, no `MONGO_URI`) |
| AI service | started, Gemini key present but rejected by Google |

## 2. Defects

### D1 — No Tailwind CSS in the browser
- File: `needbridge-frontend/vite.config.js`
- Severity: Critical
- Root cause: the `@tailwindcss/vite` plugin was never registered. `@import "tailwindcss"` is a no-op without it, so no utility class was generated. Evidence: `h1` computed `font-size: 16px`, 176 CSS rules, unstyled layout.
- Fix: added `tailwindcss()` to the plugin list.
- Test: browser computed styles.
- Result: `h1` 48px, header `position: sticky`, 244+ rules, no console errors.

### D2 — Registration and login failed for every user
- Files: `security/JwtService.java`, `controller/AuthController.java`
- Severity: Critical
- Root cause: `app.jwt.secret` defaults to `change-me-in-production` (184 bits). JJWT rejects HMAC keys under 256 bits with `WeakKeyException`, thrown after `userRepository.save`, so the account existed but no token was returned, and the response was 403.
- Fix: derive the key with SHA-256 in `JwtService.key()`; create the token before saving the user; return 401 on bad credentials.
- Test: `POST /auth/register` and `POST /auth/login`.
- Result: register 200 with token, login 200, wrong password 401, no orphan users.

### D3 — Backend source did not compile
- Files: `controller/AiController.java`, `service/DuplicateDetectionService.java`, `service/RequestService.java`
- Severity: Critical
- Root cause: record-style accessors used on a Lombok class, a setter that did not exist (`setText`), `Map.of` with null values, and a `Request` passed to a method that expects a `Map`.
- Fix: getters, `requestText` setter, null-tolerant `LinkedHashMap`, and a new `detectDuplicates(Request)` overload.
- Test: `mvn -q package -DskipTests`.
- Result: exit 0.

### D4 — Deliveries could never be verified
- File: `service/ResourceMatchingService.java`
- Severity: Critical
- Root cause: nothing created a `Fulfilment` document, so `POST /fulfilments/{id}/confirm` had no target and outstanding quantity never changed.
- Fix: `completeAllocation` creates one `PENDING_DELIVERY` fulfilment per allocation (idempotent).
- Test: full allocation flow.
- Result: fulfilment created, confirm 200, requirement `fulfilledQuantity` updated, request `FULFILLED`.

### D5 — Browser blocked every API call
- Files: `config/SecurityConfig.java`, `config/CorsConfig.java`
- Severity: Critical
- Root cause: a `CorsConfigurationSource` bean existed, but the filter chain never called `.cors(...)`, so no `Access-Control-Allow-Origin` header was sent. Console: `net::ERR_FAILED`.
- Fix: `.cors(Customizer.withDefaults())`.
- Test: `GET /api/v1/public/stats` from the page.
- Result: 200, no console errors.

### D6 — Providers could not be activated
- Files: `controller/AdminController.java`, `service/AdminService.java`, `repository/UserRepository.java`
- Severity: High
- Root cause: no endpoint changed `providerProfile.active`, and resource creation requires it, so every provider got 403.
- Fix: `PATCH /api/v1/admin/users/{id}/verification` sets verified status, provider activation and an audit entry.
- Test: verify provider, then create resource.
- Result: 403 before, 200 after.

### D7 — Provider could not complete its own delivery
- File: `controller/AllocationController.java`
- Severity: Medium
- Root cause: `complete` allowed only VOLUNTEER and ADMIN.
- Fix: the owning provider is also allowed, with an ownership check.
- Test: `PATCH /allocations/{id}/complete`.
- Result: 200, allocation `COMPLETED`.

### D8 — Hardcoded statistics
- Files: `pages/PublicPage.jsx`, `service/AdminService.java`, new `controller/PublicController.java`
- Severity: High
- Root cause: landing impact values were literal `'0'`; admin `activeProviders`, `activeVolunteers`, `pendingVerification` were literal `0`.
- Fix: `GET /api/v1/public/stats` plus repository counts.
- Test: browser and API.
- Result: live values 2 / 3 / 1 / 1 on the landing page; admin counts match the database.

### D9 — Admin sidebar links led to a blank redirect
- Files: `pages/AdminDashboard.jsx`, `App.jsx`, `layouts/Sidebar.jsx`
- Severity: High
- Root cause: the sidebar used `/dashboard/users`, `/dashboard/requests`, ..., but `App.jsx` only declared `dashboard/admin/*`; unknown paths fell through to `/`. The admin dashboard kept its tab in local state only.
- Fix: added admin child routes and made the tab follow the URL; added an Escalations link.
- Test: open `/dashboard/users`.
- Result: URL kept, users table rendered with 8 rows.

### D10 — Wrong sidebar subtitle for non-admins
- File: `layouts/Sidebar.jsx`
- Severity: Medium
- Root cause: `t('dashboard.adminSubtitle')` was unconditional.
- Fix: use the platform tagline.
- Test: requester and volunteer dashboards.
- Result: correct text.

### D11 — Text contrast below WCAG AA
- Files: `pages/PublicPage.jsx` (category badges), 10 buttons in JSX files
- Severity: Medium
- Root cause: white text on light fills (`#f59e0b`, `#10b981`, `#ef4444`, `#3b82f6`).
- Fix: darker fills for badges and buttons (`700` scale).
- Test: canvas-based contrast scan in dark and light mode.
- Result: 2.13 → 0 low-contrast items on landing, provider, volunteer and admin pages.

### D12 — Accessibility warning from the mobile menu
- File: `components/Navbar.jsx`
- Severity: Low
- Root cause: `aria-hidden` on a container that still holds focusable links.
- Fix: `inert` when closed.
- Test: console.
- Result: warning gone.

### D13 — Credentials in an example file
- File: `needbridge-backend/.env.example`
- Severity: Critical (secret hygiene)
- Root cause: a real Atlas connection string with the password was stored in the example file.
- Fix: placeholders only; the real value lives in the git-ignored `.env`.
- Test: file review.
- Result: no secret in tracked files.

### D14 — Navbar used "Welcome back" and "Register here"
- Files: `components/Navbar.jsx`, `locales/en|ta|hi/translation.json`
- Severity: Low (product copy)
- Root cause: the account links reused the login card wording.
- Fix: added `auth.getStarted` in all three languages; the navbar now shows "Sign In" and "Get Started".
- Test: browser labels.

### D15 — No built-in administrator
- Files: new `config/DemoAdminInitializer.java`, `needbridge-backend/.env`
- Severity: Medium (demo readiness)
- Root cause: admin creation required calling `/auth/admin-register` with a secret.
- Fix: an opt-in seeder creates the admin from `DEMO_ADMIN_USERNAME` / `DEMO_ADMIN_PASSWORD` when `SEED_DEMO_ADMIN=true`. No credential is hardcoded in source.
- Test: login as `admin-needbridge`.
- Result: 200, role ADMIN, verified.

## 3. Still open

- Browser screenshots are blocked while the Freebuff window is covered; verification used DOM, computed styles and a canvas contrast scan.
- Gemini returns 503, so AI extraction runs on rules.
- Duplicate detection is lexical, not the described embedding model.
- The admin UI has no button for the new verification endpoint.
- No automated frontend tests and no CI.
