# Threat model (security and privacy audit, 2026-12-06)

A short, honest threat model of the running system, built from the source, the local probes in [../audit/SECURITY_PRIVACY_2026-12-06.md](../audit/SECURITY_PRIVACY_2026-12-06.md) and the earlier [SECURITY_AND_PRIVACY.md](SECURITY_AND_PRIVACY.md). It is **the team's own analysis**. It is not a penetration test, a third-party audit or a compliance statement, and no workshop with outside security reviewers took place. "Verified" below means: reproduced on a local instance with synthetic accounts on 2026-12-06, or read in the code; production was never attacked or probed.

## 1. What we protect (assets)
| Asset | Why it matters | Where it lives |
|---|---|---|
| Member identity: e-mail, name, username, profile text, photo | personal data; the e-mail is the sign-in key | `users`, `/uploads/avatars` |
| Credentials: BCrypt hashes, reset and e-mail-change token hashes, JWT signing secret | account takeover | `users`, `password_reset_token`, `email_change_requests`, Railway variable `JWT_SECRET` |
| Private content: private routines, private posts and their photos, private to-do lists | privacy | database, `/uploads/posts` |
| Public content and its integrity | trust in the product | database |
| Rewards: Points, XP, ledger, inventory, admin audit trail | fairness; the audit trail must not be editable | `reward_*`, `admin_reward_actions` |
| Administrator capability | can read all member e-mails, hide or delete content, ban members, grant Points | `ROLE_ADMIN` accounts, `/admin-api/**` |
| Availability of the site | the product itself | Railway services |
| Backups | contain everything above | owner's computer, possibly Railway (unverified, see [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md)) |

## 2. Who might attack (actors)
| Actor | Capability assumed |
|---|---|
| Anonymous visitor | reaches public pages and the public API, can script requests |
| Registered member acting against another member | holds a valid token, knows ids, can script requests (the IDOR case) |
| Member whose browser runs hostile content (stored or reflected XSS) | script in the page can read `localStorage` |
| Someone holding a stolen or leaked token | acts as the member until the token expires (24 h) or is revoked |
| Malicious or compromised administrator | full admin API, reads all e-mails |
| Network observer | sees traffic if HTTPS is not used; Railway terminates TLS |
| Someone with a copy of the database or a backup | reads everything stored; cannot reuse reset links or JWTs (hashes only) but can attack the BCrypt hashes offline |
| Developer mistake | a new endpoint without an owner check, a secret committed, a field rendered unescaped |

Out of scope: attacks on Railway or GitHub themselves, physical access, denial of service at network level, social engineering of the owner.

## 3. Trust boundaries
1. Browser to backend: all input is hostile; only a Bearer JWT identifies a member (no cookies, so no CSRF surface; CSRF protection is disabled on purpose).
2. Backend to PostgreSQL: private network on Railway, no public TCP proxy ([DEPLOY.md](../DEPLOY.md)).
3. Backend to AI service: private network, shared secret `X-AI-Token`.
4. Backend to Mailjet over HTTPS: the provider sees recipient addresses and reset links.
5. Browser to third parties: Google Fonts and a few hot-linked images on the login and home pages (the browser's IP address reaches those hosts).
6. Uploads volume: files outside the database, served from `/uploads/**`.

## 4. Threats, controls and status
Status: **Verified** (reproduced or read), **Gap** (a known weakness, see the finding id in the audit report), **Owner** (needs a decision or a Railway setting we cannot see).

| # | Threat | Control that exists | Status |
|---|---|---|---|
| T1 | Guessing or brute-forcing passwords | BCrypt; 10 failed sign-ins per address per 15 minutes lock that address (429); 30 attempts per client address per 5 minutes; generic 401 text | **Verified** (12 attempts end in 429, the right password is refused during the lock) |
| T2 | Telling which e-mails have accounts | forgot-password answers identically; sign-in 401 identical | **Verified**. **Gap:** sign-up answers 409 for an existing address (SP-06); sign-in timing used to differ (16 ms against 65 ms), **fixed** on this branch (SP-06) |
| T3 | Forging or tampering with a token | HS-signed JWT; `alg=none`, a stripped signature, a changed subject, an expired claim, a swapped algorithm and look-alike spellings are refused | **Verified** (the probe's JWT checks plus the existing 16-test `JwtTokenIntegrityRegressionTest`) |
| T4 | A token that must stop working | sign-out stores a SHA-256 fingerprint; ban, password reset, e-mail change and account deletion end old tokens (`ver` claim, ban check on every request) | **Verified**. No refresh tokens: sessions last 24 h |
| T5 | One member reading or changing another member's private data (IDOR) | owner checks in services; "not found" for private objects | **Verified** on the cross-member probes of the audit (see the audit report for the count) (routines, habits, posts, post images, comments, likes, saves, reports, to-do lists, tasks, account record, follows) |
| T6 | A member using administrator functions | URL rule `/admin-api/**` needs `ROLE_ADMIN`, read from the database on every request; an admin cannot ban themselves or another admin | **Verified** (13 of 13 parameterless admin GET endpoints answer 403 to a member and 401/403 to a visitor) |
| T7 | Stored or reflected XSS | server-side validation; front end builds DOM through escaping helpers; image URLs filtered; `nosniff`; uploads served with a fixed type and `Content-Security-Policy: default-src 'none'; sandbox` | **Verified** (existing browser test plus 25 extra page loads with hostile data in every field we could reach: no script ran). **Gap:** CSP is report-only and still allows inline scripts (S3) |
| T8 | Stolen token through XSS | none beyond T7 | **Gap:** the JWT is in `localStorage` (S4) |
| T9 | Hostile file upload (script in an image, SVG, polyglot, traversal, oversize) | signature check and decoding, random names, type fixed on serving, 5 MB limit | **Verified** (SVG, HTML, script-after-GIF-header, truncated, oversize and traversal names refused or neutralised) |
| T10 | Reading private post images by URL | `/uploads/posts/**` denied; image only through the permission-checked endpoint | **Verified** |
| T11 | Password-reset abuse | random UUID token, hash stored, 1 hour, single use, session ended after reset, per-address and per-e-mail limits | **Verified**. Expired unused links were never removed (**fixed**, SP-07). Legacy plaintext links from before hashing are still accepted for up to one hour after issue (Info) |
| T12 | Taking over an account through the e-mail change | needs the current password (5 tries per 15 minutes) and a link sent to the new address; old address notified | **Verified** (no password, wrong password, direct `PUT` with a new address all refused) |
| T13 | Mass registration or spam | 10 sign-ups per address per hour | **Verified** for public addresses. Loopback and private addresses are exempt (local use). The limits are per instance and in memory (S5) |
| T14 | Abuse of Rewards | idempotency keys, row locks, ledger constraints, admin audit trail that the database refuses to change | **Verified** at database level ([DATABASE_GUIDE.md](../database/DATABASE_GUIDE.md) section 4.1) and by the existing suite |
| T15 | A malicious administrator | audit trail for Rewards grants only | **Gap:** bans, hides and deletes made directly on the admin pages leave no record (SP-05); no two-person rule, no 2FA (S8) |
| T16 | Personal data kept after a member leaves | nothing | **Gap:** account deletion works only for members with no content; files stay on disk (SP-01, SP-02) |
| T17 | Data loss | manual dumps | **Owner:** backup schedule and restore time unknown ([BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md)) |
| T18 | Leaked secrets in Git or logs | `.env` ignored; log searches found no tokens or passwords logged | **Verified** by scans of this branch's diff and a search of `log.*` calls; no continuous secret scanning (S6) |
| T19 | Vulnerable dependencies | none beyond Spring Boot updates | **Gap:** no dependency or secret scanning in CI (S6) |
| T20 | Third parties learning visitors' IP addresses | none | **Gap (privacy):** Google Fonts and hot-linked images (SP-12) |
| T21 | Misconfigured production (weak `JWT_SECRET`, debug on, flags) | `.env.example`, [CONFIGURATION.md](../architecture/CONFIGURATION.md) | **Owner:** production variables cannot be read from the repository |

## 5. What would change the picture
- Moving the token to an `httpOnly` cookie requires CSRF protection and a change of every page; not done, not proposed for the freeze.
- Enforcing the CSP requires removing inline scripts first (22 of the 31 HTML pages contain them); compatibility with the whole front end has **not** been proven, so nothing was enforced.
- A real penetration test, dependency scanning and a documented review by someone outside the team are the largest missing assurance steps.

## 6. Review rule
Re-read this file when an endpoint, a role, an upload type or a third-party service is added, and after any incident ([../operations/INCIDENT_RESPONSE.md](../operations/INCIDENT_RESPONSE.md)).
