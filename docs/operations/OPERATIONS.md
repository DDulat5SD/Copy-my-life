# Operations: environments, health, monitoring, incidents, releases

Status date **2026-12-06**. Deployment mechanics are in [DEPLOY.md](../DEPLOY.md) (read its status note) and release history in [releases](../releases/v0.9-beta.md). This page adds what an operator needs on the day something goes wrong, and says plainly what is **not** in place.

## 1. Environments (as verified on 2026-12-05, read-only)

| | Production | Staging |
|---|---|---|
| URL | https://copymylife-production.up.railway.app | https://copymylife-staging-staging.up.railway.app |
| Deploys from | **`Elsico12/CopyMyLife` `main`** (a separate repository, no CI gate); current deployment `042aefdc` on commit `a69a8e2` | this repository `DDulat5SD/Copy-my-life` `main` (every merge redeploys) |
| Rewards | on (`APP_REWARDS_ENABLED=true`, admin grants on) | **off** |
| Mail | real Mailjet keys | disabled on purpose |
| Database | own PostgreSQL 18, no public proxy | own PostgreSQL 18 |

**Important:** this repository's `main` is **not** what production runs automatically. The tag workflow (`release.yml`) exists but production is not connected to it; a tag such as `v0.9.2-beta` does not deploy (it does not match `vMAJOR.MINOR.PATCH`). On 2026-12-06 the application source (`src`, `ai`, `db`) of this repository and of the production repository's `main` (`a69a8e2`) differ only by ten Halloween cover images (present only in production) and `ai/README.md`; documentation-only merges here therefore do not change production, and code merges here do **not** reach production until the same change is made in the production repository. This comparison is repeatable; see [VALIDATION_2026-12-06.md](../audit/VALIDATION_2026-12-06.md).

## 2. Health checks

| Service | Check | Evidence |
|---|---|---|
| AI service | `GET /health` (no token) — model name, dimension, weights; Railway health check path `/health`, 120 s timeout (`ai/railway.json`) | source |
| Backend | **no dedicated health endpoint and no Spring Actuator** is configured. Practical checks: `GET /login.html` -> 200; `GET /site-stats` -> 200 JSON (also touches the database); `GET /routines/built-in` -> 200 (the release workflow uses the login page and built-in routines) | source; local run 2026-12-06 |
| Database | `pg_isready` in CI containers; in production only through the backend's `/site-stats` and Railway's service status | source |
| After a deploy | log shows `Started CopyMyLifeApplication` and no `ERROR`; the three checks above answer 200 | [DEPLOY.md](../DEPLOY.md) |

Read-only production smoke test used by QA: [production-readonly-checks.py](../qa/evidence/production-readonly-checks.py) (21 GET checks).

## 3. Monitoring and alerting — what exists
- **Nothing automated is documented or verified**: no uptime monitor, no error tracker, no alert routing, no log retention policy, no dashboard. Railway's dashboard shows deployment status, logs and resource graphs; whether the owner receives Railway notifications is **unknown**.
- Recommended minimum (not done): an external uptime check on `/site-stats` every 5 minutes with e-mail alert; Railway deployment-failure notifications to two team members; review of the log for `ERROR` after each release.

## 4. Incident procedure (proposal; no incident has been recorded in the repository)

| Step | Action |
|---|---|
| 1. Detect and name an owner | Who noticed, when, what the member sees. One person leads (the Project Manager unless stated). |
| 2. Classify | Use the issue severities: **Critical** (site down, data loss or exposure, money-like value wrong), **Major** (a core feature broken for many), **Minor** (cosmetic or workaround exists) — see [week13-issue-review.md](../qa/week13-issue-review.md). |
| 3. Stop the damage | Roll back (section 6) or switch a feature off (Rewards: `APP_REWARDS_ENABLED=false`; admin grants: `APP_REWARDS_ADMIN_GRANTS_ENABLED=false`). Do not edit production data by hand without a fresh backup ([BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md)). |
| 4. Preserve evidence | Copy the relevant log lines (no secrets, no member data) and the deployment ids into a GitHub Issue with a severity label. |
| 5. Fix through the normal path | Branch, pull request, review, staging retest, then production. |
| 6. Record | Add a short post-incident note to the Issue: cause, fix, what would have detected it earlier. |
| Credential leak | Rotate the secret immediately ([CONFIGURATION.md](../architecture/CONFIGURATION.md#secrets-rules)), tell the owner, check Railway logs for misuse. |

## 5. Staging, production and the release path today

1. Change goes through a pull request into this repository's `main` -> staging redeploys automatically.
2. Test on staging (the QA scripts in `docs/qa/evidence` show how).
3. Production: the same code change must be applied to the **production repository** (`Elsico12/CopyMyLife`) `main`, which deploys to production on push. Before it, take a database backup if the change touches entities or Rewards, and read the code-freeze rules (README, *Code freeze and Beta*).
4. The designed alternative (tag `vX.Y.Z` -> tests -> deploy) is in [DEPLOY.md](../DEPLOY.md#releasing-to-production) and is **not active for production**.
5. After deploy: section 2 checks; record the deployment id in the release notes.

Release history: `v0.9.0` (2026-11-21, the only run of the release workflow), `v0.9.1-beta` (unpublished tag), **`v0.9.2-beta`** (published pre-release, commit `c927eb8`). Notes: [RELEASE_NOTES.md](../RELEASE_NOTES.md) (historical) and [releases/v0.9-beta.md](../releases/v0.9-beta.md).

### Pull-request checks (added 2026-12-06)
`.github/workflows/pr-checks.yml` runs on every pull request (not on pushes or tags): a focused test subset, database script and integrity checks on throwaway PostgreSQL 18 databases, the AI tests when `ai/` changes, and documentation consistency checks. It uses **no secrets**, never contacts staging or production and never deploys; the release path above is unchanged. What it runs, how long it takes, how to reproduce a failure and its limits: [CI.md](CI.md). Not yet run on GitHub at the time of writing.

## 6. Rollback

| Scope | How | Database step |
|---|---|---|
| Production backend or AI service | Railway -> service -> Deployments -> last good deployment -> Redeploy. Known good references recorded in the project: `042aefdc` (`a69a8e2`, current); earlier `c131c959` (`1fbd518`) and `3ea9e85e` (`6d8fa90`) | none: all schema changes so far are additive |
| Staging | revert the pull request on GitHub and merge the revert | none |
| A feature | set its flag to `false` and redeploy/restart (Rewards) | none (tables stay) |
| Data | restore from a backup into a **separate** database first, compare, repair rows | see the recovery table in [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) |

No rollback was rehearsed and recorded for the Beta release (listed as a gap in [CHARTER.md](../CHARTER.md)).

## 7. Routine operator tasks
- Weekly: open the production site, check `/site-stats`, skim the Railway log for `ERROR`.
- Before a release: backup if the database is touched; confirm which hand-run scripts the release needs ([MANUAL_SQL_SCRIPTS.md](../database/MANUAL_SQL_SCRIPTS.md)).
- After a release: smoke test, update the release notes with the deployment id.
- Monthly (proposal): rotate nothing that works unless leaked; review administrator accounts (`SELECT email FROM users WHERE role='ADMIN'` through the owner's own access, never in a document); check that QA accounts are still labelled as such.
