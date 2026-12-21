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

### Admin management and provider approval

The management API also requires `ROLE_ADMIN` and uses the existing JWT/session authentication:

* `GET /api/admin/profile` and `GET /api/admin/dashboard` return the authenticated administrator's safe profile and database-backed counts.
* `GET /api/admin/customers` and `/api/admin/providers` support `page`, `size` (maximum 100), `query`, `sortBy`, and `direction`; customers additionally accept `status`, `from`, and `to`, while providers accept approval, verification, and account-status filters. Details are available at `GET /api/admin/customers/{id}` and `/api/admin/providers/{id}`. Provider status collections are `/pending`, `/approved`, `/rejected`, and `/suspended` under `/api/admin/providers`.
* `GET /api/admin/providers/{providerId}/documents` and `/{providerId}/documents/{documentId}` provide provider-scoped document metadata; append `/download` to retrieve a private file. The legacy `/api/admin/provider-documents` routes remain supported.
* Provider review actions are `PATCH /api/admin/providers/{id}/approve`, `/reject`, `/suspend`, and `/activate`. Rejection and suspension requests require a reason. Provider approval requires the complete provider-profile checklist and approved identity verification; a suspended provider cannot be approved. Suspension/activation changes account status only and does not change approval or identity-verification status.
* Document approval/rejection actions under the provider-scoped documents path are `PATCH` operations; the legacy document-review routes use `PUT`. All supported document and provider decisions create immutable records returned by paged `GET /api/admin/audit-logs`.

Provider account status (`ACTIVE`/`SUSPENDED`), provider approval status (`PENDING`/`APPROVED`/`REJECTED`), and identity verification status are independent. Pending providers may authenticate to finish their profile, but are not approved to offer services.

### Service marketplace and bookings

All endpoints below use the existing JWT authentication and `{success,message,data,timestamp}` response envelope. Page-based endpoints accept `page` (zero-based), `size` (1–100), and whitelisted sort fields; invalid values return `400`.

**Categories (`ROLE_ADMIN`)**

* `POST /api/admin/service-categories` creates a category with `{ "name": "Plumbing", "description": "Home plumbing services", "imageUrl": null }` and returns `201`.
* `GET /api/admin/service-categories` supports `query`, `active`, `page`, `size`, `sortBy`, and `direction`; `GET /{id}` retrieves one category.
* `PUT /api/admin/service-categories/{id}` updates category details. `PATCH /{id}/activate` and `/deactivate` soft-toggle the category. A case-normalized unique database key prevents duplicate names; categories are not deleted.

**Provider listings (`ROLE_SERVICE_PROVIDER`)**

* `POST /api/provider/services` creates a service; `PUT /{serviceId}` updates the provider's own listing; `GET` lists owned services; `GET /{serviceId}` retrieves an owned service; and `PATCH /{serviceId}/activate` or `/deactivate` changes publication state.
* The request includes `categoryId`, `serviceName`, `description`, `basePrice`, `pricingType` (`FIXED`, `HOURLY`, `STARTING_FROM`, `CUSTOM_QUOTE`), optional `estimatedDurationMinutes`, `serviceLocation`, `serviceCoverageArea`, `workingDays`, `workingHours`, and `homeServiceAvailable`. Prices use decimal amounts, cannot be negative, and the authenticated provider ID is never accepted from the request.
* Creating, editing, or activating a listing requires an active, approved, unsuspended provider and an active category. Ownership violations return `404`; invalid state changes return `409`.

**Customer discovery (`ROLE_USER`)**

* `GET /api/customer/services/categories` lists active categories. `GET /categories/{categoryId}/services` lists public services in an active category.
* `GET /search` accepts `query`, `categoryId`, `minPrice`, `maxPrice`, `location`, `page`, `size`, `sortBy`, and `direction`. `GET /{serviceId}` retrieves one discoverable listing.
* Search results include only active listings in active categories from active, approved, unsuspended providers. Search covers service/category text, provider display name, and stored service/provider locations. Public listing DTOs do not include authentication or verification data.

**Customer bookings (`ROLE_USER`)**

* `POST /api/customer/bookings` accepts `serviceId`, `preferredBookingDate`, `preferredStartTime`, `preferredEndTime`, `serviceAddress`, and optional `customerNotes` / `additionalRequirements`; customer and provider IDs and initial `PENDING` status are server-derived. Price and pricing type are snapshotted.
* `GET /api/customer/bookings` and `/history` accept an optional `status` plus paging/sort parameters. `GET /{bookingId}` and `GET /{bookingId}/history` are owner-scoped. `PATCH /{bookingId}/cancel` requires `{ "reason": "..." }`.

**Provider bookings (`ROLE_SERVICE_PROVIDER`)**

* `GET /api/provider/bookings`, `/pending`, and `/history` provide own requests/history; `GET /{bookingId}` and `/history` are ownership-scoped.
* `PATCH /{bookingId}/accept`, `/confirm`, `/start`, `/complete`, `/reject`, and `/cancel` implement status transitions. Reject/cancel require `{ "reason": "..." }`. Only active, approved providers may accept; other mutations require ownership and a valid current status.

**Admin monitoring (`ROLE_ADMIN`)**

* `GET /api/admin/bookings` filters by `status`, `customerId`, `providerId`, `bookingId`, `from`, and `to` with paging/sort. `GET /{bookingId}`, `/statistics`, `/status/{status}`, and `/{bookingId}/history` provide detail and monitoring. No admin status mutation route is exposed.

Lifecycle transitions are `PENDING -> ACCEPTED -> CONFIRMED -> IN_PROGRESS -> COMPLETED`, with `PENDING -> REJECTED` and eligible `PENDING`, `ACCEPTED`, or `CONFIRMED` bookings cancellable to `CANCELLED`. Completed/rejected/cancelled bookings cannot be restarted. Every transition, including creation, writes immutable `booking_status_history` with actor and role. A transaction locks the provider row while checking slot overlap on acceptance; pending requests do not reserve slots. Accepted, confirmed, and in-progress bookings block overlapping acceptance. There is no provider availability calendar or payment/refund integration. Booking domain events are published after commit and feed the durable notification records described below.

### Notification management

All notification routes require an authenticated JWT. Recipient identity is always taken from that token; callers cannot select another user's notifications.

* `GET /api/notifications` returns a page, with optional `read`, `page`, `size` (maximum 100), `sortBy` (`createdAt` or `id`) and `direction` filters. `GET /unread` lists unread items; `GET /unread/count` returns the unread count.
* `PATCH /{notificationId}/read` marks one owned item read; `PATCH /read-all` marks all owned unread items read. `DELETE /{notificationId}` soft-deletes an owned item and returns `204`; soft-deleted items are hidden but the delivery audit remains.
* `GET /preferences` returns per-user channel and category settings. `PUT /preferences` requires all five booleans: `inAppEnabled`, `emailEnabled`, `bookingNotificationsEnabled`, `accountNotificationsEnabled`, and `serviceNotificationsEnabled`. New users default to all enabled. Category switches suppress both channels; channel switches affect only that channel.

Registration completion, provider approval/rejection/suspension/reactivation, and applicable booking transitions create in-app notification and email-outbox rows within the originating database transaction. Email is sent asynchronously by a scheduled worker, never by the booking/approval request. Event keys and database uniqueness constraints provide idempotency. SMTP failures are logged without message bodies or credentials and retried up to `SMARTSERVE_NOTIFICATION_EMAIL_MAX_ATTEMPTS` (default 5), using exponential backoff from `SMARTSERVE_NOTIFICATION_EMAIL_RETRY_BASE_SECONDS` (default 60 seconds, capped at one hour). A stale `PROCESSING` claim is recoverable after `SMARTSERVE_NOTIFICATION_EMAIL_STALE_MINUTES` (default 10); worker batch size defaults to 25 and poll interval to 15 seconds. Configure these with `SMARTSERVE_NOTIFICATION_EMAIL_BATCH_SIZE`, `SMARTSERVE_NOTIFICATION_EMAIL_POLL_INTERVAL_MS`, and the corresponding property names in `application.properties`. SMTP must be configured using the existing `SMARTSERVE_SMTP_*` variables. Delivery is at-least-once: a process interruption after SMTP accepts a message but before the sent state commits may result in a duplicate email. Outbox rows contain recipient addresses and message snapshots; apply database access controls and an operational retention policy appropriate to the deployment.

New persistence is additive: `service_categories`, `bookings`, and `booking_status_history`; the existing `provider_services` table gains category, pricing, activation, timestamps, version, and indexes. Existing provider-service rows remain readable, but listings without a managed category are intentionally not public/discoverable. Production deployments should apply reviewed additive migrations rather than rely on `ddl-auto=update`.

## Security and scope notes

Access tokens are signed, issuer-checked, and expiry-checked. Requests also check the associated database session so logout/rotation immediately revokes the access token. Refresh-token values are stored as SHA-256 hashes. OTP values are stored using BCrypt and are not returned or logged. Public registration continues to assign only the existing `USER` or `SERVICE_PROVIDER` roles; admin routes require `ROLE_ADMIN`.

**Registration workflow limitation:** The existing project used an email proof token followed by separate customer/provider registration requests. This implementation preserves that contract: `/send-otp` currently accepts only email, `/verify-otp` returns the proof, and the existing registration endpoint creates the account afterward. It does not yet stage the full registration payload or provider profile photo in a `pending_registrations` table, nor create the user directly at OTP verification. Thus, the strict two-stage pending-registration requirement still needs a coordinated API/domain migration. No claim is made that this portion is complete.

### Password reset

The public endpoints are `POST /api/auth/forgot-password` and `POST /api/auth/resend-reset-otp` with `{ "email": "user@example.com" }`, `POST /api/auth/verify-reset-otp` with `{ "email": "user@example.com", "otp": "123456" }`, and `POST /api/auth/reset-password` with `{ "resetToken": "<one-time-proof>", "newPassword": "NewPassword@123", "confirmPassword": "NewPassword@123" }`. Request/resend responses are generic for registered and unregistered addresses. OTPs and reset proofs are stored as hashes; OTPs expire after five minutes, and the single-use reset proof expires after ten minutes. Password reset uses the existing password policy and BCrypt encoder and revokes existing sessions. Reset OTP data is stored separately from registration verification records.

Refresh responses include `sessionExpiresAt`, which remains unchanged during refresh rotation. Sessions issued before this schema change have no trustworthy original deadline and are rejected; users must log in again after deployment. No frontend source is present in this backend workspace, so client-side reset screens and automatic redirect/session-state handling must be implemented in the separate frontend project.

Provider upload cleanup for unverified users, distributed/IP-based rate limiting, scheduled cleanup, and exhaustive endpoint/concurrency testing remain outside the current coverage. Account login failures are protected by a persisted per-account counter and pessimistic user-row locking.

## Tests

Run `mvnw.cmd test` on Windows (`./mvnw test` elsewhere). Spring context tests use in-memory H2 databases; they do not verify MySQL connectivity. Notification API ownership/preferences and outbox retry state are tested without live SMTP. Live email delivery and full business registration API workflows have not been tested; valid SMTP credentials and production MySQL configuration are required before deployment.
