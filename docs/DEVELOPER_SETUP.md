# Developer setup and workflow

A short orientation for someone joining the project. The step-by-step installation (database, `.env`, running the backend, optional AI service) is in the [README](../README.md#local-installation); this page adds what the README leaves out. Checked 2026-12-06.

Contribution rules, the checklist before opening a pull request and the pull request template: [../CONTRIBUTING.md](../CONTRIBUTING.md). Map of all documents: [README.md](README.md).

## 1. First hour
1. Read the [README](../README.md), then [SYSTEM_ARCHITECTURE.md](architecture/SYSTEM_ARCHITECTURE.md) (15 minutes).
2. Follow README steps 1 to 4 (Java 21, PostgreSQL 15+, `.env` from `.env.example`). Every variable is explained in [CONFIGURATION.md](architecture/CONFIGURATION.md).
3. Open http://localhost:8080, register, create a routine. The first account is an ordinary user; to see the administrator pages promote it as in README step 5 (local database only).
4. Skim [API_REFERENCE.md](architecture/API_REFERENCE.md) and [DATABASE_GUIDE.md](database/DATABASE_GUIDE.md).

## 2. Where things are
| I need to change... | Look in |
|---|---|
| a page | `src/main/resources/static/*.html` with its `.css` and `.js` (plain JavaScript, no build step). Add a new page or asset to the permit list in `SecurityConfig` or it will be refused |
| an endpoint | `controller/` -> `service/` -> `repository/`; request and response classes in `dto/` |
| a table or column | the entity in `model/` (Hibernate adds it at start) **plus** a guarded script in `db/manual/` and an update of [ERD_CURRENT.md](ERD_CURRENT.md); read [MIGRATION_STRATEGY.md](database/MIGRATION_STRATEGY.md) section 4 first |
| a Shop item or level | `RewardItem` and `RewardRules` (code, not database) |
| the dark theme | `scripts/generate_dark_theme.py` regenerates it from the page styles; run it after any CSS change |
| the AI service | `ai/` (see `ai/README.md`); tests in `ai/tests` |

## 3. Tests
| What | Command | Notes |
|---|---|---|
| quick backend tests | `./mvnw test` | needs the README environment and a database |
| everything (integration and browser) | `./mvnw verify` | needs `TEST_DB_URL` for a **local** database whose name ends in `_test`, Node.js 22+, Chrome; then `python .github/scripts/check_test_reports.py target/surefire-reports src/test/java --allow-skip LifestyleMatchingAiIntegrationTest` |
| AI service | `cd ai && python -m pytest tests` | needs the model (`download_model.py`) and `CML_AI_TOKEN` unset |
| API reference | `python scripts/generate_api_reference.py` | no database needed |
| documentation links | `python scripts/check_links.py` | no network; also run it after moving or renaming any document |

Never point tests at a shared or real database; the integration tests refuse to run unless the name ends in `_test` and the host is local.

## 4. Workflow
- Branch from `main`, open a pull request, ask another member to review it, merge when approved. **Be aware:** until 2026-12-05 almost every pull request was opened and merged by one account with no recorded review; the course rubric expects reviewed pull requests from every member.
- The **code freeze** from 2026-12-05 allows only fixes for bugs logged as GitHub Issues ([code-freeze-announcement.md](qa/code-freeze-announcement.md)). Severity labels: `Critical`, `Major`, `Minor` (only `Minor` exists today because no other issue was filed).
- Merging to `main` redeploys **staging**. Production is deployed from a **separate repository** today ([operations/OPERATIONS.md](operations/OPERATIONS.md)); a change here does not reach production by itself.
- Every pull request runs the **PR checks** workflow (a focused test subset, database and documentation checks; [operations/CI.md](operations/CI.md)). It is not a full regression test: run the tests of your area locally. Run the documentation checks yourself first: `python scripts/check_links.py`, `python scripts/check_required_docs.py`, `python scripts/generate_api_reference.py --check`.
- Never commit `.env`, credentials, tokens, member data, database dumps or QA credential files.
- A database change needs a backup and a rehearsal on a restored copy first ([database/BACKUP_AND_RECOVERY.md](database/BACKUP_AND_RECOVERY.md)).

## 5. Known traps
- `JWT_SECRET` must be a clean Base64 string; a stray `\r` from Windows OpenSSL breaks sign-in ([DEPLOY.md](DEPLOY.md#common-problems-and-solutions)).
- Hibernate never rewrites an existing `CHECK`; new enum values stored with a check need a script ([database/MANUAL_SQL_SCRIPTS.md](database/MANUAL_SQL_SCRIPTS.md)).
- A fresh local database does not have the unique e-mail index; run `db/manual/users_email_unique.sql` if you test sign-up races.
- Unauthenticated calls to protected endpoints answer **403**, not 401.
- Git Bash on Windows rewrites arguments that start with `/`; use PowerShell or `MSYS_NO_PATHCONV=1` for Railway commands.
