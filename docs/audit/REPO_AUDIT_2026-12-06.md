# Repository, database and documentation audit, 2026-12-06

> **Status update 2026-12-06 (final cleanup, branch `cleanup/repository-structure-2026-12-06`).** The report below is kept as written. Since then: **F-03** (Rewards script order) fixed and **F-04/F-10** documented by the [database safety audit](DATABASE_SAFETY_2026-12-06.md); **F-12** partly addressed by the pull-request checks workflow ([CI.md](../operations/CI.md); no dependency scanning yet, reviews still the owner's setting); **F-13** documented by the [security audit](SECURITY_PRIVACY_2026-12-06.md) and [DATA_RETENTION.md](../security/DATA_RETENTION.md) (no policy published); **F-14** `SECURITY.md`, `CONTRIBUTING.md` and a pull request template added (`LICENSE` and `CODEOWNERS` still open); **F-17** the 22 legacy prototype files moved to [`archive/`](../../archive/README.md) with `git mv`; **F-18** machine-specific paths removed from the four documents (the QA evidence scripts keep theirs on purpose). Other findings are unchanged.

Scope: the whole team repository (`DDulat5SD/Copy-my-life`, branch `main` at `f10516b`) compared with the production source repository (`Elsico12/CopyMyLife` `main`, `a69a8e2`, read through `git ls-tree`, no change made there). Method and results of the checks are in [VALIDATION_2026-12-06.md](VALIDATION_2026-12-06.md). **No SQL was run against production or staging, nothing was deployed, no application behaviour was changed, and no credential was read or written.** Database facts come from an isolated local PostgreSQL 18.

## How much was actually inspected

| Category | Tracked files | How it was inspected |
|---|---:|---|
| Backend Java source (`src/main/java`) | 291 | all 38 controllers **parsed programmatically** for the endpoint tables (210 endpoints; `AuthController`, `UserController` and the Rewards controllers also read by hand); `SecurityConfig`, the JWT filter, the startup constraint classes, `JwtService`, the password-reset, e-mail-change, rate-limit, upload and reward services read in the relevant parts; the 40 entities parsed and compared with a real schema; the rest searched and counted |
| Java tests (`src/test/java`) | 80 | counted (76 test classes); the full suite was **run** (see validation) |
| Browser tests (`src/test/e2e`) | 38 | counted, run as part of the suite |
| Frontend served (`static/*.html/css/js`) | 95 | counted by type; `session.js`, the security headers and the permit list inspected; pages not read one by one |
| Frontend images | 5 | listed |
| Database SQL (`db/manual`) | 29 | all 29 read (headers and statements) and classified |
| AI service and tests | 18 | `app.py` security parts, `Dockerfile`, `railway.json`, `README.md` read; tests counted |
| Documentation (`docs/*.md`, `README.md`) | 33 + 1 | every Markdown file opened or searched; the new documents written from source; the ones that were most likely stale (runbook, release notes, README, DEPLOY, ERD, BASELINE) read in full |
| QA evidence (`docs/qa/evidence`) | 31 | listed and checked for secrets by pattern; not re-run |
| CI/CD, scripts, build config | 12 | `release.yml`, helper scripts and `pom.xml` searched |
| Legacy prototypes (repository root and `static/`) | 22 | listed against [INTEGRATION.md](../INTEGRATION.md); not served |
| **Total tracked at the start** | **655** | |

"Inspected" is deliberately split: roughly 70 files were opened by hand (in full or in the relevant part); the remaining ~585 were classified by path, counted, parsed by script or pattern-searched, and none of those was read line by line. Nothing was assumed to match production because it matches the team repository.

## Findings

Severity: **High** = can mislead a decision or break an environment; **Medium** = a real gap; **Low** = hygiene; **Info** = verified good or for the record. Status: **Fixed** (in this change), **Open** (needs a decision or access).

| ID | Sev. | Finding | Evidence / path | Action | Status |
|---|---|---|---|---|---|
| F-01 | High | The four defense documents were deleted from `main` (commit `f10516b` "Delete docs/defense directory", parent `5a02b71`, author `Elsico12`, 2026-12-06 02:19 +05:00). `README.md` then linked three files that no longer existed (before the restore: 97 relative links, 3 broken). No copy or replacement exists elsewhere in the tree, and the submission text depends on them. | `git show --stat f10516b`; link check of `origin/main` | Restored all four from `5a02b71` on this branch, unchanged; README now links all four and the new index lists them | **Fixed** |
| F-02 | High | `DEPLOY.md` and the README told maintainers that only `users_email_unique.sql` is needed on an existing database. A fresh Hibernate-built database also lacks the partial unique index `ux_user_reward_items_equipped_slot` and the append-only triggers on `admin_reward_actions`, and an older database keeps a narrow `reward_transactions_type_check` until `rewards_items.sql` and `rewards_admin.sql` widen it. | schema of a fresh database vs `db/manual/rewards_items.sql`, `rewards_admin.sql` | Corrected `DEPLOY.md`; wrote [MANUAL_SQL_SCRIPTS.md](../database/MANUAL_SQL_SCRIPTS.md) with the order and hazards | **Fixed** (docs) |
| F-03 | High | **Re-running `rewards_items.sql` after `rewards_admin.sql` narrows the ledger check** and makes every admin grant fail, although the header says "safe to run more than once". | both scripts read | Hazard documented; recommend adding the `ADMIN_*` types to `rewards_items.sql` in a follow-up code/SQL change (not done: scripts are history) | Documented; **Open** |
| F-04 | High | No baseline DDL and no migration tool: 16 of 40 tables have no `CREATE TABLE` in `db/manual`; schema changes depend on Hibernate `update` plus hand-run SQL, and nothing records what each environment has. | `db/manual` vs entities | [MIGRATION_STRATEGY.md](../database/MIGRATION_STRATEGY.md) proposes six stages; nothing switched | **Open** (proposal) |
| F-05 | Medium | `docs/qa/production-qa-runbook.md` opened with outdated status (BLOCKED Rewards writes and purchases, "5 BLOCKED"), and a table row said follow/copy/comment were "not automated". | file | Current-status block added on top; historical text kept; the row corrected | **Fixed** |
| F-06 | Medium | `docs/releases/v0.9-beta.md` ("13 production tests are BLOCKED ... NOT verified") and `docs/qa/week13-production-results.md` (13 BLOCKED) read as current. | files | Dated status banners added; original text unchanged | **Fixed** |
| F-07 | Medium | README test-results line said "four signed-in QA-account runs" and listed five, and omitted the 12-step rules run; "12 intentional differences" described an old baseline. Re-measured: only ten Halloween images and `ai/README.md` differ in `src`, `ai`, `db`. | README, `BASELINE_SYNC.md`, tree comparison | README updated; `BASELINE_SYNC.md` marked historical | **Fixed** |
| F-08 | Medium | Missing documentation: no docs index, system architecture, API reference, configuration reference, database guide, backup/recovery, migration strategy, security/privacy and operations documents, and no developer onboarding page. | `docs/` listing | Created (see change list) | **Fixed** |
| F-09 | Medium | Production deploys from a **different repository** and is not connected to this repository's release workflow; a merge here does not change production. Divergence risk (ten images, `ai/README.md` today). | README, `DEPLOY.md`, tree comparison | Operations page states it; decision to consolidate belongs to the owners | **Open** |
| F-10 | Medium | Backup policy unverified: no evidence of scheduled backups, retention, off-platform copies, uploads-volume backup or a timed restore. Manual dumps before releases are documented. | `DEPLOY.md`, `ai-routine-assistant-v1.md` | [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) lists facts vs unknowns; owner must answer four questions | **Open** |
| F-11 | Medium | No monitoring, alerting, uptime check, error tracking or backend health endpoint (no Actuator). | `pom.xml`, `application.properties` | [OPERATIONS.md](../operations/OPERATIONS.md) records it and a minimum set | **Open** |
| F-12 | Medium | No CI on pull requests; full suite only for release tags; no Dependabot/CodeQL/secret scanning; reviews: 0 recorded on 21 PRs (see CHARTER and issue review). | `.github/`, `docs/qa/week13-issue-review.md` | Recommendations in the security document | **Open** |
| F-13 | Medium | No privacy policy, terms, data-retention or erasure procedure; members with content cannot delete their account. | `UserService.deleteById`, FK actions | Documented in [SECURITY_AND_PRIVACY.md](../security/SECURITY_AND_PRIVACY.md) (S1, S2) | **Open** |
| F-14 | Low | No `LICENSE`, `SECURITY.md`, `CONTRIBUTING.md`, pull-request template or `CODEOWNERS`. | `git ls-files` | Developer page covers workflow; the files themselves need the owners' choices (licence) | **Open** |
| F-15 | Low | CSP is report-only with `'unsafe-inline'`; JWT in `localStorage`. | `SecurityConfig`, `session.js` | Documented (S3, S4) | **Open** |
| F-16 | Low | Registering with a password shorter than 8 characters answers Spring's default 400 body **without a message** (observed on a local instance), unlike the other field errors. | local request | Documented in the API reference; no code change under the documentation task | **Open** |
| F-17 | Low | 22 legacy prototype files in the repository root and `static/` are not served; a team decision is pending ([INTEGRATION.md](../INTEGRATION.md)). | `git ls-files` | Kept, labelled; **not deleted** | **Open** |
| F-18 | Low | Machine-specific absolute paths in four documents (`ai/README.md`, `ai-routine-assistant-v1.md`, `FEATURE_INVENTORY.md`, the runbook example). | grep | Left (historical or example text); listed here | **Open** |
| F-19 | Low | Naming inconsistency: `UserFlowAndFigma` has no extension, `CopyMyLife ERD.png` has spaces, `docs/us-*.md` and `docs/ai-routine-assistant-v1.md` are lower-case at top level. | `docs/` | Kept: course-required or externally linked names; the index explains them | **Accepted** |
| F-20 | Low | `ai/test_similarity.py` is a root-level prototype script outside `ai/tests`. | `ai/` | Left; noted | **Open** |
| F-21 | Info | `docs/ERD_CURRENT.md` matches a schema created from scratch by the current code exactly (40 tables, 284 columns). The original ERD PNG shows 13 tables and is correctly labelled outdated. | fresh-database comparison | Verification note added to the ERD; schema reference added | **Verified** |
| F-22 | Info | Test-case and traceability numbers verified from the files: 47 stories, 140 acceptance criteria, **328 test cases**, 121 of 140 criteria with a manual test, 19 gaps, no duplicate or undefined test ids; production 48-case table 43 PASS, 5 staging only, 0 BLOCKED, 0 current FAIL; no secret patterns. | `check.py` consistency run (see validation) | none | **Verified** |
| F-23 | Info | Historical failures and blockers are preserved: TC-10 first failure, the five staging-only cases, the BLOCKED history of TC-41 and the 13 first-pass BLOCKED cases remain in the documents. | `test-cases.md` and the dated banners | none | **Verified** |

## Documentation currently present (after this change)

`docs/` (top level): `README.md` (new index), `DEVELOPER_SETUP.md` (new), `SRS.md`, `Traceability_Table.md`, `CHARTER.md`, `FEATURE_INVENTORY.md`, `UserFlowAndFigma`, `ERD_CURRENT.md`, `CopyMyLife ERD.png`, `DEPLOY.md`, `INTEGRATION.md`, `RELEASE_NOTES.md`, `WEEK13_RELEASE.md`, `BASELINE_SYNC.md`, `ai-routine-assistant-v1.md`, `us-07-progress-status.md`, `us-12-creator-statistics.md`, `us-16-saved-posts.md`, `us-22-routine-reminders.md`, `us-24-report-content.md`, `images/` (3 PNG).
`docs/architecture/`: `SYSTEM_ARCHITECTURE.md`, `API_REFERENCE.md`, `CONFIGURATION.md` (new).
`docs/database/`: `DATABASE_GUIDE.md`, `MANUAL_SQL_SCRIPTS.md`, `BACKUP_AND_RECOVERY.md`, `MIGRATION_STRATEGY.md`, `reference/schema-generated-fresh-db.sql` (new).
`docs/security/SECURITY_AND_PRIVACY.md`, `docs/operations/OPERATIONS.md`, `docs/audit/` (new).
`docs/defense/` (restored): four files. `docs/qa/`: seven Markdown files and `evidence/` (31 files). `docs/releases/v0.9-beta.md`. Outside `docs/`: `README.md`, `ai/README.md`, 29 SQL files in `db/manual`, `.env.example`.

## Missing documentation by priority (after this change)

- **Critical:** none remaining that blocks a defense. (The deleted defense documents were the critical item and are restored.)
- **High:** an owner-confirmed backup and recovery policy (needs Railway dashboard answers); a privacy policy and data-retention/erasure procedure; the migration tool decision.
- **Medium:** `SECURITY.md` and a vulnerability-reporting contact; `CONTRIBUTING.md` and a pull-request template; a runbook for administrators (how to promote, ban, grant, with approval rules); an OpenAPI description if external clients appear; a per-page frontend guide.
- **Optional:** architecture decision records; a glossary; a changelog following one convention; screenshots of the administrator pages (none exist; administrator functions were not run on production).

## Not done on purpose
- No file was moved, renamed or deleted (links stay valid; historical evidence kept).
- No Flyway/Liquibase, no `ddl-auto` change, no application code change, no SQL executed outside an isolated local database, no Railway or GitHub setting changed.
- The legacy prototypes, the outdated ERD PNG and every historical report remain in place.
