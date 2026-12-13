# NeedBridge Security Audit

This document records the security audit of NeedBridge.

## 1. Authentication and session management

- Spring Boot uses JWT authentication.
- Tokens are signed with an HMAC secret configured through `app.jwt.secret`.
- Passwords are hashed with BCrypt.
- The backend is stateless. There is no server-side session.
- The `JwtAuthenticationFilter` validates tokens on every authenticated request.
- WebSocket connections authenticate through the same JWT path via `WebSocketAuthHandler`.

## 2. Authorization

- Role-based access control is used.
- Roles include `ADMIN`, `REQUESTER`, `RESOURCE_PROVIDER`, and `VOLUNTEER`.
- Admin endpoints verify the authenticated user's role before acting.
- Request ownership checks exist for requester-visible endpoints.
- Allocation visibility and actions are protected by role and ownership checks.

## 3. Admin registration

- Normal public registration cannot create an admin account.
- Admin registration requires `ADMIN_SECRET_KEY` on the backend only.
- The secret is validated on the server. It is not exposed to the frontend.
- Failed admin registration attempts are not exposed with the expected secret.

## 4. Secrets management

- Real secrets must live in `.env`, which is excluded from version control.
- The project uses `.env.example` with placeholders only.
- The Gemini API key is not exposed to the frontend.
- The Gemini key is not logged by the AI service.
- The backend does not log the MongoDB connection string, username, or password in its health response.

## 5. Input validation

- Spring Boot uses Jakarta Bean Validation on DTOs.
- The frontend submits structured DTOs, not arbitrary JSON.
- The AI service validates Gemini replies with Pydantic.
- Malformed AI replies are rejected and treated as fallback, not trusted.

## 6. CORS

- CORS is restricted to expected origins such as localhost and Vercel-style patterns.
- Credentials are allowed only for those origins.
- OPTIONS is permitted for preflight.

## 7. File uploads

- Supporting document fields exist on request and fulfilment models.
- Upload handling must enforce file type and size limits.
- Uploaded content must not be trusted as executable or safe without validation.

## 8. AI privacy

- Only the minimum text needed for analysis is sent to Gemini.
- Sensitive attachments should not be sent to the AI service unnecessarily.
- Gemini processing is external processing and must be treated as such.
- The project must not present AI as a replacement for official emergency services or professional medical triage.

## 9. Database security

- MongoDB should be accessed over TLS where possible.
- Connection credentials must not be committed.
- The application uses a dedicated database name.
- Database health checks ping the server without exposing credentials.

## 10. Indexes and concurrency

- Unique indexes are used on `username` and `email`.
- Geospatial indexes are used on `requests.location`, `resources.location`, and `incidents.location`.
- Inventory updates should use atomic operations to prevent over-allocation.
- Duplicate detection does not modify request records directly.

## 11. Recommendations

- Keep `.env` out of version control.
- Use a strong JWT secret.
- Use a strong admin secret.
- Restrict MongoDB network access.
- Restrict Gemini key usage to the AI service only.
- Review file upload limits before production use.
- Review WebSocket authorization in depth before live deployment.
- Review audit log completeness for admin actions.
- Review rate limiting on authentication endpoints.
