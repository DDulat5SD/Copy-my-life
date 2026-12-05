# Manual test table, Week 13 rerun on production

**Environment:** production, https://copymylife-production.up.railway.app, commit `1fbd518` (Railway deployment `c131c959`).
**Date:** 2026-12-05. **Tester:** project member with Claude Code assistance (scripted HTTP calls and Chrome).
**Basis:** no Week 10 manual table exists in either repository, so these cases are built from the 13 Must-have stories of `docs/SRS.md` (US-01, 02, 03, 04, 06, 08, 09, 13, 15, 17, 20, 23, 27), with a normal case and at least one edge case for each, plus Rewards, Shop and Admin access. If the team has the original Week 10 table, map its IDs and rerun any missing rows.

**Method and limits.** Only read-only and guest-level requests were made on production. Nothing was created, changed or deleted in production: validation failures create no data, and the duplicate check used the seeded system address `explore@copymylife.local`. Every case that needs a signed-in member is **BLOCKED on production**, because no production QA account has been provided; none is reported as passed on production. The same signed-in cases were run on **staging** (below).

**Correction (2026-12-05).** The first production pass used some request paths that do not exist (for example `/routines/{id}/like`), so a 403 there proved nothing. Those five rows (TC-17, 29, 33, 37, 39) were rerun with the real paths on **staging**, using a non-existent routine id, and are marked `PASS (staging)`. Production is not sent unauthenticated write requests. Evidence: `production-api-run-2026-12-05.txt` and `.json` (every status code and message), the Chrome checks named in the rows, and the QA2 release report.

| ID | SRS story | Feature | Preconditions | Steps | Expected | Actual | Result |
|---|---|---|---|---|---|---|---|
| TC-01 | US-01 | Registration page | Guest | Open `/signin.html` | Form with name, e-mail, password | 200; fields `fullname`, `email`, `password` | PASS |
| TC-02 | US-01 | Register, normal case | Approved QA account | Submit valid name, e-mail, strong password | Account created | Not run: would create a real production account | BLOCKED |
| TC-03 | US-01 | Empty fields | Guest | Submit the empty form (UI); `POST /auth/register` with empty fields | Field messages; API 400 | UI: "Please enter your full name / email address", "Please create a password"; API 400 | PASS |
| TC-04 | US-01 | Invalid e-mail, weak password | Guest | Name "Q", e-mail "bad-email", password "123" | Messages; API 400 | UI: "Please enter a valid email address", "Your password must meet all 4 requirements"; API 400, nothing created | PASS |
| TC-05 | US-01 | Very long name (300 chars) | Guest | `POST /auth/register` | Refused | 400 | PASS |
| TC-06 | US-01 | Duplicate e-mail | Seeded address exists | Register `explore@copymylife.local` | Refused, original untouched | 409 | PASS |
| TC-07 | US-02 | Sign in, normal case | Approved QA account | Valid e-mail and password | Token, redirect | Not run (needs credentials) | BLOCKED |
| TC-08 | US-02 | Wrong password | Guest | Unknown e-mail and wrong password (UI and API) | Generic message that does not say which part is wrong | 401 "Invalid email or password. Please try again."; shown under the form | PASS |
| TC-09 | US-02 | Empty sign-in fields | Guest | Submit the empty form | "Please enter your email address / password" | Messages shown on a fresh page; API 400 | PASS |
| TC-10 | US-02 | Earlier error does not persist | Guest | Wrong password, then submit the empty form | Only the new field errors | The old "Invalid email or password" stayed beside the new errors on production (`1fbd518`). **Retest on staging `c927eb8` (deployment `b1a2245f`, 2026-12-05): after a wrong password, an empty submit shows only "Please enter your email address." and "Please enter your password."; a partial submit shows only the password message.** Issue #12, PR #13. | **FAIL on production (fix not deployed there); PASS on staging** |
| TC-11 | US-02 | Logged-out access to protected pages | Guest | Open `profile.html`, `todo-lists.html`, `posts.html`, `community.html`, `routine-run.html`, `onboarding.html` | Redirect to sign-in | All redirect to `/login.html` (profile and run keep `?next=`) | PASS |
| TC-12 | US-02 | Forged or missing token | Guest | `GET /users/me` with no token and with `Bearer not.a.token` | Refused | 403 and 403 | PASS |
| TC-13 | US-02 | Sign out | Approved QA account | Sign out, reuse the token | Token refused | Not run | BLOCKED |
| TC-14 | US-03 | Edit profile, normal case | Approved QA account | Change name, bio, photo | Saved, survives refresh | Not run | BLOCKED |
| TC-15 | US-03 | Guest cannot edit a profile | Guest | `PUT /users/me` | Refused | 403; `profile.html` redirects to sign-in | PASS |
| TC-16 | US-27 | Weekly calendar | Approved QA account | Add a repeating event | Appears in the week | Not run | BLOCKED |
| TC-17 | US-27 | Guest calendar access | Guest | `GET /calendar/events` | Refused | 403 on staging with the real path `GET /calendar-events` (the first production run used a wrong path; write and calendar requests are not sent to production) | PASS (staging) |
| TC-18 | US-04 | Explore lists public routines | Guest | Open Explore; `GET /routines/public` | Public routines only | 200; 4 public routines; page 200 | PASS |
| TC-19 | US-04 | Search, normal case | Guest | `GET /routines/search?q=morning` | Matching routine ids | 200, 8 ids | PASS |
| TC-20 | US-04 | Search, no match | Guest | `q=zzzzqqqq-no-match` | Empty result | 200 `[]` | PASS |
| TC-21 | US-04 | Search, over 100 characters | Guest | `q` of 3,000 characters | Refused with a reason | 400 "Please keep the search to at most 100 characters" | PASS |
| TC-22 | US-04 | Search, markup and quotes | Guest | `q=<script>alert(1)</script>%'` | No error, no script | 200 `[]` | PASS |
| TC-23 | US-04 | People search without a query | Guest | `GET /users/search` | 400 naming the parameter | 400 "Missing required parameter: query" | PASS |
| TC-24 | US-06 | Routine details | Guest | Open a public routine (id 34) | Timeline page | 200 | PASS |
| TC-25 | US-06 | Missing or malformed routine | Guest | `/routines/99999999`, `/routines/abc` | 4xx, no data | 404 and 403 (no data leaked) | PASS |
| TC-26 | US-08 | Create routine, normal case | Approved QA account | Create a routine with activities | Saved | Not run | BLOCKED |
| TC-27 | US-08 | Guest cannot create | Guest | `POST /routines` | Refused | 403 | PASS |
| TC-28 | US-09 | Manage activities, normal case | Approved QA account | Add, edit, reorder, delete | Saved | Not run | BLOCKED |
| TC-29 | US-09 | Guest cannot change activities | Guest | `POST` a habit, `DELETE` a routine | Refused | 403 and 403 on staging (`POST /routines/{id}/habits`, `DELETE /routines/{id}/routine-habits/{id}`) | PASS (staging) |
| TC-30 | US-13 | Follow a creator | Approved QA account | Follow, unfollow | Count changes | Not run | BLOCKED |
| TC-31 | US-13 | Guest cannot follow | Guest | `POST /users/1/follow` | Refused | 403 | PASS |
| TC-32 | US-15 | Like and comment | Approved QA account | Like, unlike, comment | Stored | Not run | BLOCKED |
| TC-33 | US-15 | Guest cannot like or comment | Guest | `POST` like and comment | Refused | 403 and 403 on staging (`POST /liked-routines/{id}`, `POST /routine-comments/{id}`) | PASS (staging) |
| TC-34 | US-17 | Copy a public routine | Approved QA account | Copy | Own copy created | Not run | BLOCKED |
| TC-35 | US-17 | Guest cannot copy | Guest | `POST /routines/{id}/copy` | Refused | 403 | PASS |
| TC-36 | US-20 | Track today's habits | Approved QA account | Start, complete, skip | Stored | Not run | BLOCKED |
| TC-37 | US-20 | Guest cannot track | Guest | `POST` run start, `GET /progress` | Refused | 403 and 403 on staging (`POST /routine-runs/{id}/start`, `GET /progress`) | PASS (staging) |
| TC-38 | US-23 | Privacy setting | Approved QA account | Make a routine private | Hidden from others | Not run | BLOCKED |
| TC-39 | US-23 | Guest cannot change visibility | Guest | `PUT /routines/{id}/visibility` | Refused | 403 and 403 on staging (`PUT /routines/{id}` with `isPublic=false`, `DELETE /routines/{id}`) | PASS (staging) |
| TC-40 | Rewards | Rewards and Shop access | Guest | `GET /rewards/shop`, `/rewards/me`, `/rewards/inventory`; `POST` a purchase | Refused | 403 on all four | PASS |
| TC-41 | Rewards | Purchase, check-in, equip | Approved QA account | Buy an item, equip a theme | Charged once | Not run (would write Rewards data) | BLOCKED |
| TC-42 | Admin | Admin access as guest | Guest | Open an admin page; call the admin API with no and with a forged token | Redirect or refused | `admin-dashboard.html` goes to `/admin-login.html`; `/admin-api/reports` 403; `/admin-api/rewards/.../grants` 401; forged token 403 | PASS |
| TC-43 | Admin | Admin sign-in page | Guest | Open `/admin-login.html` at 320 px | Fits the screen, AA contrast | 200; scroll width 320, card 24 to 296; subtitle 5.4:1 | PASS |
| TC-44 | Top Routines | Leaderboard | Guest | `GET /top-routines` and the page | Ranked list | 200 | PASS |
| TC-45 | UI | Layout at 320x568, 390x844, 768x1024, 1440x900, 1920x1080 | Guest | Load home, Explore, Top Routines, login, sign-up, forgot password, admin login in a frame of each size | No page-level horizontal overflow | None at any size (Explore's category chip row scrolls sideways by design) | PASS |
| TC-46 | UI | Missing page | Guest | Open `/no-such-page-xyz.html` | 404 | 404 | PASS |
| TC-47 | Security | Headers | Guest | `GET /login.html` | HSTS, frame, nosniff, referrer, permissions | All present (CSP is report-only) | PASS |
| TC-48 | UI | Keyboard focus on Explore chips | Guest | Tab to "Morning" | Visible ring | `:focus-visible`, solid 2.4 px inset outline | PASS |

## Counts (48 cases, production table)

| Result | Count |
|---|---|
| PASS on production | 29 |
| PASS on staging only (TC-17, 29, 33, 37, 39) | 5 |
| FAIL on production, fixed and PASS on staging | 1 (TC-10, Minor; Issue #12 closed by PR #13; the production repository is not changed) |
| BLOCKED on production | 13 (TC-02, 07, 13, 14, 16, 26, 28, 30, 32, 34, 36, 38, 41: every normal case that needs a signed-in member) |
| NOT TESTED | 0 |

## Staging run of the signed-in cases (2026-12-05, first run commit `c905736` / deployment `fc538d7e`; rerun after the login fix on `c927eb8` / deployment `b1a2245f`: **47 of 47 PASS again**, 94 of 94 static files match, eight themes 200)

Staging (`https://copymylife-staging-staging.up.railway.app`) is a separate environment with its own database, so signed-in tests could be run for real with two dedicated QA accounts (`qa-w13-a/b-<time>@invalid.test`, created by the script; evidence in `docs/qa/evidence/staging-auth-*`). **47 checks, 47 PASS, 0 FAIL.** Rewards are off on staging (the two flags are unset), so Rewards and the Shop were only checked as "answers `enabled: false` without error".

| Story | Staging result |
|---|---|
| US-01 | Register 200; same e-mail in other letter case 409 (S-01, 02) |
| US-02 | Wrong password 401 with the generic message; login 200 with a token; `/users/me` 200; logout 204 and the token is then refused 403 (S-03, 04, 05, 43, 44) |
| US-03 | `PUT /users/me` 200 and read back; empty name refused 400 (S-06, 07, 08) |
| US-08 | Create routine 200; blank title 400; 400-character title 400 (S-09, 10, 11) |
| US-09 | Add two activities (a second one overlapping the first is refused); list; edit routine; routine shown to a guest and on Explore (S-12 to S-16) |
| US-15 | Like, listed, unlike (204); comment and list it (S-17 to S-21) |
| US-13 | Follow, follower visible, unfollow (S-22 to S-24) |
| US-17 | Copy a public routine 200 with a new id; copy a missing routine 404 (S-25, 26) |
| US-20 | Start run; complete before the duration refused 400; complete after 63 s 200; skip; run shows COMPLETED and SKIPPED; progress 200 (S-27 to S-33) |
| US-23 | Make private: other member 404, guest 404, owner 200; copy refused 404; other member cannot edit or delete (404) (S-34 to S-38) |
| US-27 | Calendar event created and listed (S-39, 40) |
| Rewards | Off on staging: `/rewards/me` and `/rewards/shop` answer `enabled: false` (S-41, 42) |
| Cleanup | The owner deletes the routine; an account with activity cannot be deleted by its owner (409, by design), so the four QA accounts created in the final and earlier runs remain on staging as `@invalid.test` rows (S-45, 46) |

Also on staging: all 94 static files equal the commit; the eight themes (`theme.css` for Original, Autumn and Dark, plus Aurora, Ocean, Sakura, Cyberpunk, Nebula) answer 200; admin API refuses guests (403/401). **Not verified on staging:** a signed-in administrator (no admin account exists there), Rewards 2.0 and the Shop with the flags on, the original production rows TC-02 to TC-41 on production itself.

To close the 13 production rows: provide a dedicated production QA account in a file outside the repository, and a cleanup plan (an account with activity cannot be deleted by its owner; an administrator must remove it).
