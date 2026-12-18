# Smart Serve AI Backend

## Authentication API

Base path: `/api/auth`. JSON responses use `{ "success": true, "message": "...", "data": ..., "timestamp": "...Z" }`.

### Configuration

Set `SMARTSERVE_JWT_SECRET` to at least 32 bytes of cryptographically random data. Never use the test key in production. SMTP is required for OTP delivery: set `SMARTSERVE_SMTP_HOST`, `SMARTSERVE_SMTP_PORT` (default `587`), and the applicable `SMARTSERVE_SMTP_USERNAME` / `SMARTSERVE_SMTP_PASSWORD`. `SMARTSERVE_SMTP_AUTH` and `SMARTSERVE_SMTP_STARTTLS` default to `true`. `SMARTSERVE_CORS_ALLOWED_ORIGINS` is a comma-separated origin allowlist (default `http://localhost:4200`).

Optional token settings: `SMARTSERVE_JWT_ISSUER` (default `smartserve-ai`) and `SMARTSERVE_JWT_ACCESS_TTL_SECONDS` (900). Access tokens are short-lived; all roles have a fixed 24-hour absolute session from login, and refresh rotation never extends it. Registration OTP defaults are 300-second expiry, 60-second cooldown, five attempts, and five sends per email per 3600 seconds. Password-reset OTP uses the same default limits and has a 10-minute reset-grant lifetime.

Database connection settings remain the existing `spring.datasource.*` properties. Production should use a reviewed schema migration, not rely on Hibernate `ddl-auto=update`.

### Swagger / OpenAPI

With the backend running on its configured port, open `http://localhost:8082/swagger-ui.html`. The OpenAPI JSON is available at `http://localhost:8082/v3/api-docs` (YAML at `/v3/api-docs.yaml`). These documentation resources are public; business APIs remain protected according to the existing security rules.

The controllers expose 38 operations across authentication, customer/provider registration and profiles, and admin provider-document review. Registration, OTP, login, password-reset, and refresh endpoints are public. Login permits five incorrect passwords in the one-hour failure window; the sixth locks the account for one hour and returns HTTP 423. Customer profile routes require `ROLE_USER`, provider profile routes require `ROLE_SERVICE_PROVIDER`, and provider-document review routes require `ROLE_ADMIN`. After login, use Swagger's **Authorize** button and enter the `accessToken` value only; Swagger sends it as `Authorization: Bearer <token>`. The refresh token is not a bearer access token and must be submitted only to `/api/auth/refresh-token`.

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

Only the current refresh-token session is revoked. Password reset revokes every stored refresh-token session for that account.

### Current user

`GET /api/auth/me` requires `Authorization: Bearer <accessToken>` and has no request body.

Response:
```json
{ "success": true, "message": "User details retrieved successfully", "data": { "id": 1, "name": "Example User", "email": "user@example.com", "phone": "9876543210", "role": "USER" }, "timestamp": "2026-12-17T10:00:00Z" }
```

### Customer profile

All profile requests require a customer access token (`ROLE_USER`). `GET /api/customer/profile` returns the authenticated customer's profile. `PUT /api/customer/profile` accepts `firstName`, `lastName`, `phoneNumber`, `gender`, and `dateOfBirth`; email, role, account status, password, and address are not editable through this API. Photo APIs are `GET /api/customer/profile/photo` (authenticated binary image), `POST` or `PUT /api/customer/profile/photo` (multipart field `photo`, JPEG/PNG, max configured profile size), and `DELETE /api/customer/profile/photo`. Photo storage references remain private; the response URL is the authenticated photo endpoint.

### Provider profile and document review

Provider self-service routes require a provider access token (`ROLE_SERVICE_PROVIDER`) and always operate on the authenticated provider's profile: `GET`/`PUT /api/provider/profile`; `GET`, `POST`, `PUT`, and `DELETE /api/provider/profile/photo`; document upload/list/download/withdrawal under `/api/provider/profile/documents`; and read-only `/verification-status`, `/approval-status`, `/completion`, and `/account` endpoints. Profile photos are mandatory, so photo deletion is rejected; upload or replace the photo instead. Provider document downloads are private and ownership-checked. Resubmitted rejected documents are stored as new pending records, retaining prior review history.

Admin document review routes require `ROLE_ADMIN`: `GET /api/admin/provider-documents/pending`, `GET /api/admin/provider-documents/{documentId}`, `GET /api/admin/provider-documents/{documentId}/file`, and `PUT` approve/reject actions. Rejections require a reason. The reviewer and decision time are persisted; decisions are one-way for each submission. Document verification does not alter provider approval status.

## Security and scope notes

Access tokens are signed, issuer-checked, and expiry-checked. Requests also check the associated database session so logout/rotation immediately revokes the access token. Refresh-token values are stored as SHA-256 hashes. OTP values are stored using BCrypt and are not returned or logged. Public registration continues to assign only the existing `USER` or `SERVICE_PROVIDER` roles; admin routes require `ROLE_ADMIN`.

**Registration workflow limitation:** The existing project used an email proof token followed by separate customer/provider registration requests. This implementation preserves that contract: `/send-otp` currently accepts only email, `/verify-otp` returns the proof, and the existing registration endpoint creates the account afterward. It does not yet stage the full registration payload or provider profile photo in a `pending_registrations` table, nor create the user directly at OTP verification. Thus, the strict two-stage pending-registration requirement still needs a coordinated API/domain migration. No claim is made that this portion is complete.

### Password reset

The public endpoints are `POST /api/auth/forgot-password` and `POST /api/auth/resend-reset-otp` with `{ "email": "user@example.com" }`, `POST /api/auth/verify-reset-otp` with `{ "email": "user@example.com", "otp": "123456" }`, and `POST /api/auth/reset-password` with `{ "resetToken": "<one-time-proof>", "newPassword": "NewPassword@123", "confirmPassword": "NewPassword@123" }`. Request/resend responses are generic for registered and unregistered addresses. OTPs and reset proofs are stored as hashes; OTPs expire after five minutes, and the single-use reset proof expires after ten minutes. Password reset uses the existing password policy and BCrypt encoder and revokes existing sessions. Reset OTP data is stored separately from registration verification records.

Refresh responses include `sessionExpiresAt`, which remains unchanged during refresh rotation. Sessions issued before this schema change have no trustworthy original deadline and are rejected; users must log in again after deployment. No frontend source is present in this backend workspace, so client-side reset screens and automatic redirect/session-state handling must be implemented in the separate frontend project.

Provider upload cleanup for unverified users, distributed/IP-based rate limiting, scheduled cleanup, and exhaustive endpoint/concurrency testing remain outside the current coverage. Account login failures are protected by a persisted per-account counter and pessimistic user-row locking.

## Tests

Run `mvnw.cmd test` on Windows (`./mvnw test` elsewhere). Spring context tests use in-memory H2 databases; they do not verify MySQL connectivity. SMTP/live delivery and full business registration API workflows have not been tested; valid SMTP credentials and production MySQL configuration are required before deployment.
