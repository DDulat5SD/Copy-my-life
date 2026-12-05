# Week 13 issue review

Date: 2026-12-05 · Production commit: `1fbd518` · Team `main` after PR #10: `c905736` (staging deployment `fc538d7e`) · Assignment: sort every open issue into **Fix now** or **Accepted known limitation**; no open Critical; no Major without a written decision.

## 1. What GitHub says (checked 2026-12-05 through the public API)

| Repository | Issues | Pull requests | Result |
|---|---|---|---|
| `DDulat5SD/Copy-my-life` (team repo, public) | **0 issues ever opened** | 9 (8 closed, #2 open) | Nothing to classify. Open PR #2 "Add Zamanbek role description" is a documentation PR from September, not an issue. |
| `Elsico12/CopyMyLife` (private; production deploys from it) | **NOT VERIFIED** | NOT VERIFIED | The repository is private and no GitHub credential is available to Claude, so its Issues could not be read. Someone with access must confirm the count (Issues tab, filter `is:open`). |

No Issue numbers are invented below. Rows that are not GitHub Issues say so.

## 2. Defects and limitations known today (not GitHub Issues)

Severity uses the Week 10 definitions (Critical: a Must-have flow cannot be completed, data is lost, or the app crashes; Major: wrong results or confusing enough to need help; Minor: cosmetic or rare).

| # | Item | Severity | Decision | Reason and evidence |
|---|---|---|---|---|
| K-1 | Sign-in keeps the old "Invalid email or password" next to new field errors after an empty submit (TC-10) | Minor | **Fix now** | One-line fix in this repository: branch `fix/login-stale-error-banner`, commit `e4b02f0`, with a test that fails without it. **Open steps (need a person with GitHub access):** create the Issue (text in the Week 13 hand-off), open and review the PR so it says `Closes #<Issue>`, merge, then retest on staging. Not deployed to production. |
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
| K-13 | Signed-in manual tests not run on production | Process | **Blocked (documented)** | Needs a dedicated production QA account. 13 of 48 rows. The same cases pass on staging (47 of 47). |

**Critical open: 0. Major open: 0** (none found in the production run, the staging run or the audits).

| K-14 | Rewards and the Shop cannot be exercised on staging: `APP_REWARDS_ENABLED` and `APP_REWARDS_ADMIN_GRANTS_ENABLED` are not set there | Minor (test setup) | **Decision needed from an owner** | Setting both to `true` on `CopyMyLife-staging` is a staging-only change; without it the Rewards 2.0 and Shop retest on staging is BLOCKED. Covered by 1,210 automated tests and by production's own checks. |
| K-15 | No signed-in administrator exists on staging | Minor (test setup) | **Accepted** | Admin pages and API were checked as a guest (refused); admin behaviour is covered by the automated tests. |

## 3. Process honesty

QA2 fixes and the Rewards releases were committed directly to `main` of `Elsico12/CopyMyLife` and deployed by its Railway trigger. They were not reviewed pull requests, so they do not satisfy "every fix needs a PR and a review". The only reviewable work from this freeze is K-1, which has not yet been pushed.

## 4. Repositories and staging are out of step

- Production deploys from `Elsico12/CopyMyLife` `main` (Railway trigger `654be313`, no CI). Production runs `1fbd518`.
- The team repo `DDulat5SD/Copy-my-life` `main` (`864da75`) holds the Week 11 to 13 documents, its own staging deployment, and the pre-release `v0.9.0` (published 2026-11-21). Its code is far behind production: 235 files differ in `src/` and `pom.xml`, 111 exist only in production (Rewards, Shop, QA2 and later work).
- Therefore a Beta tag on the team repo would not describe what production runs, and a retest on the current staging would not test production's code. **Decision (project owner, 2026-12-05): the Beta is tagged in this repository.** PR #10 synchronised the source with production's `1fbd518` and was merged; staging was retested; the tag `v0.9.1-beta` was then created on `c905736`.
