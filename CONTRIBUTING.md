# Contributing to CopyMyLife

A short guide for team members. Setup and where things are: [docs/DEVELOPER_SETUP.md](docs/DEVELOPER_SETUP.md). The documentation map: [docs/README.md](docs/README.md). Security problems: [SECURITY.md](SECURITY.md), not a public issue.

## 1. Before you start
- Read the [code freeze note](docs/qa/code-freeze-announcement.md): since 2026-12-05 only fixes for bugs logged as GitHub Issues are accepted, unless the owner says otherwise.
- Work on a branch from an up-to-date `main`. Never push straight to `main`. Name it after the change (`fix/...`, `docs/...`, `ci/...`, `audit/...`).
- Production is **not** deployed from this repository today ([docs/operations/OPERATIONS.md](docs/operations/OPERATIONS.md)). A merge here redeploys staging only; copying a change to the production source repository and deploying it is the owner's separate step.

## 2. Make the change
- Keep it small and focused: one purpose per pull request, a few logical commits.
- Match the surrounding code (naming, comment density, plain JavaScript without a build step in the pages).
- **Never commit** `.env`, credentials, tokens, member data, database dumps or QA credential files. Test values must be obviously fake.
- A **database change** needs: the entity change, a guarded script in `db/manual/` (header with prerequisites and rollback), an update of [docs/ERD_CURRENT.md](docs/ERD_CURRENT.md), and a read of [docs/database/MIGRATION_STRATEGY.md](docs/database/MIGRATION_STRATEGY.md) section 4. Back up and rehearse on a restored copy first.
- A **new endpoint** needs an owner check in the service, a regression test, and a regenerated API reference (`python scripts/generate_api_reference.py`).
- A **new page, script or stylesheet** under `src/main/resources/static` must be added to the permit list in `SecurityConfig` or it will be refused.
- Moving or renaming a document: run the link check and update every link; course-required files (`docs/SRS.md`, `docs/CHARTER.md`, `docs/Traceability_Table.md`, `docs/UserFlowAndFigma`) keep their names and places.
- Historical documents keep their original text; add a dated status note on top instead ([docs/README.md](docs/README.md), "Rules for editing documentation").

## 3. Check it on your computer
| Always | `python scripts/check_links.py`, `python scripts/check_required_docs.py`, `python scripts/generate_api_reference.py --check` |
|---|---|
| Java change | the tests of the area you changed, on a **local** `*_test` database: `./mvnw test -Dtest=<ClassName>` (environment in the README) |
| Database script change | `python scripts/check_manual_sql_order.py ...`, `check_schema_integrity.py ...` (local superuser, see [docs/operations/CI.md](docs/operations/CI.md)) |
| Workflow change | `actionlint` and `python scripts/check_workflow_policy.py` |
Never point a test at a shared, staging or production database.

## 4. Open the pull request
- Use the template; say what changed, why, how you tested it, and what you did **not** test.
- The **PR checks** workflow runs automatically ([docs/operations/CI.md](docs/operations/CI.md)): a focused test subset (about a fifth of the Java tests), database and documentation checks. A green check is not a full regression test; run the area's tests yourself.
- Ask another member to review. The course expects reviewed pull requests from every member; an approval by someone who did not write the change is the point.
- Do not merge your own change without a review unless the owner agreed in writing for that change.

## 5. After merging
Staging redeploys. If the change should reach production, tell the owner which commit and which `db/manual` scripts (if any) it needs, and in which order ([docs/database/MANUAL_SQL_SCRIPTS.md](docs/database/MANUAL_SQL_SCRIPTS.md)).
