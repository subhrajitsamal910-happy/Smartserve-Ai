# Smart Serve AI Backend

## Authentication API

Base path: `/api/auth`. JSON responses use `{ "success": true, "message": "...", "data": ..., "timestamp": "...Z" }`.

### Configuration

Set `SMARTSERVE_JWT_SECRET` to at least 32 bytes of cryptographically random data. Never use the test key in production. SMTP is required for OTP delivery: set `SMARTSERVE_SMTP_HOST`, `SMARTSERVE_SMTP_PORT` (default `587`), and the applicable `SMARTSERVE_SMTP_USERNAME` / `SMARTSERVE_SMTP_PASSWORD`. `SMARTSERVE_SMTP_AUTH` and `SMARTSERVE_SMTP_STARTTLS` default to `true`. `SMARTSERVE_CORS_ALLOWED_ORIGINS` is a comma-separated origin allowlist (default `http://localhost:4200`).

Optional token settings: `SMARTSERVE_JWT_ISSUER` (default `smartserve-ai`), `SMARTSERVE_JWT_ACCESS_TTL_SECONDS` (900), and `SMARTSERVE_JWT_REFRESH_TTL_SECONDS` (604800). OTP configuration defaults are 300-second expiry, 60-second cooldown, five attempts, and five sends per email per 3600 seconds.

Database connection settings remain the existing `spring.datasource.*` properties. Production should use a reviewed schema migration, not rely on Hibernate `ddl-auto=update`.

### Swagger / OpenAPI

With the backend running on its configured port, open `http://localhost:8082/swagger-ui.html`. The OpenAPI JSON is available at `http://localhost:8082/v3/api-docs` (YAML at `/v3/api-docs.yaml`). These documentation resources are public; business APIs remain protected according to the existing security rules.

The current controllers expose only authentication and registration operations: OTP send/resend/verify, login, refresh, logout, current-user lookup, customer registration, and service-provider registration. OTP, login, refresh, and registration endpoints are public. `POST /api/auth/logout` and `GET /api/auth/me` require a valid access token. After login, use Swagger's **Authorize** button and enter the `accessToken` value only; Swagger sends it as `Authorization: Bearer <token>`. The refresh token is not a bearer access token and must be submitted only to `/api/auth/refresh-token`.

### Registration email verification

`POST /api/auth/send-otp`

Request:
```json
{ "email": "user@example.com" }
```

Response (same generic response for registered addresses):
```json
{ "success": true, "message": "If the address can be registered, a verification code will be sent.", "data": null, "timestamp": "2026-12-17T10:00:00Z" }
```

`POST /api/auth/resend-otp` accepts the same request and response and applies the cooldown and send-window limits.

`POST /api/auth/verify-otp`

Request:
```json
{ "email": "user@example.com", "otp": "123456" }
```

Success response:
```json
{ "success": true, "message": "Email verified. Continue registration.", "data": { "registrationVerificationToken": "<short-lived-proof>" }, "timestamp": "2026-12-17T10:00:00Z" }
```

Use the returned proof with the existing registration routes:

* `POST /api/auth/customer/register`: submit the existing customer registration JSON, including `registrationVerificationToken`, `fullName`, `mobileNumber`, `email`, `address`, `password`, and `confirmPassword` (plus optional alternate mobile). The existing service assigns the `USER` role.
* `POST /api/auth/provider/register`: multipart form with `request` (the existing provider JSON), mandatory `profilePhoto`, and `governmentIdDocument`; optionally include `businessRegistrationDocument`. Put the proof in `request.registrationVerificationToken`. Provider terms acceptance, identity-verification reference and profile/document validation remain enforced by the existing service.

### Login

`POST /api/auth/login`

Request:
```json
{ "email": "user@example.com", "password": "User@123" }
```

Success response:
```json
{ "success": true, "message": "Login successful", "data": { "accessToken": "<jwt>", "refreshToken": "<opaque-token>", "tokenType": "Bearer", "expiresIn": 900, "user": { "id": 1, "name": "Example User", "email": "user@example.com", "phone": "9876543210", "role": "USER" } }, "timestamp": "2026-12-17T10:00:00Z" }
```

### Refresh session

`POST /api/auth/refresh-token`

Request:
```json
{ "refreshToken": "<opaque-token>" }
```

Response has the same `data` shape as login. Each successful refresh revokes the old refresh token and issues a new pair; the old access session is consequently invalid.

### Logout

`POST /api/auth/logout` requires `Authorization: Bearer <accessToken>` and has no request body.

Response:
```json
{ "success": true, "message": "Logout successful", "data": null, "timestamp": "2026-12-17T10:00:00Z" }
```

Only the current refresh-token session is revoked.

### Current user

`GET /api/auth/me` requires `Authorization: Bearer <accessToken>` and has no request body.

Response:
```json
{ "success": true, "message": "User details retrieved successfully", "data": { "id": 1, "name": "Example User", "email": "user@example.com", "phone": "9876543210", "role": "USER" }, "timestamp": "2026-12-17T10:00:00Z" }
```

## Security and scope notes

Access tokens are signed, issuer-checked, and expiry-checked. Requests also check the associated database session so logout/rotation immediately revokes the access token. Refresh-token values are stored as SHA-256 hashes. OTP values are stored using BCrypt and are not returned or logged. Public registration continues to assign only the existing `USER` or `SERVICE_PROVIDER` roles; admin routes require `ROLE_ADMIN`.

**Registration workflow limitation:** The existing project used an email proof token followed by separate customer/provider registration requests. This implementation preserves that contract: `/send-otp` currently accepts only email, `/verify-otp` returns the proof, and the existing registration endpoint creates the account afterward. It does not yet stage the full registration payload or provider profile photo in a `pending_registrations` table, nor create the user directly at OTP verification. Thus, the strict two-stage pending-registration requirement still needs a coordinated API/domain migration. No claim is made that this portion is complete.

Provider upload cleanup for unverified users, distributed rate limiting, scheduled cleanup, and a full endpoint/integration/concurrency test suite are also not covered by the current change.

## Tests

Run `mvnw.cmd test` on Windows (`./mvnw test` elsewhere). The verified suite has six tests: one Spring context test and five OTP unit tests. It uses the configured local MySQL database for the context test. SMTP/live delivery and end-to-end authentication endpoints have not been tested; valid SMTP credentials and production MySQL configuration are required before deployment.
