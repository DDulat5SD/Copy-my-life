# Week 13 issue review

Date: 2026-12-05 · Production commit: `a69a8e2` (deployment `042aefdc`; first QA run on `1fbd518`) · Team `main`: tested at `c927eb8` (staging deployment `b1a2245f`) · Assignment: sort every open issue into **Fix now** or **Accepted known limitation**; no open Critical; no Major without a written decision.

## 0. Corrections and verified state on 2026-12-05 (Week 14 audit)

Section 1 below is the state when it was first written (before PR #10) and is kept for history. Verified against the GitHub API and Railway on 2026-12-05:

| Item | Verified state |
|---|---|
| Issues in `DDulat5SD/Copy-my-life` | **1**: #12 `[Minor] Login keeps stale error after empty submit`, **closed** 2026-12-05 09:16:46Z by merge commit `c927eb8` of **PR #13** (`Closes #12`). Its only label is `bug`. |
| Severity and area labels | **Update 2026-12-05 (Milestone 3 audit, GitHub API): the `Minor` label now exists and Issue #12 carries `bug` and `Minor` (applied 13:18:39Z by `Elsico12`). `Critical`, `Major` and the area labels do not exist, because no issue needs them.** Earlier state, kept as history: **Missing.** The Week 10 convention needs a severity label (`Critical`/`Major`/`Minor`) and an area label (`frontend`/`backend`/`auth`). The repository has no such labels (existing: accessibility, bug, documentation, duplicate, enhancement, good first issue, help wanted, invalid, question, wontfix). The title carries `[Minor]`. **Status re-checked 2026-12-05 (final pass): the labels still do not exist and #12 still has only `bug`** (GitHub API: 10 default labels). The label could not be applied because Claude has no repository write access. **Exact steps (a repository admin):** GitHub, `DDulat5SD/Copy-my-life`, **Issues**, **Labels**, **New label**: create `Critical` (red `#B60205`), `Major` (orange `#D93F0B`), `Minor` (yellow `#FBCA04`), `frontend` (blue `#1D76DB`), `backend` (blue `#0E8A16`), `auth` (purple `#5319E7`); open Issue #12, **Labels** gear, tick `Minor` and `frontend` (keep `bug`). The link to the fix is already recorded by GitHub (closed by merge `c927eb8`, PR #13 says `Closes #12`). Suggested closing comment for #12: *"Fixed in PR #13 (staging, deployment b1a2245f) and in production by Elsico12/CopyMyLife PR #1 (merge a69a8e2, deployment 042aefdc). TC-10 retested PASS on staging and production on 2026-12-05. Evidence: docs/qa/test-cases.md."* |
| PR #10 (baseline synchronisation) | Merged 2026-12-05 08:31:42Z as `c905736`. Opened and merged by `Elsico12`. |
| PR #11 (Week 13 docs) | Merged 08:55:31Z as `038befe`. Opened and merged by `Elsico12`. |
| PR #13 (login fix) | Merged 09:16:44Z as `c927eb8`. Opened and merged by `Elsico12`. |
| PR #14 (Week 13 retest and notes) | Merged 09:46:35Z as `a26bd08`. Opened and merged by `Elsico12`. |
| Reviews | **GitHub records no review and no comment on PRs #10, #11, #13 or #14.** The project owner reported that the team approved the synchronisation and the freeze; that approval happened outside GitHub and is not verifiable from the repository. The freeze rule "every fix needs a review by another member" is therefore **not evidenced in GitHub** for these PRs. |
| Production vs this repository | **Updated 2026-12-05:** production runs `Elsico12/CopyMyLife` `a69a8e2` (deployment `042aefdc`, SUCCESS); staging runs this repository's `main`. The two application sources are identical except 12 intentional files (verified by file comparison, 568 identical). The sign-in fix (PR #13 here, PR #1 there) is now on both. |
| Published releases | `v0.9.0` (pre-release, 2026-11-21) and `v0.9.2-beta` (pre-release). The tag `v0.9.1-beta` exists without a release and was not moved. |
| Issues in the private `Elsico12/CopyMyLife` | Not readable without a token: **NOT VERIFIED**. |

## 1. What GitHub said when this file was first written (before PR #10; historical)

| Repository | Issues | Pull requests | Result |
|---|---|---|---|
| `DDulat5SD/Copy-my-life` (team repo, public) | **0 issues ever opened** | 9 (8 closed, #2 open) | Nothing to classify. Open PR #2 "Add Zamanbek role description" is a documentation PR from September, not an issue. |
| `Elsico12/CopyMyLife` (private; production deploys from it) | **NOT VERIFIED** | NOT VERIFIED | The repository is private and no GitHub credential is available to Claude, so its Issues could not be read. Someone with access must confirm the count (Issues tab, filter `is:open`). |

No Issue numbers are invented below. Rows that are not GitHub Issues say so.

## 2. Defects and limitations known today (not GitHub Issues)

Severity uses the Week 10 definitions (Critical: a Must-have flow cannot be completed, data is lost, or the app crashes; Major: wrong results or confusing enough to need help; Minor: cosmetic or rare).

| # | Item | Severity | Decision | Reason and evidence |
|---|---|---|---|---|
| K-1 | Sign-in keeps the old "Invalid email or password" next to new field errors after an empty submit (TC-10) | Minor | **Fixed** (staging and production) | GitHub Issue #12 (closed) fixed by PR #13 (`e4b02f0`, merge `c927eb8`) in this repository; on production by the identical change `0b6f321` in `Elsico12/CopyMyLife` (PR #1, merge `a69a8e2`, deployment `042aefdc`). Retested PASS on staging (`b1a2245f`) and on production (2026-12-05); production static files equal this repository's. |
| K-2 | Admin sign-in subtitle contrast 3.92:1 | Minor | **Fixed and deployed** | Commit `1fbd518` (5.4:1), live on production, checked in Chrome. |
| K-3 | The 11 QA2 findings (2 P2, 9 P3) | P2/P3 | **Fixed and deployed** | Commits c6f13c5 to 1fbd518; QA2 reports. Direct commits, not reviewed PRs (see section 3). |
| K-4 | A member can rate their own routine (QA2-002) | Minor | **Accepted known limitation** | Product decision by the project owner on 2026-12-04: rule unchanged. |
| K-5 | No screen to change e-mail address | Minor | **Accepted** | Owner decision 2026-12-04; not in the Must-have stories. |
| K-6 | 30 routine images hosted on `i.ibb.co.com`; the Halloween covers (team repo) | Minor | **Accepted** | Owner decision 2026-12-04: left as they are. External image host could go down; letter placeholders appear then. |
| K-7 | Video posts unsupported (images to 5 MB), NFR-03 | Minor | **Accepted** | Out of scope in the SRS. |
| K-8 | Performance and usability targets (NFR-01, -02, -06) not measured formally | Minor | **Accepted** | Documented; no defect observed. |
| K-9 | Firefox and Safari not tested; Chrome only | Minor | **Accepted** | Only Chrome was available for every audit. |
| K-10 | Two live-AI integration tests skipped (need the private AI service) | Minor | **Accepted** | The AI service has its own pytest suite; production calls are private and paid, not exercised. |
| K-11 | `AI_MATCHING_TOKEN` was exposed once in a transcript | Security hygiene | **Fix after Beta (separate task)** | The AI service has no public domain, so exposure is low; rotation is a separate Railway operation that redeploys both services. **Owner action.** |
| K-12 | Staging belongs to the team repo and was not aligned with production | Process | **Resolved** | PR #10 (baseline synchronisation, approved by the team) was merged; staging redeployed `c905736` (`fc538d7e`, SUCCESS) and passes 47 of 47 signed-in checks. See `docs/BASELINE_SYNC.md`. |
| K-13 | Signed-in manual tests not run on production | Process | **Closed** | Dedicated QA accounts were used on 2026-12-05: all 13 BLOCKED cases are now PASS on production (TC-34 and TC-38 with limited scope: QA-owned routine, guest visitor; TC-30 and TC-32 between two QA accounts; TC-41 after one authorized Streak Freeze purchase with an owner grant of 1000 Points, TC-311 to TC-316). The BLOCKED history stays in test-cases.md. |
| K-16 | Deleting a routine is a soft delete: its activities stay in the habit library and cannot be deleted afterwards (409 "Remove habit from routines first") although no routine uses them | Minor (observation, not a GitHub Issue) | **Accepted for now; candidate Issue** | Seen on production (two QA habits) and on staging. Cause: `RoutineService.deleteRoutine` sets `deleted=true` and the routine activities stay active, so `HabitLibraryService.delete` refuses. No data loss. A fix is outside the freeze unless logged as an Issue. |

**Critical open: 0. Major open: 0** (none found in the production run, the staging run or the audits).

| K-14 | Rewards and the Shop cannot be exercised on staging: `APP_REWARDS_ENABLED` and `APP_REWARDS_ADMIN_GRANTS_ENABLED` are not set there | Minor (test setup) | **Decision needed from an owner** | Setting both to `true` on `CopyMyLife-staging` is a staging-only change; without it the Rewards 2.0 and Shop retest on staging is BLOCKED. Covered by 1,210 automated tests and by production's own checks. |
| K-15 | No signed-in administrator exists on staging | Minor (test setup) | **Accepted** | Admin pages and API were checked as a guest (refused); admin behaviour is covered by the automated tests. |

## 3. Process honesty

QA2 fixes and the Rewards releases were committed directly to `main` of `Elsico12/CopyMyLife` and deployed by its Railway trigger. They were not reviewed pull requests, so they do not satisfy "every fix needs a PR and a review". The only reviewable work from this freeze is K-1, which has not yet been pushed.

## 4. Repositories and staging are out of step

- Production deploys from `Elsico12/CopyMyLife` `main` (Railway trigger `654be313`, no CI). Production ran `1fbd518` when this section was written and now runs `a69a8e2`.
- The team repo `DDulat5SD/Copy-my-life` `main` (`864da75`) holds the Week 11 to 13 documents, its own staging deployment, and the pre-release `v0.9.0` (published 2026-11-21). Its code is far behind production: 235 files differ in `src/` and `pom.xml`, 111 exist only in production (Rewards, Shop, QA2 and later work).
- Therefore a Beta tag on the team repo would not describe what production runs, and a retest on the current staging would not test production's code. **Decision (project owner, 2026-12-05): the Beta is tagged in this repository.** PR #10 synchronised the source with production's `1fbd518` and was merged; staging was retested; the tag `v0.9.1-beta` was created on `c905736`. After the sign-in fix (PR #13) a new tag `v0.9.2-beta` was created on `c927eb8`; `v0.9.1-beta` is left where it is.
