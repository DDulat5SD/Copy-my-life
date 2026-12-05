# Manual test table, Week 13 rerun on production

**Environment:** production, https://copymylife-production.up.railway.app. The 48 cases below were run on commit `1fbd518` (Railway deployment `c131c959`). After the sign-in fix was deployed (merge `a69a8e2`, deployment `042aefdc`, 2026-12-05) TC-10 and 21 read-only checks (TC-149 to TC-169) were run again; they are marked with their own commit.
**Date:** 2026-12-05. **Tester:** project member with Claude Code assistance (scripted HTTP calls and Chrome).
**Basis:** no Week 10 manual table exists in either *repository*; the team's original Week 10 evidence is a 15-case PDF kept outside Git (found on 2026-12-05, see [week10-original-test-cases.md](week10-original-test-cases.md); its IDs `TC-01` to `TC-15` are a different table and are not the cases below). These cases are built from the 13 Must-have stories of `docs/SRS.md` (US-01, 02, 03, 04, 06, 08, 09, 13, 15, 17, 20, 23, 27), with a normal case and at least one edge case for each, plus Rewards, Shop and Admin access. If the team has the original Week 10 table, map its IDs and rerun any missing rows.

**Method and limits.** Only read-only and guest-level requests were made on production. Nothing was created, changed or deleted in production: validation failures create no data, and the duplicate check used the seeded system address `explore@copymylife.local`. Every case that needs a signed-in member is **BLOCKED on production**, because no production QA account has been provided; none is reported as passed on production. The same signed-in cases were run on **staging** (below).

**Correction (2026-12-05).** The first production pass used some request paths that do not exist (for example `/routines/{id}/like`), so a 403 there proved nothing. Those five rows (TC-17, 29, 33, 37, 39) were rerun with the real paths on **staging**, using a non-existent routine id, and are marked `PASS (staging)`. Production is not sent unauthenticated write requests. Evidence: `production-api-run-2026-12-05.txt` and `.json` (every status code and message), the Chrome checks named in the rows, and the QA2 release report.

| ID | SRS story | Feature | Preconditions | Steps | Expected | Actual | Result |
|---|---|---|---|---|---|---|---|
| TC-01 | US-01 | Registration page | Guest | Open `/signin.html` | Form with name, e-mail, password | 200; fields `fullname`, `email`, `password` | PASS |
| TC-02 | US-01 | Register, normal case | Approved QA account | Submit valid name, e-mail, strong password | Account created | Not run: would create a real production account **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): the QA account `QA Week14 Tester` was registered on production by the project owner (reported); the tester did not run the registration form, but the account exists and signs in (`PQ-01`, 200 and a token).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** (owner-executed registration, corroborated by sign-in) |
| TC-03 | US-01 | Empty fields | Guest | Submit the empty form (UI); `POST /auth/register` with empty fields | Field messages; API 400 | UI: "Please enter your full name / email address", "Please create a password"; API 400 | PASS |
| TC-04 | US-01 | Invalid e-mail, weak password | Guest | Name "Q", e-mail "bad-email", password "123" | Messages; API 400 | UI: "Please enter a valid email address", "Your password must meet all 4 requirements"; API 400, nothing created | PASS |
| TC-05 | US-01 | Very long name (300 chars) | Guest | `POST /auth/register` | Refused | 400 | PASS |
| TC-06 | US-01 | Duplicate e-mail | Seeded address exists | Register `explore@copymylife.local` | Refused, original untouched | 409 | PASS |
| TC-07 | US-02 | Sign in, normal case | Approved QA account | Valid e-mail and password | Token, redirect | Not run (needs credentials) **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): 200 and a token (`PQ-01`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-08 | US-02 | Wrong password | Guest | Unknown e-mail and wrong password (UI and API) | Generic message that does not say which part is wrong | 401 "Invalid email or password. Please try again."; shown under the form | PASS |
| TC-09 | US-02 | Empty sign-in fields | Guest | Submit the empty form | "Please enter your email address / password" | Messages shown on a fresh page; API 400 | PASS |
| TC-10 | US-02 | Earlier error does not persist | Guest | Wrong password, then submit the empty form | Only the new field errors | The old "Invalid email or password" stayed beside the new errors on production (`1fbd518`). **Retest on staging `c927eb8` (deployment `b1a2245f`, 2026-12-05): after a wrong password, an empty submit shows only "Please enter your email address." and "Please enter your password."; a partial submit shows only the password message.** Issue #12, PR #13. **Retest on production after the fix was deployed (merge `a69a8e2`, deployment `042aefdc`, 2026-12-05, Chrome): after a wrong password, an empty submit shows only "Please enter your email address." and "Please enter your password."; a partial submit shows only the password message; the old message is gone.** (The original run above was on `1fbd518`.) | **FAIL on production at the first run (`1fbd518`); PASS on production after the fix (`042aefdc`, 2026-12-05); PASS on staging** |
| TC-11 | US-02 | Logged-out access to protected pages | Guest | Open `profile.html`, `todo-lists.html`, `posts.html`, `community.html`, `routine-run.html`, `onboarding.html` | Redirect to sign-in | All redirect to `/login.html` (profile and run keep `?next=`) | PASS |
| TC-12 | US-02 | Forged or missing token | Guest | `GET /users/me` with no token and with `Bearer not.a.token` | Refused | 403 and 403 | PASS |
| TC-13 | US-02 | Sign out | Approved QA account | Sign out, reuse the token | Token refused | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): sign-out 204 and the token is then refused with 403 (`PQ-37`, `PQ-38`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-14 | US-03 | Edit profile, normal case | Approved QA account | Change name, bio, photo | Saved, survives refresh | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): profile saved (200) and read back (`PQ-02`, `PQ-03`); an empty name is refused with 400 (`PQ-04`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-15 | US-03 | Guest cannot edit a profile | Guest | `PUT /users/me` | Refused | 403; `profile.html` redirects to sign-in | PASS |
| TC-16 | US-27 | Weekly calendar | Approved QA account | Add a repeating event | Appears in the week | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): calendar event added (200) and listed (`PQ-16`, `PQ-17`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-17 | US-27 | Guest calendar access | Guest | `GET /calendar/events` | Refused | 403 on staging with the real path `GET /calendar-events` (the first production run used a wrong path; write and calendar requests are not sent to production) | PASS (staging) |
| TC-18 | US-04 | Explore lists public routines | Guest | Open Explore; `GET /routines/public` | Public routines only | 200; 4 public routines; page 200 | PASS |
| TC-19 | US-04 | Search, normal case | Guest | `GET /routines/search?q=morning` | Matching routine ids | 200, 8 ids | PASS |
| TC-20 | US-04 | Search, no match | Guest | `q=zzzzqqqq-no-match` | Empty result | 200 `[]` | PASS |
| TC-21 | US-04 | Search, over 100 characters | Guest | `q` of 3,000 characters | Refused with a reason | 400 "Please keep the search to at most 100 characters" | PASS |
| TC-22 | US-04 | Search, markup and quotes | Guest | `q=<script>alert(1)</script>%'` | No error, no script | 200 `[]` | PASS |
| TC-23 | US-04 | People search without a query | Guest | `GET /users/search` | 400 naming the parameter | 400 "Missing required parameter: query" | PASS |
| TC-24 | US-06 | Routine details | Guest | Open a public routine (id 34) | Timeline page | 200 | PASS |
| TC-25 | US-06 | Missing or malformed routine | Guest | `/routines/99999999`, `/routines/abc` | 4xx, no data | 404 and 403 (no data leaked) | PASS |
| TC-26 | US-08 | Create routine, normal case | Approved QA account | Create a routine with activities | Saved | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): a private routine was created (200); a blank title is refused with 400 (`PQ-05`, `PQ-06`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-27 | US-08 | Guest cannot create | Guest | `POST /routines` | Refused | 403 | PASS |
| TC-28 | US-09 | Manage activities, normal case | Approved QA account | Add, edit, reorder, delete | Saved | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): two activities added, listed, routine edited (`PQ-07` to `PQ-09`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-29 | US-09 | Guest cannot change activities | Guest | `POST` a habit, `DELETE` a routine | Refused | 403 and 403 on staging (`POST /routines/{id}/habits`, `DELETE /routines/{id}/routine-habits/{id}`) | PASS (staging) |
| TC-30 | US-13 | Follow a creator | Approved QA account | Follow, unfollow | Count changes | Not run **Production run 2026-12-05 (two dedicated QA accounts, deployment `042aefdc`, social script): B followed A, A's follower list and count showed B, B unfollowed and everything returned to zero; following twice created no duplicate, a non-existent member returned 404, a self-follow was refused (400) and a visitor was refused (403) (`SO-03` to `SO-10`, `SO-32` to `SO-34`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (two QA accounts, one synthetic routine)** |
| TC-31 | US-13 | Guest cannot follow | Guest | `POST /users/1/follow` | Refused | 403 | PASS |
| TC-32 | US-15 | Like and comment | Approved QA account | Like, unlike, comment | Stored | Not run **Partial production evidence (2026-12-05, QA account): a comment on the QA account's own routine and an empty comment refused passed (`PQ-19`, `PQ-20`); a member cannot like their own routine (400, `PQ-18`). Likes and comments on another member's content were not run (needs a second QA account), so this case stays BLOCKED.** **Production run 2026-12-05 (two dedicated QA accounts, deployment `042aefdc`, social script): between the two QA accounts on one synthetic public routine: like, listed, count 1, unlike, count 0; comment with the author name, a reply under it, a comment like and its removal; empty and over-1,000-character comments refused (400); visitors refused (403); a non-author could not delete the comment (404); each author deleted their own comment and reply (`SO-12` to `SO-31`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (two QA accounts, one synthetic routine)** |
| TC-33 | US-15 | Guest cannot like or comment | Guest | `POST` like and comment | Refused | 403 and 403 on staging (`POST /liked-routines/{id}`, `POST /routine-comments/{id}`) | PASS (staging) |
| TC-34 | US-17 | Copy a public routine | Approved QA account | Copy | Own copy created | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`, visibility script): the QA-owned routine was copied (200, new id), the copy holds the activity, the original is unchanged and the copy is private for visitors (`V-07` to `V-10`). **Limited scope:** only a routine owned by the QA account was copied; copying another member's public routine was not run (it would touch a real member).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run, limited scope: QA-owned routine)** |
| TC-35 | US-17 | Guest cannot copy | Guest | `POST /routines/{id}/copy` | Refused | 403 | PASS |
| TC-36 | US-20 | Track today's habits | Approved QA account | Start, complete, skip | Stored | Not run **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`): run started; completing before the duration refused (400); completed after 63 s (200); second activity skipped; the run shows COMPLETED and SKIPPED (`PQ-11` to `PQ-15`).** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run)** |
| TC-37 | US-20 | Guest cannot track | Guest | `POST` run start, `GET /progress` | Refused | 403 and 403 on staging (`POST /routine-runs/{id}/start`, `GET /progress`) | PASS (staging) |
| TC-38 | US-23 | Privacy setting | Approved QA account | Make a routine private | Hidden from others | Not run **Partial production evidence (2026-12-05, QA account): a private routine returns 404 to a visitor (`PQ-10`). Making it public and back was not run (needs `--allow-public`), so this case stays BLOCKED.** **Production run 2026-12-05 (dedicated QA account, deployment `042aefdc`, visibility script): a new synthetic QA routine: private -> visitor 404, public -> visitor 200 and listed on the public list, private again -> visitor 404 and removed from the list, the owner can still open it (`V-03` to `V-14`). **Limited scope:** the visitor was a guest; another signed-in member's view was not tested.** | **BLOCKED at the Week 13 run; PASS on production on 2026-12-05 (QA run, limited scope: QA-owned routine)** |
| TC-39 | US-23 | Guest cannot change visibility | Guest | `PUT /routines/{id}/visibility` | Refused | 403 and 403 on staging (`PUT /routines/{id}` with `isPublic=false`, `DELETE /routines/{id}`) | PASS (staging) |
| TC-40 | Rewards | Rewards and Shop access | Guest | `GET /rewards/shop`, `/rewards/me`, `/rewards/inventory`; `POST` a purchase | Refused | 403 on all four | PASS |
| TC-41 | Rewards | Purchase, check-in, equip | Approved QA account | Buy an item, equip a theme | Charged once | Not run (would write Rewards data) **Read-only production evidence (2026-12-05, QA account, GET only): Rewards enabled; balance 10 Points; the only ledger entry is one CHECK_IN of 10 Points at 13:25:23Z created before any tester run; the Shop lists 30 items and none is purchasable with 10 Points; inventory and streak readable (`R-01` to `R-06`). No check-in, purchase or other Rewards write was performed, so this case stays BLOCKED.** **Production run 2026-12-05 (dedicated QA account, Rewards/Shop script, authorized purchase test): the Shop (30 items), the balance (10 Points) and the history were read; refused purchases (not enough Points, level-locked item, missing or malformed Idempotency-Key, unknown item, visitor) and an equip of an unowned item were all refused with the right reason, a repeated refused request with the same key gave the same refusal, and nothing changed (`RW-01` to `RW-13`, TC-297 to TC-309). The successful purchase, its Points deduction, the purchase record and the inventory entry could NOT be run: the cheapest item (Streak Freeze, 400 Points) is 390 Points beyond the balance, at most 70 Points a day can be earned legitimately and an administrator grant is not authorized. TC-41 stays BLOCKED.** **Update 2026-12-05 (project owner granted 1000 Points to the QA account and authorized one purchase): ONE Streak Freeze was bought on production with a unique Idempotency-Key. Balance 1010 -> 610 (exactly 400 deducted), exactly one new PURCHASE ledger row of -400, the Freeze is in the inventory (0 -> 1, nothing equipped or consumed), and a replay with the same key returned the first result and changed nothing (`PU-01` to `PU-06`, TC-311 to TC-316). The earlier BLOCKED results above are kept as history.** | **BLOCKED at the Week 13 run and at the first Rewards run (10 Points, 390 short); PASS on production on 2026-12-05 (authorized single purchase)** |
| TC-42 | Admin | Admin access as guest | Guest | Open an admin page; call the admin API with no and with a forged token | Redirect or refused | `admin-dashboard.html` goes to `/admin-login.html`; `/admin-api/reports` 403; `/admin-api/rewards/.../grants` 401; forged token 403 | PASS |
| TC-43 | Admin | Admin sign-in page | Guest | Open `/admin-login.html` at 320 px | Fits the screen, AA contrast | 200; scroll width 320, card 24 to 296; subtitle 5.4:1 | PASS |
| TC-44 | Top Routines | Leaderboard | Guest | `GET /top-routines` and the page | Ranked list | 200 | PASS |
| TC-45 | UI | Layout at 320x568, 390x844, 768x1024, 1440x900, 1920x1080 | Guest | Load home, Explore, Top Routines, login, sign-up, forgot password, admin login in a frame of each size | No page-level horizontal overflow | None at any size (Explore's category chip row scrolls sideways by design) | PASS |
| TC-46 | UI | Missing page | Guest | Open `/no-such-page-xyz.html` | 404 | 404 | PASS |
| TC-47 | Security | Headers | Guest | `GET /login.html` | HSTS, frame, nosniff, referrer, permissions | All present (CSP is report-only) | PASS |
| TC-48 | UI | Keyboard focus on Explore chips | Guest | Tab to "Morning" | Visible ring | `:focus-visible`, solid 2.4 px inset outline | PASS |

## Week 14 additions: coverage of every user story (staging run, 100 checks)

The 48 production cases above are unchanged and keep their original results (TC-10 was FAIL on production at the first run and is PASS on production after the fix, see its row). The Week 14 audit found that the table covered only the 13 Must-have stories, so the cases below were added for the other 15 original stories and for the 19 stories added in Week 14. They were **run on staging only**, on 2026-12-05, against `main` `c927eb8` (deployment `b1a2245f`), with throwaway `@invalid.test` accounts (script `evidence/staging-week14-tests.py` and `evidence/staging-week14-guest-checks.py`, results `evidence/staging-week14-results.json`). **A staging PASS is not a production PASS.** Production is not tested for these cases: signed-in ones are BLOCKED (no production QA account), and no write request is sent to production.

| ID | Story | Criterion | Script ID | What was checked | Expected | Actual on staging | Staging | Production |
|---|---|---|---|---|---|---|---|---|
| TC-49 | US-29 | US-29-AC1 | N-01 | reset request for an unknown address gives the generic answer | 200 generic | (200, "{'message': 'If an account uses this email, a reset link is on its way. It expir") | PASS | BLOCKED (no production QA account) |
| TC-50 | US-29 | US-29-AC1 | N-02 | reset request for a real address gives the same answer | 200 same text | (200, "{'message': 'If an account uses this email, a reset link is on its way. It expir") | PASS | BLOCKED (no production QA account) |
| TC-51 | US-29 | US-29-AC2 | N-03 | an invalid reset token is refused | 400/404 'Invalid reset token' | (400, "{'message': 'Invalid reset token'}") | PASS | BLOCKED (no production QA account) |
| TC-52 | US-29 | US-29-AC3 | N-04 | a weak new password is refused | 4xx | (400, "{'message': 'Invalid reset token'}") | PASS | BLOCKED (no production QA account) |
| TC-53 | US-30 | US-30-AC1 | N-05 | e-mail change with a wrong current password is refused | 4xx, e-mail unchanged | (403, "{'message': 'Your current password is not correct'}") | PASS | BLOCKED (no production QA account) |
| TC-54 | US-30 | US-30-AC2 | N-06 | e-mail change with an invalid address is refused | 400 | (400, "{'message': 'Please enter a valid email address'}") | PASS | BLOCKED (no production QA account) |
| TC-55 | US-30 | US-30-AC3 | N-07 | an invalid confirmation link is refused | 400/404/410 | (400, "{'timestamp': '2026-12-05T10:15:47.424298653Z', 'status': 400, 'error': 'Bad Request', 'me") | PASS | BLOCKED (no production QA account) |
| TC-56 | US-30 | US-30-AC1 | N-08 | sign-in e-mail unchanged | qa-w14-a-1205151536@invalid.test | qa-w14-a-1205151536@invalid.test | PASS | BLOCKED (no production QA account) |
| TC-57 | US-31 | US-31-AC1 | N-09 | create a public text post | 200 | (200, "{'id': 4, 'text': 'QA week 14 post', 'imageUrl': None, 'isPu") | PASS | BLOCKED (no production QA account) |
| TC-58 | US-31 | US-31-AC2 | N-10 | a post with no text and no photo is refused | 400 'Write something or add a photo' | (400, "{'message': 'Write something or add a photo'}") | PASS | BLOCKED (no production QA account) |
| TC-59 | US-31 | US-31-AC2 | N-11 | a post over 2000 characters is refused | 400 | (400, "{'message': 'A post can be at most 2000 characters'}") | PASS | BLOCKED (no production QA account) |
| TC-60 | US-31 | US-31-AC5 | N-12 | posts need sign-in: a visitor is refused, a signed-in member opens a public post | 403 / 200 | (403, 200) | PASS | BLOCKED (no production QA account) |
| TC-61 | US-31 | US-31-AC3 | N-13 | owner edits and makes it private | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-62 | US-31 | US-31-AC3 | N-14 | a private post is hidden from another member | 403/404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-63 | US-31 | US-31-AC4 | N-15 | another member cannot edit the post | 403/404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-64 | US-32 | US-32-AC1 | N-16 | the community feed lists public posts for a signed-in member | 200 with the post | (200, "{'posts': [{'id': 4, 'text': 'QA week 14 post (edited)', 'im") | PASS | BLOCKED (no production QA account) |
| TC-65 | US-32 | US-32-AC2 | N-17 | an unknown sort is refused | 400 | (400, "{'message': 'Choose latest, popular or following'}") | PASS | BLOCKED (no production QA account) |
| TC-66 | US-32 | US-32-AC3 | N-18 | B likes the post | 200 | (200, "{'postId': 4, 'likeCount': 1, 'likedByMe': True}") | PASS | BLOCKED (no production QA account) |
| TC-67 | US-32 | US-32-AC3 | N-19 | B removes the like | 200/204 | 200 | PASS | BLOCKED (no production QA account) |
| TC-68 | US-16 | US-16-AC1 | N-20 | B saves the post | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-69 | US-16 | US-16-AC1 | N-21 | the saved post is listed | contains | 200 | PASS | BLOCKED (no production QA account) |
| TC-70 | US-16 | US-16-AC2 | N-22 | a saved post made private is no longer listed | not listed | (200, []) | PASS | BLOCKED (no production QA account) |
| TC-71 | US-31 | US-31-AC3 | N-23 | owner deletes the post | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-72 | US-16 | US-16-AC1 | N-24 | B saves A's public routine | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-73 | US-16 | US-16-AC1 | N-25 | the saved routine is listed | contains | 200 | PASS | BLOCKED (no production QA account) |
| TC-74 | US-16 | US-16-AC1 | N-26 | B removes it from Saved | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-75 | US-33 | US-33-AC1 | N-27 | create a to-do list | 200 | (200, "{'id': 4, 'title': 'QA W14 list', 'isPublic': Fals") | PASS | BLOCKED (no production QA account) |
| TC-76 | US-33 | US-33-AC2 | N-28 | an empty list title is refused | 400 'Give the list a title' | (400, "{'message': 'Give the list a title'}") | PASS | BLOCKED (no production QA account) |
| TC-77 | US-33 | US-33-AC2 | N-29 | a list title over 100 characters is refused | 400 | (400, "{'message': 'The title can be at most 100 characters'}") | PASS | BLOCKED (no production QA account) |
| TC-78 | US-33 | US-33-AC3 | N-30 | add a task | 200 | (200, "{'id': 4, 'title': 'QA W14 list', 'isPublic': Fals") | PASS | BLOCKED (no production QA account) |
| TC-79 | US-33 | US-33-AC2 | N-31 | an empty task is refused | 400 | (400, "{'message': 'Write what the task is'}") | PASS | BLOCKED (no production QA account) |
| TC-80 | US-33 | US-33-AC3 | N-32 | mark the task done | 200, done | (200, True) | PASS | BLOCKED (no production QA account) |
| TC-81 | US-33 | US-33-AC4 | N-33 | a private list is hidden from another member | 403/404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-82 | US-33 | US-33-AC4 | N-34 | owner deletes the list | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-83 | US-34 | US-34-AC1 | N-35 | B rates A's routine 5 | 200 | (200, "{'averageRating': 5.0, 'ratingCount': 1, 'userRating': 5}") | PASS | BLOCKED (no production QA account) |
| TC-84 | US-34 | US-34-AC2 | N-36.0 | a rating of 0 is refused | 400 'between 1 and 5' | (400, "{'message': 'Rating must be between 1 and 5'}") | PASS | BLOCKED (no production QA account) |
| TC-85 | US-34 | US-34-AC2 | N-36.6 | a rating of 6 is refused | 400 'between 1 and 5' | (400, "{'message': 'Rating must be between 1 and 5'}") | PASS | BLOCKED (no production QA account) |
| TC-86 | US-34 | US-34-AC1 | N-37 | the average and own rating are shown | 200 | (200, "{'averageRating': 5.0, 'ratingCount': 1, 'userRating': 5}") | PASS | BLOCKED (no production QA account) |
| TC-87 | US-34 | US-34-AC3 | N-38 | a visitor cannot rate | 403 | 403 | PASS | BLOCKED (no production QA account) |
| TC-88 | US-35 | US-35-AC1 | N-39 | B rates the website 4 | 200 | (200, "{'averageRating': 4.0, 'ratingCount': 4, 'userRating': 4}") | PASS | BLOCKED (no production QA account) |
| TC-89 | US-35 | US-35-AC2 | N-40 | a site rating of 9 is refused | 400 | (400, "{'timestamp': '2026-12-05T10:16:06.712Z', 'status': 400, 'er") | PASS | BLOCKED (no production QA account) |
| TC-90 | US-35 | US-35-AC1 | N-41 | the average is shown | 200 with averageRating | (200, "{'averageRating': 4.0, 'ratingCount': 4, 'userRating': 4}") | PASS | BLOCKED (no production QA account) |
| TC-91 | US-36 | US-36-AC1 | N-42 | create a reusable habit | 200 | (200, "{'completed': False, 'description': 'd', 'durationMinutes': ") | PASS | BLOCKED (no production QA account) |
| TC-92 | US-36 | US-36-AC1 | N-43 | a habit without a title is refused | 400 | (400, "{'timestamp': '2026-12-05T10:16:08.182Z', 'status': 400, 'er") | PASS | BLOCKED (no production QA account) |
| TC-93 | US-36 | US-36-AC1 | N-44 | the habit is listed | contains | 200 | PASS | BLOCKED (no production QA account) |
| TC-94 | US-36 | US-36-AC2 | N-45a | a habit that is only in someone's private library cannot be saved by another member | 404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-95 | US-36 | US-36-AC2 | N-45 | B saves a habit of A's public routine | 200 | (200, "{'category': 'Morning', 'description': 'd', 'durationMinutes") | PASS | BLOCKED (no production QA account) |
| TC-96 | US-36 | US-36-AC2 | N-45b | the saved habit is listed | contains | 200 | PASS | BLOCKED (no production QA account) |
| TC-97 | US-36 | US-36-AC2 | N-45c | B removes the saved habit | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-98 | US-36 | US-36-AC3 | N-46 | owner deletes the unused habit | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-99 | US-37 | US-37-AC1 | N-47 | A replies to B's comment | 200 | (200, "{'avatarUrl': None, 'createdAt': '2026-12-05T10:16:12.576065") | PASS | BLOCKED (no production QA account) |
| TC-100 | US-37 | US-37-AC2 | N-48 | A likes the comment | 200 | (200, "{'commentId': 13, 'likeCount': 1, 'likedByMe': True}") | PASS | BLOCKED (no production QA account) |
| TC-101 | US-37 | US-37-AC2 | N-49 | A removes the comment like | 200/204 | 200 | PASS | BLOCKED (no production QA account) |
| TC-102 | US-37 | US-37-AC3 | N-50 | another member cannot delete B's comment | 403/404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-103 | US-15 | US-15-AC2 | N-51 | an empty comment is refused | 400 | 400 | PASS | BLOCKED (no production QA account) |
| TC-104 | US-38 | US-38-AC1 | N-52 | quick fill from one sentence | 200 | (200, "{'preferences': {'wake': '07:00'}, 'habits': [], 'commitments': [], 'recognised'") | PASS | BLOCKED (no production QA account) |
| TC-105 | US-38 | US-38-AC2 | N-53 | saved planning preferences are readable | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-106 | US-38 | US-38-AC2 | N-54 | daily summary | 200 | (200, "{'date': '2026-12-05', 'status': 'NO_RUNS', 'counts': {'planned': 0, '") | PASS | BLOCKED (no production QA account) |
| TC-107 | US-38 | US-38-AC3 | N-55 | a visitor cannot use the assistant | 403 | 403 | PASS | BLOCKED (no production QA account) |
| TC-108 | US-14 | US-14-AC1 | N-56 | A sends a friend request to B | 200 | (200, "{'avatarUrl': None, 'createdAt': '2026-12-05T10:16:16.988769") | PASS | BLOCKED (no production QA account) |
| TC-109 | US-14 | US-14-AC1 | N-57 | B sees the request | 1+ | 5 | PASS | BLOCKED (no production QA account) |
| TC-110 | US-14 | US-14-AC2 | N-58 | B accepts | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-111 | US-14 | US-14-AC2 | N-59 | both lists contain each other | both | (1, 1) | PASS | BLOCKED (no production QA account) |
| TC-112 | US-14 | US-14-AC4 | N-60 | A removes B | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-113 | US-14 | US-14-AC3 | N-61 | C declines A's request | 200 | 200 | PASS | BLOCKED (no production QA account) |
| TC-114 | US-14 | US-14-AC3 | N-62 | the declined request is gone | empty | [] | PASS | BLOCKED (no production QA account) |
| TC-115 | US-05 | US-05-AC1 | N-63 | search finds the new public routine by keyword | contains | (200, True) | PASS | BLOCKED (no production QA account) |
| TC-116 | US-05 | US-05-AC1 | N-64 | people search finds the QA members | 200 | (200, "[{'avatarUrl': None, 'id': 24, 'name': 'QA Week14 A', 'profe") | PASS | BLOCKED (no production QA account) |
| TC-117 | US-11 | US-11-AC3 | N-65 | Top Routines overall | 200 list | (200, 3) | PASS | BLOCKED (no production QA account) |
| TC-118 | US-11 | US-11-AC2 | N-66 | Top Routines for the morning filter | 200 list | (200, 3) | PASS | BLOCKED (no production QA account) |
| TC-119 | US-10 | - | N-67 | vote summary readable | 200 | (200, "{'status': 'NOT_STARTED', 'votingDays': 7, 'closesAt': None, 'closedAt': None, '") | PASS | BLOCKED (no production QA account) |
| TC-120 | US-10 | US-10-AC1 | N-68 | B (liked and rated) votes for a category | 200 | (200, "{'status': 'OPEN', 'votingDays': 7, 'closesAt': '2026-12-12T10:16:25.039065643Z'") | PASS | BLOCKED (no production QA account) |
| TC-121 | US-10 | US-10-AC3 | N-69 | a second vote is refused | 4xx | (409, '{\'message\': "You have already voted for this routine\'s category"}') | PASS | BLOCKED (no production QA account) |
| TC-122 | US-10 | US-10-AC3 | N-70 | a member who has not liked and rated cannot vote | 4xx | (400, "{'message': 'Like and rate this routine before voting for its category'}") | PASS | BLOCKED (no production QA account) |
| TC-123 | US-18 | US-18-AC1 | N-71 | B copies one activity into their own routine | 200 | (200, "[{'description': 'd', 'durationMinutes': 1, 'endTime': '08:02', 'endsN") | PASS | BLOCKED (no production QA account) |
| TC-124 | US-18 | US-18-AC1 | N-72 | only that activity was copied | 1 | 1 | PASS | BLOCKED (no production QA account) |
| TC-125 | US-18 | - | N-73 | copy into a missing routine is refused | 404 | 404 | PASS | BLOCKED (no production QA account) |
| TC-126 | US-07 | US-07-AC1 | N-74 | progress status | 200 | (200, "{'level': 1, 'name': 'Starter', 'completedActivities': 0, 'levelStarts") | PASS | BLOCKED (no production QA account) |
| TC-127 | US-21 | US-21-AC2 | N-75 | empty progress for a new member is not an error | 200 | (200, "{'period': 'day', 'from': '2026-12-05', 'to': '2026-12-05', 'routines'") | PASS | BLOCKED (no production QA account) |
| TC-128 | US-22 | US-22-AC1 | N-76 | reminder settings readable | 200 | (200, "{'enabled': True, 'leadMinutes': 15, 'leadOptions': [5, 10, 15, 30, 60") | PASS | BLOCKED (no production QA account) |
| TC-129 | US-22 | US-22-AC1 | N-77 | reminders switched on | 200 | (200, "{'enabled': True, 'leadMinutes': 10, 'leadOptions': [5, 10, 15, 30, 60") | PASS | BLOCKED (no production QA account) |
| TC-130 | US-22 | US-22-AC2 | N-78 | reminders switched off | 200 enabled false | (200, "{'enabled': False, 'leadMinutes': 10, 'leadOptions': [5, 10, 15, 30, 6") | PASS | BLOCKED (no production QA account) |
| TC-131 | US-12 | US-12-AC2 | N-79 | creator statistics of a new member show zero values | 200 | (200, "{'followersCount': 0, 'totalCopies': 0, 'totalPublicRoutines': 0, 'routines': []") | PASS | BLOCKED (no production QA account) |
| TC-132 | US-24 | US-24-AC1 | N-80 | B reports A's routine | 200 | (200, "{'id': 2, 'type': 'ROUTINE', 'reportedUserId': 34, 'reportedCommentId'") | PASS | BLOCKED (no production QA account) |
| TC-133 | US-24 | US-24-AC2 | N-81 | a second report says it was already reported | 200/409 with message | (409, "{'message': 'You have already reported this content.', 'code': 'ALREADY_REPORTED'}") | PASS | BLOCKED (no production QA account) |
| TC-134 | US-24 | US-24-AC3 | N-82 | an unknown reason is refused | 400 | 400 | PASS | BLOCKED (no production QA account) |
| TC-135 | US-26 | - | N-83 | lifestyle matches answer without error | 200 | (200, "{'status': 'OK', 'message': None, 'weights': {'semantic': 60, 'interests': 15, '") | PASS | BLOCKED (no production QA account) |
| TC-136 | US-28 | - | N-84 | Rewards are off on staging (flags unset) | enabled false | (200, "{'enabled': False, 'pointsBalance': 0, 'xpTotal': 0, 'level'") | PASS | BLOCKED (no production QA account) |
| TC-137 | US-39 | US-39-AC1 | N-85 | a visitor sees a public profile | 200 | (200, "{'avatarUrl': None, 'bio': None, 'followersCount': 0, 'followingCount': 0, 'goal") | PASS | BLOCKED (no production QA account) |
| TC-138 | US-39 | US-39-AC1 | N-86 | only public routines are listed on it | 200 | (200, [69]) | PASS | BLOCKED (no production QA account) |
| TC-139 | US-40 | US-40-AC2 | N-87 | an account with activity cannot be deleted | 409 and nothing deleted | (409, "{'message': 'This account still has routines, posts or other activity, so it cannot be del") | PASS | BLOCKED (no production QA account) |
| TC-140 | US-40 | US-40-AC3 | N-88 | a member cannot delete someone else's account | 403 | 403 | PASS | BLOCKED (no production QA account) |
| TC-141 | US-40 | US-40-AC1 | N-89 | an account without activity can be deleted | 200/204 | 204 | PASS | BLOCKED (no production QA account) |
| TC-142 | US-40 | US-40-AC1 | N-90 | the deleted account can no longer sign in | 401 | 401 | PASS | BLOCKED (no production QA account) |
| TC-143 | US-41 | US-41-AC1 | N-91 | built-in routines include the Halloween category | Halloween listed | (200, 43, True) | PASS | BLOCKED (no production QA account) |
| TC-144 | US-42 | US-42-AC3 | N-92 | the setup page is served without signing in | 200 | 200 | PASS | NOT RUN (production is limited to the Week 13 read-only checks) |
| TC-145 | US-43 | US-43-AC3 | N-93 | the stylesheets of all eight themes are served (theme.css holds Original, Autumn, Dark) | all 200 | {'theme': 200, 'aurora': 200, 'ocean': 200, 'sakura': 200, 'cyberpunk': 200, 'nebula': 200} | PASS | NOT RUN (production is limited to the Week 13 read-only checks) |
| TC-146 | US-44/46 | US-44-AC3, US-46-AC3 | N-94 | admin Rewards and user APIs refuse a guest | 401/403 | [401, 403, 403] | PASS | NOT RUN (production is limited to the Week 13 read-only checks) |
| TC-147 | US-45 | US-45-AC1 | N-95 | site statistics are public | 200 with rating, routines, users, creators | (200, ['creators', 'rating', 'routines', 'users']) | PASS | NOT RUN (production is limited to the Week 13 read-only checks) |
| TC-148 | US-45 | US-45-AC1 | N-96 | 43 built-in starter routines exist | 43 | 43 | PASS | NOT RUN (production is limited to the Week 13 read-only checks) |

### Stories and criteria with no executed manual case

These are recorded as **NOT RUN** or **BLOCKED**, never as passed. Their automated tests are listed in [Traceability_Table.md](../Traceability_Table.md).

| Story | Why it was not run manually | Status |
|---|---|---|
| US-19 Adapt a Copied Routine | The adapted-copy request needs one entry per activity; not scripted this week | NOT RUN (automated: `AdaptCopiedRoutineRegressionTest`) |
| US-25 / US-44 / US-46 Admin functions | No administrator account on staging or production | BLOCKED on both (guest refusal passed: TC-42 on production, TC-146 on staging) |
| US-28 Rewards and Shop | Staging has both Rewards flags unset (off); production purchases would change real data | BLOCKED on staging and production (staging confirms `enabled: false`) |
| US-29 / US-30 complete e-mail flows | Staging mail delivery is disabled | BLOCKED (the refusal paths passed) |
| US-42 Profile setup, US-43 theme switching in the browser | Browser-driven flows | NOT RUN manually (automated browser tests; Week 13 Chrome checks for layout) |
| US-47 Video posts | Not implemented | NOT APPLICABLE |

## Week 14 production read-only checks (TC-149 to TC-169)

Run on **production** on 2026-12-05 after the sign-in fix was deployed (commit `a69a8e2`, deployment `042aefdc`). They send **GET requests only and need no account**; nothing can be created, changed or deleted. Script `evidence/production-readonly-checks.py`, results `evidence/production-readonly-results.json`. They do not change any BLOCKED case: every signed-in case remains BLOCKED on production.

| ID | Story | Criterion | Script ID | What was checked | Expected | Actual on production | Production | Staging |
|---|---|---|---|---|---|---|---|---|
| TC-149 | US-41 | US-41-AC1 | P-01 | built-in routines include the Halloween category | Halloween listed | (200, 43, True) | PASS | PASS (TC-143) |
| TC-150 | US-45 | US-45-AC1 | P-02 | 43 built-in starter routines | 43 | 43 | PASS | PASS (TC-148) |
| TC-151 | US-45/US-35 | US-45-AC1 | P-03 | site statistics are public | rating, routines, users, creators | (200, ['creators', 'rating', 'routines', 'users']) | PASS | PASS (TC-147) |
| TC-152 | US-42 | US-42-AC3 | P-04 | the profile-setup page is served without signing in | 200 | 200 | PASS | PASS (TC-144) |
| TC-153 | US-43 | US-43-AC3 | P-05 | stylesheets of all eight themes are served | all 200 | {'theme': 200, 'aurora': 200, 'ocean': 200, 'sakura': 200, 'cyberpunk': 200, 'nebula': 200} | PASS | PASS (TC-145) |
| TC-154 | US-29/30/31/33/39 | - | P-06 | the pages of the added stories are served | all 200 | {'forgot-password': 200, 'reset-password': 200, 'confirm-email': 200, 'community': 200, 'posts': 200, 'todo-lists': 200, 'user-profile': 200 | PASS | not repeated |
| TC-155 | US-04 | - | P-07 | category list | 6 categories | (200, ['Morning', 'Fitness', 'Study', 'Wellness', 'Productivity', 'Creators']) | PASS | not repeated |
| TC-156 | US-06 | US-06-AC1 | P-08 | public routine details readable by a visitor | 200 with habits | (200, 'Task') | PASS | not repeated |
| TC-157 | US-39 | US-39-AC1 | P-09 | a visitor can open a public profile (found through the people search; no personal data recorded) | 200 | 200 | PASS | not repeated |
| TC-158 | US-39 | US-39-AC1 | P-10 | public routines are listed; the member's posts need sign-in | 200 list / posts 403 | (200, 403) | PASS | not repeated |
| TC-159 | US-05 | US-05-AC1 | P-11 | keyword search | 200 list | (200, '[2,7,11,12,13,43,51,80]') | PASS | not repeated |
| TC-160 | US-05 | US-05-AC2 | P-12 | no match gives an empty list | [] | [] | PASS | not repeated |
| TC-161 | US-05 | US-04-AC3 | P-13 | search over 100 characters refused | 400 | (400, '{"message":"Please keep the search to at most 100 characters"}') | PASS | not repeated |
| TC-162 | US-05 | - | P-14 | people search without a query refused with a message | 400 message | (400, '{"message":"Missing required parameter: query"}') | PASS | not repeated |
| TC-163 | US-11 | US-11-AC3 | P-15-all | Top Routines time=all | 200 list | (200, 5) | PASS | not repeated |
| TC-164 | US-11 | US-11-AC2 | P-15-morning | Top Routines time=morning | 200 list | (200, 0) | PASS | not repeated |
| TC-165 | US-11 | US-11-AC2 | P-15-evening | Top Routines time=evening | 200 list | (200, 0) | PASS | not repeated |
| TC-166 | US-02/03/13/14/16/20/21/22/27/28/31-33/36/38 | - | P-16 | member-only read endpoints refuse a guest | 403 each | {'/users/me': 403, '/rewards/me': 403, '/rewards/shop': 403, '/rewards/inventory': 403, '/posts': 403, '/posts/feed': 403, '/todo-lists': 40 | PASS | not repeated |
| TC-167 | US-25/44/46 | US-44-AC3 | P-17 | admin read endpoints refuse a guest | 401/403 each | {'/admin-api/reports': 403, '/admin-api/users': 403, '/admin-api/rewards/overview': 401, '/admin-api/routines': 403, '/admin-api/categories' | PASS | PASS (TC-146) |
| TC-168 | security | - | P-18 | security headers present | HSTS, X-Frame-Options, nosniff, Referrer-Policy | {'strict-transport-security': True, 'x-frame-options': True, 'x-content-type-options': True, 'referrer-policy': True} | PASS | not repeated |
| TC-169 | UI | - | P-19 | a missing page answers 404 | 404 | 404 | PASS | not repeated |

Static files: the deployed `login.html` contains the fix and all 94 static files equal `main` of this repository (0 differences). The whole application source of production (`a69a8e2`) equals this repository except the 12 intentional files (10 Halloween images, `.gitignore`, `ai/README.md`).

## Week 14 final: staging checks that close acceptance-criteria gaps (TC-170 to TC-197)

Run on **staging** on 2026-12-05 against `main` (application code of `c927eb8`, then docs-only redeploys), with throwaway `@invalid.test` accounts: scripts `evidence/staging-gap-tests.py` and `evidence/staging-status-level.py`, results `evidence/staging-gap-results.json` and `evidence/staging-status-level-results.json`, plus three Chrome checks. They close coverage gaps of the acceptance criteria listed in [coverage-gap-closure.md](coverage-gap-closure.md). **A staging PASS is not a production PASS**: production is not tested for these cases and they are BLOCKED there (no production QA account).

| ID | Criterion | Script ID | What was checked | Expected | Actual on staging | Staging | Production |
|---|---|---|---|---|---|---|---|
| TC-170 | US-06-AC2 | G-01 | a public routine with no activities opens for a visitor (habitCount 0) | 200, habitCount 0 | (200, 0) | PASS | BLOCKED (no production QA account) |
| TC-171 | US-06-AC2 | G-01b | its activity list is empty, not an error | 200 [] | (200, []) | PASS | BLOCKED (no production QA account) |
| TC-172 | US-12-AC1 | G-02 | creator statistics show followers and copies per public routine | followers>=1 and a routine with copies>=1 | (200, "{'followersCount': 1, 'totalCopies': 1, 'totalPublicRoutines': 2, 'routines': [{'routineId': 72, 'title': 'QA gap stats routine', 'copiesCount' | PASS | BLOCKED (no production QA account) |
| TC-173 | US-11-AC1 | G-03 | the higher-rated routine ranks above the lower-rated one | rank one before rank two or both listed in that order | (200, [0, 3], 4) | PASS | BLOCKED (no production QA account) |
| TC-174 | US-11-AC4 | G-04 | new ratings change a routine's average (and so its ranking input) | average above the earlier 2.0 | (200, "{'averageRating': 5.0, 'ratingCount': 3, 'userRating': 5}") | PASS | BLOCKED (no production QA account) |
| TC-175 | US-19-AC1 | G-05 | valid changes are saved in B's own copy | 200 with a new routine id | (200, 77) | PASS | BLOCKED (no production QA account) |
| TC-176 | US-19-AC1 | G-05b | the source routine is unchanged | start times still 11:01 and 11:03 | [{'description': 'd', 'durationMinutes': 1, 'endTime': '11:02', 'endsNextDay': False, 'habitId': 119, 'id': 115, 'notes' | PASS | BLOCKED (no production QA account) |
| TC-177 | US-19-AC2 | G-06 | overlapping activities are refused with a reason | 400 with a message | (400, '{\'activity\': 2, \'message\': \'Activity 2 "G step 2": Overlaps with "G step 1" (06:00 – 06:05) on Mon. Two timed ') | PASS | BLOCKED (no production QA account) |
| TC-178 | US-26-AC1 | G-07 | a member with the same interests is recommended | status OK and B in the list | (200, "{'status': 'OK', 'message': None, 'weights': {'schedule': 25, 'interests': 15, 'semantic': 60}, 'mat") | PASS | BLOCKED (no production QA account) |
| TC-179 | US-26-AC2 | G-08 | each recommendation carries what is needed to open the profile | id/name fields | (200, True) | PASS | BLOCKED (no production QA account) |
| TC-180 | US-26-AC3 | G-09 | after B changes interests the recommendations are recomputed | result differs from before | (200, True) | PASS | BLOCKED (no production QA account) |
| TC-181 | US-27-AC2 | G-10 | an event on the selected day shows the routine's details | title of the routine in the event | (200, "[{'id': 5, 'routineId': 78, 'title': 'QA gap calendar routine', 'category': 'Morning', 'durationMinutes': 1, 'day': '202") | PASS | BLOCKED (no production QA account) |
| TC-182 | US-27-AC3 | G-11 | editing moves the event and deleting removes it from the calendar | 14:00 shown, then gone | (True, True) | PASS | BLOCKED (no production QA account) |
| TC-183 | US-31-AC1 | G-12 | a post with a photo is published | 200 | (200, "{'id': 5, 'text': 'gap photo post', 'imageUrl': '/posts/5/image', 'isP") | PASS | BLOCKED (no production QA account) |
| TC-184 | US-31-AC1 | G-12b | the photo is served to another signed-in member | 200 | (200, '<70 bytes>') | PASS | BLOCKED (no production QA account) |
| TC-185 | US-32-AC4 | G-13 | B comments on the post | 200 | (200, "{'id': 1, 'postId': 5, 'text': 'gap comment', 'ownedByMe': True, 'auth") | PASS | BLOCKED (no production QA account) |
| TC-186 | US-32-AC4 | G-13b | the comment appears under the post | contains the text | (200, "[{'id': 1, 'postId': 5, 'text': 'gap comment', 'ownedByMe': False, 'authorId': 3") | PASS | BLOCKED (no production QA account) |
| TC-187 | US-39-AC2 | G-14 | private posts, routines and lists of A are not shown to B on A's profile | none of the three private items listed | (200, 200, 200, False, False, False) | PASS | BLOCKED (no production QA account) |
| TC-188 | US-41-AC2 | G-15 | a Halloween routine opens for a visitor and lists its timed activities | 200 and 1+ activities | (200, 200, 7) | PASS | BLOCKED (no production QA account) |
| TC-189 | US-33-AC2 | G-16 | a task over 200 characters is refused | 400 | (400, "{'message': 'A task can be at most 200 characters'}") | PASS | BLOCKED (no production QA account) |
| TC-190 | US-33-AC2 | G-17 | the 101st task is refused (limit 100 per list) | 400 'at most 100' | (200, 400, "{'message': 'A list can hold at most 100 tasks'}") | PASS | BLOCKED (no production QA account) |
| TC-191 | US-36-AC3 | G-18 | a habit that is used in a routine cannot be deleted | 4xx with a reason | (200, 409, "{'message': 'Remove habit from routines first'}") | PASS | BLOCKED (no production QA account) |
| TC-192 | US-07-AC3 | G-19 | a member with too few completed tasks stays at the first level and sees what the next level needs | Starter and a next-level requirement | (200, "{'level': 1, 'name': 'Starter', 'completedActivities': 0, 'levelStartsAt': 0, 'nextLevel': 2, 'nextName': 'Builder', 'nextLevelAt'") | PASS | BLOCKED (no production QA account) |
| TC-193 | US-07-AC2 | G-20 | after 10 completed activities (one after another) the status is upgraded to the next level | level 2 Builder | (completed 10, before {'level': 1, 'name': 'Starter', 'completedActivities': 0, 'l, after {'level': 2, 'name': 'Builder', 'completedActivities': 10, 'levelStartsAt': 10, 'nextLevel': 3, 'nextName': 'C) | PASS | BLOCKED (no production QA account) |
| TC-194 | US-02-AC4 | G-21 | after repeated failed sign-ins the server answers 429 | 401 x10 then 429 | [401, 401, 401, 401, 401, 401, 401, 401, 401, 401, 429, 429] | PASS | BLOCKED (no production QA account) |
| TC-195 | US-06-AC2 | U-01 | a routine without activities, opened by a visitor in Chrome, shows an empty state | a sentence saying there are no habits | page title 'QA empty routine UI'; text 'This routine doesn't have any habits yet.' (owner view shows '0 habits' and an 'Edit habits' action without that sentence) | PASS | BLOCKED (no production QA account) |
| TC-196 | US-43-AC1 | U-02 | the free themes apply to the whole site and are remembered after a reload (Chrome) | data-theme dark / autumn / original with different backgrounds | dark rgb(15,17,27); autumn rgb(250,243,233); original rgb(245,247,251); the choice stored in the browser and applied on reload (set through the stored preference the switch writes, not by clicking the switch) | PASS | BLOCKED (no production QA account) |
| TC-197 | US-45-AC2 | U-03 | a signed-in user sees the create-routine card on the home page (Chrome) | a 'Create routine' control | 2 'Create routine' controls on main.html for a signed-in member; header shows the member name | PASS | BLOCKED (no production QA account) |

Findings worth knowing: only one routine run can be active at a time (so the status-level test runs ten completions one after another); a member cannot like their own routine; the visitor's empty-routine page has an explicit sentence while the owner's page shows `0 habits` and an `Edit habits` action only.

## Week 14 production signed-in run (QA account, TC-198 to TC-233)

Run on **production** on 2026-12-05 with the dedicated account `QA Week14 Tester` (registered by the project owner; credentials kept outside the repository and never printed), deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-signed-in.py` **without** `--allow-public` or `--allow-rewards`. Only synthetic data belonging to the QA account was used. **Not done** (not authorized): making anything public, Rewards operations (daily check-in, purchases), account deletion, administrator actions, any interaction with another member. Results: `evidence/production-qa-signed-in-results-2026-12-05.json`, post-run checks: `evidence/production-qa-post-run-checks.json`. Production result is the last column; staging results are in the sections above and are never mixed in.

| ID | Story | Criterion | Script ID | Original case | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|---|
| TC-198 | US-02 | US-02-AC1 | PQ-01 | TC-07 | sign in with the QA account | 200 and a token | 200 | PASS |
| TC-199 | US-03 | US-03-AC1 | PQ-02 | TC-14 | edit the QA profile | 200 | 200 | PASS |
| TC-200 | US-03 | US-03-AC1 | PQ-03 | TC-14 | profile read back after the save | profession QA tester | QA tester | PASS |
| TC-201 | US-03 | US-03-AC3 | PQ-04 | TC-14 | an empty name is refused | 400 | 400 | PASS |
| TC-202 | US-08 | US-08-AC1 | PQ-05 | TC-26 | create a private routine | 200 | 200 | PASS |
| TC-203 | US-08 | US-08-AC2, US-08-AC3 | PQ-06 | TC-27 | a blank title is refused | 400 | 400 | PASS |
| TC-204 | US-09 | US-09-AC1 | PQ-07.1 | TC-28 | add activity 1 | 200 | 200 | PASS |
| TC-205 | US-09 | US-09-AC1 | PQ-07.2 | TC-28 | add activity 2 | 200 | 200 | PASS |
| TC-206 | US-09 | US-09-AC1 | PQ-08 | TC-28 | both activities are listed | 2 | 2 | PASS |
| TC-207 | US-09 | US-09-AC1 | PQ-09 | TC-28 | edit the routine | 200 | 200 | PASS |
| TC-208 | US-23 | US-23-AC1 | PQ-10 | TC-38 (partial) | a private routine is hidden from a visitor | 404 | 404 | PASS |
| TC-209 | US-20 | US-20-AC1 | PQ-11 | TC-36 | start the routine run | 200 | 200 | PASS |
| TC-210 | US-20 | US-20-AC3 | PQ-12 | TC-36 | completing before the duration is refused | 4xx | 400 | PASS |
| TC-211 | US-20 | US-20-AC1 | PQ-13 | TC-36 | complete after the duration | 200 | 200 | PASS |
| TC-212 | US-20 | US-20-AC2 | PQ-14 | TC-36 | skip the second activity | 200 | 200 | PASS |
| TC-213 | US-20 | US-20-AC2 | PQ-15 | TC-36 | the run shows COMPLETED and SKIPPED | both | {'runId': 17, 'routineId': 83, 'date': '2026-12-05', 'status': 'FINISHED', 'startedAt': '2026-12-05T | PASS |
| TC-214 | US-27 | US-27-AC1 | PQ-16 | TC-16 | add a calendar event | 200 | 200 | PASS |
| TC-215 | US-27 | US-27-AC1 | PQ-17 | TC-16 | the event is listed | contains the routine | 200 | PASS |
| TC-216 | US-15 | - | PQ-18 | TC-32 (partial) | a member cannot like their own routine (product rule; a real like needs a second QA account) | 4xx with a reason | (400, "{'timestamp': '2026-12-05T13:32:39.216957712Z', 'status': 400, 'error'") | PASS |
| TC-217 | US-15 | US-15-AC2 | PQ-19 | TC-32 (partial) | comment on the QA routine (own content only) | 200 | 200 | PASS |
| TC-218 | US-15 | US-15-AC2 | PQ-20 | TC-32 (partial) | an empty comment is refused | 400 | 400 | PASS |
| TC-219 | US-31 | US-31-AC1 | PQ-21 | - | create a private post | 200 | 200 | PASS |
| TC-220 | US-33 | US-33-AC1 | PQ-22 | - | create a private to-do list | 200 | 200 | PASS |
| TC-221 | US-36 | US-36-AC1 | PQ-23 | - | create a library habit | 200 | 200 | PASS |
| TC-222 | US-22 | - | PQ-24 | - | switch reminders on | 200 | 200 | PASS |
| TC-223 | US-38 | US-38-AC1 | PQ-25 | - | assistant quick fill (word patterns, no paid call) | 200 | 200 | PASS |
| TC-224 | US-21 | - | PQ-26 | - | progress readable | 200 | 200 | PASS |
| TC-225 | US-28 | - | PQ-27 | - | Rewards state readable | 200 | (200, "{'enabled': True, 'pointsBalance': 10, 'xpTotal': 0, 'level'") | PASS |
| TC-226 | US-28 | - | PQ-28 | - | Shop readable | 200 with items | (200, 30) | PASS |
| TC-227 | - | - | PQ-29 | TC-38, TC-34 | make public, copy, make private again | - | needs --allow-public (a QA routine is public for a few seconds) | BLOCKED |
| TC-228 | - | - | PQ-32 | TC-41 | daily check-in | - | needs --allow-rewards (changes the QA account's Points) | BLOCKED |
| TC-229 | - | - | PQ-34 | TC-30, TC-32, TC-34 | follow, copy or comment on ANOTHER member's content | - | would affect a real member; needs a second QA account | BLOCKED |
| TC-230 | - | - | PQ-35 | TC-41 | buy a Shop item | - | needs Points beyond a new account's; payment-like; needs explicit authorization or an admin grant | BLOCKED |
| TC-231 | US-29/30 | - | PQ-36 | US-29, US-30 | password reset and e-mail change end to end | - | needs a mailbox controlled by the project owner | BLOCKED |
| TC-232 | US-02 | US-02-AC3 | PQ-37 | TC-13 | sign out | 200/204 | 204 | PASS |
| TC-233 | US-02 | US-02-AC3 | PQ-38 | TC-13 | the token is refused after sign-out | 403 | 403 | PASS |

**Post-run checks (read-only, same account):** all routines, posts, to-do lists and calendar events created by the run were removed (routines are soft-deleted by the application: they disappear from every list but their rows remain); reminders were switched back off. **Two library habits (`QA step 1`, `QA step 2`) remain and cannot be deleted** (409 "Remove habit from routines first"): deleting a routine in the application is a soft delete, so its activities stay linked in the library. The same happens on staging. This is recorded as an observation (Minor, see the issue review), not as a fix. The public routine list (4 routines) and the public site statistics were identical before and after the run. The account's only Rewards record is one `CHECK_IN` of 10 Points created at 13:25:23Z, **before** the run started (not created by the tester; the run made no Rewards operation and created no routine reward). Rewards read endpoints showed `enabled: true`.

## Week 14 production visibility, copy and read-only Rewards run (TC-234 to TC-256)

Run on **production** on 2026-12-05 with the dedicated account `QA Week14 Tester`, deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-visibility.py`. A **new synthetic routine owned by the QA account** was made public for about three seconds, opened as a visitor, copied (the QA account's own routine only), made private again and deleted. The cleanup is guaranteed by a `finally` block that was **proven on staging first**, including a forced failure right after the routine was made public (privacy restored, both routines deleted, public list identical). Rewards were checked with **GET requests only**: no check-in, no Points, no purchase, no write. No other member was followed, liked, rated, commented on or copied; no administrative function was used. Results: `evidence/production-qa-visibility-results-2026-12-05.json`. Production result is the last column; staging results are never mixed in.

| ID | Story | Criterion | Script ID | Original case | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|---|
| TC-234 | US-23 | - | V-01 | TC-38 | create a new synthetic QA routine (private) | 200 and an id | (200, 84) | PASS |
| TC-235 | US-23 | - | V-02 | TC-38 | add one activity | 200 | 200 | PASS |
| TC-236 | US-23 | US-23-AC1 | V-03 | TC-38 | a visitor gets 404 for the private routine | 404 | 404 | PASS |
| TC-237 | US-23 | US-23-AC1 | V-04 | TC-38 | switch the QA routine to public | 200 | 200 | PASS |
| TC-238 | US-23 | US-23-AC1 | V-05 | TC-38 | a visitor can open the public QA routine | 200 | (200, 'QA Week14 visibility safe to ignore 1205194705') | PASS |
| TC-239 | US-23 | US-23-AC1 | V-06 | TC-38 | the public routine appears on the public list | id listed | (200, True) | PASS |
| TC-240 | US-17 | US-17-AC1 | V-07 | TC-34 | copy the QA-owned routine (no other member involved) | 200 and a new id | (200, 85) | PASS |
| TC-241 | US-17 | US-17-AC1 | V-08 | TC-34 | the copy contains the activity | 1 activity | (200, 1) | PASS |
| TC-242 | US-17 | US-17-AC1 | V-09 | TC-34 | the original is unchanged | 1 activity, still public | (200, 1) | PASS |
| TC-243 | US-17 | - | V-10 | TC-34 | the copy is private for visitors (not published by the copy) | 404 | 404 | PASS |
| TC-244 | US-23 | US-23-AC1 | V-11 | TC-38 | switch the QA routine back to private | 200 | 200 | PASS |
| TC-245 | US-23 | US-23-AC1 | V-12 | TC-38 | a visitor gets 404 again | 404 | 404 | PASS |
| TC-246 | US-23 | US-23-AC1 | V-13 | TC-38 | the routine is gone from the public list | id not listed | (200, False) | PASS |
| TC-247 | US-23 | US-23-AC1 | V-14 | TC-38 | the owner can still open the private routine | 200 | 200 | PASS |
| TC-248 | - | - | V-15 | cleanup | a visitor gets 404 for the QA routine and its copy after cleanup | 404 and 404 | (404, 404) | PASS |
| TC-249 | - | - | V-16 | cleanup | the public routine list equals the list before the run | identical | (True, [34, 42, 43, 80]) | PASS |
| TC-250 | - | - | V-17 | cleanup | the QA account has no visibility-test routine left | 0 | 0 | PASS |
| TC-251 | US-28 | - | R-01 | TC-41 (read-only) | Rewards state is readable | 200, enabled, balance, checked-in flag | (200, {'enabled': True, 'pointsBalance': 10, 'xpTotal': 0, 'level': 1, 'checkedInToday': True}) | PASS |
| TC-252 | US-28 | - | R-02 | TC-41 (read-only) | the history is readable and lists the existing check-in only | one CHECK_IN of 10 Points | (200, [('CHECK_IN', 10)]) | PASS |
| TC-253 | US-28 | - | R-03 | TC-41 (read-only) | the balance equals the ledger (10 Points) and is unchanged by this run | 10 | 10 | PASS |
| TC-254 | US-28 | - | R-04 | TC-41 (read-only) | the Shop is readable and nothing is purchasable with 10 Points | 30 items, none affordable | (200, 30, 0) | PASS |
| TC-255 | US-28 | - | R-05 | TC-41 (read-only) | the inventory is readable | 200 | (200, "{'freezes': 0, 'maxFreezes': 2, 'equipped': {}, 'items': [], 'enabled': True, 'a") | PASS |
| TC-256 | US-28 | - | R-06 | TC-41 (read-only) | the streak calendar is readable | 200 | (200, "{'today': '2026-12-05', 'streakCurrent': 0, 'streakBest': 0, 'freezes': 0, 'days") | PASS |

**Verified again from outside the script:** guest requests for both QA routines answered 404; the public routine list was `[34, 42, 43, 80]` before and after; the public site statistics were identical (48 routines, 29 users); the QA account has no routine left; the Rewards ledger still holds only the one CHECK_IN of 10 Points created before the run; the production deployment stayed `042aefdc`.

## Week 14 production social-interaction run (two QA accounts, TC-257 to TC-296)

Run on **production** on 2026-12-05 with the two dedicated accounts `QA Week14 Tester` (A, id 31) and `QA Week14 Tester 2` (B, id 32), deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-social.py`. Only the two QA accounts interacted, on **one new synthetic routine** created by A, public only for the interaction part. The cleanup is guaranteed by a `finally` block that was **proven on staging first**, including a forced failure while follows, a like, comments and a public routine existed. No real member was followed, liked or commented on; no Rewards, Shop, administrative or e-mail operation was performed. Results: `evidence/production-qa-social-results-2026-12-05.json`. Production result is the last column; staging results are never mixed in.

| ID | Story | Criterion | Script ID | Original case | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|---|
| TC-257 | - | - | SO-01 | setup | account A creates one new synthetic private routine | 200 and an id | (200, 86) | PASS |
| TC-258 | - | - | SO-02 | TC-32 | the private routine is hidden from account B | 404 | 404 | PASS |
| TC-259 | - | - | SO-03 | TC-30 | baseline: A has no followers and B follows nobody | 0 / 0 | (0, []) | PASS |
| TC-260 | US-13 | US-13-AC1 | SO-04 | TC-30 | B follows A | 200 | (200, "{'followersCount': 1, 'followingCount': 0, 'isFollowing': Tr") | PASS |
| TC-261 | US-13 | US-13-AC1 | SO-05 | TC-30 | A's follower list contains B and B's following list contains A | both | (True, True) | PASS |
| TC-262 | US-13 | US-13-AC1 | SO-06 | TC-30 | A's follower count on the profile increased by one | 1 | 1 | PASS |
| TC-263 | US-13 | - | SO-07 | TC-30 | following the same member again does not create a second follow | no duplicate (idempotent or refused) | (200, [32]) | PASS |
| TC-264 | US-13 | - | SO-08 | TC-30 | following a non-existent member is refused | 404 | 404 | PASS |
| TC-265 | US-13 | - | SO-09 | TC-30 | a member cannot follow themselves | 4xx and no self-follow | (400, False) | PASS |
| TC-266 | US-13 | - | SO-10 | TC-30 | a visitor cannot follow | 403 | 403 | PASS |
| TC-267 | - | - | SO-11 | setup | account A switches the QA routine to public (for the interaction tests only) | 200 | 200 | PASS |
| TC-268 | US-15 | US-15-AC1 | SO-12 | TC-32 | B likes A's public QA routine | 200 | (200, "{'authorAvatarUrl': None, 'authorName': None, 'aut") | PASS |
| TC-269 | US-15 | US-15-AC1 | SO-13 | TC-32 | the like is listed for B | routine in list | (200, True) | PASS |
| TC-270 | US-15 | US-15-AC1 | SO-14 | TC-32 | the routine's like count is 1 for a visitor | 1 | (200, 1) | PASS |
| TC-271 | US-15 | - | SO-15 | TC-32 | observation: the owner can like their own PUBLIC routine (a private routine could not be liked, see PQ-18) | recorded, no server error | (200, "{'authorAvatarUrl': None, 'authorName': None, 'aut") | PASS |
| TC-272 | US-15 | - | SO-15b | TC-32 | the owner removes their own like again | 200/204 | 204 | PASS |
| TC-273 | US-15 | US-15-AC3 | SO-16 | TC-32 | a visitor cannot like | 403 | 403 | PASS |
| TC-274 | US-15 | US-15-AC2 | SO-17 | TC-32 | B comments on A's public QA routine | 200 and an id | (200, 47) | PASS |
| TC-275 | US-15 | US-15-AC2 | SO-18 | TC-32 | A sees B's comment with the author name | comment listed with its author | (200, True, True) | PASS |
| TC-276 | US-37 | US-37-AC1 | SO-19 | TC-32 | A replies to B's comment | 200 and an id | (200, 48) | PASS |
| TC-277 | US-37 | US-37-AC1 | SO-20 | TC-32 | B sees the reply under the original comment | reply listed | (200, True) | PASS |
| TC-278 | US-37 | US-37-AC2 | SO-21 | TC-32 | A likes B's comment | 200 | (200, "{'commentId': 47, 'likeCount': 1, 'likedByMe': True}") | PASS |
| TC-279 | US-37 | US-37-AC2 | SO-22 | TC-32 | A removes the comment like | 200/204 | 200 | PASS |
| TC-280 | US-15 | US-15-AC2 | SO-23 | TC-32 | an empty comment is refused | 400 | 400 | PASS |
| TC-281 | US-15 | - | SO-24 | TC-32 | a comment over 1,000 characters is refused | 400 | (400, "{'message': 'A comment can be at most 1000 characters'}") | PASS |
| TC-282 | US-15 | US-15-AC3 | SO-25 | TC-32 | a visitor cannot comment | 403 | 403 | PASS |
| TC-283 | US-37 | US-37-AC3 | SO-26 | TC-32 | A (not the author) cannot delete B's comment | 403/404, comment stays | (404, True) | PASS |
| TC-284 | US-15 | US-15-AC1 | SO-27 | TC-32 | B removes the like (unlike) | 200/204 | 204 | PASS |
| TC-285 | US-15 | US-15-AC1 | SO-28 | TC-32 | the like count is 0 again | 0 | (200, 0) | PASS |
| TC-286 | US-37 | - | SO-29 | TC-32 | A deletes their own reply | 200/204 | 204 | PASS |
| TC-287 | US-15 | - | SO-30 | TC-32 | B deletes their own comment | 200/204 | 204 | PASS |
| TC-288 | US-15 | - | SO-31 | TC-32 | neither comment text is shown any more | texts absent | (200, True) | PASS |
| TC-289 | US-13 | US-13-AC2 | SO-32 | TC-30 | B unfollows A | 200/204 | 200 | PASS |
| TC-290 | US-13 | US-13-AC2 | SO-33 | TC-30 | the follower list and the count are back to zero | 0 / 0 / 0 | ([], [], 0) | PASS |
| TC-291 | US-13 | - | SO-34 | TC-30 | unfollowing again (already unfollowed) does not fail badly | no server error | 200 | PASS |
| TC-292 | - | - | SOC-01 | cleanup | a visitor gets 404 for the QA routine after cleanup | 404 | 404 | PASS |
| TC-293 | - | - | SOC-02 | cleanup | the public routine list equals the list before the run | identical | (True, [34, 42, 43, 80]) | PASS |
| TC-294 | - | - | SOC-03 | cleanup | no follow remains in either direction, including a self-follow | all empty | ([], [], [], []) | PASS |
| TC-295 | - | - | SOC-04 | cleanup | neither account has a like left | empty | ([], []) | PASS |
| TC-296 | - | - | SOC-05 | cleanup | neither account owns a routine any more | 0 / 0 | (0, 0) | PASS |

**Verified again from outside the script:** the guest request for the QA routine answered 404; the public routine list was `[34, 42, 43, 80]` before and after; the public site statistics were identical (48 routines, 30 users); neither account follows, is followed by, likes or owns anything; the production deployment stayed `042aefdc`. Each account's Rewards ledger holds exactly one `CHECK_IN` of 10 Points created when its owner first signed in through the website (account A at 13:25:23Z, account B at 15:06:02Z), **before** this run; none of the social actions created a Rewards record. Observations: the owner can like their own **public** routine (a private routine could not be liked, see `PQ-18`); a deleted comment disappears from the page but, as for routines, the application keeps a soft-deleted row.

## Week 14 production Rewards and Shop run (TC-297 to TC-310)

Run on **production** on 2026-12-05 with the dedicated account `QA Week14 Tester` (10 Points, level 1), deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-rewards.py`, after the project owner authorized a purchase test with this account. The cheapest Shop item is **Streak Freeze at 400 Points** (level 1); the account is **390 Points short**. No database balance was changed and no administrative Points were awarded (not authorized); earning the Points legitimately is capped at 70 a day (daily check-in 10 + two routines at 30), about six days. The script therefore sent only requests the server must refuse, and proved afterwards that the balance, XP, ledger and inventory were identical. Results: `evidence/production-qa-rewards-results-2026-12-05.json`. Production result is the last column; automated local evidence is listed separately and is **not** a production result.

| ID | Story | Criterion | Script ID | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|
| TC-297 | US-28 | - | RW-01 | Rewards are on and the balance, level and history are readable | enabled true, balance, level, ledger | (True, 10, 1, [('CHECK_IN', 10, 0, None)]) | PASS |
| TC-298 | US-28 | - | RW-02 | the Shop lists the whole catalogue with server-side prices and levels | 30 items | (30, 'cheapest STREAK_FREEZE 400 Points, level 1') | PASS |
| TC-299 | US-28 | US-28-AC6 | RW-03 | the cheapest item is not purchasable with the current balance and the Shop says why | canPurchase false, NOT_ENOUGH_POINTS | (False, 'NOT_ENOUGH_POINTS', 10, 400) | PASS |
| TC-300 | US-28 | US-28-AC6 | RW-04 | a level-locked item is shown as LOCKED with the XP still needed | LOCKED | ('NEON_FRAME', 3, 'LOCKED', 300) | PASS |
| TC-301 | US-28 | US-28-AC6 | RW-05 | buying the cheapest item with too few Points is refused with the reason | 409 'Not enough Points: ... costs N' | (409, 'Not enough Points: Streak Freeze costs 400') | PASS |
| TC-302 | US-28 | - | RW-06 | repeating the same refused request with the same Idempotency-Key gives the same refusal and charges nothing (a retry is harmless) | 409 again | (409, 'Not enough Points: Streak Freeze costs 400') | PASS |
| TC-303 | US-28 | US-28-AC6 | RW-07 | buying a level-locked item is refused with the required level | 409 'Reach Rewards level N' | (409, 'Reach Rewards level 3 to buy Neon Profile Frame') | PASS |
| TC-304 | US-28 | - | RW-08 | a purchase without an Idempotency-Key is refused | 400 | (400, 'Send an Idempotency-Key header of 8 to 64 letters, digits, - or _') | PASS |
| TC-305 | US-28 | - | RW-09 | a malformed Idempotency-Key (under 8 characters) is refused | 400 | 400 | PASS |
| TC-306 | US-28 | US-28-AC6 | RW-10 | an unknown item code is refused | 404 | 404 | PASS |
| TC-307 | US-28 | US-28-AC6 | RW-11 | a visitor cannot buy | 403 | 403 | PASS |
| TC-308 | US-28 | - | RW-12 | equipping an item the account does not own is refused | 409 'You do not own ...' | (409, 'You do not own Neon Profile Frame') | PASS |
| TC-309 | US-28 | US-28-AC6 | RW-13 | after every refused request nothing changed: same balance, same XP, same ledger, same inventory | identical | (True, True, True, True) | PASS |
| TC-310 | US-28 | - | RW-14 | NOT RUN: a successful purchase, its Points deduction, the purchase record and the inventory entry | one item bought, balance reduced by the price, ledger PURCHASE row, item in the inventory | BLOCKED: 390 Points short; the most that can be earned legitimately is 70 Points a day (check-in 10 + two routines at 30), so about 6 days, or an administrator grant (not authorized) | BLOCKED at that run (superseded by TC-311 to TC-316 after the grant) |

**Verified again from outside the script:** the account still has 10 Points, 0 XP, level 1, one ledger entry (the earlier CHECK_IN of 10 Points) and an empty inventory; the production deployment stayed `042aefdc`.

**Automated evidence for the purchase success path (local, isolated PostgreSQL, not production):** on the code of this repository's `main`, `RewardsRegressionTest` (24), `RewardsShopV2RegressionTest` (8), `RewardsPurchaseConcurrencyRegressionTest` (7), `RewardShopServiceTest` (14), `RewardRulesTest` (7), `RewardServiceTest` (13), `RewardTimeZoneTest` (8), `StreakRulesTest` (4) and `StreakServiceTest` (7): **92 tests, 0 failures, 0 errors, 0 skipped**. They include `aPurchaseSpendsExactlyThePriceAndRecordsIt`, `aPermanentItemIsBoughtOnceAndARepeatedKeyNeverChargesTwice`, `levelAndPointsAreCheckedOnTheServerAndNothingIsChargedWhenRefused`, `equipOnlyOwnedItemsOnePerSlot`, `oneKeySentManyTimesAtOnceBuysOnceAndChargesOnce` and `purchasesCompetingForOneBalanceNeverOverdrawAndStayConsistent`.

**TC-41 is finished:** see TC-311 to TC-316 below. This paragraph described the way to finish it and was done with a project-owner grant of 1000 Points.

## Week 14 production Shop purchase (TC-311 to TC-316)

Run on **production** on 2026-12-05 with `QA Week14 Tester` (id 31), deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-purchase.py`, after the project owner granted **1000 Points** (ledger `ADMIN_GRANT` +1000 at 16:09:42Z) and authorized **exactly one** purchase. Starting state read first: balance **1010** (1000 + the earlier check-in of 10), Streak Freeze **400 Points**, level 1, purchasable, 0 Freezes held, no earlier purchase. Expected final balance 1010 - 400 = **610**. The script uses one Idempotency-Key, replays it once, makes no second purchase, does not equip or consume the item and grants nothing. Results: `evidence/production-qa-purchase-results-2026-12-05.json`.

| ID | Story | Criterion | Script ID | Original case | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|---|
| TC-311 | US-28 | US-28-AC5 | PU-01 | TC-41 | one Streak Freeze is bought with a unique Idempotency-Key | 200 with the purchase result | (200, {'itemCode': 'STREAK_FREEZE', 'replayed': False, 'pointsSpent': 400, 'pointsBalance': 610, 'freezes': 1, 'owned': True, 'transactionId': 91}) | PASS |
| TC-312 | US-28 | US-28-AC5 | PU-02 | TC-41 | exactly 400 Points were deducted | balance 1010 -> 610 | (1010, 610) | PASS |
| TC-313 | US-28 | US-28-AC5 | PU-03 | TC-41 | the ledger holds exactly one new PURCHASE transaction of -400 | 1 new row | (1, [('PURCHASE', -400, 'STREAK_FREEZE')]) | PASS |
| TC-314 | US-28 | US-28-AC5 | PU-04 | TC-41 | the Streak Freeze appears in the inventory (count 0 -> 1) and nothing else was added | freezes 1 | (0, 1, 0, 0) | PASS |
| TC-315 | US-28 | US-28-AC5 | PU-05 | TC-41 | repeating the request with the same Idempotency-Key returns the first result and charges nothing | balance, ledger and freezes unchanged | (200, True, True, True) | PASS |
| TC-316 | US-28 | US-28-AC5 | PU-06 | TC-41 | no second purchase and no extra deduction: final state | balance 610, one PURCHASE, one Freeze | (610, 1, 1) | PASS |

**Verified again from outside the script:** balance **610**, XP 0; ledger `PURCHASE -400 STREAK_FREEZE` (16:11:11Z), `ADMIN_GRANT +1000`, `CHECK_IN +10`; Streak Freezes held 1 of 2; no other item; nothing equipped; the production deployment stayed `042aefdc`. Automated evidence for the same behaviour (local, not production): 92 Rewards tests pass, including `aPurchaseSpendsExactlyThePriceAndRecordsIt` and `aPermanentItemIsBoughtOnceAndARepeatedKeyNeverChargesTwice`. Remaining state of the QA account: 610 Points and one Streak Freeze (not consumed). Observation: the replay answered with the stored first result (`replayed: true` in the service contract) instead of an error.

## Week 14 production Rewards rules run: three gap-closing checks (TC-317 to TC-328)

Run on **production** on 2026-12-05 with the dedicated account `QA Week14 Tester 2` (id 32), deployment `042aefdc` (commit `a69a8e2`), script `evidence/production-qa-rewards-rules.py`, to close three acceptance criteria that had no manual test: **US-28-AC2** (second daily check-in), **US-43-AC2** (premium theme not owned) and **US-28-AC1** (a fully completed planned routine earns Points and XP). Own data of the QA account only; no purchase, no grant, no administrator or e-mail operation, nothing for another member. The routine and its calendar entry were synthetic, private and deleted afterwards (cleanup in a `finally` block). **The Points and XP earned in RR-10 are real and stay on the account** (+30 Points, +30 XP); they cannot be taken back. Results: `evidence/production-qa-rewards-rules-results-2026-12-05.json`.

| ID | Story | Criterion | Script ID | What was checked | Expected | Actual on production | Production |
|---|---|---|---|---|---|---|---|
| TC-317 | US-28 | US-28-AC2 | RR-01 | a second daily check-in on the same day adds nothing | no Points, no new ledger row | (200, {'granted': False, 'pointsAwarded': 0, 'pointsBalance': 1010}, 'rows 2 -> 2') | PASS |
| TC-318 | US-28 | US-28-AC2 | RR-02 | the first check-in of the day exists exactly once in the history | one CHECK_IN of 10 Points today | 1 | PASS |
| TC-319 | US-43 | US-43-AC2 | RR-03 | a premium theme that is not owned is locked and not purchasable in the Shop | owned false, canPurchase false | ('AURORA_THEME', False, False, 'LOCKED') | PASS |
| TC-320 | US-43 | US-43-AC2 | RR-04 | equipping the premium theme that is not owned is refused | 409 'You do not own ...' | (409, 'You do not own Aurora Theme') | PASS |
| TC-321 | US-43 | US-43-AC2 | RR-05 | buying it is refused too (level and Points too low), so the theme cannot be reached without owning it | 409 | (409, 'Reach Rewards level 10 to buy Aurora Theme') | PASS |
| TC-322 | US-43 | US-43-AC2 | RR-06 | no active premium theme is offered to the account and nothing changed | activeTheme null, balance and ledger unchanged | (None, True, True, True) | PASS |
| TC-323 | US-28 | US-28-AC1 | RR-07 | create one private synthetic routine with one 1-minute activity | 200 | 200 | PASS |
| TC-324 | US-28 | US-28-AC1 | RR-08 | the routine is planned for today (calendar entry) and has one activity | 200, one activity | (200, 1) | PASS |
| TC-325 | US-28 | US-28-AC1 | RR-09 | the planned routine is fully completed (1 of 1 activities) | 200 | 200 | PASS |
| TC-326 | US-28 | US-28-AC1 | RR-10 | Points and XP are added when the day's progress is saved | +30 Points and +30 XP (80% milestone 15/15 + 100% milestone 15/15) | (30, 30) | PASS |
| TC-327 | US-28 | US-28-AC1 | RR-11 | the entries appear in the Rewards history | new earning rows | [('ROUTINE_100', 15, 15), ('ROUTINE_80', 15, 15)] | PASS |
| TC-328 | US-28 | US-28-AC1 | RR-12 | the level is computed from the XP (level 2 starts at 100 XP) | level 1 for 30 XP | (1, 30) | PASS |

**Verified again from outside the script:** account B holds 1040 Points and 30 XP (level 1), has no routine and no calendar entry, the public routine list is still `[34, 42, 43, 80]`, account A is unchanged (610 Points, 1 Streak Freeze), the production deployment stayed `042aefdc`. **Observations:** (1) the second check-in is answered with HTTP 200 and `granted: false`, `pointsAwarded: 0` (the endpoint is documented as safe to call on every visit), not with an error: the criterion's word "refused" is met in effect (no Points, no new history row), not as an error status. (2) After the routine was completed the Smart Streak read 1 (best 1) and the day counted as scheduled; this is only the first step of US-28-AC3, whose consecutive-day and rest-day parts need several calendar days and stay untested. (3) **Account B received an owner grant of 1000 Points (`ADMIN_GRANT` at 16:06:46Z, 3 minutes before account A's at 16:09:42Z) after the social run; the earlier statement that B's only Rewards record was one CHECK_IN was true at the time of that run.** This work did not make or request any grant.

## Counts (48 cases, production table)

| Result | Count |
|---|---|
| PASS on production (first run, `1fbd518`) | 29 |
| Unblocked and PASS on production on 2026-12-05 (QA runs: TC-02 owner-executed, TC-07, 13, 14, 16, 26, 28, 36; then TC-34 and TC-38 with limited scope; then TC-30 and TC-32 with two QA accounts; then TC-41 with one authorized purchase) | 13 |
| PASS on staging only (TC-17, 29, 33, 37, 39) | 5 |
| FAIL at the first run, now PASS on production and on staging | 1 (TC-10, Minor; Issue #12 closed by PR #13 here; production repository PR #1, deployment `042aefdc`). The historical FAIL is kept in the row |
| BLOCKED on production at the Week 13 run | 13 (TC-02, 07, 13, 14, 16, 26, 28, 30, 32, 34, 36, 38, 41) |
| **Still BLOCKED on production after the QA runs** | **0** (TC-41 was BLOCKED at the Week 13 run and is now PASS after one authorized purchase) |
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

To close the 13 production rows: provide a dedicated production QA account in a file outside the repository, and a cleanup plan (an account with activity cannot be deleted by its owner; an administrator must remove it). **Update 2026-12-05:** the account was created and 8 of the 13 rows were run on production; see the section "Week 14 production signed-in run" and the remaining 5 BLOCKED rows.

## Totals after Week 14

| Environment | PASS | FAIL | BLOCKED | NOT RUN |
|---|---|---|---|---|
| Production (48 cases): first run `1fbd518`, TC-10 retest and QA-account runs on `042aefdc` | 43 (29 + TC-10 + 13 unblocked; +5 PASS on staging only) | 0 now (TC-10 was FAIL at the first run) | 0 | 0 |
| Production, Week 14 read-only checks (21, GET only, `042aefdc`) | 21 | 0 | 0 | 0 |
| Staging, Week 13 signed-in suite (`c927eb8`) | 47 | 0 | 0 | 0 |
| Staging, Week 14 stories (100 checks, `c927eb8`) | 100 | 0 | 0 | 0 |
| Staging, Week 14 gap-closing checks (28, TC-170 to TC-197, `main`) | 28 | 0 | 0 | 0 |
| Production, signed-in QA-account run (36 rows, TC-198 to TC-233, no optional flags) | 31 | 0 | 5 (not authorized in that run: public toggle and copy, check-in, other members, purchase, mail; the public toggle and copy were run afterwards, see the next row) | 0 |
| Production, visibility + copy (QA-owned routine) + read-only Rewards (23 rows, TC-234 to TC-256) | 23 | 0 | 0 | 0 |
| Production, social interactions between two QA accounts (40 rows, TC-257 to TC-296) | 40 | 0 | 0 | 0 |
| Production, Rewards and Shop refusals and retry safety (14 rows, TC-297 to TC-310; the purchase row was BLOCKED then) | 13 | 0 | 1 | 0 |
| Production, one authorized Shop purchase and its replay (6 rows, TC-311 to TC-316) | 6 | 0 | 0 | 0 |
| Production, Rewards rules closing three gaps (12 rows, TC-317 to TC-328) | 12 | 0 | 0 | 0 |
| Production, the other Week 14 staging story cases (TC-49 to TC-197) | 0 | 0 | not run on production (admin, mail, Rewards flags, other members, or no need to repeat) | most |
