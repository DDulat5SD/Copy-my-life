# Security and privacy audit, 2026-12-06

Follows [REPO_AUDIT_2026-12-06.md](REPO_AUDIT_2026-12-06.md) and [DATABASE_SAFETY_2026-12-06.md](DATABASE_SAFETY_2026-12-06.md). Branch `audit/security-privacy-2026-12-06`, based on `main` at `1b8e84f` (merge of PR #26).

## 0. Scope and limits (read first)
- **Production and staging were not touched.** No request, scan or SQL went to https://copymylife-production.up.railway.app or to staging, no Railway setting or variable was read or changed, nothing was deployed, the production source repository was not modified, and no real member's data was accessed.
- Every probe ran against a **local copy of the application** (the jar built from this branch) on an isolated local PostgreSQL 18 database, with synthetic accounts created for the purpose. The probe scripts refuse any address except `127.0.0.1` and `localhost` and any database whose name does not end in `_test`.
- This is the team's own review, helped by an AI assistant. It is **not a penetration test, not a third-party audit and not a compliance assessment**. Statements about production configuration (the real `JWT_SECRET`, Railway settings, backups, who holds ADMIN) cannot be verified from the repository and are marked "Owner".
- Severity scale: Critical (remote compromise or mass data exposure), High (account takeover or cross-member data access), Medium (meaningful weakness or privacy gap), Low (hardening), Informational.

## 1. Result in one paragraph
No Critical or High vulnerability was found in the code that can be reproduced locally. Authentication, token handling, authorization and uploads held up against the probes (see section 3). The material problems are about **privacy and data lifecycle**, not exploitation: account deletion does not work for most real members and never removes files (SP-01), replaced or cleared photos stay publicly reachable (SP-02), no privacy policy or retention rules exist (SP-04), and administrators' direct moderation leaves no audit record (SP-05). Two small, safe weaknesses were **fixed on this branch with tests**: a timing difference that revealed which e-mail addresses have accounts (SP-06) and an unused reset link that blocked account deletion while expired links accumulated (SP-07). The CSP is still report-only and the token still lives in `localStorage` (SP-03); neither was changed because compatibility with the whole front end was not proven.

## 2. Findings
| ID | Severity | Status | Finding | Evidence | Disposition |
|---|---|---|---|---|---|
| SP-01 | **Medium** | Confirmed | **Account deletion** removes the user row only when nothing refers to it. Rows in 18 tables (routines, comments, ratings, habits, completions, calendar, friendships, reports, saved items, site ratings, reset links) make the database refuse; the member gets 409. Files are never removed. No erasure or export procedure. | probe `account deletion`; 37 foreign keys to `users`, 18 `NO ACTION`; [ACCOUNT_DELETION.md](../security/ACCOUNT_DELETION.md) | Tested **design** (tombstone SQL + harness, 24/24 checks), implementation plan and owner decisions; **not implemented** |
| SP-02 | **Medium** (privacy) | Confirmed | A **replaced or cleared avatar file stays on the server and is served anonymously** at its old address; a deleted account's avatar and post images stay too; routine images are never deleted. `/uploads/**` is public by design. | probe: second upload, old URL still 200; file left after account deletion | Not fixed (irreversible file deletion needs approval); plan in ACCOUNT_DELETION.md section 6 |
| SP-03 | Medium | Known (S3, S4) | CSP is **report-only** and allows `'unsafe-inline'` (22 of 31 pages contain inline scripts); the JWT is kept in `localStorage`, so any XSS would steal it. | `SecurityConfig`, page scan | No XSS found (section 3.4), so exploitation needs a new bug. **Not changed:** enforcing the CSP or moving the token needs a proven whole-front-end plan and separate approval |
| SP-04 | Medium | Confirmed | No privacy policy, terms or retention rules; retention of data, logs and dumps is undefined; third parties (Mailjet, Railway, Google Fonts, two image hosts) are not disclosed to members. | repository | [DATA_RETENTION.md](../security/DATA_RETENTION.md) (inventory and proposals). Owner must decide and publish |
| SP-05 | Medium / Low | Confirmed | **Administrator actions are mostly unrecorded.** Only Rewards grants have an append-only audit table. Direct bans, unbans, hides and deletes from the admin pages are not logged or stored (reports record the reviewer and action only for moderation through reports). Administrators read every member's e-mail with no record. There is no 2FA (S8). | grep of admin controllers and services; probe: ban works and leaves no row | Not changed (needs a design and a schema change); proposed in section 5 |
| SP-06 | Low | **Fixed** / Known | **Which addresses have accounts could be learned.** (a) sign-in with an unknown address skipped BCrypt: 16 ms against 64 ms for a known address; **fixed**. (b) sign-up answers **409** for an existing address; not changed because the page tells the member the address is taken. (c) e-mail addresses are **not verified at sign-up** (only e-mail changes are). | probe timing; `UserService.login`; `LoginTimingUnitTest` (RED before, GREEN after) | (a) fixed; (b) and (c) are product decisions, per-address sign-up limit applies (10 per hour) |
| SP-07 | Low | **Fixed** | An **unused password-reset link blocked account deletion** with a misleading "you still have routines" message, and expired unused links were never deleted. | probe; `AccountDeletionSecurityRegressionTest` (2 of 5 RED before) | Fixed: the account's links are removed with it; expired rows are purged when anyone requests a reset |
| SP-08 | Low | Confirmed | Account deletion (and nothing else destructive) needs only a valid token; the **current password is not asked**, unlike the e-mail change. | `UserController.deleteUser` | Proposed in ACCOUNT_DELETION.md (D6); behaviour change, needs approval |
| SP-09 | Low | Confirmed | Per-address limits are **exempt for private and loopback addresses** and are per instance, in memory. If the production proxy ever presented an internal client address, address limits would silently not apply (per-e-mail limits still do). | `AuthAttemptLimits.perAddress`, `ClientAddress`; probe | Owner: confirm from Railway logs that the real client address is seen; unchanged |
| SP-10 | Low | Confirmed | **Sessions** last 24 h with no refresh and no list of active sessions; a password reset or e-mail change ends all of them, but there is no "sign out everywhere" and **no e-mail is sent after a password reset**. | `JwtService`, `PasswordResetService` | Proposed; not changed |
| SP-11 | Low | Confirmed | **Password policy:** at least 8 characters with a letter, a digit and one of `!#$%^&*_`; no common-password or breach check; the 72-byte BCrypt limit is enforced with the message "password cannot be more than 72 bytes" instead of the friendly rule text. | `PasswordRules`; probe | Not changed |
| SP-12 | Low (privacy) | Confirmed | The browser fetches **Google Fonts and hot-linked images** (`i.pinimg.com`, `i.ibb.co`) from third parties, so those hosts see visitors' IP addresses. | page scan (78 references) | Disclose, or self-host; owner decision |
| SP-13 | Info | Confirmed | A **legacy plaintext reset-token path** still redeems rows stored before hashing (valid for at most one hour from issue; the rows no longer exist). | `PasswordResetService.find` | Can be removed in a later cleanup |
| SP-14 | Info | Owner | The strength of the real `JWT_SECRET`, the Railway variables, TLS settings and who holds ADMIN cannot be checked from the repository. The signing algorithm follows the secret's length (a 64-byte secret gives HS512). | n/a | Owner checklist, section 6 |

What was **checked and found sound** is listed in section 3; those are not findings.

## 3. Verification performed (local instance, synthetic accounts)
Run with `scripts/security_probe.py` against local jars: first the build from just **before** the fixes (`905875c`), then the **fixed** build (`80cb46e`). Both: **120 PASS, 0 FAIL, 13 INFO** (the INFO lines are facts recorded as findings: sign-up 409, sign-in timing, deletion behaviour, legacy reset path, CSP report-only). Before/after the fix: sign-in timing for an unknown against a known address **16 ms / 64 ms before, 78 ms / 78 ms after**; deleting an account with an unused reset link answered **409 before, 204 after**.

### 3.1 Authentication and sessions
Weak, over-long (73 bytes and above) and malformed passwords are refused with 400; a `role` field in the sign-up body is ignored (stored role `USER`); sign-in with unknown or wrong credentials gives the **same 401 and body**; SQL-injection style input is refused; ten wrong passwords for one address end in 429 and the lock also stops the right password for that address; 12 sign-ups from one public address end in 429 and a spoofed left-hand `X-Forwarded-For` entry does not escape the limit; forgot-password answers identically for known and unknown addresses and is limited per address.

### 3.2 JWT
Valid token accepted; payload changed to another member's id, `alg=none`, stripped signature, swapped header algorithm, forged administrator subject, expired claims, garbage and a missing `Bearer` prefix are all refused; the lifetime is 24 hours; a signed-out token is refused afterwards (also when the sign-out used a padded look-alike); a banned member's existing token is refused, they cannot sign in and their profile is not public.

### 3.3 Authorization and object ownership
A normal member gets 403 on every parameterless admin GET endpoint (13 of 13) and a visitor is refused on all; `GET /users` (all e-mails) is admin only; ordinary members cannot ban or delete through the admin API; an administrator cannot ban themselves (409) or another administrator (403). With a second member B against member A's private routine, habit, post, post image, comments, likes, saves, report, to-do list and tasks, B's every read, write and delete is refused (404, 403 or 415) and B's feed, search, public lists and A's public lists show none of it; B cannot read, rename or delete A's account record; A's public profile and the people search never show an e-mail; no member's e-mail appeared in any response to B. Direct and encoded path traversal under `/uploads` is refused and `/uploads/posts/**` is closed.

### 3.4 Front end
- **Stored and reflected XSS:** besides the existing browser test, hostile text (`"><img src=x onerror=...>` and attribute breakers) was stored in the name, username, profession, bio, interests, goals, routine title and description, habit title and description, a post and its comment, a to-do list and task, a category and a report, then **25 more page loads in headless Chrome** (posts, community, to-do lists, user and own profile, routine page, Explore, main, assistant, lifestyle matches, top routines, routine run, seven admin pages, plus hostile query-string and hash values on the reset-password, sign-in and profile pages) executed **no script**; the hostile text was shown as plain text where it was expected.
- **Redirects and external links:** `login.html` follows `?next=` only for a plain page name of the site; no `target="_blank"` or `window.open` exists; no `eval` or `new Function`; console logging prints no token or password.
- **CORS:** none configured; a foreign `Origin` receives no `Access-Control-Allow-Origin` and a foreign preflight is refused. CSRF protection is off on purpose (Bearer tokens, no cookies).
- **Headers:** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, referrer policy, permissions policy, `Cache-Control: no-store` on API answers, uploads with a fixed type, `nosniff` and `default-src 'none'; sandbox`. No stack trace on an error page.
- **Uploads:** a real PNG is accepted; SVG (labelled PNG or SVG), HTML labelled PNG, a GIF header followed by script, a truncated image, an image over 5 MB and a traversal file name are refused or not used for storage; stored files are served as images with `nosniff`.

### 3.5 Password reset and e-mail change
Invented token, the stored hash used as a token, weak new password, reused token and expired token are all refused; a valid reset ends the old session and the old password; links hold hashes only. The e-mail change is refused without or with a wrong password, also through `PUT /users/{id}`; a garbage or empty confirmation is refused; an address another member uses is not applied.

### 3.6 Account deletion and personal data
See SP-01, SP-02, SP-07 and [ACCOUNT_DELETION.md](../security/ACCOUNT_DELETION.md). The tombstone design passes 24 of 24 checks on a synthetic member built through the real API.

### 3.7 Tests
| Check | Result |
|---|---|
| New Java tests `LoginTimingUnitTest` (4) and `AccountDeletionSecurityRegressionTest` (5) | RED on the previous code (3 failures: unknown-address timing, reset link blocking deletion, expired links kept), GREEN on this branch (9 of 9) |
| Full backend suite (`./mvnw verify`, isolated `*_test` database, export of commit `80cb46e`, which contains both code fixes) | **BUILD SUCCESS in 57 min 32 s: 1,220 tests, 0 failures, 0 errors, 2 skipped** (`LifestyleMatchingAiIntegrationTest`, needs the live AI service, allowed by the report check). `check_test_reports.py`: every test class ran. 1,220 = the 1,211 of the previous audit + the 9 new tests. An earlier version of this report said INCOMPLETE because the run was unattended for a while; it did finish |
| `scripts/security_probe.py` against the **fixed** jar (export of `80cb46e`, local port, isolated database) | **120 PASS, 0 FAIL, 13 INFO**. The same probe on the jar from before the fixes (`905875c`) also gave 120 / 0 / 13 |
| `scripts/check_account_anonymization_design.py` (fixed jar; the design is SQL, independent of the Java fixes) | 24 PASS, 0 FAIL |
| Existing security classes (JWT integrity, upload security, private routine access, privacy settings, frontend escaping, stored-XSS browser test, safe-DOM contract, account identity, image-URL validation) | included in the full suite |
| Documentation links (`python scripts/check_links.py`) | 379 relative links, 0 broken |
| Secret scan of every added line against `origin/main` (assignments of long secrets, connection strings with passwords, private keys, JWTs, AWS, GitHub and Slack tokens) | 0 hits. The only credential-like strings are the synthetic test passwords `Probe-Pass-123!` and `Audit#12345` used for throwaway local accounts, as in the existing tests |

### 3.8 Which changes are tested
| Change | Tested | Result |
|---|---|---|
| Constant-cost sign-in (`UserService.login`) | `LoginTimingUnitTest` 4 of 4 (RED before, GREEN after); live timing 16/64 ms before, 78/78 ms after; full suite | **tested, passing** |
| Reset links removed with the account; expired links purged | `AccountDeletionSecurityRegressionTest` 5 of 5 (2 RED before); live probe 409 before, 204 after; full suite | **tested, passing** |
| Existing authentication and privacy classes after the change | `AccountIdentityRegressionTest` 20 of 20, `AuthProfilePrivacyRegressionTest` 35 of 35 (focused run, 64 of 64 with the two new classes); the whole suite 1,220 of 1,220 (2 allowed skips) | **passing** |
| Probe, design SQL, harness, documents | executed as described | not part of the application |
A second focused run of eight further classes was started while the full suite held 95 of the cluster's 100 database connections, and five of them could not connect ("Unable to determine Dialect without JDBC metadata"). That is an environment limit, not a code failure; those classes (`JwtTokenIntegrityRegressionTest`, `PrivacySettingsRegressionTest`, `WebsiteRemediationRegressionTest`, `ProfileSectionsRegressionTest`, `SearchAndFilterRegressionTest`) passed in the full suite.

**Not run:** anything against production or staging; the admin UI by hand; mail flows end to end (no mailbox); the AI service tests; load or denial-of-service tests; dependency scanning (no scanner is installed here).

## 4. Changes in this branch
| Commit | What | Risk to deploy |
|---|---|---|
| `4bd8c5e` | `UserService.login` (constant-cost sign-in), `UserService.deleteById` (remove reset links), `PasswordResetService` + repository (purge expired links), 2 test classes | low: no schema or API change; sign-in for unknown addresses now costs about 60 ms more |
| `80cb46e`, later test commits | `scripts/security_probe.py`, `scripts/check_account_anonymization_design.py`, tested design SQL | none (local tools, design file not run by the app) |
| docs commit | `SECURITY.md`, `docs/security/{THREAT_MODEL,ACCOUNT_DELETION,DATA_RETENTION}.md`, `docs/operations/INCIDENT_RESPONSE.md`, this report, updates to `SECURITY_AND_PRIVACY.md` and the docs index | none |
No database script, configuration or Docker file changed.

## 5. Proposals needing the owner's approval (none implemented)
1. **Account erasure** and **file cleanup** as in ACCOUNT_DELETION.md, with D1 to D7 answered (also closes SP-01, SP-02, SP-08).
2. **Admin audit log** for bans, unbans, hides, deletes and e-mail views: a new append-only table like `admin_reward_actions` (schema change, manual script, rehearsal on a restored copy).
3. **CSP enforcement:** move inline scripts out of 22 pages, then enforce with nonces; prove compatibility page by page with the existing browser tests. **Token storage:** an `httpOnly` cookie plus CSRF protection touches every page; a separate project.
4. E-mail verification at sign-up; an e-mail after a password reset; a uniform answer to sign-up for existing addresses (changes the sign-up text).
5. Self-host fonts and the home-page images; publish a privacy notice.
6. Dependency and secret scanning and pull-request CI (settings and a workflow; no application change).

## 6. Owner checklist (cannot be done from the repository)
- `JWT_SECRET` is random, Base64, 64 bytes or more, unique to production, not reused from staging.
- No production secret appears in Git history (a scan of history, not only of this diff, was **not** done here).
- Railway: TLS only, database not public, backup and log retention settings recorded in [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) and [DATA_RETENTION.md](../security/DATA_RETENTION.md).
- Who holds `ADMIN` is written down privately; removal when someone leaves.
- GitHub: private vulnerability reporting enabled (then update [SECURITY.md](../../SECURITY.md)), Dependabot and secret scanning enabled, branch protection with a required review.
- Fill the contact line in `SECURITY.md`.
- Production still runs a build **without** the fixes of this branch until the owner deploys them from the production repository.
