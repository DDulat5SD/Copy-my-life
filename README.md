# CopyMyLife

CopyMyLife is a social web platform for sharing and copying productive daily routines. People
publish how they really organise their day: timed routines, habits, to-do lists and photo posts.
Others follow them, copy a whole routine or a single habit, adapt it to their own schedule and track
how consistently they keep it.

**Live:** production https://copymylife-production.up.railway.app · staging https://copymylife-staging-staging.up.railway.app

## Problem and objectives

Social media shows people's results, not the schedule behind them, so there is no simple way to see
*how* someone structures their day and turn it into a personal plan. CopyMyLife aims to:

- make routines visible: timed activities on a day or week timeline, not just a photo of the outcome;
- make them copyable: a full routine or one habit, adjusted to your own times and days;
- make them trackable: daily completion, streaks, progress and status levels;
- keep people in control: public or private content, reporting and administrator moderation.

The full requirements are in the [Software Requirements Specification](docs/SRS.md).

## Main features

- **Accounts and profiles:** sign up with a short two-step profile setup, sign in, sign out; profile with photo, profession, interests, goals and bio; reset a forgotten password by e-mail; change the sign-in e-mail only after confirming it; delete an account that has no activity; Original, Autumn and Dark themes.
- **Discovery:** Explore public routines; search and filter by keyword, profession, goal, category or habit; routine details on a timeline; a Top Routines leaderboard by category and time of day.
- **Creating:** personal routines with timed activities, durations, repeat days and notes; add, edit, reorder, pause and delete activities; a weekly calendar.
- **Copying:** copy a full public routine, copy a single habit into one of your routines, adapt a copied routine's times, durations and days before saving.
- **Social:** follow and unfollow creators, friend requests, likes, comments (with replies and comment likes) and 1 to 5 star ratings on routines, photo posts with a community feed and post likes, saved routines, habits and posts, community voting on a routine's category, a rating for the website itself.
- **Tracking:** mark today's activities completed, skipped or postponed; completion percentage, streaks and weekly progress; status levels; in-app reminders before timed activities.
- **Creators:** follower count and how often each public routine was copied.
- **To-do lists and habits:** public or private to-do lists with tasks; a personal habit library.
- **Rewards and Shop:** Points, XP and 50 levels, a daily check-in, a Smart Streak with Streak Freezes, and a Shop of 30 items (frames, badges, name effects, backgrounds and five premium themes) bought only with Points. Controlled by the switch `APP_REWARDS_ENABLED` (off by default; **off on staging**); administrator grants need `APP_REWARDS_ADMIN_GRANTS_ENABLED`.
- **Privacy and moderation:** public or private routines, to-do lists and posts; report a post, comment, routine or user; an administrator area for profiles, routines, posts, categories, reports, banning members and Rewards grants.
- **AI (separate Python service):** *Find Similar People* (lifestyle matching) and a routine assistant that plans a day and suggests similar public routines. Without the service, the rest of the site keeps working.

## Screenshots

Taken on 2026-12-05. The first two are the production site as a visitor (no account, no private data); the third is a **local test instance with a synthetic account** (the Rewards Shop is off on staging and was not exercised on production).

| Production home page | Production sign-in page |
|---|---|
| ![Production home page](docs/images/production-home.png) | ![Production sign-in page](docs/images/production-login.png) |

![Rewards Shop in the Dark theme (local test instance)](docs/images/local-rewards-shop-dark-theme.png)

## Technology stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation, Mail), Hibernate, JJWT 0.13 |
| Frontend | HTML, CSS and plain JavaScript, served by Spring Boot from `src/main/resources/static` |
| Database | PostgreSQL (18 on Railway) |
| AI service | Python 3.13, FastAPI, Uvicorn, ONNX Runtime, the Apache-2.0 model `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2` |
| E-mail | Mailjet API (password-reset e-mails) |
| Build and tests | Maven (wrapper included), JUnit 5, Spring Boot Test, Node.js + headless Chrome browser checks, pytest |
| Hosting and releases | Railway (production and staging), GitHub Actions for tagged production releases |

## Architecture

```
 browser ──HTTPS──▶ Spring Boot backend + static frontend ──JDBC──▶ PostgreSQL
                         │  uploads on a volume (/app/uploads)
                         └──HTTP + X-AI-Token──▶ Python AI service (FastAPI + ONNX model)
```

- The backend exposes a JSON API and serves the pages; authentication uses JWT tokens.
- On start, Hibernate creates and updates the database schema (`ddl-auto=update`). A few startup
  classes add constraints Hibernate cannot express, and seeders add the built-in routines and categories.
- The AI service is optional and private. The backend calls it for lifestyle matching (`/match`) and
  semantic search (`/similar`); see [ai/README.md](ai/README.md).

## Repository layout

| Path | Contents |
|---|---|
| `src/main/java/com/copymylife/copymylife/` | backend: `controller`, `service`, `repository`, `model`, `dto`, `config` (security, startup constraints, seeders), `assistant`, `exception` |
| `src/main/resources/static/` | the frontend that is served (HTML, CSS, JavaScript, images) |
| `src/main/resources/application.properties` | configuration; every credential comes from an environment variable |
| `src/test/java/`, `src/test/e2e/` | unit, integration and browser regression tests |
| `ai/` | Python AI service, its Dockerfile and tests |
| `db/manual/` | hand-written SQL for the schema changes the application also makes itself |
| `docs/` | requirements, architecture, database, operations, security, QA evidence, releases, defense (index: [docs/README.md](docs/README.md)) |
| `scripts/` | helper scripts: `generate_dark_theme.py`, `generate_api_reference.py` |
| `.github/` | `workflows/pr-checks.yml` (checks on every pull request, [docs/operations/CI.md](docs/operations/CI.md)), `workflows/release.yml` (tag-based release) and helper scripts |
| `archive/` | earlier frontend prototypes (moved out of the repository root on 2026-12-06), kept for history and grading; **not** built, served or tested ([archive/README.md](archive/README.md)) |

## Requirements

- **Java 21** (JDK). Maven is not needed; use the included wrapper `mvnw` / `mvnw.cmd`.
- **PostgreSQL** 15 or newer (18 is used in production) and its `psql` client.
- **Git**.
- Optional, for the AI service: **Python 3.13**.
- Optional, for the browser regression tests: **Node.js 22 or newer** and **Google Chrome**.

## Local installation

### 1. Clone

```bash
git clone https://github.com/DDulat5SD/Copy-my-life.git
cd Copy-my-life
```

### 2. Create the database

Connect to your PostgreSQL server as an administrator (for example `psql -U postgres`) and run:

```sql
CREATE ROLE copymylife LOGIN PASSWORD 'change-me';
CREATE DATABASE copymylife OWNER copymylife
    TEMPLATE template0 ENCODING 'UTF8' LOCALE_PROVIDER icu ICU_LOCALE 'en-US' LOCALE 'C';
```

The ICU locale makes case-insensitive search work for non-Latin text (for example Kazakh and Russian).
Use your own password; it only has to match `DB_PASSWORD` below. The application creates every table
on first start.

### 3. Configure environment variables

```bash
cp .env.example .env
```

Edit `.env` (it is git-ignored; never commit it):

- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`: your database from step 2.
- `JWT_SECRET`: **replace the placeholder**. It must be Base64; generate one with
  `openssl rand -base64 64 | tr -d '\r\n'`.
- `MAIL_*`, `MAILJET_*`: required at startup but may stay as placeholders locally; then only
  *Forgot password* cannot send its e-mail.
- `AI_*`: only if you run the AI service (step 6).

Spring Boot does not read `.env` by itself, so load it into the shell that starts the backend:

```bash
# Git Bash, Linux, macOS
set -a; . ./.env; set +a
```

```powershell
# PowerShell
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }
```

Every variable is described in [.env.example](.env.example).

### 4. Start the backend and frontend

```bash
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

Open http://localhost:8080. The log ends with `Started CopyMyLifeApplication`. The frontend needs no
separate build or server.

To build a jar instead: `./mvnw -DskipTests package`, then `java -jar target/copymylife-0.0.1-SNAPSHOT.jar`
(with the same environment variables loaded).

### 5. Create an administrator (optional)

New accounts are ordinary users. To use the administrator area, sign up and then promote the account
in the database:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'you@example.com';
```

### 6. Start the AI service (optional)

```bash
cd ai
python -m venv .venv
.venv/Scripts/python -m pip install -r requirements-dev.txt        # Linux/macOS: .venv/bin/python
.venv/Scripts/python download_model.py models/multilingual-minilm  # about 128 MB, checked by SHA-256
.venv/Scripts/python app.py                                        # http://127.0.0.1:8001
```

The backend finds it at `AI_MATCHING_URL` (default `http://127.0.0.1:8001`). If you set `CML_AI_TOKEN`
for the AI service, set the same value as `AI_MATCHING_TOKEN` for the backend.

## Running tests

| What | Command | Needs |
|---|---|---|
| Build and unit tests | `./mvnw test` | the environment from step 3 and the database from step 2 (the application-context test starts the app) |
| Full backend suite (integration + browser) | see below | a separate `*_test` database, Node.js 22+, Chrome |
| AI service | `cd ai && env -u CML_AI_TOKEN .venv/Scripts/python -m pytest tests` | the model from step 6; run without `CML_AI_TOKEN` set (the tests send no token), e.g. in a shell where `.env` is not loaded |

**On pull requests:** GitHub Actions (`.github/workflows/pr-checks.yml`) runs a focused subset of 229 security, authentication and database tests, the database script and integrity checks, the AI tests when `ai/` changes, and the documentation checks; the full suite below runs at release time and locally. What runs, estimated times and troubleshooting: [docs/operations/CI.md](docs/operations/CI.md). Run the documentation checks yourself with `python scripts/check_links.py`, `python scripts/check_required_docs.py` and `python scripts/generate_api_reference.py --check`.

The integration tests switch themselves off unless `TEST_DB_URL` points at a **local** database whose
name ends in `_test`, so they can never touch a real database:

```sql
CREATE DATABASE copymylife_test OWNER copymylife
    TEMPLATE template0 ENCODING 'UTF8' LOCALE_PROVIDER icu ICU_LOCALE 'en-US' LOCALE 'C';
```

```bash
export TEST_DB_URL=jdbc:postgresql://localhost:5432/copymylife_test
export TEST_DB_USERNAME=copymylife TEST_DB_PASSWORD=change-me
./mvnw verify
python .github/scripts/check_test_reports.py target/surefire-reports src/test/java \
    --allow-skip LifestyleMatchingAiIntegrationTest
```

Maven still passes when tests switch themselves off, so the last command checks that every test
class really ran. The browser checks find Chrome in its usual install location, or at `CHROME_BIN`.
The full suite takes a while, so GitHub does not run it on pull requests; it runs automatically only
for a production release ([`.github/workflows/release.yml`](.github/workflows/release.yml)).

## Deployment

Railway hosts two separate environments, each with its own backend, AI service, PostgreSQL database
and secrets. **Verified on 2026-12-05 (read-only):**

- **Staging** deploys automatically from **this repository's** `main` (service `CopyMyLife-staging`, trigger on `DDulat5SD/Copy-my-life`). It currently runs `a26bd08` (deployment `57dd9785`), whose application code is identical to the commit `c927eb8` (deployment `b1a2245f`) on which all staging tests were run; the commits in between changed documentation only. Every later merge to `main` redeploys staging.
- **Production** currently deploys from the **separate repository `Elsico12/CopyMyLife`**, branch `main` (trigger `654be313`, no CI gate). It runs that repository's merge commit `a69a8e2` (deployment `042aefdc`, SUCCESS), which equals commit `1fbd518` (deployment `c131c959`, the QA baseline) plus the sign-in fix. Compared again on 2026-12-06 (`git ls-tree` of `src`, `ai` and `db` in both repositories), its application source is identical to this repository's `main` except the ten Halloween cover images (present only in production) and `ai/README.md`. The 12 intentional differences of the original baseline are described in [docs/BASELINE_SYNC.md](docs/BASELINE_SYNC.md) (historical). **A code change merged here does not reach production by itself**; see [docs/operations/OPERATIONS.md](docs/operations/OPERATIONS.md).
- The tag-based release workflow (`.github/workflows/release.yml`) still exists here, but the only run of that workflow so far was for `v0.9.0` on 2026-11-21. **Creating a Beta tag such as `v0.9.2-beta` deploys nothing:** the workflow runs only for `vMAJOR.MINOR.PATCH` tags and `-beta` does not match.

Deployment, the release process and rollback are described in [docs/DEPLOY.md](docs/DEPLOY.md).

| Environment | URL |
|---|---|
| Production | https://copymylife-production.up.railway.app |
| Staging | https://copymylife-staging-staging.up.railway.app |

## Code freeze and Beta

- **Code freeze:** in effect from **5 December 2026** (date confirmed by the team; see the
  [announcement and agenda](docs/qa/code-freeze-announcement.md)). No new features, no unrelated
  refactoring. Only fixes for bugs logged as GitHub Issues are merged, each through a pull request
  that names its issue, a review by another member and a retest on staging before production.
- **Beta release:** [v0.9.2-beta](https://github.com/DDulat5SD/Copy-my-life/releases/tag/v0.9.2-beta), a published GitHub pre-release on commit `c927eb8` (the code aligned with production `1fbd518`, plus the sign-in fix);
  release notes in [docs/releases/v0.9-beta.md](docs/releases/v0.9-beta.md). The tag `v0.9.1-beta` (on `c905736`) is an earlier, unpublished tag and was left unchanged.
- **Test results (Week 13 and 14):** [test table](docs/qa/test-cases.md) and
  [summary](docs/qa/week13-production-results.md): on production 43 PASS (including TC-10 after the fix and 13 signed-in cases run with dedicated QA accounts on 2026-12-05), 5 PASS on staging only, 0 BLOCKED of 48 cases (TC-41 passed after one authorized Streak Freeze purchase: 1010 -> 610 Points), plus 21 read-only checks and six signed-in QA-account runs on production (**125 steps PASS in total** across the runs of 31, 23, 40, 13, 6 and 12 steps; five steps of the first run and one of the Rewards run were BLOCKED when first run and were closed later, see the runbook), no failure; staging 47 of 47 signed-in checks PASS.
- **Issue review and known limitations:** [docs/qa/week13-issue-review.md](docs/qa/week13-issue-review.md).

## Documentation

**Start at the [documentation index](docs/README.md).** It groups every document by purpose and marks which ones are historical. The main entry points:

- **Requirements:** [Software Requirements Specification](docs/SRS.md) (implementation status of every user story), [Traceability table](docs/Traceability_Table.md), [Feature inventory](docs/FEATURE_INVENTORY.md), [user flow and Figma link](docs/UserFlowAndFigma), [case status page: project-derived Charter](docs/CHARTER.md) (the original Milestone 2 Charter and tier are not available)
- **Architecture and API:** [System architecture](docs/architecture/SYSTEM_ARCHITECTURE.md), [API reference](docs/architecture/API_REFERENCE.md), [configuration and environment variables](docs/architecture/CONFIGURATION.md), [AI service](ai/README.md), [how the application was integrated](docs/INTEGRATION.md)
- **Database:** [Database guide](docs/database/DATABASE_GUIDE.md), [current ERD](docs/ERD_CURRENT.md) (the [original ERD image](docs/CopyMyLife%20ERD.png) is outdated), [manual SQL scripts](docs/database/MANUAL_SQL_SCRIPTS.md), [backup and recovery](docs/database/BACKUP_AND_RECOVERY.md), [migration strategy (proposal)](docs/database/MIGRATION_STRATEGY.md)
- **Operations and security:** [Deployment, releases and rollback](docs/DEPLOY.md), [operations, health and incidents](docs/operations/OPERATIONS.md), [security and privacy](docs/security/SECURITY_AND_PRIVACY.md), [security policy and reporting](SECURITY.md), [pull-request checks (CI)](docs/operations/CI.md)
- **Quality assurance:** [Running tests](#running-tests), the [test table (328 cases)](docs/qa/test-cases.md), [Week 13 production summary](docs/qa/week13-production-results.md), [issue review and known limitations](docs/qa/week13-issue-review.md), [coverage-gap closure](docs/qa/coverage-gap-closure.md), [production QA runbook](docs/qa/production-qa-runbook.md), [original Week 10 test evidence](docs/qa/week10-original-test-cases.md), the per-story notes in `docs/us-*.md`, the tests run by the [release workflow](.github/workflows/release.yml)
- **Releases:** [v0.9.2-beta notes](docs/releases/v0.9-beta.md), [0.9.0 beta notes (historical, 2026-11-21)](docs/RELEASE_NOTES.md), [Week 13 final QA (historical)](docs/WEEK13_RELEASE.md), [baseline synchronisation (historical)](docs/BASELINE_SYNC.md)
- **Milestone 3 defense and submission:** [demo script](docs/defense/MVP3_DEMO_SCRIPT.md), [QA evidence and prepared answers](docs/defense/MVP3_QA.md), [submission information](docs/defense/MVP3_SUBMISSION.md), [live-demo checklist](docs/defense/LIVE_DEMO_CHECKLIST.md)
- **Repository audit:** [audit report of 2026-12-06](docs/audit/REPO_AUDIT_2026-12-06.md)

## Team

- Zamanbek Sailau — Backend Developer
- Beknur Kurishbayev — Frontend Developer
- Daulet Akhmetzhanuly — UI/UX Designer
- Dulat Daniyar — Project Manager and Frontend Developer
- Bahir Suleman - 	QA Tester

## Known limitations

- **Video posts are not supported.** Posts take images up to 5 MB; the SRS performance target for
  50 MB videos (NFR-03) is not met.
- **Reminders appear only inside the app,** on a signed-in page that is open in the browser. There
  are no e-mail, SMS or push notifications.
- **E-mail** is used only for password reset and needs real Mailjet keys. Staging has mail disabled
  on purpose, so *Forgot password* fails there.
- **The AI features need the separate AI service.** Without it, *Find Similar People* and the
  assistant's similar-routine suggestions say they are unavailable; everything else works.
- **The built-in Halloween routines have no cover images** in this repository (the original images
  could not be redistributed); the pages show letter placeholders.
- **Performance and usability targets** in the SRS (page load times, first-routine time) have not
  been measured formally.
- **Legacy frontend prototypes** are kept in [`archive/legacy-frontend-prototypes/`](archive/README.md) (moved from the repository root on 2026-12-06); they are not served. Deleting them for good is a team decision.

## SOE 205 Defense Demo Account

- Email: demo@example.com
- Password: Provided privately through Moodle.
