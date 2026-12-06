# System architecture

Written 2026-12-06 from the source code of `main` (commit `f10516b`), not from memory. Deployment topology is described in [DEPLOY.md](../DEPLOY.md); this document explains how the pieces work together.

## 1. Components

```mermaid
flowchart LR
    B[Browser<br/>HTML + CSS + plain JS] -- HTTPS --> S[Spring Boot backend<br/>Java 21, Spring Boot 4.1<br/>serves pages and JSON API]
    S -- JDBC --> P[(PostgreSQL 18)]
    S -- files --> U[/Uploads volume<br/>/app/uploads/]
    S -- "HTTP + X-AI-Token<br/>(private network)" --> A[AI service<br/>Python, FastAPI, ONNX Runtime]
    S -- "HTTPS API (password reset,<br/>e-mail change)" --> M[Mailjet]
```

| Component | Where | Notes |
|---|---|---|
| Frontend | `src/main/resources/static` (31 HTML pages, 36 CSS, 27 JS files) | No build step, no framework. Pages call the JSON API with `fetch`; the JWT is kept in the browser's `localStorage` (`session.js`). Served by Spring Boot itself. |
| Backend | `src/main/java/com/copymylife/copymylife` | Layers: `controller` (REST, 38 classes) -> `service` -> `repository` (Spring Data JPA) -> `model` (40 entities); `dto` for requests and responses; `config` (security, startup constraints, seeders, upload filter, scheduling); `assistant` (rule-based routine planning, no network); `exception` (error mapping). |
| Database | PostgreSQL | Schema created by Hibernate at startup; see [DATABASE_GUIDE.md](../database/DATABASE_GUIDE.md). |
| AI service | `ai/` (Python 3.13) | Optional. Sentence-embedding model only (`/match`, `/similar`). Never touches the database. |
| E-mail | Mailjet HTTP API (`EmailService`) | Used for password-reset and e-mail-change messages. `spring.mail.*` (SMTP) is configured and required at startup but **not used to send**. |
| Uploads | Directory `app.upload-dir` (`uploads`), a volume at `/app/uploads` on Railway | Avatars and post images; served by `UploadServingFilter`, post images only through `GET /posts/{id}/image`. |
| CI/CD | `.github/workflows/pr-checks.yml`, `.github/workflows/release.yml` | `pr-checks.yml` (added 2026-12-06, tests only, no secrets, no deploy) runs a focused subset of tests and consistency checks on every pull request, see [CI.md](../operations/CI.md); `release.yml` runs only for tags `vMAJOR.MINOR.PATCH`. Before 2026-12-06 there was no CI on pull requests. |

## 2. Request lifecycle
1. Every request passes the Spring Security chain (`SecurityConfig`): stateless (no session, no CSRF cookie), security headers, then `JwtAuthenticationFilter`.
2. `JwtAuthenticationFilter` reads `Authorization: Bearer <jwt>`. A token is accepted only if its signature and expiry are valid, the member exists and is **not banned**, its `ver` claim equals the member's current `token_version`, and its SHA-256 fingerprint is **not** in `revoked_tokens`. Otherwise the request continues unauthenticated.
3. `authorizeHttpRequests` decides: `/admin-api/**` needs role ADMIN; `/reports/**` needs role USER; a list of pages, static assets and a few read-only endpoints is public; everything else needs a signed-in member. Unauthenticated access answers **403** (except `/admin-api/rewards/**`, which answers 401).
4. The controller calls a service; services enforce ownership and visibility (a private routine answers as missing to others). Errors are mapped by `GlobalExceptionHandler` and four feature handlers.
5. `RewardSettlementInterceptor` runs before signed-in requests that may change data: it settles the member's finished days (Rewards Smart Streak) with the schedule as it is then, so a later edit cannot rewrite a day that is over. Read-only requests pass untouched and a failure there is logged without stopping the request.

## 3. Authentication and authorization

```mermaid
sequenceDiagram
    participant U as Browser
    participant S as Backend
    participant D as PostgreSQL
    U->>S: POST /auth/login {email, password}
    S->>D: load user, check BCrypt hash, rate limits
    S-->>U: 200 {token (JWT), user}   or 401 / 429
    U->>S: GET /rewards/me  Authorization: Bearer JWT
    S->>S: verify signature, expiry, ver == token_version, not banned
    S->>D: is SHA-256(token) in revoked_tokens?
    S-->>U: 200 JSON  (or 403 if any check fails)
    U->>S: POST /auth/logout
    S->>D: insert fingerprint into revoked_tokens
```

- **JWT:** HMAC-signed, subject = member id, claim `ver`; lifetime `jwt.expiration` = 86 400 000 ms (24 hours); key from `JWT_SECRET` (Base64, at least 32 bytes). There is no refresh token: after expiry the member signs in again.
- **Revocation:** sign-out stores the token's SHA-256 hash until its expiry; a password reset raises `users.token_version`, which invalidates every older token; a ban makes the filter refuse the member.
- **Passwords:** BCrypt (`BCryptPasswordEncoder`). Registration requires at least 8 characters and the rules in `PasswordRules`.
- **Roles:** `USER` and `ADMIN` (`users.role`). The first administrator is created by changing the role in the database (README step 5); there is no sign-up path to ADMIN.
- **Owner checks:** endpoints with a member id in the path (`/users/{id}`) compare the e-mail of the token with the account and answer 403 for another member or a missing account (so ids cannot be probed).
- **Rate limits** (`AuthAttemptLimits`, in-memory, per backend instance): 30 sign-in attempts per address per 5 minutes; **10 failed sign-ins per e-mail per 15 minutes** (then 429 with `Retry-After`); 10 registrations per address per hour; password-reset requests 10 per address and 3 per e-mail per hour; reset submissions 20 per address per 15 minutes; 30 AI requests per member per minute; e-mail change: 5 password tries per 15 minutes. Limits are lost on restart and are not shared between instances (the application runs as one instance).

## 4. AI integration
- Two features call `ai/app.py`: **Find Similar People** (`GET /users/me/lifestyle-matches` -> `POST /match`) and the **routine assistant's** similar-routine search (`POST /similar`). All other assistant functions (scheduling, reviews, duration analysis) are fixed rules in Java (`assistant` package) and work without the AI service.
- Transport: plain HTTP over Railway's private network; header `X-AI-Token` must equal `CML_AI_TOKEN` (compared in constant time); `GET /health` is open so Railway can probe it. The AI service refuses to start remotely without a token of at least 32 characters. Locally only loopback clients are accepted unless `CML_AI_ALLOW_REMOTE=1`.
- Data sent: interests, goals, bio, profession and routine texts of members who may be matched. The service rejects unknown fields (for example an e-mail address) with 422 and never persists anything.
- Timeouts (`AI_MATCHING_TIMEOUT_SECONDS`=20, `AI_ASSISTANT_TIMEOUT_SECONDS`=10 by default); on failure the backend degrades to "unavailable" and the rest of the site keeps working.
- The model files are not in Git (`ai/model-manifest.json` pins them; `download_model.py` checks SHA-256). Model licence: Apache-2.0.

## 5. Rewards data flow (purchase example)
```mermaid
sequenceDiagram
    participant U as Browser
    participant C as RewardController
    participant S as RewardShopService
    participant D as PostgreSQL
    U->>C: POST /rewards/shop/{code}/purchase  Idempotency-Key: K
    C->>S: purchase(member, code, K)
    S->>D: lock reward_accounts row for the member
    S->>D: look up ledger row (user, "PURCHASE:"+K)
    alt same key seen before
        S-->>U: 200 the first result (replayed)
    else new key
        S->>S: checks: item exists, level, not owned, limit, Points
        S->>D: insert PURCHASE ledger row (-price), update balance, add item
        S-->>U: 200 {balance, item}
    end
```
Refusals: 400 (missing or malformed key), 404 (unknown item), 409 (not enough Points, level too low, already owned, limit reached, key reused for another item, Rewards off). Verified on production on 2026-12-05 with one authorized purchase ([test-cases.md](../qa/test-cases.md), TC-311 to TC-316).

## 6. Background work
- `CategoryVoteService` runs a scheduled job (`app.category-voting.count-every-ms`, default 10 minutes) that closes ended category-voting periods.
- Reminders are **not** pushed: the browser polls while a signed-in page is open (no e-mail, SMS or push).
- Startup tasks: Hibernate DDL, the three constraint classes, the category and routine seeders (see the database guide).

## 7. Testing architecture
- 77 Java test classes (unit, Spring integration against a **local `*_test` PostgreSQL only**, static regression tests) and 38 Node.js browser scripts in `src/test/e2e` driven through headless Chrome, plus 4 Python test modules and a `conftest.py` in `ai/tests`. Full suite: `./mvnw verify` with `TEST_DB_URL` (README, *Running tests*); it runs automatically only for a release tag.

## 8. Known architectural limitations
- Single backend instance assumed (in-memory rate limits and caches).
- Content-Security-Policy is **report-only** (pages still use inline scripts and styles).
- JWT in `localStorage` is readable by any script on the page; mitigated by escaping helpers (`safe-dom.js`) and the CSP report, not eliminated.
- No video posts; no e-mail reminders; Chrome is the only browser tested.
- No automated schema migration tool (see [MIGRATION_STRATEGY.md](../database/MIGRATION_STRATEGY.md)).
