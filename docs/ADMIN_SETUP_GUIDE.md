# NeedBridge administrator setup guide

This guide shows how to configure `ADMIN_SIGNUP_KEY` and create the first
administrator. The key is a server secret. It never goes into frontend code.

## 1. How administrator security works

- Administrator sign-in uses the existing username/password login, BCrypt
  password hashes and JWT tokens.
- The admin sign-in page is `/admin/login`. It asks for an email and a password.
- The backend checks the `ADMIN` role after it checks the password. A wrong
  role returns `403`.
- Every `/api/v1/admin/**` endpoint needs `ROLE_ADMIN` in Spring Security.
  The frontend route guard is only a convenience.
- The first administrator needs the `ADMIN_SIGNUP_KEY` value.
- When one administrator already exists, the sign-up key creates nothing.
  It returns `409 Conflict`. A signed-in administrator must create the next
  administrator from Admin Dashboard > Profile > Add an administrator.
- Ordinary registration (`/api/v1/auth/register`) cannot create an `ADMIN`
  account. It falls back to `REQUESTER`.
- The profile update endpoint accepts only email and phone. A user cannot
  promote themselves to `ADMIN`.

## 2. Set the sign-up key on the backend

Generate a long random value. Do not reuse a password, and do not commit it.

```bash
# Example: generate a 32-byte random key
openssl rand -base64 32
```

Add the value to `needbridge-backend/.env` or to the environment of the
backend process:

```bash
ADMIN_SIGNUP_KEY="paste-your-random-key-here"
```

Rules:

- Minimum length: 8 characters. Use 32 or more characters in production.
- Keep `.env` out of version control (it is already git-ignored).
- `ADMIN_SECRET_KEY` still works as a fallback for older deployments.
  Prefer `ADMIN_SIGNUP_KEY`.
- Remove or change the key after the first administrator exists.

Restart the backend after you change the value. The key is read at startup.

## 3. Create the first administrator

1. Open `http://localhost:5173/admin/setup`.
2. If no administrator exists, the form appears. If one exists, the page shows
   a message and sends you to the sign-in page.
3. Enter a username, email, password (at least 8 characters) and the
   `ADMIN_SIGNUP_KEY` value.
4. Submit. On success the backend returns a JWT and the browser opens `/admin`.

The new account is stored with a BCrypt hash, the `ADMIN` role and the
`VERIFIED` status. The sign-up attempt is written to `audit_logs`.

## 4. Sign in as an administrator

1. Open `http://localhost:5173/admin/login`.
2. Enter the administrator email and password.
3. Use the eye button to show or hide the password.
4. On success the browser opens `/admin`.

Error messages:

| Situation | Status | Message |
| --- | --- | --- |
| Unknown email | 401 | Invalid email or password |
| Wrong password | 401 | Invalid email or password |
| Correct password, not an admin | 403 | This account is not an administrator |
| Too many attempts | 429 | Too many administrator sign-in attempts |

## 5. Add more administrators

1. Sign in as an administrator.
2. Open Admin Dashboard > Profile.
3. Use "Add an administrator".
4. Enter the username, email and a password of at least 8 characters.

The request goes to `POST /api/v1/admin-auth/administrators`. Spring Security
and `@PreAuthorize("hasRole('ADMIN')")` protect that endpoint.

## 6. Rate limiting and audit logging

- Sign-in: 10 attempts per IP in 15 minutes, then `429`.
- Sign-up: 5 attempts per IP in 15 minutes, then `429`.
- The limiter is in memory. A multi-instance deployment needs a shared store.
- Audit records use resource type `ADMIN_ACCOUNT`. Their actions are
  `ADMIN_LOGIN`, `ADMIN_LOGIN_FAILED`, `ADMIN_LOGIN_REJECTED`,
  `ADMIN_CREATED` and `ADMIN_CREATE_REJECTED`. They show in
  Admin Dashboard > Audit.
- The sign-up key value and the password are never written to the audit log.

## 7. Existing administrator accounts

Existing accounts and JWTs keep working. The demo seeder
(`SEED_DEMO_ADMIN`, `DEMO_ADMIN_USERNAME`, `DEMO_ADMIN_PASSWORD`) is still
opt-in and still uses BCrypt. Do not use it in production.

## 8. Tests

Run the backend tests:

```bash
cd needbridge-backend
mvn -q test -Dtest='AdminAuthControllerTest,AdminApiSecurityTest,AuthControllerTest'
```

They cover admin login, wrong password, non-admin access, missing and invalid
sign-up keys, duplicate administrators, unauthenticated admin API access and
admin API authorization.
