# Milestone 3 defense: quality evidence and prepared answers

Everything here is verified against the repository, GitHub and the running services on **2026-12-05**. Production and staging results are never mixed. Where something is missing the page says so.

## 1. Quality evidence at a glance

| Area | Number | Where |
|---|---|---|
| User stories | 47 (45 Done, 1 Partial, 1 Deferred); the original 28 plus 19 added in Week 14 | [SRS.md](../SRS.md) |
| Acceptance criteria | 140, numbered `US-nn-ACm` | [SRS.md](../SRS.md), [Traceability_Table.md](../Traceability_Table.md) |
| Criteria with at least one manual test case | 117 of 140 (the rest are recorded limitations) | [Traceability_Table.md](../Traceability_Table.md), [coverage-gap-closure.md](../qa/coverage-gap-closure.md) |
| Test cases in the table | 197 (TC-01 to TC-197) | [test-cases.md](../qa/test-cases.md) |
| Automated tests | 1,210 run, 0 failed, 0 errors, 2 skipped (live AI service) | `src/test/java`, 76 classes, plus 38 browser checks in `src/test/e2e` |
| GitHub Issues | 1 ever opened (#12, Minor, closed); no Critical or Major open | [Issue #12](https://github.com/DDulat5SD/Copy-my-life/issues/12) |

### Manual results by environment
| Environment | PASS | FAIL | BLOCKED | NOT RUN |
|---|---|---|---|---|
| **Production**, Week 13 table (48 cases, first run `1fbd518`; TC-10 and the QA-account run on `042aefdc`) | 43 (29 + TC-10 + 13 unblocked) | 0 now (TC-10 FAIL at the first run, kept in the table) | 0 | 0 |
| **Production**, 21 read-only guest checks (`042aefdc`) | 21 | 0 | 0 | 0 |
| **Production**, signed-in QA-account run (36 steps, TC-198 to TC-233, own data only, no optional flags) | 31 | 0 | 5 (not authorized in that run) | 0 |
| **Production**, visibility, copy of a QA-owned routine and read-only Rewards (23 steps, TC-234 to TC-256) | 23 | 0 | 0 | 0 |
| **Production**, follow, like, comment, reply and removal between two QA accounts (40 steps, TC-257 to TC-296) | 40 | 0 | 0 | 0 |
| **Production**, Rewards and Shop refusals and retry safety (14 steps, TC-297 to TC-310; the purchase row was BLOCKED then) | 13 | 0 | 1 | 0 |
| **Production**, one authorized Streak Freeze purchase and its same-key replay (6 steps, TC-311 to TC-316) | 6 | 0 | 0 | 0 |
| **Production**, Rewards rules closing three criteria: second check-in, unowned premium theme, completed planned routine (12 steps, TC-317 to TC-328) | 12 | 0 | 0 | 0 |
| **Staging**, first signed-in suite (`c927eb8`) | 47 | 0 | 0 | 0 |
| **Staging**, Week 14 story checks | 100 | 0 | 0 | 0 |
| **Staging**, gap-closing checks and Chrome checks (TC-170 to TC-197) | 28 | 0 | 0 | 0 |
| Original Week 10 table (production, Week 10) | 15 cases, all marked PASS on the PDF | - | - | only the first pages could be transcribed: [week10-original-test-cases.md](../qa/week10-original-test-cases.md) |

No original production case is BLOCKED any more. TC-41 was BLOCKED until the project owner granted 1000 Points to the QA account and authorized one purchase; then one Streak Freeze was bought (1010 -> 610 Points, exactly one PURCHASE row of -400, one Freeze in the inventory, a same-key replay changed nothing). The BLOCKED history is kept in the table. TC-34 copy and TC-38 visibility are PASS with limited scope (a QA-owned routine and a guest visitor); TC-30 follow and TC-32 likes and comments are PASS between two dedicated QA accounts. Five cases (TC-17, 29, 33, 37, 39: guest write protection) passed only on **staging**, because no unauthenticated write request is sent to production. They are counted as staging passes, not production passes.

### Evidence files
`docs/qa/evidence/`: `production-api-tests.py` and results, `production-readonly-checks.py` and results (21 checks), `staging-auth-tests.py` (47), `staging-week14-tests.py` and `staging-week14-guest-checks.py` (100), `staging-gap-tests.py` and `staging-status-level.py`, and `production-qa-signed-in.py`, the safe runner for the signed-in production run ([runbook](../qa/production-qa-runbook.md)), validated on staging (36 PASS, 0 FAIL, 3 BLOCKED by design). Also `production-qa-visibility.py` (public/private and copy of a QA-owned routine) and `production-qa-social.py` (follow, like, comment between two QA accounts), both with a `finally` cleanup that was proven on staging with a forced failure.

## 2. Defect tracking story: TC-10 (use as the one bug "from report to fix")
| Step | Evidence |
|---|---|
| Found | Week 13 production run: after a wrong password, an empty submit kept the old error beside the field errors (TC-10 FAIL, Minor) |
| Reported | Issue #12 `[Minor] Login keeps stale error after empty submit`, label `bug` |
| Fixed | 4 lines in `src/main/resources/static/login.html` and `Week13FreezeFixesStaticTest` (fails without the fix); PR #13 merged `c927eb8` |
| Staging retest | deployment `b1a2245f`: TC-10 PASS in Chrome; 47/47 signed-in checks |
| Production | production repo PR #1, merge `a69a8e2`; Railway deployment `042aefdc` SUCCESS, 7.2 s start, 0 errors, no data writes |
| Production retest | TC-10 PASS in Chrome; 94 of 94 static files equal the repository; 21 read-only checks PASS |
| Honest gaps | the Issue has no severity label yet (repo has none); PRs have no recorded GitHub review |
| Observation from the production run | deleting a routine is a soft delete, so its activities stay in the habit library and cannot be deleted (409); recorded as a Minor observation, not fixed |

## 3. Prepared questions and answers

**Java and Spring Boot.** Java 21 and Spring Boot 4.1: Spring MVC controllers (38 classes, 210 mappings) call services, services call Spring Data JPA repositories. The frontend is plain HTML, CSS and JavaScript served from `src/main/resources/static`; there is no separate frontend build. Validation and business rules are in the services (for example 2,000 characters per post, 100 tasks per list, ratings 1 to 5).

**PostgreSQL and JPA.** PostgreSQL 18; 40 entities map to 40 tables with 68 foreign keys (generated in [ERD_CURRENT.md](../ERD_CURRENT.md)). Hibernate creates and updates the schema at start (`ddl-auto=update`); constraints Hibernate cannot express are added by startup code or by reviewed SQL in `db/manual`. A case-insensitive unique index on `lower(email)` protects against duplicate accounts. The original ERD image shows 13 tables and is outdated.

**Authentication and security.** Passwords are stored with BCrypt. Sign-in returns a JWT; the API is stateless (CSRF disabled because the token travels in a header, not a cookie); logging out revokes the token; each user has a token version. `/admin-api/**` needs the ADMIN role. Rate limits: 30 sign-in requests per address per 5 minutes, 10 failed sign-ins per e-mail per 15 minutes (verified: the 11th answers HTTP 429), 10 registrations per address per hour. Responses carry HSTS, frame, nosniff, referrer and permissions headers; the Content-Security-Policy is **report-only** for now (honest limitation). User text is escaped in the pages.

**Railway deployment.** One Railway project with two environments, each with its own backend, AI service, PostgreSQL database and secrets. Staging deploys from this repository's `main`. Production deploys from `Elsico12/CopyMyLife` `main` (trigger without a CI gate), running the same application source except 12 intentional files ([BASELINE_SYNC.md](../BASELINE_SYNC.md)). Secrets are Railway variables, never in Git.

**Production versus staging.** Separate databases and secrets; staging has mail disabled and the Rewards flags off, production has Rewards on. Signed-in QA ran on staging with throwaway accounts; production got read-only checks plus the Week 13 guest cases. We never count one environment's result for the other.

**Manual and automated testing.** Automated: 1,210 JUnit tests against a real PostgreSQL plus Chrome-driven checks, run before every release and on demand. Manual: the table in `docs/qa/test-cases.md`, written from the acceptance criteria, rerun on production where safe. Automated tests map to stories at class level; manual cases map to individual criteria.

**CI/CD and GitHub workflows.** One workflow, `release.yml`, runs on tags `vMAJOR.MINOR.PATCH`: it checks the tag is on `main`, runs the backend tests on a PostgreSQL 18 service (failing if a test class was skipped), runs the AI tests when `ai/` changed, then deploys with the Railway CLI and smoke-tests. **Until 2026-12-06 there was no CI on pull requests** (it had been removed); `pr-checks.yml` now runs a focused subset on every pull request (see `docs/operations/CI.md`; first GitHub run pending), and production currently deploys from the other repository's branch, not from this workflow. A Beta tag such as `v0.9.2-beta` deploys nothing.

**SRS and acceptance criteria.** 47 stories in the standard format with Given/When/Then criteria; status is Done, Partial or Deferred (45/1/1) and is kept apart from QA status; the traceability matrix links each story to its evidence and tests.

**Known limitations (say them first).** Signed-in production coverage is strong but not complete (QA-account runs passed 125 steps; mail, administrator and further Rewards cases were not run); original Milestone 2 Charter and tier not available (the Charter page is project-derived); US-29 to US-46 are outside the documented SRS and not claimed as agreed scope; video posts not implemented; Halloween cover images removed; mail flows and admin functions not exercised end to end on production (the Shop purchase was verified once with one item); no recorded GitHub reviews (0 reviews on 21 PRs); only the `Minor` label exists (no Critical or Major issue exists); Chrome only; the CSP is report-only.

**Original Milestone 2 scope.** The team does not have the original Milestone 2 Charter or an assigned-tier document, so [CHARTER.md](../CHARTER.md) is project-derived from the SRS and the test evidence. We do not claim a tier, instructor approval or approved scope changes. The SRS's 28 original stories are implemented; the later stories (US-29 to US-47) are listed separately and are not presented as agreed requirements.

**Who answers what (suggested).** Backend, security and database: backend developer. Pages, themes and UI checks: frontend developers and designer. Tests, issues, evidence: QA owner. Branches, PRs, freeze, release, README: project manager.

## 4. What could reduce the Milestone 3 score (be ready)
1. Production signed-in coverage is strong for the Must-have flows (125 steps across the QA-account runs) but not complete: mail and administrator cases were not run, interaction with real members was avoided by design, copy and visibility were tested on QA-owned routines only, and the Shop purchase was verified once (one item, one account).
2. The Charter page is project-derived: the original Charter and the tier are not available, so "Case Delivery vs Charter" can only be judged against the team's own SRS criteria.
3. PR history shows one account (`Elsico12`) opening 20 of 21 PRs and merging them, with **0 recorded reviews** (GitHub API, 2026-12-05); `surgern32` has 30 commits and `DDulat5SD` 14 but opened no PR, and PR #2 (`Add Zamanbek role description`) is still open. The rubric asks for reviewed PRs from every member.
3a. **19 of 140 acceptance criteria have no manual test case** (listed with reasons in [the traceability matrix](../Traceability_Table.md) and [coverage-gap-closure.md](../qa/coverage-gap-closure.md)); the rubric asks that the table covers every criterion. Say so before being asked.
4. Features outside the documented scope do not count towards "Case Delivery vs Charter".
5. A defect found live that the table did not declare lowers Beta Stability: rehearse the demo on production first.
