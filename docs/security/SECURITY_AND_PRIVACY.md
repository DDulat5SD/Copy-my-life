# Security and privacy (technical)

Written 2026-12-06 from the source of `main` (commit `f10516b`) and from checks against a **local test instance** (response headers, status codes of unauthenticated requests). No production system was attacked or probed beyond what earlier QA runs recorded in [test-cases.md](../qa/test-cases.md).

> **Update 2026-12-06 (security and privacy audit, branch `audit/security-privacy-2026-12-06`).** This page is kept as written the same day from `f10516b`; the later audit **confirmed** the controls below on a local instance (120 probes, see [the audit](../audit/SECURITY_PRIVACY_2026-12-06.md)), **fixed** two small weaknesses (sign-in timing, a reset link blocking account deletion) and **added**: [THREAT_MODEL.md](THREAT_MODEL.md), [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md) (what deletion really does, tested design), [DATA_RETENTION.md](DATA_RETENTION.md), [../../SECURITY.md](../../SECURITY.md) and [../operations/INCIDENT_RESPONSE.md](../operations/INCIDENT_RESPONSE.md). Where this page says "not reviewed" or "no `SECURITY.md`", read those documents. Production still runs a build without the two fixes until the owner deploys them.

## What this document is not
- **Not a penetration test.** No external penetration test, no automated vulnerability scan (SAST/DAST/dependency scanner) and no threat-model workshop is recorded anywhere in the repository. There is no Dependabot or CodeQL configuration in `.github/`.
- **Not legal advice and not a compliance statement.** The project makes no claim of GDPR, Kazakhstan personal-data law or any other compliance. There is no published privacy policy or terms of service in the repository (finding S1).
- Findings are what the code does; each row says how it was checked.

## 1. Controls that exist (with evidence)

| Area | What the code does | Where | Checked by |
|---|---|---|---|
| Passwords | BCrypt hash in `users.password`; minimum 8 characters plus `PasswordRules` | `SecurityConfig`, `PasswordRules` | source |
| Sign-in | generic 401 message for wrong e-mail or password; 10 failed attempts per e-mail in 15 minutes lock that e-mail for the rest of the window (429, `Retry-After`); 30 attempts per address per 5 minutes | `AuthController`, `AuthAttemptLimits` | source; production QA of the sign-in message (TC-10) |
| Sessions | stateless JWT, 24 h, `ver` claim; sign-out stores a SHA-256 fingerprint; password reset invalidates older tokens; banned members refused on every request | `JwtService`, `JwtAuthenticationFilter`, `TokenRevocationService` | source, tests |
| Password reset | random UUID token, **only its SHA-256 hash is stored**, valid 1 hour, one active per member, same public answer for every address, per-address and per-e-mail limits | `PasswordResetService` | source |
| E-mail change | needs the current password (5 tries per 15 minutes), confirmed from the new address within 30 minutes, token hash stored, notice sent to the old address | `EmailChangeService` | source |
| Authorization | URL rules in `SecurityConfig` (`/admin-api/**` ADMIN only; everything not listed public needs a token); owner checks in services; a missing account and another member's account both answer 403 | `SecurityConfig`, `UserController` | source, local requests (403 for `/rewards/me`, `/users`, `/admin-api/users` without a token; 401 for `/admin-api/rewards/config`) |
| Admin actions | Rewards grants require ADMIN, a feature flag, a reason (5+ characters), an idempotency key, a body limit of 4 096 bytes and a per-request limit; every action is stored in `admin_reward_actions` (append-only once `rewards_admin.sql` was run) | `AdminRewardService`, `AdminRewardRequestLimit` | source |
| Uploads | 5 MB limit; type decided by **file signature** and decoded with ImageIO, must match the declared type; random UUID file names; `/uploads/posts/**` denied; post images only through the privacy-checked endpoint; stored files re-checked by `UploadServingFilter` | `FileUploadService`, `UploadServingFilter` | source, local 403 for `/uploads/posts/x.png` |
| Input and XSS | server-side bean validation on requests; the pages build DOM with escaping helpers (`safe-dom.js`, `safeImageUrl`); image URLs filtered by `ImageUrlPolicy` | `dto`, `safe-dom.js` | source and the regression tests in `src/test` |
| SQL injection | data access through Spring Data JPA and parameterised JDBC; a crude search found no string-concatenated SQL | repositories | source search only; **not** a formal review |
| Response headers | `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy` (camera, microphone, geolocation, payment, usb off), HSTS for one year when the request arrived over HTTPS, `Cache-Control: no-store` on API answers | `SecurityConfig` | local `curl -I` on 2026-12-06 |
| CSP | **report-only** (`default-src 'self'`, scripts and styles still allow `'unsafe-inline'`) | `SecurityConfig` | local `curl -I` |
| AI service | private network only, shared secret `X-AI-Token` compared in constant time, refuses to start remotely without a 32+ character token, unknown request fields rejected, body limited to 1 MB | `ai/app.py` | source and `ai/tests` |
| Rate-limit client address | only the right-hand end of `X-Forwarded-For`, behind private proxy hops, is trusted | `ClientAddress` | source |

## 2. Public and private data

| Data | Who can see it |
|---|---|
| Public profile (`GET /users/{id}/profile`, `/users/search`) | anyone, **including visitors**: name, username, profession, bio, interests, goals, avatar, follower and following counts, equipped cosmetics. Never the e-mail. An administrator can hide a profile (`profile_hidden_at`). |
| Routines | public ones to everyone; private only to the owner (others get "not found"); built-in routines to everyone; administrators can hide any routine |
| Posts, to-do lists | `is_public` per item; private post images are not reachable by URL |
| Comments, ratings, likes | visible on public content; comments carry the author's name |
| E-mail address, password hash, token version, role | owner only; never in public profile or search responses (administrator screens may show some of them: not reviewed in this audit) |
| Rewards (Points, XP, ledger, inventory) | the member; cosmetics (frames, themes) are shown publicly; administrators see Rewards through `/admin-api/rewards` |
| AI | lifestyle matching uses profile text and routine text of members and returns **ids, scores and reasons** only; it never sends e-mail addresses (the AI service rejects unknown fields) |

## 3. Personal data, retention and deletion

- **Stored:** name, e-mail, BCrypt hash, profile fields, avatar and post images (files), routines, completion and streak history, comments, reports (including reporter and reviewer ids), Rewards ledger, rate-limit counters (memory only, lost on restart), revoked-token fingerprints until their expiry. No payment data exists (Points are virtual; there is no real-money flow).
- **Third parties:** Mailjet receives the recipient address and the e-mail text for password-reset and e-mail-change messages. Railway hosts everything. The AI service is first-party and stateless.
- **Deletion (see [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md) for the verified detail; uploaded files are never removed and replaced photos stay public):** a member can delete their account **only when no blocking rows exist** (the database refuses otherwise and the member is told "Nothing was deleted"). In practice any member with routines cannot self-delete. There is **no documented retention period, no erasure procedure and no data-export function** (finding S2). Test accounts created during QA stay on production (listed in [production-qa-runbook.md](../qa/production-qa-runbook.md)).
- **Reports** keep a link to content even if it is deleted (`SET NULL`), and the admin audit table has no foreign keys by design.

## 4. Logging and sensitive data
- Default log level; SQL echo is **off** (`spring.jpa.show-sql=false`).
- Searched for log statements that include e-mails, passwords or tokens: the mail-failure messages log the **user id and the exception message**, not the address or the token. Rate-limit warnings name no member. This was a search of `log.*` calls, not a full audit; an exception message from a provider could still contain a recipient address.
- Never place real credentials or member data in documentation, issues or commits. QA credential files live outside the repository.

## 5. Secrets and environments
Secrets exist only as Railway variables and the owner's local files; `.env` is git-ignored; staging has its own secrets and disabled mail; the production database has no public TCP proxy ([DEPLOY.md](../DEPLOY.md)). No scan for committed secrets other than manual review and the checks described in [VALIDATION_2026-12-06.md](../audit/VALIDATION_2026-12-06.md) is recorded.

## 6. Open findings

| ID | Finding | Severity | Recommendation |
|---|---|---|---|
| S1 | No privacy policy, terms or cookie/local-storage notice in the repository | Medium | Write them before a public launch; have a qualified person review for the applicable law |
| S2 | No erasure, retention or export procedure; members with content cannot delete their account | Medium | Define the policy first ([DATABASE_GUIDE.md](../database/DATABASE_GUIDE.md) D3) |
| S3 | CSP is report-only and allows inline scripts | Medium | Remove inline scripts, then enforce with nonces |
| S4 | JWT is kept in `localStorage` (readable by injected script); no refresh/rotation | Medium | Keep XSS defences strict; consider httpOnly cookies with CSRF protection in a later design |
| S5 | Rate limits are per instance and in memory | Low | Fine for one instance; move to a shared store before scaling out |
| S6 | No dependency or secret scanning in CI (a pull-request workflow with a small credential-pattern check and focused security tests exists since 2026-12-06, see [../operations/CI.md](../operations/CI.md); it is not a scanner) | Medium | Enable Dependabot alerts and secret scanning on the repository (settings, no code change) |
| S7 | No penetration test, no recorded security review by anyone outside the team | Medium | State this honestly in the defense; schedule a review if the product is promoted |
| S8 | Administrator accounts are created by editing the database; no 2FA; no admin sign-in lockout beyond the shared rate limits | Low | Document who holds ADMIN; consider 2FA later |
| S9 | Unauthenticated access answers 403, not 401 (except the admin Rewards API) | Info | Clients must treat 403 as "sign in again" |
| SP-01 | Account deletion works for almost no active member; files never removed (verified 2026-12-06) | Medium | [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md): tested tombstone design and plan |
| SP-02 | Replaced or cleared photos stay publicly reachable at their old address | Medium (privacy) | file cleanup in the same plan; needs approval |
| SP-05 | Administrator moderation (ban, hide, delete) and reads of e-mails are not recorded | Medium / Low | an append-only admin log; schema change, needs approval |
| SP-06 | Sign-in timing revealed registered addresses (**fixed**); sign-up still answers 409 for an existing address; e-mail not verified at sign-up | Low | see the audit |
| SP-07 | An unused reset link blocked account deletion; expired links were never purged (**fixed**) | Low | done, tested |
| SP-08 | Deleting the account does not ask for the password | Low | proposed (D6) |
| SP-12 | Google Fonts and hot-linked images disclose visitors' IP addresses to third parties | Low (privacy) | disclose or self-host |

## 7. Reporting a vulnerability
See [../../SECURITY.md](../../SECURITY.md) (added 2026-12-06; its contact line must be filled in by the owner). Report privately, do not open a public issue with exploit details, and never include real member data. Handling inside the team: [../operations/INCIDENT_RESPONSE.md](../operations/INCIDENT_RESPONSE.md).
