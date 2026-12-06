# Pull-request checks (CI) and troubleshooting

Added 2026-12-06 with `.github/workflows/pr-checks.yml`. This page says what runs on every pull request, what it deliberately does **not** do, how to reproduce a failure on your computer, and what is still unverified.

> **Status of this workflow:** the first GitHub run (section 7) proved the Java tests pass on a runner and found one workflow bug, now fixed and awaiting a rerun. Before that it passed `actionlint` and the project's own policy check (`scripts/check_workflow_policy.py`) on a developer machine, and every command in it was run locally against PostgreSQL 18. Treat the timings below as estimates until the results are recorded in the table at the end.

## 1. What runs, and when
Trigger: `pull_request` with the types `opened`, `synchronize`, `reopened`, `ready_for_review`. Draft pull requests run nothing until they are marked ready.

| Job | Runs when | What it does | Estimate |
|---|---|---|---|
| **What changed** | always | lists the files the pull request changes and decides which of the three jobs below are needed | under 1 min |
| **Backend** | `src/`, `pom.xml`, `mvnw`, `.mvn/` or `.github/` changed | Java 21, PostgreSQL 18 service container, compiles every main and test class, runs **229 focused tests** (list below), then checks the Surefire reports to prove none of them silently skipped | 8 to 14 min |
| **Database** | `db/`, `docs/database/reference/`, the three database check scripts or `.github/` changed | PostgreSQL 18 client tools, then `check_manual_sql_order.py` (82 checks), `check_schema_integrity.py` (43 probes), `check_backup_restore.py` (18 checks) on throwaway `cml_*_test` databases | 2 to 4 min |
| **AI service tests** | `ai/` or `.github/` changed | Python 3.13, hash-pinned dependencies, the model downloaded and SHA-256 verified (cached), `pytest` (73 tests) | 4 to 8 min (first run, model download); 2 to 4 min cached |
| **Documentation and workflow policy** | always (not drafts) | Markdown links, required documents exist, API reference matches the controllers, the workflow still obeys its safety policy, no credential-like line was added | about 1 min |
| **PR checks passed** | always (not drafts) | one stable check that is green when every other job passed or was skipped on purpose; **require this one** in branch protection | seconds |

Typical pull request: documentation only about 2 minutes; a backend change 10 to 15 minutes; a change touching everything (workflow, `pom.xml`) 15 to 20 minutes, jobs running in parallel. A new push cancels the previous run of the same pull request.

### The Java subset
`CopyMyLifeApplicationTests` (the application starts and Hibernate builds the schema), `AccountIdentityRegressionTest`, `AccountDeletionSecurityRegressionTest`, `LoginTimingUnitTest`, `JwtTokenIntegrityRegressionTest`, `PrivacySettingsRegressionTest`, `PrivateRoutineAccessRegressionTest`, `RoutineOwnerControlsRegressionTest`, `UploadSecurityRegressionTest`, `ImageUrlValidationApiTest`, `FrontendEscapingGuardTest`, `SafeDomContractTest`, `StoredXssBrowserRegressionTest` (headless Chrome), `AuthProfilePrivacyRegressionTest`, `AdminRewardsRegressionTest`, `RewardsPurchaseConcurrencyRegressionTest`, `ReportContentRegressionTest`.
Chosen because they cover sign-up and sign-in, token integrity and revocation, ownership of private content, administrator boundaries, uploads, stored XSS, account deletion, Rewards concurrency and idempotency, and report constraints: the places a regression would hurt members most. On a developer machine against a local PostgreSQL 18 they ran 229 tests, 0 failures, in 6 min 54 s including compilation.
**Not in the subset:** the other roughly 1,000 feature tests (routines, habits, calendar, assistant, community and so on), the AI-to-backend integration test, and the browser checks other than the stored-XSS one. They still run in the **full suite at release time** (`release.yml`, about an hour) and can be run locally (`./mvnw verify`, see the README). A pull request that touches those areas should be tested locally before merging; CI will not catch a regression there.
To change the subset, edit `PR_TEST_CLASSES` at the top of the workflow **and** this list.

## 2. Safety rules (checked by `scripts/check_workflow_policy.py`)
- Only the `pull_request` trigger. `pull_request_target` is never used, so code from a fork is **never** run with secrets or a write token.
- Workflow permissions are exactly `contents: read`; no job widens them. No job uses a GitHub environment.
- **No secret of any kind is referenced.** Every credential in the file is a test-only value for a throwaway PostgreSQL container on `localhost` (`test`/`test`, `ci_admin`/`ci_password`, `not-a-real-key`). The JWT signing secret is generated fresh for each run.
- Nothing contacts staging, production or the hosting platform. No deploy, no Railway command, no write to the production source repository. Releases stay in `release.yml` (version tags only), which this change did not touch.
- Every job has a timeout; concurrency cancels superseded runs.
- Only first-party GitHub actions (`actions/*`) at a major version are used, so there is no third-party code in the pipeline. (Pinning actions to commit hashes would be stricter and is a possible later step.)
- The database scripts refuse a non-local host, only create and drop databases named `cml_*_test`, and use synthetic rows.
- The AI job downloads the public model from its pinned address and verifies its SHA-256; no token is set.
- The diff scan (`scripts/check_diff_secrets.py`) is a safety net with a handful of patterns. It is **not** a secret scanner; enable GitHub secret scanning on the repository too.

## 3. Reproduce a failure locally
| Failed job or step | Locally |
|---|---|
| Documentation: links | `python scripts/check_links.py` |
| Documentation: required documents | `python scripts/check_required_docs.py` |
| Documentation: API reference | `python scripts/generate_api_reference.py` (rewrites the tables), commit the change, then `python scripts/generate_api_reference.py --check` |
| Documentation: workflow policy | `python -m pip install pyyaml` then `python scripts/check_workflow_policy.py`; syntax: `actionlint .github/workflows/pr-checks.yml` |
| Documentation: credential-like lines | `python scripts/check_diff_secrets.py origin/main` |
| Database: any of the three | a **local** PostgreSQL 18 superuser: `python scripts/check_manual_sql_order.py --host 127.0.0.1 --port 5432 --user postgres` (same for `check_schema_integrity.py`; `check_backup_restore.py` also needs `--bin <PostgreSQL bin folder>`); never against a shared database |
| Backend tests | create a local database whose name ends in `_test`, set `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (any Base64, 64 bytes), `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAILJET_API_KEY`, `MAILJET_SECRET_KEY`, `MAILJET_SENDER_EMAIL` (dummy values), then `./mvnw test -Dtest=<ClassName>`; see [../DEVELOPER_SETUP.md](../DEVELOPER_SETUP.md) |
| AI tests | `cd ai && python -m pip install --require-hashes -r requirements.lock.txt`, `python download_model.py <dir>`, `CML_AI_MODEL_DIR=<dir> python -m pytest -q` |

## 4. Troubleshooting
| Symptom | Likely cause | What to do |
|---|---|---|
| Backend: "Check that every selected test class really ran" fails, tests were "skipped" | the database or browser was not reachable, so tests switched themselves off (Maven still says success) | read the step before it; confirm `TEST_DB_URL` is a local `*_test` database and Chrome starts (`google-chrome --version`) |
| Backend: `Unable to determine Dialect without JDBC metadata` | the database refused the connection (too many connections or wrong credentials) | locally, close other running Spring tests; in CI re-run the job once and report it if it repeats |
| Backend: `StoredXssBrowserRegressionTest` fails or times out | Chrome or node missing or slow | the job installs node 24 and uses the runner's Chrome; re-run once; run it locally with Chrome installed |
| Backend: a compile error in a test you did not touch | `test-compile` builds **all** test classes | fix the compile error; it is real |
| Database: `pg_dump: error: aborting because of server version mismatch` | client tools older than the server | the job installs `postgresql-client-18`; locally use the 18 `bin` folder with `--bin` |
| Database: `permission denied to set parameter "lc_messages"` | the role is not a superuser | use a superuser on a **local** throwaway cluster |
| Database: `refusing to run against a non-local host` | the script protects shared databases | use `127.0.0.1` |
| Docs: broken link | a file was moved, renamed or never added | fix the link or add the file |
| Docs: API reference out of date | a controller or its mapping changed | regenerate and commit |
| Docs: required document missing | a path in `scripts/check_required_docs.py` no longer exists | restore the file, or update the list **and** every link to it |
| Docs: workflow policy | someone added a secret, a wider permission, `pull_request_target`, a non-local database or a deploy step | remove it; the policy exists to keep fork pull requests harmless |
| Docs: "possible secret" | a line looks like a credential (the line is deliberately not printed) | remove it, rotate it if it was real, use an environment variable; if it is a public test value add it to `ALLOWED` in `scripts/check_diff_secrets.py` with a reason |
| "PR checks passed" fails but jobs look green | a job was cancelled by a newer push | wait for the newest run |
| No checks start | the pull request is a draft, or has merge conflicts (GitHub creates no merge commit then), or the first run on a fork waits for a maintainer's approval | mark ready, resolve conflicts, approve the run |
| AI: model download fails | the model host was unreachable | re-run; the model is cached by manifest hash after the first success |

## 5. Branch protection (the owner's setting; not changed by the repository)
Recommended for `main`: require the check **PR checks passed**, require one review, and require branches to be up to date. Without this, the checks inform but do not block a merge. This is a GitHub repository setting that cannot be configured from the repository's files.

## 6. Limits of this CI
- It runs about a fifth of the Java tests. A regression outside the subset is found only at release or by a developer running the whole suite locally.
- It does not test the admin pages, mail delivery, the AI-to-backend integration, the production configuration or the Railway deployment.
- It does not scan dependencies (no Dependabot, no CodeQL), and the credential scan is a small pattern list.
- It does not run for pushes straight to `main` (pull requests only) or for tags (that is `release.yml`).
- Production deploys from a separate repository (`Elsico12/CopyMyLife`), so a green check here does not mean production is safe: the owner copies a change there on purpose ([../DEPLOY.md](../DEPLOY.md)).
- Actions are used at major versions (`@v4`, `@v5`), not pinned to hashes.

## 7. First real run
| Date | Pull request | Result by job | Duration | Notes |
|---|---|---|---|---|
| 2026-12-06 | [#28](https://github.com/DDulat5SD/Copy-my-life/pull/28), run 47625637151 | Backend: all **229 tests passed on GitHub** (0 failures, 0 errors, 0 skipped, BUILD SUCCESS); the step "Check that every selected test class really ran" **failed** because the script takes one `--only` per class and the workflow passed one `--only` followed by a list (argument error, not a test failure). Other jobs: not recorded here | not recorded | fixed in the next commit: one `--only` per class; verified locally against the real reports (17 classes, 229 tests) and by a negative test. A rerun is pending |
