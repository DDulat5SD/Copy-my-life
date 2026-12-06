# Security incident handling (guidance)

Written 2026-12-06 by the security and privacy audit. A practical checklist for a small team. It **adds** to [OPERATIONS.md](OPERATIONS.md) (health checks and rollback) and does not replace it. Nothing here has been rehearsed with a real incident, and nothing here is a legal duty: whether a leak must be reported to authorities or members is a question for the project owner and a qualified adviser. Names and contact details are not written here on purpose; the owner keeps them privately.

## 1. Roles
| Role | Who (owner fills in privately) | Does |
|---|---|---|
| Incident lead | Project Manager | decides, communicates, keeps the timeline |
| Technical lead | a developer with Railway access | contains, investigates, fixes |
| Scribe | anyone | writes down every action with the time |
Only people who hold Railway and GitHub access can act on production; the repository cannot.

## 2. Classify (first 15 minutes)
| Severity | Examples | Target |
|---|---|---|
| **Critical** | production database or backup exposed; a secret in Git or logs (JWT secret, database password, Mailjet keys); an administrator account taken over; members' e-mails or passwords hashes leaked | start now, contain within the hour |
| **High** | a working account-takeover or cross-member data read; stored XSS in a public page; admin endpoints reachable without ADMIN | contain the same day |
| **Medium** | an IDOR on non-sensitive data, missing rate limit, upload bypass without a way to run it | fix in the next release |
| **Low** | information disclosure of no real consequence, hardening gaps | backlog |

## 3. Contain (choose the smallest action that stops the harm)
| Situation | Action | Reversible? |
|---|---|---|
| Leaked **JWT secret** | change `JWT_SECRET` in Railway and redeploy: every session ends at once; members sign in again | yes |
| Leaked **database password or connection string** | rotate the database credentials in Railway, update the backend variables, redeploy; check access logs if Railway offers them | yes |
| Leaked **Mailjet keys** | revoke and recreate them in Mailjet, update the variables | yes |
| Leaked **AI token** | change `CML_AI_TOKEN` on both services | yes |
| **One member** compromised | an administrator bans the account (the token stops working immediately); the member resets the password (this also ends every session) | yes |
| **Administrator** compromised | ban the account through another administrator, or set `role = 'USER'` in the database; rotate `JWT_SECRET`; review what that account did (Rewards actions are in `admin_reward_actions`; other admin actions are **not** recorded, so compare against the latest backup) | partly |
| **Rewards abuse** | `APP_REWARDS_ADMIN_GRANTS_ENABLED=false`, then `APP_REWARDS_ENABLED=false` if needed | yes |
| **Stored XSS** or hostile content | an administrator hides or removes the item (admin pages), then fix and regression-test; if the pages themselves are vulnerable, redeploy the previous good deployment ([OPERATIONS.md](OPERATIONS.md)) | yes |
| **Hostile file** in uploads | remove the file from the volume (with whatever access Railway provides) after recording its name; the serving filter already serves only image and video types with `nosniff` | no |
| **Abuse or flood** | Railway can pause or restrict the service; the per-address limits are per instance and in memory | yes |
Do **not** delete data, logs or backups to "clean up" before evidence is saved.

## 4. Preserve evidence
Record times, request ids and member ids; save relevant Railway log excerpts **without** pasting tokens or passwords into chat or documents; take a fresh database dump ([BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) section 5) before any repair; keep it outside the repository.

## 5. Investigate
Find the entry point and the time window; list what could have been read or changed (use [THREAT_MODEL.md](../security/THREAT_MODEL.md) and the data list in [DATA_RETENTION.md](../security/DATA_RETENTION.md)); check whether the same weakness exists elsewhere; reproduce on a **local** copy only.

## 6. Fix and recover
Fix on a branch from `main` with a regression test, review by a second person, then the owner deploys. Restore data only through [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) section 9 (rollback decision order). After a secret rotation, confirm sign-in, sign-up and a password reset on the live site and check the AI service health.

## 7. Communicate
- Inside the team: one channel, one lead, written timeline.
- Members: if their data may have been exposed, tell them plainly what happened, what data, what they should do (for example choose a new password) and who to contact. Do not guess; say what is unknown.
- Whether authorities, the university or a supervisor must be told is the owner's decision; check the course and local rules instead of assuming.
- Reporters of a vulnerability ([SECURITY.md](../../SECURITY.md)): thank them and tell them when it is fixed.

## 8. After the incident (within a week)
Write a short review: timeline, cause, what worked, what did not, actions with owners and dates. Update [THREAT_MODEL.md](../security/THREAT_MODEL.md), add a regression test, and record the incident in `docs/audit/` or the release notes. Close the loop on any secret that was exposed: rotated, old value dead, confirmed.

## 9. Known gaps that slow an incident down
- No monitoring or alerting; the team finds out from members or by chance ([OPERATIONS.md](OPERATIONS.md)).
- No record of direct administrator moderation actions; no record of who holds `ADMIN`.
- No verified backup schedule or timed restore.
- Production variables cannot be inspected from the repository; the owner must keep a private list of which secrets exist and where.
- No on-call arrangement; response depends on who reads messages.
