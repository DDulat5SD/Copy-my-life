# Database guide

How the CopyMyLife PostgreSQL schema is defined, which document or file is the source of truth for what, and what a new maintainer must know before touching the database. Facts below were checked on **2026-12-06** against the code of `main` (commit `f10516b`) by starting the application once against an **empty, isolated local PostgreSQL 18** (no production data, no production access) and reading the resulting schema. See [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql).

Related: [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md) (every file in `db/manual/`), [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md), [MIGRATION_STRATEGY.md](MIGRATION_STRATEGY.md), [ERD_CURRENT.md](../ERD_CURRENT.md).

## 1. Source of truth: which file answers which question

| Question | Authoritative source | Notes |
|---|---|---|
| What tables and columns exist right now? | The 40 `@Entity` classes in `src/main/java/com/copymylife/copymylife/model` | Hibernate creates and adds them at startup. |
| What does the live production schema look like? | Only the production database itself | [ERD_CURRENT.md](../ERD_CURRENT.md) was generated from a production backup taken on 2026-12-05 before the QA2 release. Nothing in this repository can prove today's production schema. |
| What does a brand-new database look like? | [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql) | Generated 2026-12-06; reference only. |
| Which extra constraints, indexes and triggers does Hibernate **not** create? | [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md) and the startup classes in `config/` | See section 4. |
| How are tables related (diagram)? | [ERD_CURRENT.md](../ERD_CURRENT.md) (Mermaid, 40 tables) | Matches the fresh database column for column (40 tables, 284 columns, checked 2026-12-06). |
| The Milestone 1 diagram | [CopyMyLife ERD.png](../CopyMyLife%20ERD.png) | **Outdated**: 13 tables of 40. Kept untouched as history (course deliverable). Do not use it to understand the schema. |

Rule of thumb: **code decides, ERD_CURRENT explains, the SQL scripts record what must be done by hand.** If they disagree, the entity classes win and the document is wrong.

## 2. How the schema is created and changed

- `spring.jpa.hibernate.ddl-auto=update` (in `application.properties`): on every start Hibernate **creates missing tables and adds missing columns and constraints it declares**. It never drops a column, never narrows or rewrites an existing `CHECK` constraint and never creates partial indexes, expression indexes or triggers.
- Three startup classes in `config/` add what Hibernate cannot express and run on **every** start, before the server accepts requests: `FriendshipPairIndex` (unique index on the unordered friendship pair), `ReportConstraints` (report type and target `CHECK`s and one active report per person and content), `RoutineCopyConstraints` (a routine cannot be a copy of itself). `FriendshipPairIndex` skips the index with a warning when old rows already hold both directions of a pair; the others widen or add checks idempotently (see the SQL in each class).
- Seeders add reference data when missing: `CategorySeeder` (categories), `ExploreRoutineSeeder`, `HalloweenRoutineSeeder` (built-in routines). A fresh database therefore starts with 6 categories and 43 built-in routines (counted on 2026-12-06).
- There is **no baseline DDL file and no migration tool** (no Flyway, no Liquibase). Of the 40 tables, 24 have a `CREATE TABLE` in `db/manual`; the other 16 (`users`, `routines`, `habits`, `routine_habits`, `calendar_events`, `habit_completions`, `routine_completions`, `routine_comments`, `routine_ratings`, `site_ratings`, `saved_habits`, `saved_routines`, `liked_routines`, `password_reset_token`, `friendships`, `reports`) exist only as entity classes. See [MIGRATION_STRATEGY.md](MIGRATION_STRATEGY.md) for the recommendation. Nothing was switched to Flyway or Liquibase.

### Startup schema requirements
- The database must exist and be reachable at `DB_URL`; the role in `DB_USERNAME` needs `CREATE`/`ALTER` rights on schema `public` (Hibernate DDL) and the right to create indexes.
- Use PostgreSQL 15 or newer (production runs 18). Create the database with an ICU locale so case-insensitive search works for Kazakh and Russian text (see the README, step 2). Tests refuse to run unless the database name ends in `_test`.
- The backend starts even if the optional AI service is down; it does **not** start without a database or without `JWT_SECRET`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAILJET_*` values (placeholders are enough locally). Details: [CONFIGURATION.md](../architecture/CONFIGURATION.md).

## 3. Tables by area (40)

| Area | Tables |
|---|---|
| Accounts, sessions, privacy | `users`, `password_reset_token`, `email_change_requests`, `revoked_tokens`, `user_follows`, `friendships` |
| Routines, habits, calendar | `routines`, `habits`, `routine_habits`, `calendar_events`, `calendar_event_exceptions`, `categories`, `routine_category_votes`, `routine_category_votings`, `saved_habits`, `saved_routines`, `liked_routines`, `routine_ratings`, `site_ratings` |
| Tracking, reminders | `habit_completions`, `routine_completions`, `streak_days`, `streak_active_days`, `reminder_settings`, `reminder_deliveries` |
| Comments, posts, to-do | `routine_comments`, `routine_comment_likes`, `posts`, `post_likes`, `post_comments`, `saved_posts`, `todo_lists`, `todo_tasks` |
| Rewards and Shop | `reward_accounts`, `reward_transactions`, `user_reward_items`, `admin_reward_actions` |
| Moderation, assistant | `reports`, `assistant_preferences`, `assistant_decisions` |

Naming quirks to know: the table `password_reset_token` is singular (no `@Table` name; Hibernate default); Hibernate-generated constraint names such as `uk7oj3s6uiy8ssgxrljxfw13e4y` are hashes and differ between creations, so never refer to them in scripts (the hand-written ones are named `uk_...`, `ck_...`, `idx_...`).

## 4. Constraints and indexes (counts from the fresh database)

68 foreign keys, 27 `UNIQUE` constraints, 93 indexes (including primary keys), 17 `CHECK` constraints, plus 6 unique indexes created by the startup classes.

**Rules enforced by the database** (these back the SRS rules; the services also check them):
- one rating per site member (`site_ratings.user_id`), one rating per member and routine, one like/save per member and item, one comment like per member and comment;
- one vote per member and routine, one voting period per routine (`uk_category_votes_routine_user`, `uk_category_votings_routine`);
- one friendship per **unordered** pair (`friendships (sender_id, receiver_id)` plus the expression index `uk_friendships_pair`), one follow per ordered pair, no self-follow (`ck_user_follows_not_self`);
- Rewards: Points, XP never negative, Freezes 0 to 2, `streak_best >= streak_current` (`ck_reward_accounts_*`); **one ledger entry per user and idempotency key** (`uk_reward_transactions_user_key`); one owned item per member and item (`uk_user_reward_items_user_item`); one Rewards day per member and date (`uk_streak_days_user_date`, `uk_streak_active_days_user_date`); admin action request key unique, each action corrected at most once;
- one active (OPEN or IN_REVIEW) report per reporter and content (`uk_reports_active_*`), exactly one target per report type (`chk_reports_target`);
- one e-mail change request per member, token hashes unique (`email_change_requests`, `revoked_tokens`).

**Protections that exist only if a script was run by hand** (a fresh Hibernate-built database does **not** have them; verified 2026-12-06):
| Protection | Script | Why it matters |
|---|---|---|
| Case-insensitive unique e-mail `users_email_lower_uq` | `users_email_unique.sql` | Without it two simultaneous sign-ups with the same address, differing only in letter case, could both succeed. `UserService` expects the index by name. |
| One equipped Shop item per slot `ux_user_reward_items_equipped_slot` | `rewards_items.sql` | Database backstop for the service's own check. |
| Append-only audit trail for admin Rewards actions (triggers refuse UPDATE, DELETE, TRUNCATE) | `rewards_admin.sql` | Makes the administrator audit history tamper-evident at database level. |
| Wide `reward_transactions_type_check` on a database that pre-dates the Shop or admin grants | `rewards_items.sql`, `rewards_admin.sql` | Hibernate never rewrites an existing check, so purchases or admin grants fail until it is widened. A fresh database already has the wide list. |

Whether production has each of these is recorded in the project owner's release notes, not in this repository. Confirm with the read-only checks `rewards_verify.sql`, `rewards_admin_verify.sql`, `rewards_shop_v2_verify.sql` and `email_change_requests_verify.sql` (SELECT only) before relying on them. The earlier statement in `DEPLOY.md` and the README that `users_email_unique.sql` is the only script still needed on an existing database was **incomplete**; see [the audit report](../audit/REPO_AUDIT_2026-12-06.md).

### 4.1 Verified behaviour (database-safety audit, 2026-12-06)
`python scripts/check_schema_integrity.py` builds a throwaway local database from [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql), applies `users_email_unique.sql`, `rewards_items.sql` and `rewards_admin.sql`, and tries to break each rule below with synthetic rows (each probe in a rolled-back transaction; the three race probes use two real sessions). **43 of 43 pass.** "Needs script" marks a rule a Hibernate-only database does **not** have.

| Rule | Mechanism | Needs script |
|---|---|---|
| One account per e-mail ignoring case | `users_email_lower_uq`; the second of two simultaneous sign-ups is rejected | yes (`users_email_unique.sql`) |
| One ledger row per (member, idempotency key); the same key for different members is fine; also under a two-session race | `uk_reward_transactions_user_key` | no |
| Ledger accepts exactly the nine types and rejects an unknown one | `reward_transactions_type_check` | fresh: no; existing: yes (and see section 8, D7) |
| Points never negative, Freezes 0 to 2 | `ck_reward_accounts_points`, `ck_reward_accounts_freezes` | no |
| One equipped item per cosmetic slot (also under a race); one owned row per member and item | `ux_user_reward_items_equipped_slot`, `uk_user_reward_items_user_item` | the slot index: yes (`rewards_items.sql`) |
| Admin audit trail cannot be changed: UPDATE, DELETE and TRUNCATE refused; request key unique; reason at least 5 characters; amounts match the action type | triggers `trg_admin_reward_actions_no_change` / `_no_truncate`, `uk_admin_reward_actions_request`, `ck_admin_reward_actions_*` | the triggers: yes (`rewards_admin.sql`) |
| No self-follow; no duplicate follow; follows in both directions allowed | `ck_user_follows_not_self`, `uk_user_follows_pair` | no |
| One friendship per unordered pair; unknown status rejected | `uk_friendships_pair` (startup class), `friendships_status_check` | startup class |
| A routine, post, post comment and routine comment need an existing owner or parent; a routine cannot copy itself | foreign keys, `chk_routines_copied_from_not_self` | no |
| A report has exactly one target of its own type | `chk_reports_target` | startup class |
| Soft deletion: `routines.deleted` is NOT NULL and the row stays after being set | column | no |
| Deleting a member **with a routine** is refused by the database; deleting one with only cascading rows (Rewards account, ledger, owned items) removes them; the admin audit trail is untouched | 18 `NO ACTION` foreign keys to `users` vs the cascading ones | no |

The read-only `db/manual/schema_protections_verify.sql` reports `PASS` or `MISSING` for the six items marked "yes" or "startup class", so an owner can check a real environment without writing SQL.

**Not verified here:** concurrent purchases at application level are covered by the Java test `RewardsPurchaseConcurrencyRegressionTest` family in the full suite (see [the audit](../audit/DATABASE_SAFETY_2026-12-06.md) for the run); the SQL probes show only that the database backstops hold.

## 5. Deletion, cascade and soft deletion

Of the 68 foreign keys: **29 `ON DELETE CASCADE`**, **4 `ON DELETE SET NULL`**, **35 no action** (the database refuses the delete).

- **Cascade** (child goes with parent): a member's `reward_accounts`, `reward_transactions`, `user_reward_items`, `streak_days`, `streak_active_days`, `posts`, `post_likes`, `post_comments`, `saved_posts`, `todo_lists` and `todo_tasks`, `user_follows`, `reminder_*`, `revoked_tokens`, `assistant_*`; `calendar_event_exceptions` with their event; comment likes with comment or member; category votes with their routine or member.
- **Set null**: `routines.copied_from_id` (a copy outlives the original) and the three content links in `reports` (`reported_routine_id`, `reported_post_id`, `reported_post_comment_id`), so a report survives deletion of the content.
- **No action** (blocks deletion): everything that points at `users` or `routines` from the core model, e.g. `routines.user_id`, `habits`, `routine_habits`, `calendar_events`, `habit_completions`, `routine_completions`, `routine_comments`, `routine_ratings`, `saved_routines`, `liked_routines`, `friendships`, `password_reset_token`, `email_change_requests` (the application deletes this one first) and the `reports` links to users and `routine_comments`.
- **Consequence:** a member who has routines or other core rows **cannot delete the account**. `UserService.deleteById` turns the refusal into `409` "This account still has routines, posts or other activity ... Nothing was deleted." There is no deletion policy for what to keep (ledger, audit) yet. Treat any request to erase a member's data as a manual, reviewed task, not a `DELETE FROM users`.
- **`admin_reward_actions` has no foreign keys** on purpose (ids stored as plain numbers) so the admin audit trail outlives users; it can therefore contain ids of members that no longer exist.
- **Soft deletion / hiding:** `routines.deleted`, `routine_comments.deleted` + `deleted_at` (a deleted comment keeps its replies); `routines.hidden_at`, `posts.hidden_at`, `users.profile_hidden_at` (hidden by an administrator, US-25); `users.banned`. Queries that list content must filter these; there is no database view doing it.

## 6. Rewards: balances, ledger, idempotency, inventory

- `reward_accounts` (one row per member, created on first Rewards use): `points_balance`, `xp_total`, streak fields, `freeze_count` (0-2), `time_zone`. A balance is a stored number, **not** derived from the ledger on read; the ledger is the audit trail.
- `reward_transactions`: append-style ledger with `type` (`CHECK_IN`, `ROUTINE_80`, `ROUTINE_100`, `PURCHASE`, `FREEZE_USED`, `ADMIN_GRANT`, `ADMIN_CORRECTION`, `ADMIN_GIFT`, `ADMIN_GIFT_REVOKE`), signed `points_delta` / `xp_delta`, `local_date`, `item_code` (text, so history outlives catalog changes) and `idempotency_key`, unique per member. Purchases use `"PURCHASE:" + Idempotency-Key`; a replay finds the earlier row and charges nothing.
- `user_reward_items`: what a member owns (unique per member and item) and which one is equipped.
- `admin_reward_actions`: who granted what to whom and why (reason of at least 5 characters), append-only if `rewards_admin.sql` was run.
- The catalog (30 items, 50 levels) lives **in code** (`RewardItem`), not in a table. Changing the catalog needs no migration.
- Rewards can be switched off (`APP_REWARDS_ENABLED=false`): earning and buying stop, but Hibernate still creates the tables.

## 7. Accounts, sessions, password resets, privacy data

- `users`: name, e-mail, `password` (**BCrypt hash**, never the plain text), profile fields (`bio`, `profession`, `goals`, `interests`, `avatar_url`), `role` (`USER`/`ADMIN`), `banned`, `token_version`, `profile_hidden_at`.
- Sessions are stateless JWTs; the database stores only what is needed to refuse tokens: `users.token_version` (raised on password reset, so older tokens stop working) and `revoked_tokens` (SHA-256 **hash** of each signed-out token with its expiry; indexed by expiry for clean-up).
- `password_reset_token`: the column `token` holds a **hash** of the e-mailed token (comment in `PasswordResetService`); lifetime 1 hour; at most one per member (the old one is deleted when a new one is issued).
- `email_change_requests`: pending new address, `token_hash` (unique), 30-minute link, one per member.
- Personal data stored: name, e-mail, profile text and photo URL, uploaded images (files on a volume, not in the database), routines and tracking history, reports. See [SECURITY_AND_PRIVACY.md](../security/SECURITY_AND_PRIVACY.md) for visibility, retention and deletion behaviour.

## 8. Known issues and risks (database)

| # | Finding | Severity | Recommended action |
|---|---|---|---|
| D1 | No baseline DDL and no migration tool; 16 tables have no script. A new environment depends on Hibernate and on remembering the manual scripts. | High | Adopt the staged plan in [MIGRATION_STRATEGY.md](MIGRATION_STRATEGY.md); until then follow the fresh-environment checklist in [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md). |
| D2 | Three protections exist only via hand-run SQL (section 4), and the older docs listed only one. | High (fixed in docs) | Run and verify them on every new environment; staging should have them. |
| D3 | Account deletion is refused for any member with routines; no erasure policy. | Medium | Define a retention and erasure policy before promising deletion to members. |
| D4 | `admin_reward_actions` has no FKs (by design) and no scheduled retention rule. | Low | Keep; document in privacy notes. |
| D5 | Hibernate-generated constraint names are hashes. | Low | Reference constraints by column in scripts, as the existing ones do. |
| D6 | Production schema cannot be re-verified from the repository. | Info | Re-run a read-only schema comparison against a fresh backup before each release that touches entities, and run `db/manual/schema_protections_verify.sql` (SELECT only) on each environment. |
| D7 | **`rewards_items.sql` re-run after `rewards_admin.sql` narrowed the ledger check to five types and made every admin grant fail.** Reproduced 2026-12-06 on PostgreSQL 18. | High | **Fixed in the scripts** (guarded replacement) with a regression check, `scripts/check_manual_sql_order.py`; nothing applied to production or staging. See [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md) Hazards. |
| D8 | 18 foreign keys to `users` are `NO ACTION` (calendar events, e-mail change requests, friendships (2), habit completions, habits, liked and saved routines, password reset tokens, reports (3), routine comments, completions, ratings, routines, saved habits, site ratings). Any such row blocks `DELETE FROM users`; the other 19 cascade. | Medium | Part of D3: decide the erasure policy first (anonymise, or delete in dependency order inside one reviewed transaction), then write it as a script; do not change the keys without that decision. |
| D9 | 31 foreign-key columns have no index that starts with them (for example `routines.user_id`, `routine_comments.routine_id`, `routine_completions.user_id`, `habits.routine_id`, `calendar_events.user_id`). Measured on the fresh schema 2026-12-06 with `pg_constraint` against `pg_index`. | Low now (small tables), Medium as data grows | Not changed. If listings slow down, add the indexes with additive `CREATE INDEX IF NOT EXISTS` scripts, and verify with `EXPLAIN` on a restored copy first. |
| D10 | `users.role` is free text (`varchar(255)`) with no `CHECK`; other enum columns have one. | Low | Not changed; the application writes only known values. A check would need a script, because Hibernate never adds one to an existing table. |
| D11 | Backup policy, RPO and RTO unknown; restore of a real dump never timed. | High (unverified) | See the runbook in [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md); the owner answers the four questions there. |

## 9. How to regenerate the reference schema (isolated database only)
1. Create an empty database whose name ends in `_test` on a **local** PostgreSQL (never production, never staging).
2. Start the backend once against it with test-only environment values (README step 3), wait for `Started CopyMyLifeApplication`, stop it.
3. `pg_dump --schema-only --no-owner <db>` and remove the `\restrict` lines.
4. Compare table and column names with [ERD_CURRENT.md](../ERD_CURRENT.md); update the ERD if they differ.
5. Run the three local checks against a **local** superuser connection and expect all to pass: `python scripts/check_manual_sql_order.py ...` (82 checks), `python scripts/check_schema_integrity.py ...` (43 probes), `python scripts/check_backup_restore.py ...` (18 checks). Each creates and drops its own `cml_*_test` databases and refuses a non-local host.
