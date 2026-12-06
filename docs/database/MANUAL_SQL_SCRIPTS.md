# Manual SQL scripts (`db/manual/`)

Catalogue of the 30 hand-written SQL files (the 29 historical ones plus the read-only `schema_protections_verify.sql` added 2026-12-06): what each does, when it is needed, its prerequisites, whether it is safe to run twice, and how to verify it. Written 2026-12-06 from the headers and statements of the files themselves. **Nothing here was run against production or staging.** The scripts were first read and, in the database-safety audit of the same day, **executed on isolated local PostgreSQL 18 databases** (every apply script twice, in order and in the reverse order of the two Rewards scripts; see [Verification](#verification) below and [the audit](../audit/DATABASE_SAFETY_2026-12-06.md)).

## How to read this
- **None of these files is run by the application.** `spring.jpa.hibernate.ddl-auto=update` makes almost all of the *additive* changes itself on start. The files document those changes and are the fallback if that setting is ever turned off.
- A few files do things Hibernate **cannot** do. Those are **required by hand** on any existing database that pre-dates the feature, and also on a fresh database for the parts a fresh Hibernate build lacks (see "Required by hand" below).
- Run one at a time with `psql -v ON_ERROR_STOP=1 --single-transaction -f db/manual/<file>.sql <database-url>` against a database you own, after a backup ([BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md)). Verification files only `SELECT`.
- Never run any of them against production or staging without the project owner's explicit decision. Try them first on a restored copy in a `*_test` database.
- None of the 30 files contains an unguarded `DELETE`, `UPDATE`, `DROP` or `TRUNCATE` outside comments, except the deliberate constraint replacements noted in the table (`DROP CONSTRAINT IF EXISTS` followed by `ADD CONSTRAINT`).

## Required by hand (Hibernate does not do these)
| Script | What it adds that Hibernate will not | Needed on | Idempotent | Verify |
|---|---|---|---|---|
| `users_email_unique.sql` | unique index `users_email_lower_uq` on `lower(email)` (step 1 lists duplicates and must return 0 rows first) | every database, including a fresh one | yes (`IF NOT EXISTS`) | `\d users` shows `users_email_lower_uq` |
| `rewards_items.sql` | partial unique index `ux_user_reward_items_equipped_slot`; widens `reward_transactions_type_check` to add `PURCHASE`, `FREEZE_USED` | databases that had Rewards Phase 1 or 2 (old check); the partial index on **every** database | yes since 2026-12-06 (the check is replaced only if it lacks `PURCHASE`/`FREEZE_USED`); **before** that change a rerun after `rewards_admin.sql` narrowed the check, see Hazards | `rewards_verify.sql` (Part A) |
| `rewards_admin.sql` | widens the check again (`ADMIN_*` types); append-only triggers on `admin_reward_actions`; two ledger indexes | databases that pre-date admin grants (check); the triggers on **every** database before `APP_REWARDS_ADMIN_GRANTS_ENABLED=true` | yes (`CREATE OR REPLACE`, `IF NOT EXISTS`; the check is replaced only if an `ADMIN_*` type is missing) | `rewards_admin_verify.sql` |
| `friendships_pair_unique.sql`, `report_content_targets.sql`, `routine_copied_from.sql` | same blocks the application runs on **every start** (`FriendshipPairIndex`, `ReportConstraints`, `RoutineCopyConstraints`) | nothing by hand; the application does it | yes | `email_change_requests_verify.sql` is separate; see each file's checks |

## Order for a new environment
A new database needs no script to *start*; run these after the first successful start so the tables exist:
1. `users_email_unique.sql` (step 1, then step 2).
2. `rewards_items.sql`, then `rewards_admin.sql` (in this order; both are safe on a fresh database and add the partial index and the audit triggers).
3. Run `rewards_verify.sql`, `rewards_admin_verify.sql` and `rewards_shop_v2_verify.sql` (read-only) and read the expected result written above each query.
4. Only then set `APP_REWARDS_ENABLED` and, last, `APP_REWARDS_ADMIN_GRANTS_ENABLED`.

For an **existing** database the same order applies, plus the dated scripts below if the database is older than the feature. The release notes of each release say which are needed; none is needed by a code rollback (all changes are additive).

## All 30 files
Prerequisite order inside Rewards: `rewards_ledger.sql` -> `rewards_streak.sql` -> `rewards_items.sql` -> `rewards_active_days.sql` -> `rewards_admin.sql`.

| File | Feature / story | Changes | Run needed by hand? | Idempotent |
|---|---|---|---|---|
| `admin_content_moderation.sql` | US-25 admin content | 3 nullable columns (`hidden_at`), table | no (Hibernate) | yes |
| `auth_profile_privacy.sql` | US-02, US-03 | `revoked_tokens`, 3 nullable `users` columns | no | yes |
| `calendar_event_exceptions.sql` | US-27 | table, 2 nullable columns, FKs | no | yes |
| `email_change_requests.sql` | SEC-03 | table `email_change_requests` | no | yes |
| `email_change_requests_verify.sql` | SEC-03 | SELECT only; G1-G3 must return 0 rows | read-only | yes |
| `friendships_pair_unique.sql` | US-29 | unique index on the unordered pair | no (startup class) | yes |
| `habit_tracking_statuses.sql` | US-20 | status columns, unique `uk_habit_completions_run_step` | no | yes |
| `post_likes_and_comments.sql` | US-15 | tables `post_likes`, `post_comments` | no | yes |
| `report_content_targets.sql` | US-24 | 3 columns, FKs, checks, active-report unique indexes | no (startup class) | yes |
| `rewards_active_days.sql` | Rewards | table `streak_active_days` | no | yes |
| `rewards_admin.sql` | Admin Rewards | table, indexes, check widening, append-only triggers | **yes** | yes |
| `rewards_admin_verify.sql` | Admin Rewards | SELECT only | read-only | yes |
| `rewards_items.sql` | Shop | table, column, partial index, check widening | **yes** | yes |
| `rewards_ledger.sql` | Rewards Phase 1 | `reward_accounts`, `reward_transactions`, `routine_completions.planned_step_ids` | no | yes |
| `rewards_shop_v2_verify.sql` | Rewards 2.0 | SELECT only; "needs NO migration" (catalog is in code) | read-only | yes |
| `rewards_streak.sql` | Rewards Phase 2 | `streak_days`, 5 `reward_accounts` columns | no | yes |
| `rewards_verify.sql` | Rewards 1.0 | SELECT only (Part A schema, later parts monitoring) | read-only | yes |
| `routine_assistant.sql` | AI assistant | 2 tables, 2 nullable columns | no | yes |
| `routine_category_votes.sql` | US-28 voting | 2 tables | no | yes |
| `routine_comment_likes.sql` | comment hearts | table | no | yes |
| `routine_copied_from.sql` | US-12 | `copied_from_id`, FK, index, not-self check | no (startup class) | yes |
| `routine_habits_paused.sql` | US-09 | nullable `paused_at` | no | yes |
| `routine_habits_removed.sql` | US-09 | nullable `removed_at` | no | yes |
| `routine_habits_schedule.sql` | US-06, US-08 | 3 nullable columns | no | yes |
| `routine_reminders.sql` | US-22 | 2 tables | no | yes |
| `saved_posts.sql` | US-16 | table | no | yes |
| `todo_lists_and_posts.sql` | US-23 | `todo_lists`, `todo_tasks`, `posts` | no | yes |
| `user_follows.sql` | US-13 | table | no | yes |
| `users_email_unique.sql` | one account per e-mail | unique index | **yes** | yes |
| `schema_protections_verify.sql` | database-safety audit 2026-12-06 | **read-only**: PASS or MISSING for the six protections that Hibernate alone does not provide (P1 e-mail index, P2 equipped-slot index, P3 audit triggers, P4 ledger check with nine types, P5 friendship pair index, P6 report constraints) | no (`SELECT` only) | yes |

"Idempotent" was first taken from each file's own header and guards. On 2026-12-06 it was **exercised**: `scripts/check_manual_sql_order.py` applies all 25 apply scripts twice on a database built from the reference schema, with no error (the four older `*_verify.sql` files and `schema_protections_verify.sql` only read).

## Hazards (read before running anything)
1. **`rewards_items.sql` narrowed the ledger check. FIXED in the scripts on 2026-12-06 (branch `audit/database-safety-2026-12-06`); the text below is kept as the historical description.** It drops `reward_transactions_type_check` and recreates it with only five types (`CHECK_IN`, `ROUTINE_80`, `ROUTINE_100`, `PURCHASE`, `FREEZE_USED`). If it is run **after** `rewards_admin.sql` (or on a fresh Hibernate-built database that already has the full list), the `ADMIN_*` types are rejected and every administrator grant, gift and correction fails (and is rolled back) until `rewards_admin.sql` is run again. Always run the two in the order `rewards_items.sql`, then `rewards_admin.sql`, and re-run `rewards_admin.sql` last if in doubt. The header's "safe to run more than once" is true for data, not for this ordering. (Found 2026-12-06 by reading both files, then reproduced on an isolated PostgreSQL 18 database: after the second `rewards_items.sql` the check allowed 5 types and an `ADMIN_GRANT` insert failed with a check violation. **Fix:** both scripts now replace the check only when it lacks the types they add, so a rerun leaves a wider check alone. Compatibility: a database that already ran both scripts keeps its nine-type check and needs no action; a database that was narrowed by an earlier rerun is repaired by running the new `rewards_admin.sql` once, and `schema_protections_verify.sql` check P4 detects it. The new text has **not** been applied to production or staging; it is optional there because the existing scripts already ran.)
2. **Constraint replacement is not atomic without `--single-transaction`.** The `DROP CONSTRAINT IF EXISTS` / `ADD CONSTRAINT` pairs leave a moment without a check if the second statement fails. Use `psql -v ON_ERROR_STOP=1 --single-transaction`.
3. **`users_email_unique.sql` step 2 fails while duplicate e-mails (ignoring case) exist.** Resolve duplicates by hand first; never delete members to make it pass.

## Gaps in the script set
- 16 of the 40 tables have no `CREATE TABLE` script (listed in [DATABASE_GUIDE.md](DATABASE_GUIDE.md) section 2). The scripts are therefore **not** a complete rebuild path. [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql) shows the complete fresh schema.
- Several script headers say "this script is only needed if `ddl-auto=update` is ever turned off". That is true for the tables and columns, but **not** for the protections in the first table above; do not skip them.
- Script headers refer to the application as already running the change on start; if the application's entities change, the scripts are not updated automatically. Treat the entity classes as authoritative.

## Verification
Run on 2026-12-06 against throwaway local databases only (PostgreSQL 18, names ending `_test`); nothing touched production or staging.

| Check | Command | Result |
|---|---|---|
| Order, reruns and all nine ledger types | `python scripts/check_manual_sql_order.py --host 127.0.0.1 --port <p> --user <superuser>` | 82 checks pass with the fixed scripts; with the **original** scripts the same check fails 6 ways (final check allows 5 types, `ADMIN_GRANT` rejected) |
| Protections present | `psql -f db/manual/schema_protections_verify.sql` | bare reference schema: P1, P2, P3 `MISSING`, P4 to P6 `PASS`; after `users_email_unique.sql`, `rewards_items.sql`, `rewards_admin.sql`: all `PASS`; with the old narrowed check: P4 `MISSING` |
| Constraints behave as documented | `python scripts/check_schema_integrity.py ...` | 43 probes pass ([DATABASE_GUIDE.md](DATABASE_GUIDE.md) section 4) |

To check a **real** environment, the project owner runs `schema_protections_verify.sql` (SELECT only) against staging and then production and records the answer; this audit could not and did not.
