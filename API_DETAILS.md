# Smart Serve AI — Complete API Details

**Project root:** `Backend`  
**Documentation basis:** Verified against the 14 REST controller classes, service/repository/entity/DTO implementation, security configuration, exception handling, and existing test reports.  
**Inventory reference:** `API_INVENTORY.md` (107 mapped operations); this document expands it into implementation-level detail.

## Table of Contents

- [Part 1: Project Overview](#part-1-project-overview)
- [Part 2: API Summary](#part-2-api-summary)
- [Part 3: API Documentation](#part-3-api-documentation)
  - [Authentication and Registration](#module-authentication-and-registration)
  - [Customer Profile](#module-customer-profile)
  - [Provider Profile and Documents](#module-provider-profile-and-documents)
  - [Admin Document Review](#module-admin-document-review)
  - [Admin Management](#module-admin-management)
  - [Service Categories](#module-service-categories)
  - [Provider Services](#module-provider-services)
  - [Customer Service Discovery](#module-customer-service-discovery)
  - [Customer Bookings](#module-customer-bookings)
  - [Provider Bookings](#module-provider-bookings)
  - [Admin Booking Monitoring](#module-admin-booking-monitoring)
  - [Notifications](#module-notifications)
- [Implementation and Testing Status](#implementation-and-testing-status)
- [Validation Report](#validation-report)

# Part 1: Project Overview

## What Smart Serve AI Does

Smart Serve AI is a role-based local-services marketplace backend. Customers discover active provider services, create bookings, track booking status, and cancel eligible bookings. Providers maintain profiles and listings, submit verification documents, and manage the booking lifecycle. Administrators review users/providers/documents, maintain service categories, monitor bookings, and read audit logs.

## Technology Stack

- Java/Spring Boot REST API
- Spring Security with stateless JWT access tokens and persisted opaque refresh tokens
- Spring Data JPA/Hibernate
- MySQL in normal configuration; H2 in integration tests
- Bean Validation (`jakarta.validation`)
- Local private file storage under `./uploads/smartserve`
- Spring Mail and persisted notification email outbox
- SpringDoc/OpenAPI and scheduled notification delivery
- BCrypt password hashing

## Authentication Architecture

`Authorization: Bearer <ACCESS_TOKEN>` is used for protected endpoints. Access tokens contain the user ID, role and refresh-session ID. `JwtAuthenticationFilter` validates the token and builds `SmartServeUserDetails`; `SecurityConfig` enforces public/protected prefixes and `@PreAuthorize` adds role checks.

Login creates a refresh session in `refresh_tokens`, a 24-hour absolute session expiry, and a JWT access token. Refreshing rotates the opaque refresh token and revokes the old one. Logout revokes the refresh session associated with the access token.

Public auth routes include registration/OTP/password-reset/login/refresh. `/api/admin/**` requires `ROLE_ADMIN`, `/api/provider/**` requires `ROLE_SERVICE_PROVIDER`, `/api/customer/**` requires `ROLE_USER`, and notification routes require any authenticated role. Missing/invalid authentication produces 401; wrong role produces 403.

## Database Architecture

The JPA entities include `User`, `Role`, `CustomerProfile`, `ProviderProfile`, `ProviderDocument`, `IdentityVerificationRecord`, `EmailVerificationRecord`, `PasswordResetRecord`, `RefreshToken`, `ServiceCategory`, `ProviderService`, `Booking`, `BookingStatusHistory`, `AdminAuditLog`, and notification entities. Provider and customer profiles are linked to users. Bookings link customer users, provider profiles, and provider services, and every lifecycle transition is stored in `BookingStatusHistory`.

## Main Roles

- **USER / Customer:** discovery, profile, bookings and notifications.
- **SERVICE_PROVIDER:** profile/documents/listings/bookings and notifications.
- **ADMIN:** provider/document/user monitoring, category management, audit logs and booking monitoring.

# Part 2: API Summary

Status meanings:

- **IMPLEMENTED:** controller/service mapping exists and source behavior is verifiable.
- **AUTOMATED TESTED:** MockMvc/integration or unit evidence exists; this is not live MySQL/Spring runtime verification.
- **NOT TESTED:** no relevant passing test was found.
- **RUNTIME VERIFIED:** not claimed where only test evidence or source inspection exists.

### Overall Counts

| Metric | Count |
|---|---:|
| Controllers inspected | 14 |
| API operations discovered | 107 |
| API operations documented | 107 |
| Public APIs | 13 |
| Authenticated APIs | 94 |
| Admin-only APIs | 39 |
| Customer APIs | 16 |
| Provider APIs | 31 |
| Any-authenticated notification APIs | 8 |

API count by module:

| Module | Endpoints |
|---|---:|
| Authentication and Registration | 13 |
| Customer Profile | 6 |
| Provider Profile and Documents | 14 |
| Admin Document Review | 5 |
| Admin Management | 23 |
| Service Categories | 6 |
| Provider Services | 6 |
| Customer Service Discovery | 4 |
| Customer Bookings | 6 |
| Provider Bookings | 11 |
| Admin Booking Monitoring | 5 |
| Notifications | 8 |

### Complete API Table

| No. | Module | API Name | Method | Endpoint | Access | Status |
|---:|---|---|---|---|---|---|
| 1 | Registration OTP | Send registration OTP | POST | `/api/auth/send-otp` | Public | AUTOMATED TESTED |
| 2 | Registration OTP | Resend registration OTP | POST | `/api/auth/resend-otp` | Public | AUTOMATED TESTED |
| 3 | Registration OTP | Verify registration OTP | POST | `/api/auth/verify-otp` | Public | AUTOMATED TESTED |
| 4 | Customer registration | Register customer | POST | `/api/auth/customer/register` | Public | AUTOMATED TESTED |
| 5 | Provider registration | Register provider | POST | `/api/auth/provider/register` | Public | AUTOMATED TESTED |
| 6 | Authentication | Login | POST | `/api/auth/login` | Public | AUTOMATED TESTED |
| 7 | Password reset | Request reset OTP | POST | `/api/auth/forgot-password` | Public | AUTOMATED TESTED |
| 8 | Password reset | Resend reset OTP | POST | `/api/auth/resend-reset-otp` | Public | AUTOMATED TESTED |
| 9 | Password reset | Verify reset OTP | POST | `/api/auth/verify-reset-otp` | Public | AUTOMATED TESTED |
| 10 | Password reset | Reset password | POST | `/api/auth/reset-password` | Public | AUTOMATED TESTED |
| 11 | Authentication | Rotate refresh token | POST | `/api/auth/refresh-token` | Public | AUTOMATED TESTED |
| 12 | Authentication | Logout current session | POST | `/api/auth/logout` | Bearer, any role | AUTOMATED TESTED |
| 13 | Authentication | Get current user | GET | `/api/auth/me` | Bearer, any role | AUTOMATED TESTED |
| 14 | Customer profile | Read own profile | GET | `/api/customer/profile` | USER | AUTOMATED TESTED |
| 15 | Customer profile | Update own profile | PUT | `/api/customer/profile` | USER | AUTOMATED TESTED |
| 16 | Customer profile | Read own photo | GET | `/api/customer/profile/photo` | USER | NOT TESTED |
| 17 | Customer profile | Upload own photo | POST | `/api/customer/profile/photo` | USER | AUTOMATED TESTED |
| 18 | Customer profile | Replace own photo | PUT | `/api/customer/profile/photo` | USER | NOT TESTED |
| 19 | Customer profile | Delete own photo | DELETE | `/api/customer/profile/photo` | USER | NOT TESTED |
| 20 | Provider profile | Read own profile | GET | `/api/provider/profile` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 21 | Provider profile | Update own profile | PUT | `/api/provider/profile` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 22 | Provider profile | Read own photo | GET | `/api/provider/profile/photo` | SERVICE_PROVIDER | NOT TESTED |
| 23 | Provider profile | Upload own photo | POST | `/api/provider/profile/photo` | SERVICE_PROVIDER | NOT TESTED |
| 24 | Provider profile | Replace own photo | PUT | `/api/provider/profile/photo` | SERVICE_PROVIDER | NOT TESTED |
| 25 | Provider profile | Delete mandatory photo | DELETE | `/api/provider/profile/photo` | SERVICE_PROVIDER | NOT TESTED |
| 26 | Provider documents | Submit verification document | POST | `/api/provider/profile/documents` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 27 | Provider documents | List own documents | GET | `/api/provider/profile/documents` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 28 | Provider documents | Download own document | GET | `/api/provider/profile/documents/{documentId}/file` | SERVICE_PROVIDER | NOT TESTED |
| 29 | Provider documents | Withdraw own unapproved document | DELETE | `/api/provider/profile/documents/{documentId}` | SERVICE_PROVIDER | NOT TESTED |
| 30 | Provider profile | Read verification status | GET | `/api/provider/profile/verification-status` | SERVICE_PROVIDER | NOT TESTED |
| 31 | Provider profile | Read approval status | GET | `/api/provider/profile/approval-status` | SERVICE_PROVIDER | NOT TESTED |
| 32 | Provider profile | Read profile completion | GET | `/api/provider/profile/completion` | SERVICE_PROVIDER | NOT TESTED |
| 33 | Provider profile | Read account information | GET | `/api/provider/profile/account` | SERVICE_PROVIDER | NOT TESTED |
| 34 | Admin document review | List pending documents | GET | `/api/admin/provider-documents/pending` | ADMIN | NOT TESTED |
| 35 | Admin document review | Read document submission | GET | `/api/admin/provider-documents/{documentId}` | ADMIN | NOT TESTED |
| 36 | Admin document review | Download private document | GET | `/api/admin/provider-documents/{documentId}/file` | ADMIN | NOT TESTED |
| 37 | Admin document review | Approve document | PUT | `/api/admin/provider-documents/{documentId}/approve` | ADMIN | NOT TESTED |
| 38 | Admin document review | Reject document | PUT | `/api/admin/provider-documents/{documentId}/reject` | ADMIN | NOT TESTED |
| 39 | Admin management | Read own admin profile | GET | `/api/admin/profile` | ADMIN | NOT TESTED |
| 40 | Admin management | Read dashboard statistics | GET | `/api/admin/dashboard` | ADMIN | NOT TESTED |
| 41 | Admin customers | List/filter customers | GET | `/api/admin/customers` | ADMIN | NOT TESTED |
| 42 | Admin customers | Search customers | GET | `/api/admin/customers/search` | ADMIN | NOT TESTED |
| 43 | Admin customers | Read customer detail | GET | `/api/admin/customers/{id}` | ADMIN | NOT TESTED |
| 44 | Admin providers | List/filter providers | GET | `/api/admin/providers` | ADMIN | NOT TESTED |
| 45 | Admin providers | Search providers | GET | `/api/admin/providers/search` | ADMIN | NOT TESTED |
| 46 | Admin providers | List pending providers | GET | `/api/admin/providers/pending` | ADMIN | NOT TESTED |
| 47 | Admin providers | List approved providers | GET | `/api/admin/providers/approved` | ADMIN | NOT TESTED |
| 48 | Admin providers | List rejected providers | GET | `/api/admin/providers/rejected` | ADMIN | NOT TESTED |
| 49 | Admin providers | List suspended providers | GET | `/api/admin/providers/suspended` | ADMIN | NOT TESTED |
| 50 | Admin providers | Read provider detail | GET | `/api/admin/providers/{id}` | ADMIN | NOT TESTED |
| 51 | Admin providers | Read provider photo | GET | `/api/admin/providers/{id}/photo` | ADMIN | NOT TESTED |
| 52 | Admin providers | Approve provider | PATCH | `/api/admin/providers/{id}/approve` | ADMIN | NOT TESTED |
| 53 | Admin providers | Reject provider | PATCH | `/api/admin/providers/{id}/reject` | ADMIN | NOT TESTED |
| 54 | Admin providers | Suspend provider | PATCH | `/api/admin/providers/{id}/suspend` | ADMIN | NOT TESTED |
| 55 | Admin providers | Reactivate provider | PATCH | `/api/admin/providers/{id}/activate` | ADMIN | NOT TESTED |
| 56 | Admin provider documents | List provider documents | GET | `/api/admin/providers/{providerId}/documents` | ADMIN | NOT TESTED |
| 57 | Admin provider documents | Read provider document | GET | `/api/admin/providers/{providerId}/documents/{documentId}` | ADMIN | NOT TESTED |
| 58 | Admin provider documents | Download provider document | GET | `/api/admin/providers/{providerId}/documents/{documentId}/download` | ADMIN | NOT TESTED |
| 59 | Admin provider documents | Approve provider document | PATCH | `/api/admin/providers/{providerId}/documents/{documentId}/approve` | ADMIN | NOT TESTED |
| 60 | Admin provider documents | Reject provider document | PATCH | `/api/admin/providers/{providerId}/documents/{documentId}/reject` | ADMIN | NOT TESTED |
| 61 | Admin audit | List audit records | GET | `/api/admin/audit-logs` | ADMIN | NOT TESTED |
| 62 | Service categories | Create category | POST | `/api/admin/service-categories` | ADMIN | AUTOMATED TESTED |
| 63 | Service categories | Update category | PUT | `/api/admin/service-categories/{id}` | ADMIN | NOT TESTED |
| 64 | Service categories | List/filter categories | GET | `/api/admin/service-categories` | ADMIN | AUTOMATED TESTED |
| 65 | Service categories | Read category | GET | `/api/admin/service-categories/{id}` | ADMIN | NOT TESTED |
| 66 | Service categories | Activate category | PATCH | `/api/admin/service-categories/{id}/activate` | ADMIN | NOT TESTED |
| 67 | Service categories | Deactivate category | PATCH | `/api/admin/service-categories/{id}/deactivate` | ADMIN | NOT TESTED |
| 68 | Provider services | Create listing | POST | `/api/provider/services` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 69 | Provider services | Update own listing | PUT | `/api/provider/services/{serviceId}` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 70 | Provider services | List own listings | GET | `/api/provider/services` | SERVICE_PROVIDER | NOT TESTED |
| 71 | Provider services | Read own listing | GET | `/api/provider/services/{serviceId}` | SERVICE_PROVIDER | NOT TESTED |
| 72 | Provider services | Activate own listing | PATCH | `/api/provider/services/{serviceId}/activate` | SERVICE_PROVIDER | NOT TESTED |
| 73 | Provider services | Deactivate own listing | PATCH | `/api/provider/services/{serviceId}/deactivate` | SERVICE_PROVIDER | NOT TESTED |
| 74 | Customer discovery | List active categories | GET | `/api/customer/services/categories` | USER | NOT TESTED |
| 75 | Customer discovery | List services by category | GET | `/api/customer/services/categories/{categoryId}/services` | USER | NOT TESTED |
| 76 | Customer discovery | Search public services | GET | `/api/customer/services/search` | USER | AUTOMATED TESTED |
| 77 | Customer discovery | Read public service | GET | `/api/customer/services/{serviceId}` | USER | NOT TESTED |
| 78 | Customer bookings | Create booking request | POST | `/api/customer/bookings` | USER | AUTOMATED TESTED |
| 79 | Customer bookings | List own bookings | GET | `/api/customer/bookings` | USER | NOT TESTED |
| 80 | Customer bookings | List booking history | GET | `/api/customer/bookings/history` | USER | NOT TESTED |
| 81 | Customer bookings | Read own booking | GET | `/api/customer/bookings/{bookingId}` | USER | AUTOMATED TESTED |
| 82 | Customer bookings | Read booking status history | GET | `/api/customer/bookings/{bookingId}/history` | USER | NOT TESTED |
| 83 | Customer bookings | Cancel own booking | PATCH | `/api/customer/bookings/{bookingId}/cancel` | USER | NOT TESTED |
| 84 | Provider bookings | List provider bookings | GET | `/api/provider/bookings` | SERVICE_PROVIDER | NOT TESTED |
| 85 | Provider bookings | List pending bookings | GET | `/api/provider/bookings/pending` | SERVICE_PROVIDER | NOT TESTED |
| 86 | Provider bookings | List booking history | GET | `/api/provider/bookings/history` | SERVICE_PROVIDER | NOT TESTED |
| 87 | Provider bookings | Read own booking | GET | `/api/provider/bookings/{bookingId}` | SERVICE_PROVIDER | NOT TESTED |
| 88 | Provider bookings | Read booking status history | GET | `/api/provider/bookings/{bookingId}/history` | SERVICE_PROVIDER | NOT TESTED |
| 89 | Provider bookings | Accept booking | PATCH | `/api/provider/bookings/{bookingId}/accept` | SERVICE_PROVIDER | AUTOMATED TESTED |
| 90 | Provider bookings | Confirm booking | PATCH | `/api/provider/bookings/{bookingId}/confirm` | SERVICE_PROVIDER | NOT TESTED |
| 91 | Provider bookings | Reject booking | PATCH | `/api/provider/bookings/{bookingId}/reject` | SERVICE_PROVIDER | NOT TESTED |
| 92 | Provider bookings | Start service | PATCH | `/api/provider/bookings/{bookingId}/start` | SERVICE_PROVIDER | NOT TESTED |
| 93 | Provider bookings | Complete service | PATCH | `/api/provider/bookings/{bookingId}/complete` | SERVICE_PROVIDER | NOT TESTED |
| 94 | Provider bookings | Cancel booking | PATCH | `/api/provider/bookings/{bookingId}/cancel` | SERVICE_PROVIDER | NOT TESTED |
| 95 | Admin bookings | List/filter bookings | GET | `/api/admin/bookings` | ADMIN | NOT TESTED |
| 96 | Admin bookings | Read statistics | GET | `/api/admin/bookings/statistics` | ADMIN | NOT TESTED |
| 97 | Admin bookings | List by status | GET | `/api/admin/bookings/status/{status}` | ADMIN | NOT TESTED |
| 98 | Admin bookings | Read booking | GET | `/api/admin/bookings/{bookingId}` | ADMIN | NOT TESTED |
| 99 | Admin bookings | Read status history | GET | `/api/admin/bookings/{bookingId}/history` | ADMIN | NOT TESTED |
| 100 | Notifications | List own notifications | GET | `/api/notifications` | Any authenticated role | AUTOMATED TESTED |
| 101 | Notifications | List unread notifications | GET | `/api/notifications/unread` | Any authenticated role | AUTOMATED TESTED |
| 102 | Notifications | Read unread count | GET | `/api/notifications/unread/count` | Any authenticated role | AUTOMATED TESTED |
| 103 | Notifications | Mark notification read | PATCH | `/api/notifications/{id}/read` | Any authenticated role | AUTOMATED TESTED |
| 104 | Notifications | Mark all notifications read | PATCH | `/api/notifications/read-all` | Any authenticated role | NOT TESTED |
| 105 | Notifications | Soft-delete notification | DELETE | `/api/notifications/{id}` | Any authenticated role | NOT TESTED |
| 106 | Notification preferences | Read own preferences | GET | `/api/notifications/preferences` | Any authenticated role | AUTOMATED TESTED |
| 107 | Notification preferences | Update own preferences | PUT | `/api/notifications/preferences` | Any authenticated role | AUTOMATED TESTED |

# Part 3: API Documentation

All JSON success/error bodies use `ApiResponse<T>`:

```json
{
  "success": true,
  "message": "Human-readable result",
  "data": {},
  "timestamp": "2026-12-23T10:15:30Z"
}
```

Paginated data uses:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0,
  "first": true,
  "last": true
}
```

## Module: Authentication and Registration

### API 1: Send Registration OTP

**Purpose:** Request a one-time registration verification code for an email address. The accepted response avoids disclosing whether the address is already registered or eligible.

**Endpoint:** `POST /api/auth/send-otp`  
**Controller / Method:** `AuthController.sendOtp`  
**Access:** Public; no bearer token.

**Request Headers:** `Content-Type: application/json`  
**Request Body:** `SendOtpRequest { "email": "user@example.com" }`  Valid: not blank, valid email, maximum 150 characters.

**Successful Response:** HTTP 202 with `data: null` and the generic accepted message.  
**Possible Errors:** 400 invalid email; 429 cooldown/send limit exceeded; 500 unexpected failure.

**Internal Workflow:** Controller → `RegistrationOtpService.send(email, false)` → OTP repository/clock/email service → user/OTP database operations → generic `ApiResponse<Void>`.

**Database Impact:** Creates or updates hashed registration OTP state; OTP is stored hashed, not as plain text. Subject to 5-minute TTL, 60-second cooldown and configured send limits. Email delivery is SMTP-dependent.

**Security Rules:** Public and deliberately generic. Verification codes are six digits and attempt-limited.  
**Related APIs:** APIs 2–5.

**In Simple Words:** This asks the backend to email a registration code without revealing account details.

### API 2: Resend Registration OTP

**Purpose:** Request a replacement registration OTP when the first code expired or was not received.

**Endpoint:** `POST /api/auth/resend-otp`  
**Controller / Method:** `AuthController.resendOtp`  
**Access:** Public.

**Request:** `SendOtpRequest { "email": "user@example.com" }`; same validation as API 1.  
**Response:** HTTP 202, generic success envelope, `data: null`.  
**Errors:** 400 invalid email; 429 resend cooldown/window exceeded.

**Internal Workflow:** Controller → `otpService.send(email, true)` → resend-aware OTP state validation and email delivery.

**Database Impact:** Updates/invalidate/resends OTP state subject to `smartserve.registration.*` limits.  
**Security:** Public; no account existence disclosure.  
**Related:** APIs 1, 3, 4, 5.

**In Simple Words:** This is a second request for the same kind of email code, but it is protected from being spammed.

### API 3: Verify Registration OTP

**Purpose:** Convert a valid registration OTP into a short-lived server-side registration verification token.

**Endpoint:** `POST /api/auth/verify-otp`  
**Controller / Method:** `AuthController.verifyOtp`  
**Access:** Public.

**Request:** `VerifyOtpRequest { "email": "user@example.com", "otp": "123456" }`. OTP must contain exactly six digits.

**Successful Response:** HTTP 200:
```json
{
  "success": true,
  "message": "Email verified. Continue registration.",
  "data": { "registrationVerificationToken": "<REGISTRATION_PROOF>" },
  "timestamp": "..."
}
```

**Errors:** 400 invalid/expired OTP or malformed request; 429 attempt limit exceeded.

**Internal Workflow:** Controller → `RegistrationOtpService.verify(email, otp)` → compare hashed OTP/proof, validate expiry and attempts → return registration proof.

**Database Impact:** Marks/consumes or updates OTP verification state and stores server proof according to the registration OTP implementation. No customer/provider account is created here.

**Security:** Proof must be used by the subsequent registration route.  
**Related:** APIs 1, 2, 4, 5.

**In Simple Words:** The code proves that the email belongs to the user; the backend returns a proof for the registration form.

### API 4: Register Customer

**Purpose:** Create a customer `USER` account after server-side registration proof verification.

**Endpoint:** `POST /api/auth/customer/register`  
**Controller / Method:** `CustomerAuthController.register`  
**Access:** Public.

**Request:** `Content-Type: application/json`, `CustomerRegisterRequest`:
```json
{
  "fullName": "Rahul Kumar",
  "mobileNumber": "9876543210",
  "email": "user@example.com",
  "alternateMobileNumber": "9876543211",
  "address": "123 Main Road, Delhi",
  "password": "<PASSWORD>",
  "confirmPassword": "<PASSWORD>",
  "registrationVerificationToken": "<REGISTRATION_PROOF>"
}
```
Validation includes maximum lengths, mobile number 10–15 digits, valid email, required address/password/confirmation, and matching/strong password rules enforced by the service.

**Successful Response:** HTTP 201; `data` is `CustomerRegisterResponse` containing the created account/profile fields (no password or verification secret).

**Errors:** 400 weak/mismatched/invalid request; 403 verification proof missing/not valid for email; 409 duplicate email; 500 unexpected failure.

**Internal Workflow:** Controller → `CustomerRegistrationService.register` → validate proof and password → role lookup (`USER`) → create `User` and `CustomerProfile` → repositories flush → success DTO.

**Database Impact:** Inserts `User` and `CustomerProfile`; assigns `USER`; stores BCrypt password; registration identity fields are normalized.  
**Security:** Public, but proof and duplicate-email checks prevent unverified creation.  
**Related:** APIs 1–3, 6, 14–19.

**In Simple Words:** It creates a normal customer account only after the email is verified and the password/details are valid.

### API 5: Register Service Provider

**Purpose:** Submit a service-provider account for approval.

**Endpoint:** `POST /api/auth/provider/register`  
**Controller / Method:** `ProviderAuthController.register`  
**Access:** Public; multipart request.

**Request:** `Content-Type: multipart/form-data`

| Form field | Required | Description |
|---|---:|---|
| `request` | Yes | JSON `ProviderRegisterRequest` |
| `profilePhoto` | Yes | JPEG/PNG, max 5 MB |
| `governmentIdDocument` | Yes | JPEG/PNG/PDF document |
| `businessRegistrationDocument` | No | JPEG/PNG/PDF document |

`ProviderRegisterRequest` contains `personal`, `business`, `address`, `service`, `identity`, `terms`, `password`, `confirmPassword`, and `registrationVerificationToken`. It requires terms `accepted=true`, matching strong password, valid nested fields, and pin-code/mobile patterns.

**Successful Response:** HTTP 201; `data` is `ProviderRegisterResponse` for a pending provider registration.

**Errors:** 400 invalid JSON/file/password/terms/identity; 403 verification required; 409 duplicate email; 413 file too large; 415 unsupported file type; 500 unexpected.

**Internal Workflow:** Controller → `ProviderRegistrationService.register` → proof/password/identity/terms validation → secure file storage → create `User`, `ProviderProfile`, provider service, documents and terms acceptance → success DTO.

**Database Impact:** Inserts `User` (SERVICE_PROVIDER), `ProviderProfile`, initial `ProviderService`, provider document records and terms acceptance. Provider approval starts as PENDING.

**Security:** Public but email proof and identity reference are mandatory. Government ID number and verification data are write-only and must not be returned.  
**Related:** APIs 1–3, 20–33, 34–38, 46–60.

**In Simple Words:** It submits all provider details and documents as a pending application that an admin must approve.

### API 6: Login

**Purpose:** Authenticate a user and create a 24-hour refresh session plus a short-lived JWT access token.

**Endpoint:** `POST /api/auth/login`  
**Controller / Method:** `AuthController.login`  
**Access:** Public.

**Request:** `LoginRequest { "email": "user@example.com", "password": "<PASSWORD>" }`; valid email and password not blank; password max 128.

**Successful Response:** HTTP 200 `AuthenticationResponse`:
```json
{
  "accessToken": "<ACCESS_TOKEN>",
  "refreshToken": "<REFRESH_TOKEN>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "sessionExpiresAt": "2026-12-24T10:15:30Z",
  "user": {
    "id": 1,
    "fullName": "Example User",
    "email": "user@example.com",
    "phoneNumber": "9876543210",
    "role": "USER"
  }
}
```

**Errors:** 400 validation; 401 invalid credentials with remaining attempts; 423 lockout with remainingLockTime and lockedUntil.

**Internal Workflow:** Controller → `AuthenticationServiceImpl.login` → lockout check → Spring `AuthenticationManager`/`CustomUserDetailsService` → reset or increment failed attempts → create opaque refresh token, persist hash/session, create JWT.

**Database Impact:** Reads `User`; updates failed-login audit/lock fields; inserts `RefreshToken`. Password is compared against BCrypt storage.

**Security:** Six failed attempts within one hour trigger a one-hour lock.  
**Related:** APIs 11–13 and all bearer-protected APIs.

**In Simple Words:** Valid credentials become a short access token and a longer-lived refresh session.

### API 7: Request Password Reset OTP

**Purpose:** Send a password-reset code without revealing whether an account exists.

**Endpoint:** `POST /api/auth/forgot-password`  
**Controller / Method:** `AuthController.forgotPassword`  
**Access:** Public.

**Request:** `ForgotPasswordRequest { "email": "user@example.com" }`.  
**Response:** HTTP 202 generic envelope, `data: null`.  
**Errors:** 400 invalid email; 429 if reset-send limits are exceeded (implemented by reset service).

**Workflow:** Controller → `PasswordResetService.requestOtp(email)` → eligible account lookup, reset OTP state, SMTP delivery.

**Database:** Creates/updates hashed reset OTP state and send/attempt metadata.  
**Related:** APIs 8–10.

**In Simple Words:** This starts password recovery by emailing a code, while hiding whether the email exists.

### API 8: Resend Password Reset OTP

**Purpose:** Resend a password-reset code subject to cooldown and send-window limits.

**Endpoint:** `POST /api/auth/resend-reset-otp`  
**Controller / Method:** `AuthController.resendResetOtp`  
**Access:** Public.

**Request:** `ForgotPasswordRequest { "email": "user@example.com" }`.  
**Response:** HTTP 202 generic envelope.  
**Errors:** 400 invalid email; 429 limit/cooldown.

**Workflow:** Controller → `PasswordResetService.requestOtp(email)`; resend behavior uses the same reset OTP service.  
**Database:** Updates reset OTP state; no password changes.  
**Related:** APIs 7, 9, 10.

**In Simple Words:** It sends another recovery code while stopping repeated abuse.

### API 9: Verify Password Reset OTP

**Purpose:** Exchange a valid reset OTP for a short-lived, single-use reset authorization token.

**Endpoint:** `POST /api/auth/verify-reset-otp`  
**Controller / Method:** `AuthController.verifyResetOtp`  
**Access:** Public.

**Request:** `VerifyResetOtpRequest { "email": "user@example.com", "otp": "123456" }`.

**Response:** HTTP 200:
```json
{ "success": true, "message": "Email verified. You may now reset your password.",
  "data": { "resetToken": "<RESET_PROOF>" }, "timestamp": "..." }
```

**Errors:** 400 invalid/expired/used OTP or attempt limit; 429 possible source service limit.

**Workflow:** Controller → `PasswordResetService.verifyOtp` → OTP expiry/attempt validation → reset proof issuance.

**Database:** Updates reset record state and stores reset proof/expiry metadata.  
**Security:** Token is single-use and does not directly change password.  
**Related:** APIs 7, 8, 10.

**In Simple Words:** It proves the recovery code is valid and gives the next API a temporary permission to change the password.

### API 10: Reset Password

**Purpose:** Set a new BCrypt password and revoke existing refresh sessions.

**Endpoint:** `POST /api/auth/reset-password`  
**Controller / Method:** `AuthController.resetPassword`  
**Access:** Public.

**Request:**
```json
{
  "resetToken": "<RESET_PROOF>",
  "newPassword": "<NEW_PASSWORD>",
  "confirmPassword": "<NEW_PASSWORD>"
}
```
Password must be nonblank and max 128; service validates policy and matching confirmation.

**Response:** HTTP 200, generic success envelope, `data: null`.  
**Errors:** 400 invalid proof/password; reset token expired/used.

**Workflow:** Controller → `PasswordResetService.resetPassword` → validate proof and password → encode BCrypt → update `User.password` → revoke refresh tokens.

**Database:** Updates `User.password`; marks reset token consumed/expired; revokes persisted refresh sessions.  
**Related:** APIs 7–9, 11.

**In Simple Words:** It uses the temporary recovery proof to replace the password and sign out old refresh sessions.

### API 11: Rotate Refresh Token

**Purpose:** Exchange an unrevoked refresh token for a new access/refresh token pair without changing the 24-hour absolute session expiry.

**Endpoint:** `POST /api/auth/refresh-token`  
**Controller / Method:** `AuthController.refresh`  
**Access:** Public, but requires a valid opaque refresh token.

**Request:** `RefreshTokenRequest { "refreshToken": "<REFRESH_TOKEN>" }`.  
**Response:** HTTP 200 `AuthenticationResponse` with new access and refresh tokens.  
**Errors:** 400 missing/blank; 401 expired, revoked or unknown token; 500 unexpected.

**Workflow:** Controller → `AuthenticationServiceImpl.refresh(rawToken)` → SHA-256 lookup/pessimistic update → revoke old row → verify active user → create new refresh row/JWT.

**Database:** Revokes old `RefreshToken`; inserts a new `RefreshToken`; reads `User`.  
**Security:** Refresh token is stored by hash, and fixed session expiry is retained.  
**Related:** APIs 6, 10, 12, 13.

**In Simple Words:** It replaces old login credentials with new ones while keeping the overall login session bounded.

### API 12: Logout Current Session

**Purpose:** Revoke the refresh session associated with the current access JWT.

**Endpoint:** `POST /api/auth/logout`  
**Controller / Method:** `AuthController.logout`  
**Access:** Bearer JWT; any authenticated role.

**Request:** No body. Header `Authorization: Bearer <ACCESS_TOKEN>`.  
**Response:** HTTP 200, success envelope, `data: null`.  
**Errors:** 401 missing/invalid/expired/revoked token; 403 wrong role? This route requires authentication only, so wrong role is not expected beyond authenticated role itself.

**Workflow:** `JwtAuthenticationFilter` → principal contains `sessionId` → `AuthenticationServiceImpl.logout` → find refresh-token row by ID → set revoked=true.

**Database:** Updates `RefreshToken.revoked=true`.  
**Related:** APIs 6, 11, 13.

**In Simple Words:** It invalidates the login session represented by the JWT.

### API 13: Get Current Authenticated User

**Purpose:** Return the safe public account details of the caller.

**Endpoint:** `GET /api/auth/me`  
**Controller / Method:** `AuthController.me`  
**Access:** Bearer JWT; any authenticated role.

**Request:** No body; bearer header required.  
**Successful Data:** `AuthenticatedUserResponse { id, fullName, email, phoneNumber, role }`.

**Errors:** 401 missing/invalid/expired/revoked access token.  
**Workflow:** JWT filter → `AuthenticationServiceImpl.currentUser` → `UserRepository.findById(principal.id)` → safe DTO.

**Database:** Read-only lookup of `User`.  
**Related:** APIs 6, 11, 12 and role-specific profile APIs.

**In Simple Words:** It answers “who am I?” using the JWT.

## Module: Customer Profile

### API 14: Read Own Customer Profile

**Purpose:** Retrieve the logged-in customer's profile.  
**Endpoint:** `GET /api/customer/profile`  
**Controller / Method:** `CustomerProfileController.getProfile`  
**Access:** Bearer JWT, `ROLE_USER`; user ID comes from the JWT principal.  
**Request:** No body.  
**Success:** HTTP 200 `data: CustomerProfileResponse` with account/profile fields.  
**Errors:** 401 missing/invalid token; 404 customer profile missing; 403 wrong role.  
**Workflow:** Controller → `CustomerProfileService.getMyProfile(userId)` → `CustomerProfileRepository.findByUserId` → DTO.  
**Database:** Read-only `CustomerProfile` and linked `User`.  
**Related:** APIs 15–19.

**In Simple Words:** It shows the customer the profile stored for their account.

### API 15: Update Own Customer Profile

**Purpose:** Update editable personal fields while protecting email, role and account identifiers.  
**Endpoint:** `PUT /api/customer/profile`  
**Controller / Method:** `CustomerProfileController.updateProfile`  
**Access:** Bearer JWT, `ROLE_USER`.  
**Request:** `CustomerProfileUpdateRequest { firstName, lastName, phoneNumber, gender, dateOfBirth }`. Names 1–100 chars and Unicode-letter patterns; phone 10–15 digits; gender enum; date non-future.  
**Success:** HTTP 200 updated `CustomerProfileResponse`.  
**Errors:** 400 validation; 401/403 security; 404 profile missing.  
**Workflow:** Controller → validate → `updateMyProfile` → update profile and mirrored `User.fullName/phoneNumber` → `saveAndFlush`.  
**Database:** Updates `CustomerProfile` and linked `User` fields.  
**Related:** API 14.

**In Simple Words:** It lets a customer edit only allowed personal details.

### API 16: Read Own Customer Profile Photo

**Purpose:** Retrieve the customer's private photo.  
**Endpoint:** `GET /api/customer/profile/photo`  
**Access:** `ROLE_USER`.  
**Request:** No body; bearer token.  
**Success:** HTTP 200 binary JPEG/PNG, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`.  
**Errors:** 404 profile/photo missing; 401/403 security.  
**Workflow:** Controller principal ID → `getMyPhoto` → secure local storage read.  
**Database:** Reads `CustomerProfile.profilePhotoReference`; file bytes are read outside database.  
**Related:** APIs 17–19.

**In Simple Words:** It privately downloads the customer's profile image.

### API 17: Upload Own Customer Profile Photo

**Purpose:** Upload a profile photo when none or one already exists.  
**Endpoint:** `POST /api/customer/profile/photo`  
**Access:** `ROLE_USER`; multipart.  
**Request:** field `photo`; JPEG/PNG, max 5 MB.  
**Success:** HTTP 200 updated `CustomerProfileResponse`.  
**Errors:** 400 missing/invalid; 413 too large; 415 unsupported; 404 profile missing.  
**Workflow:** Validate file and image content/pixels → secure private storage → save reference → transaction cleanup.  
**Database:** Updates `CustomerProfile.profilePhotoReference`.  
**Related:** APIs 16, 18, 19.

**In Simple Words:** It adds or installs a customer photo in private storage.

### API 18: Replace Own Customer Profile Photo

**Purpose:** Replace the current customer photo.  
**Endpoint:** `PUT /api/customer/profile/photo`  
**Access:** `ROLE_USER`; multipart field `photo`.  
**Success:** HTTP 200 updated profile.  
**Errors:** same validation/storage errors as API 17.  
**Workflow:** Same validation/store operation; old file is deleted only after database transaction commits.  
**Database:** Replaces profile photo reference.  
**Related:** APIs 16, 17, 19.

**In Simple Words:** It puts a new photo in place of the old photo.

### API 19: Delete Own Customer Profile Photo

**Purpose:** Remove the customer's optional profile photo.  
**Endpoint:** `DELETE /api/customer/profile/photo`  
**Access:** `ROLE_USER`.  
**Request:** No body.  
**Success:** HTTP 200 `ApiResponse<Void>`.  
**Errors:** 401/403 security; 404 profile missing.  
**Workflow:** Principal ID → find profile → clear reference → transaction synchronization deletes old file after commit.  
**Database:** Sets `CustomerProfile.profilePhotoReference = null`.  
**Related:** APIs 16–18.

**In Simple Words:** It removes the customer's photo but leaves the account intact.

## Module: Provider Profile and Documents

### API 20: Read Own Provider Profile

**Purpose:** Retrieve the provider's profile, linked listings and documents.  
**Endpoint:** `GET /api/provider/profile`  
**Access:** Bearer JWT, `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `ProviderProfileResponse`.  
**Errors:** 401/403; 404 provider profile missing.  
**Workflow:** Principal user ID → find provider profile → load provider services and documents → DTO.  
**Database:** Read-only `ProviderProfile`, `ProviderService`, `ProviderDocument`, linked `User`.  
**Related:** APIs 21–33.

**In Simple Words:** It shows the provider their profile and its related data.

### API 21: Update Own Provider Profile

**Purpose:** Update editable provider personal/professional/location fields.  
**Endpoint:** `PUT /api/provider/profile`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Request:** `ProviderProfileUpdateRequest` with first/last name, phone, gender, DOB, professional bio, experience 0–70, skills, qualification, state, city, area and postal code.  
**Success:** HTTP 200 updated `ProviderProfileResponse`.  
**Errors:** 400 validation/business constraint; 404 profile/provider service missing; 401/403.  
**Workflow:** Validate combined name and fields → update `ProviderProfile` and `User` → map skills into the provider's first service record.  
**Database:** Updates `ProviderProfile`, linked `User`, and first `ProviderService.specificServicesOffered`.  
**Related:** APIs 20, 68–73.

**In Simple Words:** It edits only provider-controlled profile fields, not approval or role status.

### API 22: Read Own Provider Photo

**Purpose:** Read the provider's private profile photo.  
**Endpoint:** `GET /api/provider/profile/photo`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** Binary private image with no-store/nosniff headers.  
**Errors:** 404 photo/profile missing; 401/403.  
**Workflow:** Find profile → latest active `PROFILE_PHOTO` document → secure read.  
**Database:** Reads provider document metadata/storage reference.  
**Related:** API 50.

**In Simple Words:** It downloads the provider photo privately.

### API 23: Upload Own Provider Photo

**Purpose:** Upload the mandatory provider photo.  
**Endpoint:** `POST /api/provider/profile/photo`  
**Access:** `ROLE_SERVICE_PROVIDER`; multipart field `photo`.  
**Success:** HTTP 200 `ProviderProfileResponse`.  
**Errors:** 400/413/415 validation.  
**Workflow:** Validate image → store privately → create or update `PROFILE_PHOTO` document with APPROVED status.  
**Database:** Inserts/updates `ProviderDocument`; updates profile response.  
**Related:** APIs 22, 24, 25.

**In Simple Words:** It stores the provider photo and marks it as the mandatory approved photo.

### API 24: Replace Own Provider Photo

**Purpose:** Replace a provider photo; the profile photo is mandatory.  
**Endpoint:** `PUT /api/provider/profile/photo`  
**Access:** `ROLE_SERVICE_PROVIDER`; multipart.  
**Success:** HTTP 200 updated profile.  
**Workflow:** Same as upload, replacing latest photo storage reference and deleting old file after commit.  
**Database:** Updates `ProviderDocument`.  
**Related:** APIs 22, 23, 25.

**In Simple Words:** It swaps the provider photo for a new one.

### API 25: Delete Mandatory Provider Photo

**Purpose:** Reject deletion because a provider photo is mandatory.  
**Endpoint:** `DELETE /api/provider/profile/photo`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** No success response: service throws HTTP 409 `ProviderProfileConflictException`.  
**Workflow:** Principal profile lookup → conflict exception.  
**Database:** No change.  
**Related:** APIs 23, 24.

**In Simple Words:** This endpoint does not permit removing the provider photo; use replacement instead.

### API 26: Submit Verification Document

**Purpose:** Submit a private provider verification document for admin review.  
**Endpoint:** `POST /api/provider/profile/documents?documentType=<TYPE>`  
**Access:** `ROLE_SERVICE_PROVIDER`; multipart field `file`.  
**Request:** Query `documentType` must match `ProviderDocumentType`; supported file PDF/JPEG/PNG within configured 10 MB limit.  
**Success:** HTTP 200 `ProviderDocumentResponse`, document status PENDING.  
**Errors:** 400 invalid type/document; 413; 415; 404 profile; 401/403.  
**Workflow:** Find owned profile → validate/secure-store file → create PENDING `ProviderDocument`; if identity document, set profile identity status PENDING.  
**Database:** Inserts `ProviderDocument`; may update `ProviderProfile.identityVerificationStatus/submission timestamps`.  
**Related:** APIs 27–29, 34–38, 56–60.

**In Simple Words:** It uploads proof documents for an administrator to review.

### API 27: List Own Verification Documents

**Purpose:** List active provider verification documents excluding the profile photo.  
**Endpoint:** `GET /api/provider/profile/documents`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 list of `ProviderDocumentResponse`.  
**Workflow:** Principal profile lookup → repository documents ordered newest-first → filter archived/photo.  
**Database:** Read-only `ProviderDocument`.  
**Related:** APIs 26, 28, 29.

**In Simple Words:** It lists which documents the provider submitted and their review status.

### API 28: Download Own Verification Document

**Purpose:** Download a provider-owned private verification file.  
**Endpoint:** `GET /api/provider/profile/documents/{documentId}/file`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** Binary file attachment with no-store/nosniff headers.  
**Errors:** 404 if not owned/missing; 401/403.  
**Workflow:** Ownership-checked document lookup → secure local file read.  
**Database:** Reads `ProviderDocument` metadata; file bytes outside database.  
**Related:** API 27.

**In Simple Words:** It lets only the owning provider download a submitted document.

### API 29: Withdraw Own Unapproved Document

**Purpose:** Withdraw PENDING or REJECTED document submissions.  
**Endpoint:** `DELETE /api/provider/profile/documents/{documentId}`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `data: null`.  
**Errors:** 409 approved document cannot be deleted; 404 not owned/missing.  
**Workflow:** Ownership lookup → check status → set `archivedAt` and schedule file cleanup after commit.  
**Database:** Soft-archives `ProviderDocument`; removes file after commit.  
**Related:** APIs 26–28.

**In Simple Words:** The provider can remove an unapproved submission, but approved documents remain immutable.

### API 30: Read Verification Status

**Purpose:** Summarize document and identity verification state.  
**Endpoint:** `GET /api/provider/profile/verification-status`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `ProviderVerificationStatusResponse` containing overall identity status, pending/approved/rejected document lists, submitted/review timestamps and rejection reason.  
**Workflow:** Load profile and active documents; compute latest review and identity rejection reason.  
**Database:** Read-only `ProviderProfile`, `IdentityVerificationRecord`, `ProviderDocument`.  
**Related:** APIs 26–29, 34–38.

**In Simple Words:** It tells the provider whether identity/document review is pending, approved or rejected.

### API 31: Read Approval Status

**Purpose:** Show admin marketplace approval state.  
**Endpoint:** `GET /api/provider/profile/approval-status`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `ProviderApprovalStatusResponse` with approval status/date/reason/business name/email.  
**Workflow:** Read provider profile.  
**Database:** Read-only provider approval fields.  
**Related:** APIs 52–55, 68.

**In Simple Words:** It tells the provider if they are PENDING, APPROVED, REJECTED or otherwise managed by admin.

### API 32: Read Profile Completion

**Purpose:** Report whether the provider profile has enough data and documents.  
**Endpoint:** `GET /api/provider/profile/completion`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `ProviderProfileCompletionResponse`.  
**Workflow:** Load profile, services and active documents and compute completion fields.  
**Database:** Read-only multiple provider entities.  
**Related:** APIs 20, 21, 26.

**In Simple Words:** It gives a progress-style view of profile setup.

### API 33: Read Provider Account Information

**Purpose:** Return read-only safe account details.  
**Endpoint:** `GET /api/provider/profile/account`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 `ProviderAccountResponse`.  
**Workflow:** Load linked `User` and provider profile.  
**Database:** Read-only `User` and `ProviderProfile`.  
**Related:** APIs 20, 31.

**In Simple Words:** It shows account-level provider information that cannot be edited by this profile API.

## Module: Admin Document Review

### API 34: List Pending Provider Documents

**Purpose:** List every provider document awaiting review.  
**Endpoint:** `GET /api/admin/provider-documents/pending`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 list `AdminProviderDocumentResponse`.  
**Workflow:** `ProviderProfileService.listPendingDocuments` with PENDING filter.  
**Database:** Read-only `ProviderDocument` plus provider relations.  
**Related:** APIs 35–38.

**In Simple Words:** It gives the admin a queue of documents that need a decision.

### API 35: Read Document Submission

**Purpose:** View one document submission without downloading it.  
**Endpoint:** `GET /api/admin/provider-documents/{documentId}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `AdminProviderDocumentResponse`.  
**Errors:** 404 missing.  
**Workflow:** Profile service loads document by ID.  
**Database:** Read-only provider document and provider/user metadata.  
**Related:** APIs 34, 36–38.

**In Simple Words:** It lets an admin inspect document metadata before deciding.

### API 36: Download Private Document

**Purpose:** Download a private verification file for review.  
**Endpoint:** `GET /api/admin/provider-documents/{documentId}/file`  
**Access:** `ROLE_ADMIN`.  
**Success:** Private binary attachment, no-store/nosniff.  
**Workflow:** Load document metadata → secure file read.  
**Database:** Read-only document metadata/storage reference.  
**Related:** APIs 34, 35, 37, 38.

**In Simple Words:** It gives an authorized admin the document file.

### API 37: Approve Document

**Purpose:** Approve a provider verification document.  
**Endpoint:** `PUT /api/admin/provider-documents/{documentId}/approve`  
**Access:** `ROLE_ADMIN`.  
**Request:** No body.  
**Success:** HTTP 200 updated `AdminProviderDocumentResponse`.  
**Workflow:** Admin principal ID → `auditDocumentDecisionById` → update status/review metadata/audit log.  
**Database:** Updates `ProviderDocument`, may update provider verification state, inserts `AdminAuditLog`.  
**Related:** APIs 34–36, 30.

**In Simple Words:** It records that an admin approved a specific document.

### API 38: Reject Document

**Purpose:** Reject a provider document with a mandatory reason.  
**Endpoint:** `PUT /api/admin/provider-documents/{documentId}/reject`  
**Access:** `ROLE_ADMIN`.  
**Request:** `ProviderDocumentRejectionRequest { "reason": "Document text is not readable." }`; reason required, 10–500 characters.  
**Success:** HTTP 200 updated document.  
**Workflow:** Validate reason → audit decision → update document and provider review state/audit log.  
**Database:** Updates `ProviderDocument`; may update provider verification state; inserts audit record.  
**Related:** APIs 34–37, 30.

**In Simple Words:** It records rejection and tells the provider why the document failed.


## Module: Admin Management

### API 39: Read Own Admin Profile
**Purpose:** Retrieve the logged-in admin profile.  
**Endpoint:** `GET /api/admin/profile`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `AdminProfileResponse`.  
**Workflow:** Principal ID → `AdminManagementService.profile` → `User` lookup.  
**Database:** Read-only `User`/admin profile.  
**Related:** APIs 40–61.

**In Simple Words:** It shows who is currently logged in as admin.

### API 40: Read Admin Dashboard
**Purpose:** Read database-backed aggregate statistics.  
**Endpoint:** `GET /api/admin/dashboard`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `AdminDashboardResponse`.  
**Workflow:** `AdminManagementService.dashboard` calculates/retrieves totals.  
**Database:** Read-only counts across users/profiles/bookings/categories.  
**Related:** APIs 41–61.

**In Simple Words:** It gives the admin a summary of marketplace activity.

### API 41: List/Filter Customers
**Purpose:** List customers with paging and optional filters.  
**Endpoint:** `GET /api/admin/customers?page=0&size=20&query=&status=&from=&to=&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_ADMIN`.  
**Parameters:** `query,status,from,to` optional; paging size maximum 100; allowed sort/direction are service-specific.  
**Success:** HTTP 200 paged `AdminCustomerResponse`.  
**Workflow:** Service validates paging/filter values and repository/specification query.  
**Database:** Read-only `User` joined/filtered with `CustomerProfile`.  
**Related:** APIs 42, 43.

**In Simple Words:** It lets the admin browse and filter customer accounts.

### API 42: Search Customers
**Purpose:** Shortcut customer text search.  
**Endpoint:** `GET /api/admin/customers/search?query=&page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged `AdminCustomerResponse`.  
**Workflow:** Delegates to customer filter service with search text and defaults.  
**Database:** Read-only customer search.  
**Related:** API 41.

**In Simple Words:** It searches for customers using a short text query.

### API 43: Read Customer Detail
**Purpose:** Read one customer for admin review.  
**Endpoint:** `GET /api/admin/customers/{id}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `AdminCustomerResponse`; 404 if missing.  
**Workflow:** Admin service loads customer ID.  
**Database:** Read-only `User`/`CustomerProfile`.  
**Related:** APIs 41, 42.

**In Simple Words:** It opens the admin view of one customer.

### API 44: List/Filter Providers
**Purpose:** List and filter provider accounts.  
**Endpoint:** `GET /api/admin/providers?page=0&size=20&query=&approvalStatus=&verificationStatus=&accountStatus=&from=&to=&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged `AdminProviderResponse`.  
**Workflow:** Validate filters/paging then query provider profile and user relationships.  
**Database:** Read-only `ProviderProfile`, `User`, verification/document relations.  
**Related:** APIs 45–55.

**In Simple Words:** It lets admins browse providers with approval, verification and account filters.

### API 45: Search Providers
**Purpose:** Text-search providers.  
**Endpoint:** `GET /api/admin/providers/search?query=&page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged provider DTO.  
**Workflow:** Provider filter query with search text and defaults.  
**Database:** Read-only provider search.  
**Related:** API 44.

**In Simple Words:** It finds providers using text.

### API 46: List Pending Providers
**Purpose:** List providers whose approval status is PENDING.  
**Endpoint:** `GET /api/admin/providers/pending?page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged provider DTO.  
**Workflow:** Calls provider filter with `ProviderApprovalStatus.PENDING`.  
**Database:** Read-only provider approval filter.  
**Related:** APIs 50, 52, 53.

**In Simple Words:** It shows provider applications waiting for an admin decision.

### API 47: List Approved Providers
**Purpose:** List APPROVED providers.  
**Endpoint:** `GET /api/admin/providers/approved?page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged providers.  
**Database:** Read-only approval-status filter.  
**Related:** API 44.

**In Simple Words:** It shows providers already approved by an admin.

### API 48: List Rejected Providers
**Purpose:** List REJECTED providers.  
**Endpoint:** `GET /api/admin/providers/rejected?page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged providers.  
**Database:** Read-only approval-status filter.  
**Related:** API 44.

**In Simple Words:** It shows provider applications that were rejected.

### API 49: List Suspended Providers
**Purpose:** List providers with account status SUSPENDED.  
**Endpoint:** `GET /api/admin/providers/suspended?page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged providers.  
**Database:** Read-only provider profile filter.  
**Related:** APIs 54, 55.

**In Simple Words:** It shows providers who have been suspended.

### API 50: Read Provider Detail
**Purpose:** Read one provider in detail for admin review.  
**Endpoint:** `GET /api/admin/providers/{id}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `AdminProviderResponse`; 404 if missing.  
**Workflow:** Admin service loads provider ID.  
**Database:** Read-only provider, user, verification and document relationships.  
**Related:** APIs 51–60.

**In Simple Words:** It opens the full admin view of a provider.

### API 51: Read Provider Photo
**Purpose:** Retrieve a provider's private photo for admin review.  
**Endpoint:** `GET /api/admin/providers/{id}/photo`  
**Access:** `ROLE_ADMIN`.  
**Success:** Binary image with private cache headers.  
**Workflow:** Load provider photo by ID → secure read.  
**Database:** Reads provider document/storage metadata.  
**Related:** API 50.

**In Simple Words:** It lets an admin privately view a provider photo.

### API 52: Approve Provider
**Purpose:** Approve a provider only if the source checklist/rules pass.  
**Endpoint:** `PATCH /api/admin/providers/{id}/approve`  
**Access:** `ROLE_ADMIN`; no body.  
**Success:** HTTP 200 updated `AdminProviderResponse`.  
**Workflow:** Principal admin ID → validate approval checklist → update approval status/date/profile → audit log.  
**Database:** Updates `ProviderProfile.approvalStatus` and inserts `AdminAuditLog`; may publish account notification.

**In Simple Words:** It allows an eligible provider to operate in the marketplace.

### API 53: Reject Provider
**Purpose:** Reject a provider application with a mandatory reason.  
**Endpoint:** `PATCH /api/admin/providers/{id}/reject`  
**Access:** `ROLE_ADMIN`.  
**Request:** `ProviderDocumentRejectionRequest { "reason": "..." }`, 10–500 characters.  
**Success:** HTTP 200 updated provider.  
**Workflow:** Validate reason → update rejection fields and audit record.  
**Database:** Updates provider approval fields; inserts audit log; publishes account notification.  
**Related:** APIs 46, 50, 31.

**In Simple Words:** It declines the provider application and explains why.

### API 54: Suspend Provider
**Purpose:** Suspend an active provider and block marketplace availability.  
**Endpoint:** `PATCH /api/admin/providers/{id}/suspend`  
**Access:** `ROLE_ADMIN`.  
**Request:** Mandatory reason 10–500 characters.  
**Success:** HTTP 200 updated provider.  
**Workflow:** Set suspended timestamp/status; audit action and notify account.  
**Database:** Updates provider suspension fields; inserts audit log.  
**Related:** APIs 49, 55, 68–73.

**In Simple Words:** It stops a provider from operating until reactivated.

### API 55: Reactivate Provider
**Purpose:** Reactivate a suspended provider.  
**Endpoint:** `PATCH /api/admin/providers/{id}/activate`  
**Access:** `ROLE_ADMIN`; no body.  
**Success:** HTTP 200 updated provider.  
**Workflow:** Clear suspension state → audit and notification.  
**Database:** Updates `ProviderProfile`; inserts audit record.  
**Related:** APIs 49, 54.

**In Simple Words:** It restores the provider account after suspension.

### API 56: List Provider Documents
**Purpose:** List all documents belonging to a provider.  
**Endpoint:** `GET /api/admin/providers/{providerId}/documents`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 list `AdminProviderDocumentResponse`.  
**Workflow:** Load provider ID then documents.  
**Database:** Read-only provider/document join.  
**Related:** APIs 57–60.

**In Simple Words:** It gives an admin the provider's document list.

### API 57: Read Provider Document
**Purpose:** Read one provider-scoped document.  
**Endpoint:** `GET /api/admin/providers/{providerId}/documents/{documentId}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 document DTO.  
**Errors:** 404 provider/document mismatch.  
**Workflow:** Validate both IDs belong together.  
**Database:** Read-only provider/document.  
**Related:** APIs 56, 58–60.

**In Simple Words:** It verifies and reads one specific document for a provider.

### API 58: Download Provider Document

**Purpose:** Download a provider-scoped private document.  
**Endpoint:** `GET /api/admin/providers/{providerId}/documents/{documentId}/download`  
**Access:** `ROLE_ADMIN`.  
**Success:** Private binary attachment.  
**Workflow:** Verify provider/document relationship → secure read.  
**Database:** Read-only metadata/storage reference.  
**Related:** APIs 56, 57, 59, 60.

**In Simple Words:** It securely downloads a provider's document for review.

### API 59: Approve Provider Document
**Purpose:** Approve one provider-scoped document.  
**Endpoint:** `PATCH /api/admin/providers/{providerId}/documents/{documentId}/approve`  
**Access:** `ROLE_ADMIN`; no body.  
**Success:** HTTP 200 updated document.  
**Workflow:** Verify scope → audit decision → update status and return document.  
**Database:** Updates provider document; inserts audit log.  
**Related:** APIs 56–58, 60.

**In Simple Words:** It approves a document and leaves an audit trail.

### API 60: Reject Provider Document
**Purpose:** Reject one provider-scoped document with a reason.  
**Endpoint:** `PATCH /api/admin/providers/{providerId}/documents/{documentId}/reject`  
**Access:** `ROLE_ADMIN`.  
**Request:** Reason 10–500 chars.  
**Success:** HTTP 200 updated document.  
**Workflow:** Verify scope and reason → audit decision → update status.  
**Database:** Updates document/review state; inserts audit record.  
**Related:** APIs 56–59.

**In Simple Words:** It rejects a document and records the reason.

### API 61: List Audit Logs
**Purpose:** Read immutable/admin-action audit records.  
**Endpoint:** `GET /api/admin/audit-logs?page=0&size=20&action=&targetType=&adminId=&from=&to=`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged `AdminAuditLogResponse`.  
**Workflow:** Validate paging and optional enum/filter values → repository query.  
**Database:** Read-only `AdminAuditLog` records.  
**Related:** APIs 37, 38, 52–60.

**In Simple Words:** It shows the history of admin decisions and account actions.

## Module: Service Categories

### API 62: Create Service Category
**Purpose:** Create a marketplace category.  
**Endpoint:** `POST /api/admin/service-categories`  
**Access:** `ROLE_ADMIN`.  
**Request:** `ServiceCategoryRequest { name, description?, imageUrl? }`; name 1–120 chars, unique normalized case-insensitive.  
**Success:** HTTP 201 `ServiceCategoryResponse`.  
**Errors:** 400 validation; 409 duplicate normalized name; 404? not applicable.  
**Workflow:** Controller → `MarketplaceCatalogService.createCategory` → normalize/uniqueness check → repository insert.  
**Database:** Inserts `ServiceCategory`, active defaults true.  
**Related:** APIs 63–67, 68.

**In Simple Words:** It creates a category under which providers may list services.

### API 63: Update Service Category
**Purpose:** Update category name, description or image URL.  
**Endpoint:** `PUT /api/admin/service-categories/{id}`  
**Access:** `ROLE_ADMIN`.  
**Request:** Same `ServiceCategoryRequest`.  
**Success:** HTTP 200 updated category.  
**Errors:** 404 missing; 409 duplicate; 400 validation.  
**Workflow:** Validate and normalize; repository update.  
**Database:** Updates `ServiceCategory`.  
**Related:** APIs 62, 64–67.

**In Simple Words:** It edits an existing category.

### API 64: List/Filter Service Categories
**Purpose:** Paginate/filter categories.  
**Endpoint:** `GET /api/admin/service-categories?page=0&size=20&query=&active=&sortBy=name&direction=ASC`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged `ServiceCategoryResponse`.  
**Workflow:** Validate paging/sort; repository/specification query.  
**Database:** Read-only `ServiceCategory`.  
**Related:** APIs 62, 63, 65–67.

**In Simple Words:** It lets the admin find categories and filter active/inactive ones.

### API 65: Read Service Category
**Purpose:** Read one category.  
**Endpoint:** `GET /api/admin/service-categories/{id}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 category; 404 if missing.  
**Workflow:** `catalog.categoryById(id, false)`.  
**Database:** Read-only category.  
**Related:** API 64.

**In Simple Words:** It opens one category record.

### API 66: Activate Service Category
**Purpose:** Mark a category active for discovery/listings.  
**Endpoint:** `PATCH /api/admin/service-categories/{id}/activate`  
**Access:** `ROLE_ADMIN`; no body.  
**Success:** HTTP 200 category.  
**Workflow:** Load category; set `active=true`.  
**Database:** Updates `ServiceCategory.active`.  
**Related:** API 67.

**In Simple Words:** It makes a category usable again.

### API 67: Deactivate Service Category
**Purpose:** Soft-deactivate a category.  
**Endpoint:** `PATCH /api/admin/service-categories/{id}/deactivate`  
**Access:** `ROLE_ADMIN`; no body.  
**Success:** HTTP 200 category.  
**Workflow:** Load category; set `active=false`.  
**Database:** Updates category active flag only; no hard delete.  
**Related:** APIs 62–66.

**In Simple Words:** It hides a category without deleting its history.

## Module: Provider Services

### API 68: Create Provider Listing
**Purpose:** Create a provider-owned active service listing.  
**Endpoint:** `POST /api/provider/services`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Request:** `ProviderServiceRequest { categoryId, serviceName, description, basePrice, pricingType, estimatedDurationMinutes?, serviceLocation, serviceCoverageArea, workingDays, workingHours, homeServiceAvailable }`.  
**Success:** HTTP 201 `MarketplaceServiceResponse`.  
**Errors:** 400 validation; 409 provider inactive/unapproved/category inactive; 404 category/profile missing.  
**Workflow:** Principal provider ID → check provider eligibility and active category → insert `ProviderService`.  
**Database:** Inserts `ProviderService` linked to `ProviderProfile` and `ServiceCategory`.  
**Related:** APIs 62–67, 69–73, 74–77.

**In Simple Words:** It publishes a provider's service offer into the marketplace.

### API 69: Update Own Listing
**Purpose:** Update a provider-owned listing.  
**Endpoint:** `PUT /api/provider/services/{serviceId}`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Request:** Same `ProviderServiceRequest`.  
**Success:** HTTP 200 updated listing.  
**Errors:** 404 not owned/missing; 409 category/provider eligibility conflict.  
**Workflow:** Find service owned by principal; validate category/provider; update fields.  
**Database:** Updates `ProviderService`.  
**Related:** APIs 68, 70–73.

**In Simple Words:** It edits only the provider's own service listing.

### API 70: List Own Listings
**Purpose:** Paginate/filter the provider's listings.  
**Endpoint:** `GET /api/provider/services?page=0&size=20&active=&categoryId=&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 paged listing DTO.  
**Workflow:** Principal ID → repository/provider ownership filter.  
**Database:** Read-only provider-owned `ProviderService`.  
**Related:** APIs 68, 69, 71–73.

**In Simple Words:** It shows a provider their own catalog and lets them filter it.

### API 71: Read Own Listing
**Purpose:** Read one provider-owned listing.  
**Endpoint:** `GET /api/provider/services/{serviceId}`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 listing; 404 if not owned/missing.  
**Workflow:** Ownership-checked service lookup.  
**Database:** Read-only `ProviderService`.  
**Related:** APIs 68–70.

**In Simple Words:** It opens one of the provider's service listings.

### API 72: Activate Own Listing
**Purpose:** Activate a provider-owned listing.  
**Endpoint:** `PATCH /api/provider/services/{serviceId}/activate`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 listing.  
**Errors:** 409 if provider/category/listing is not eligible.  
**Workflow:** Ownership lookup → provider/category eligibility → set active=true.  
**Database:** Updates `ProviderService.active`.  
**Related:** APIs 67, 68–71, 73.

**In Simple Words:** It makes a provider listing discoverable if eligibility rules pass.

### API 73: Deactivate Own Listing
**Purpose:** Hide a provider listing without deleting it.  
**Endpoint:** `PATCH /api/provider/services/{serviceId}/deactivate`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 listing.  
**Workflow:** Ownership lookup → set active=false.  
**Database:** Updates `ProviderService.active=false`.  
**Related:** APIs 70, 72.

**In Simple Words:** It removes a listing from discovery but keeps it for history.

## Module: Customer Service Discovery

### API 74: List Active Categories
**Purpose:** Let customers browse active categories.  
**Endpoint:** `GET /api/customer/services/categories?page=0&size=20&query=&sortBy=name&direction=ASC`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 paged `ServiceCategoryResponse` with active=true filter.  
**Workflow:** Catalog service filters active categories.  
**Database:** Read-only active `ServiceCategory`.  
**Related:** APIs 75–77.

**In Simple Words:** It shows customers categories that are currently usable.

### API 75: List Services by Category
**Purpose:** Browse public listings in one active category.  
**Endpoint:** `GET /api/customer/services/categories/{categoryId}/services?page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 paged public `MarketplaceServiceResponse`.  
**Errors:** 404 inactive/missing category; discovery filters.  
**Workflow:** Validate active category; find active provider/listing records eligible for discovery.  
**Database:** Read-only `ServiceCategory`, `ProviderService`, `ProviderProfile`, `User`.  
**Related:** APIs 74, 76, 77, 78.

**In Simple Words:** It shows active services inside a chosen category.

### API 76: Search Public Services
**Purpose:** Search/filter discoverable listings.  
**Endpoint:** `GET /api/customer/services/search?query=&categoryId=&minPrice=&maxPrice=&location=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 paged public listing DTO.  
**Workflow:** Catalog repository query with discoverability conditions.  
**Database:** Excludes inactive listings/categories, suspended/rejected/unapproved providers and inactive users.  
**Related:** APIs 74, 75, 77, 78.

**In Simple Words:** It lets customers search services by text, category, price and location.

### API 77: Read Public Service
**Purpose:** Open one discoverable service listing.  
**Endpoint:** `GET /api/customer/services/{serviceId}`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 public listing; 404 if not discoverable.  
**Workflow:** Discoverability lookup; returns only active/category/provider eligible listing.  
**Database:** Read-only marketplace entities.  
**Related:** APIs 75, 76, 78.

**In Simple Words:** It shows a customer the details of a service they may book.

## Module: Customer Bookings

### API 78: Create Booking Request
**Purpose:** Create a PENDING booking for an active, eligible service.  
**Endpoint:** `POST /api/customer/bookings`  
**Access:** `ROLE_USER`.  
**Request:**
```json
{
  "serviceId": 100,
  "preferredBookingDate": "2026-12-24",
  "preferredStartTime": "10:00:00",
  "preferredEndTime": "11:00:00",
  "serviceAddress": "123 Main Road",
  "customerNotes": "Optional note",
  "additionalRequirements": "Optional requirement"
}
```
Date today/future; end after start; today start must be future.  
**Success:** HTTP 201 `BookingResponse` with PENDING status and price snapshot.  
**Errors:** 400 malformed/time/validation; 409 profile incomplete/inactive provider/category/service or conflicts; 404 service/provider.  
**Workflow:** Validate active user/profile/address → validate date/time → load provider service/category/provider with locks → eligibility → insert booking/history → publish event after commit.  
**Database:** Inserts `Booking` and `BookingStatusHistory(PENDING)`; no overlap check is performed at creation because acceptance checks overlap.  
**Related:** APIs 79–83, 84–93.

**In Simple Words:** A customer requests a time with a provider, creating a pending booking.

### API 79: List Own Bookings
**Purpose:** Paginate/list customer-owned bookings.  
**Endpoint:** `GET /api/customer/bookings?status=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 paged `BookingResponse`.  
**Workflow:** active USER check → specification filters customer ID and optional status.  
**Database:** Read-only booking joins.  
**Related:** APIs 80–83.

**In Simple Words:** It shows the logged-in customer all of their bookings.

### API 80: Customer Booking History
**Purpose:** Show customer booking history through the same ownership-filtered booking query.  
**Endpoint:** `GET /api/customer/bookings/history?status=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 paged bookings.  
**Workflow:** Delegates to API 79 list method.  
**Database:** Read-only customer-owned booking history.  
**Related:** API 79.

**In Simple Words:** It is a history view of the customer's bookings.

### API 81: Read Own Booking
**Purpose:** Read one customer-owned booking.  
**Endpoint:** `GET /api/customer/bookings/{bookingId}`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 `BookingResponse`; 404 if not owned/missing.  
**Workflow:** Active user check → owned booking repository lookup.  
**Database:** Read-only booking.  
**Related:** APIs 79, 82, 83.

**In Simple Words:** It opens one booking belonging to the customer.

### API 82: Read Customer Booking Status History
**Purpose:** Show ordered lifecycle changes for a customer-owned booking.  
**Endpoint:** `GET /api/customer/bookings/{bookingId}/history`  
**Access:** `ROLE_USER`.  
**Success:** HTTP 200 list `BookingStatusHistoryResponse`.  
**Errors:** 404 not owned/missing.  
**Workflow:** Ownership check → ordered history query.  
**Database:** Read-only `BookingStatusHistory`.  
**Related:** API 81.

**In Simple Words:** It shows how a booking moved from PENDING to later statuses.

### API 83: Cancel Own Booking
**Purpose:** Cancel a PENDING, ACCEPTED or CONFIRMED customer booking.  
**Endpoint:** `PATCH /api/customer/bookings/{bookingId}/cancel`  
**Access:** `ROLE_USER`.  
**Request:** `BookingReasonRequest { "reason": "Minimum 10 characters..." }`.  
**Success:** HTTP 200 cancelled `BookingResponse`.  
**Errors:** 409 status not cancellable; 404 not owned/missing.  
**Workflow:** Validate reason/ownership/status → set CANCELLED, reason, actor, time → insert history → publish event after commit.  
**Database:** Updates `Booking`; inserts status history.  
**Related:** APIs 78, 81, 82.

**In Simple Words:** A customer can cancel an eligible booking and explain why.

## Module: Provider Bookings

### API 84: List Provider Bookings
**Purpose:** Paginate provider-owned bookings.  
**Endpoint:** `GET /api/provider/bookings?status=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 paged `BookingResponse`.  
**Workflow:** Active provider account/profile check → ownership specification.  
**Database:** Read-only provider booking joins.  
**Related:** APIs 85–94.

**In Simple Words:** It shows a provider all bookings for their services.

### API 85: List Pending Provider Bookings
**Purpose:** Shortcut view of provider PENDING bookings.  
**Endpoint:** `GET /api/provider/bookings/pending?page=0&size=20`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 paged PENDING bookings sorted by createdAt ascending.  
**Workflow:** Delegates to provider booking list with PENDING filter.  
**Database:** Read-only provider-owned PENDING bookings.  
**Related:** APIs 84, 89, 91.

**In Simple Words:** It shows which requests are waiting for the provider.

### API 86: Provider Booking History
**Purpose:** Show provider booking history using the provider booking query.  
**Endpoint:** `GET /api/provider/bookings/history?status=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 paged bookings.  
**Workflow:** Delegates to provider list.  
**Database:** Read-only provider booking history.  
**Related:** API 84.

**In Simple Words:** It provides a provider history view of bookings.

### API 87: Read Own Provider Booking
**Purpose:** Read one provider-owned booking.  
**Endpoint:** `GET /api/provider/bookings/{bookingId}`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 booking; 404 if not owned/missing.  
**Workflow:** Active provider check → owned repository lookup.  
**Database:** Read-only booking.  
**Related:** APIs 88–94.

**In Simple Words:** It opens one booking assigned to the provider.

### API 88: Read Provider Booking Status History
**Purpose:** Show ordered status history for a provider-owned booking.  
**Endpoint:** `GET /api/provider/bookings/{bookingId}/history`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Success:** HTTP 200 list `BookingStatusHistoryResponse`.  
**Workflow:** Ownership check → ordered history query.  
**Database:** Read-only status history.  
**Related:** API 87.

**In Simple Words:** It shows the provider how the booking status changed.

### API 89: Accept Booking
**Purpose:** Accept a PENDING booking after provider eligibility and overlap checks.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/accept`  
**Access:** `ROLE_SERVICE_PROVIDER`; no body.  
**Success:** HTTP 200 status ACCEPTED.  
**Errors:** 409 status/time/provider/slot conflict; 404 not owned/missing.  
**Workflow:** Lock booking/provider rows → verify ownership, active/approved/not suspended provider, PENDING status, future time, and no blocking overlap.  
**Database:** Updates `Booking.status=ACCEPTED/acceptedAt`; inserts status history; publishes event after commit.  
**Related:** APIs 85, 90–94.

**In Simple Words:** It confirms the provider can take the request at that time.

### API 90: Confirm Booking
**Purpose:** Move ACCEPTED booking to CONFIRMED.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/confirm`  
**Access:** `ROLE_SERVICE_PROVIDER`; no body.  
**Success:** HTTP 200 confirmed booking.  
**Errors:** 409 wrong status; 404 not owned.  
**Workflow:** Lock booking → ownership → require ACCEPTED → set status CONFIRMED and confirmedAt → history/event.  
**Database:** Updates booking and inserts status history.  
**Related:** APIs 89, 92.

**In Simple Words:** It says the accepted booking is now confirmed.

### API 91: Reject Booking
**Purpose:** Reject a PENDING booking with a reason.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/reject`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Request:** `BookingReasonRequest`, reason 10–500 characters.  
**Success:** HTTP 200 rejected booking.  
**Errors:** 409 wrong status; 404 not owned.  
**Workflow:** Validate ownership/status/reason → set REJECTED and rejection metadata → history/event.  
**Database:** Updates booking, inserts status history.  
**Related:** APIs 85, 89.

**In Simple Words:** The provider declines a pending request and records why.

### API 92: Start Service
**Purpose:** Move CONFIRMED booking to IN_PROGRESS.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/start`  
**Access:** `ROLE_SERVICE_PROVIDER`; no body.  
**Success:** HTTP 200 in-progress booking.  
**Errors:** 409 wrong status; 404 not owned.  
**Workflow:** Lock/ownership/status check; set IN_PROGRESS and startedAt; history/event.  
**Database:** Updates booking and status history.  
**Related:** APIs 90, 93.

**In Simple Words:** It marks that the service has actually begun.

### API 93: Complete Service
**Purpose:** Move IN_PROGRESS booking to COMPLETED.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/complete`  
**Access:** `ROLE_SERVICE_PROVIDER`; no body.  
**Success:** HTTP 200 completed booking.  
**Errors:** 409 wrong status; 404 not owned.  
**Workflow:** Lock/ownership/status check; set COMPLETED and completedAt; history/event.  
**Database:** Updates booking and status history.  
**Related:** APIs 92.

**In Simple Words:** It marks the booking as finished.

### API 94: Cancel Provider Booking
**Purpose:** Cancel PENDING, ACCEPTED or CONFIRMED booking on behalf of provider.  
**Endpoint:** `PATCH /api/provider/bookings/{bookingId}/cancel`  
**Access:** `ROLE_SERVICE_PROVIDER`.  
**Request:** reason 10–500 chars.  
**Success:** HTTP 200 cancelled booking.  
**Errors:** 409 status not cancellable; 404 not owned.  
**Workflow:** Validate reason/ownership/status; set CANCELLED/cancellation metadata; history/event.  
**Database:** Updates booking and inserts status history.  
**Related:** APIs 84, 89–93.

**In Simple Words:** A provider can cancel an eligible booking and explain why.

## Module: Admin Booking Monitoring

### API 95: List/Filter All Bookings
**Purpose:** Let admins monitor all bookings with filters.  
**Endpoint:** `GET /api/admin/bookings?status=&customerId=&providerId=&bookingId=&from=&to=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 paged `BookingResponse`.  
**Workflow:** Validate active admin/date range/paging/filter; JPA specification over customer/provider/status/date/id.  
**Database:** Read-only booking join.  
**Related:** APIs 96–99.

**In Simple Words:** It gives admins a searchable global view of bookings.

### API 96: Read Booking Statistics
**Purpose:** Return total and status-grouped booking counts.  
**Endpoint:** `GET /api/admin/bookings/statistics`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `BookingStatisticsResponse { totalBookings, countsByStatus }`.  
**Workflow:** Active admin check → repository grouped status count.  
**Database:** Read-only aggregate `Booking.status`.  
**Related:** API 95.

**In Simple Words:** It tells admins how many bookings exist in each status.

### API 97: List Bookings by Status
**Purpose:** Shortcut paged list for one enum status.  
**Endpoint:** `GET /api/admin/bookings/status/{status}?page=0&size=20`  
**Access:** `ROLE_ADMIN`.  
**Path:** `status` must be one of `PENDING, ACCEPTED, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, REJECTED`.  
**Success:** HTTP 200 paged bookings.  
**Workflow:** Enum conversion and admin booking specification.  
**Database:** Read-only status filter.  
**Related:** APIs 95, 96.

**In Simple Words:** It shows all bookings that are in one selected status.

### API 98: Read Booking Detail
**Purpose:** Read any booking for admin monitoring.  
**Endpoint:** `GET /api/admin/bookings/{bookingId}`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 `BookingResponse`; 404 missing.  
**Workflow:** Active admin check → repository lookup by ID.  
**Database:** Read-only booking joins.  
**Related:** API 99.

**In Simple Words:** It opens the complete details of any booking for an admin.

### API 99: Read Booking Status History
**Purpose:** Show ordered lifecycle history for an admin.  
**Endpoint:** `GET /api/admin/bookings/{bookingId}/history`  
**Access:** `ROLE_ADMIN`.  
**Success:** HTTP 200 list `BookingStatusHistoryResponse`.  
**Workflow:** Verify booking exists and active admin; load history ordered by change time/id.  
**Database:** Read-only `BookingStatusHistory`.  
**Related:** APIs 95, 98.

**In Simple Words:** It lets an admin audit every status change of a booking.

## Module: Notifications

### API 100: List Own Notifications
**Purpose:** Paginate/list notifications for the caller.  
**Endpoint:** `GET /api/notifications?read=&page=0&size=20&sortBy=createdAt&direction=DESC`  
**Access:** Bearer JWT, any authenticated role.  
**Success:** HTTP 200 paged `NotificationResponse`.  
**Workflow:** Principal ID → filter recipient, not deleted, optional read flag.  
**Database:** Read-only `Notification`.  
**Related:** APIs 101–105.

**In Simple Words:** It shows the logged-in user their in-app notifications.

### API 101: List Unread Notifications
**Purpose:** List only unread, non-deleted notifications.  
**Endpoint:** `GET /api/notifications/unread?page=0&size=20`  
**Access:** Any authenticated role.  
**Success:** HTTP 200 paged unread `NotificationResponse`.  
**Workflow:** Principal ID → unread/not-deleted repository query sorted newest.  
**Database:** Read-only `Notification`.  
**Related:** APIs 100, 102–104.

**In Simple Words:** It shows only new notifications that the user has not read.

### API 102: Read Unread Count
**Purpose:** Return the caller's unread notification count.  
**Endpoint:** `GET /api/notifications/unread/count`  
**Access:** Any authenticated role.  
**Success:** HTTP 200 `data: <long>`.  
**Workflow:** Count recipient unread/not-deleted rows.  
**Database:** Read-only count on `Notification`.  
**Related:** APIs 100, 101, 103, 104.

**In Simple Words:** It provides a simple badge number for unread notifications.

### API 103: Mark Notification Read
**Purpose:** Mark one owned notification as read.  
**Endpoint:** `PATCH /api/notifications/{id}/read`  
**Access:** Any authenticated role.  
**Success:** HTTP 200 updated `NotificationResponse`.  
**Errors:** 404 if not owned/deleted/missing.  
**Workflow:** Ownership lookup → set read=true/readAt; update.  
**Database:** Updates `Notification`.  
**Related:** APIs 100–102, 104.

**In Simple Words:** It marks one notification as seen.

### API 104: Mark All Notifications Read
**Purpose:** Mark all recipient notifications read.  
**Endpoint:** `PATCH /api/notifications/read-all`  
**Access:** Any authenticated role; no body.  
**Success:** HTTP 200 `data: <updated count>`.  
**Workflow:** Bulk update owned not-deleted notifications; set read/readAt.  
**Database:** Updates multiple `Notification` rows.  
**Related:** APIs 100, 101, 103.

**In Simple Words:** It clears the unread state for all of the caller's notifications.

### API 105: Soft-Delete Notification
**Purpose:** Hide one owned notification without physically deleting it.  
**Endpoint:** `DELETE /api/notifications/{id}`  
**Access:** Any authenticated role.  
**Success:** HTTP 204 empty body.  
**Errors:** 404 not owned/deleted/missing.  
**Workflow:** Ownership lookup → set deletedAt.  
**Database:** Updates `Notification.deletedAt`; no row deletion.  
**Related:** APIs 100–104.

**In Simple Words:** It removes a notification from normal views but keeps the database record.

### API 106: Read Notification Preferences
**Purpose:** Return the caller's in-app/email/category preference settings.  
**Endpoint:** `GET /api/notifications/preferences`  
**Access:** Any authenticated role.  
**Success:** HTTP 200 `NotificationPreferencesResponse`:
```json
{
  "inAppEnabled": true,
  "emailEnabled": true,
  "bookingNotificationsEnabled": true,
  "accountNotificationsEnabled": true,
  "serviceNotificationsEnabled": true,
  "updatedAt": "2026-12-23T10:15:30"
}
```
**Workflow:** Find preferences; if absent, create defaults and return.  
**Database:** Creates default `NotificationPreference` only if missing.  
**Related:** API 107.

**In Simple Words:** It shows the user whether in-app and email notifications are enabled.

### API 107: Update Notification Preferences
**Purpose:** Update all notification preference switches.  
**Endpoint:** `PUT /api/notifications/preferences`  
**Access:** Any authenticated role.  
**Request:**
```json
{
  "inAppEnabled": true,
  "emailEnabled": true,
  "bookingNotificationsEnabled": true,
  "accountNotificationsEnabled": true,
  "serviceNotificationsEnabled": true
}
```
All five fields are required booleans.  
**Success:** HTTP 200 updated `NotificationPreferencesResponse`.  
**Errors:** 400 missing/null field or malformed body.  
**Workflow:** Find/create preference for principal → update all fields.  
**Database:** Inserts or updates `NotificationPreference`.  
**Related:** API 106 and notification event generation.

**In Simple Words:** It lets the user choose which notifications and delivery channels they want.

## Cross-API Workflows

```mermaid
sequenceDiagram
    participant C as Client
    participant A as AuthController
    participant O as RegistrationOtpService
    participant R as Registration Services
    C->>A: Send OTP
    A->>O: send(email)
    O-->>C: 202 accepted
    C->>A: Verify OTP
    A->>O: verify(email, otp)
    O-->>C: registrationVerificationToken
    C->>A: Register customer/provider
    A->>R: register(request/files)
    R-->>C: 201 account response
```

### Booking Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: Customer creates booking
    PENDING --> ACCEPTED: Provider accepts
    PENDING --> REJECTED: Provider rejects
    PENDING --> CANCELLED: Customer/provider cancels
    ACCEPTED --> CONFIRMED: Provider confirms
    ACCEPTED --> CANCELLED: Customer/provider cancels
    CONFIRMED --> IN_PROGRESS: Provider starts
    CONFIRMED --> CANCELLED: Customer/provider cancels
    IN_PROGRESS --> COMPLETED: Provider completes
```

### Notification Delivery

```mermaid
flowchart LR
    A[Booking/domain event] --> B[Notification listener]
    B --> C[Create de-duplicated EmailDelivery]
    C --> D[NotificationService creates in-app Notification]
    C --> E[EmailDeliveryWorker scheduled]
    E --> F[SMTP or skipped/retry state]
```

## Error Reference

| Status | Meaning |
|---|---|
| 400 | Bean Validation, malformed JSON, invalid enum/time, invalid reason or password proof |
| 401 | Missing/invalid/expired/revoked JWT or refresh credential |
| 403 | Wrong role or email verification required |
| 404 | User/profile/document/booking/service/category not found or ownership mismatch |
| 409 | Duplicate, inactive, suspended, immutable or state-conflict business rule |
| 413 | Uploaded file exceeds configured size |
| 415 | Unsupported photo/document media type |
| 423 | Login account lockout |
| 429 | OTP send/attempt limit or cooldown |
| 500 | Sanitized unexpected server failure |

## Response DTO Families

- `CustomerRegisterResponse`, `ProviderRegisterResponse`: created account summary.
- `CustomerProfileResponse`, `ProviderProfileResponse`: profile and linked relationship fields.
- `ProviderDocumentResponse`, `AdminProviderDocumentResponse`: document metadata/status.
- `AdminCustomerResponse`, `AdminProviderResponse`, `AdminProfileResponse`, `AdminDashboardResponse`: admin read models.
- `ServiceCategoryResponse`, `MarketplaceServiceResponse`: marketplace listing models.
- `BookingResponse`, `BookingStatusHistoryResponse`, `BookingStatisticsResponse`: booking models.
- `NotificationResponse`, `NotificationPreferencesResponse`: notification models.
- `PageResponse<T>`: generic paging envelope.

# Implementation and Testing Status

## Testing Evidence

Existing Surefire reports show the following integration/unit suites pass without failures:

- `AuthenticationSessionApiIntegrationTest`: login/refresh/logout/me and session behavior.
- `RegistrationOtpApiIntegrationTest`: registration OTP API behavior.
- `CustomerRegistrationApiIntegrationTest`, `ProviderRegistrationApiIntegrationTest`.
- `PasswordResetApiIntegrationTest`.
- `CustomerProfileIntegrationTest`, `ProviderProfileIntegrationTest`.
- `MarketplaceBookingIntegrationTest`: category, provider listing, discovery, booking ownership and provider accept coverage.
- `NotificationApiIntegrationTest`.
- Notification email state/worker unit tests.

These are H2 MockMvc/integration or unit results. They do not establish live MySQL runtime verification or live SMTP delivery. Normal startup is not runtime-verified in this workspace because the MySQL listener was not available during inspection.

## Known Scope and Limitations

- No payment endpoints are implemented.
- No account deletion or role-assignment endpoint is implemented.
- Categories are soft-toggled; no delete endpoint exists.
- There is no public or customer endpoint for direct provider approval; approval is admin-only.
- Provider photo deletion is deliberately rejected.
- Customer/provider history endpoints delegate to their normal list queries with optional status filters.
- OpenAPI routes `/swagger-ui.html`, `/v3/api-docs/**` and health endpoint are public infrastructure, not business REST operations.
- Live SMTP credentials and live JWT secret were not available for runtime verification.

# Validation Report

- **Documentation file:** `C:\Users\Lenovo\Desktop\SmartServe Ai\Backend\API_DETAILS.md`
- **Controllers inspected:** 14
- **Controllers:** AuthController, CustomerAuthController, ProviderAuthController, CustomerProfileController, ProviderProfileController, AdminProviderDocumentController, AdminManagementController, AdminServiceCategoryController, ProviderServiceController, CustomerServiceDiscoveryController, CustomerBookingController, ProviderBookingController, AdminBookingController, NotificationController.
- **APIs discovered/documented:** 107/107
- **Modules documented:** 12
- **Duplicate/conflicting mappings:** None found in the actual controller mappings.
- **Deprecations:** None found.
- **Undocumented endpoints:** None; the 107 controller operations match the inventory.
- **Discrepancy with API_INVENTORY.md:** No method discrepancy remains; API 103 is consistently documented as `PATCH /api/notifications/{id}/read`.
- **Incomplete implementation:** Live database/SMTP/runtime verification could not be established. No source-level unimplemented endpoint was found.
- **Missing/unclear behavior:** None identified from source; public Swagger/health infrastructure is documented separately as infrastructure rather than counted as 107 business APIs.
