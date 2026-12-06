# Database migration strategy (proposal)

Status: **PROPOSAL, not adopted, nothing implemented** (detailed adoption notes were added in sections 5 to 10 on 2026-12-06). Hibernate's `ddl-auto=update` is still the only schema mechanism, and this document does not change that. Written 2026-12-06 after reading the entities, the startup classes and `db/manual`.

## 1. Current mechanism and its limits

| Aspect | Today |
|---|---|
| Tables, columns, plain FKs and uniques | Created or added by Hibernate on every start |
| Constraints Hibernate cannot create (expression and partial indexes, triggers, widened checks) | Startup classes (`FriendshipPairIndex`, `ReportConstraints`, `RoutineCopyConstraints`) or hand-run scripts in `db/manual` |
| Record of what was applied where | None in the database; only release notes and owner memory |
| Baseline DDL | None (16 of 40 tables have no `CREATE TABLE` script) |
| Rollback of schema | Not needed so far because every change was additive |

Risks that follow: an environment can silently miss a hand-run script (a fresh database lacks three protections, see [DATABASE_GUIDE.md](DATABASE_GUIDE.md) section 4); `ddl-auto=update` can never rename, drop or retype a column, so the first non-additive change will have no safe path; two instances starting at once both run DDL.

## 2. What must NOT be done
- Do not switch `ddl-auto` to `validate`, `none` or `create` in the same change as adopting a tool.
- Do not run Flyway or Liquibase `baseline` or `migrate` against production without a fresh backup and a rehearsal on a restored copy.
- Do not rewrite or delete the files in `db/manual`; they are history and are referenced by release notes.

## 3. Recommended staged plan (each stage is separately approvable)

| Stage | Change | Risk | Done when |
|---|---|---|---|
| 0 | Adopt [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md) as the checklist for every new environment; record in the release notes which scripts a release needs | none (documentation) | **Done by this audit** |
| 1 | Add a read-only **schema check** to the release checklist: run `rewards_verify.sql`, `rewards_admin_verify.sql` and a new check for the three hand-only protections against staging and then production | low (SELECT only) | the checks return the expected result on both environments |
| 2 | Generate a **baseline** (`V1__baseline.sql`) from a restored production backup with `pg_dump --schema-only`, reconcile it with [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql), and add the three hand-only protections to it | medium | a database built from the baseline equals the production schema in a table-by-table diff |
| 3 | Introduce **Flyway** (recommended: SQL files, small team, PostgreSQL only) with `baseline-on-migrate` set to the production version, `ddl-auto=validate` **only on staging first** | medium | staging runs for a full release cycle with `validate` and no schema drift errors |
| 4 | Enable on production in a quiet window: backup, rehearse on a restored copy, deploy, check `flyway_schema_history`, keep `ddl-auto=update` available as the rollback by redeploying the previous version | high until rehearsed | production history table exists and the next additive change goes through a numbered file |
| 5 | Move the startup constraint classes into numbered migrations, then remove them | low | no startup DDL remains |

Why Flyway rather than Liquibase: the schema is small (40 tables), the team writes SQL already (`db/manual`), and there is no need for database-neutral change sets. Liquibase is acceptable if the team prefers XML/YAML diffs; the staging and rehearsal rules above are identical.

## 4. Rules for any schema change until Stage 4
1. Prefer **additive** changes (new nullable column, new table, new index). Anything else needs its own plan and a backup.
2. Write the matching `db/manual/<feature>.sql` (guarded with `IF NOT EXISTS`, header stating prerequisites and rollback) in the same pull request, and a read-only verification query.
3. If a change adds a value to an enum stored with a `CHECK` (as `reward_transactions.type` does), **widen the check by script**; Hibernate will not (see the hazard in [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md)).
4. Try the release against a restored backup in a `*_test` database before staging.
5. State in the release notes: which scripts to run, in which environment, in which order, and that rolling back the code needs no database step (or why it does).
6. Update [ERD_CURRENT.md](../ERD_CURRENT.md) when a table or column changes (section 9 of the guide describes the check).

---

# Detailed adoption notes (added 2026-12-06, database-safety audit)

Still a **proposal**. Nothing below is implemented: `pom.xml`, `application.properties` and production are unchanged, and no migration tool is on the classpath. The notes answer the questions a decision needs.

## 5. Evaluation of `ddl-auto=update`

| Strength | Weakness (observed or follows from how Hibernate works) |
|---|---|
| Zero setup; new tables and columns appear on start; additive changes have been shipped this way throughout the project | It only adds. It never drops, renames, retypes or tightens a column, and **never rewrites an existing `CHECK`** (the Rewards ledger needed hand-run SQL three times) |
| A fresh database builds itself | A fresh database is **not** equal to production: it lacks the e-mail index, the equipped-slot index and the audit-trail triggers (confirmed 2026-12-06, [DATABASE_GUIDE.md](DATABASE_GUIDE.md) section 4) |
| | No record in the database of what ran where; two instances starting together both run DDL; a failed DDL statement at start is only logged (Hibernate's default is not to halt on schema errors), so the application may still run on a half-updated schema |
| | Hibernate-generated constraint names are hashes, so scripts cannot name them |

Verdict: acceptable **while every change is additive and a person checks the hand-run list**; not acceptable for the first rename, type change or enum widening that nobody remembers. Moving to versioned migrations is justified, **in stages and not before the release it would otherwise delay**.

## 6. Tool choice
**Flyway (Community)** is recommended: plain SQL files (the team already writes them in `db/manual`), one dependency (`flyway-core` plus `flyway-database-postgresql`), a `flyway_schema_history` table that answers "what ran where", and a documented baseline mechanism. **Liquibase** is equally capable and the rules below apply unchanged; choose it only if the team wants XML/YAML change sets or rollback blocks. Do not adopt both. The choice is the owner's; this audit did not add either.

## 7. Baselining an existing database (Stage 2 and 3 in detail)
A baseline tells the tool "everything up to version N already exists, do not run it". Procedure, always **rehearsed first on a restored copy** (see [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md) sections 5 to 7):

1. **Freeze** the schema: no feature adds a table or column while the baseline is cut.
2. **Take a schema-only dump** from a *restored backup* of production (never from the live service): `pg_dump --schema-only --no-owner --no-privileges`. Remove tool-specific lines (such as `\restrict`). This is `V1__baseline.sql`.
3. **Reconcile** it with [reference/schema-generated-fresh-db.sql](reference/schema-generated-fresh-db.sql) (what the current code builds on an empty database). Every difference is a finding: either an extra production object (an older hand-run script, a leftover) or a missing protection. The three hand-only protections, the nine-type ledger check and the two audit triggers must be present in the baseline; `db/manual/schema_protections_verify.sql` returns `PASS` for all six rows when they are.
4. **Prove equivalence**: build an empty database from `V1__baseline.sql` and compare it with the restored production copy table by table (the signature query in `scripts/check_backup_restore.py` compares columns, constraints, indexes, triggers and sequences). The 2026-12-06 audit ran the same comparison between a database built from the reference schema plus the manual scripts and its dump-and-restore copy: identical.
5. **Baseline, do not migrate**, on each real environment, only after a fresh backup: `flyway baseline -baselineVersion=1` (or `spring.flyway.baseline-on-migrate=true` with `baseline-version=1`). This writes one row to `flyway_schema_history` and changes **no** table. Staging first, a full release cycle, then production in a quiet window.
6. From then on every schema change is a numbered file (`V2__...sql`) in version control, reviewed in a pull request, applied once, recorded in the history table.

## 8. What happens to the existing `db/manual` files
- They stay **exactly as they are**: they are history, referenced by release notes, and some are the only record of a production step. Do not edit, move or delete them (the 2026-12-06 change to two Rewards scripts only made reruns safe).
- Their *effect* is already inside `V1__baseline.sql` (the baseline is taken from a database that ran them). A new environment must **not** run them after the baseline; [MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md) then gets a banner "frozen; superseded by migrations from <date>".
- The `*_verify.sql` files and `schema_protections_verify.sql` stay useful as read-only post-checks.
- The startup classes (`FriendshipPairIndex`, `ReportConstraints`, `RoutineCopyConstraints`) keep running until Stage 5 moves their SQL into migrations; running both is harmless because they are idempotent.

## 9. Preventing accidental destructive schema changes
| Control | How | Stage |
|---|---|---|
| Hibernate may not change the schema | `spring.jpa.hibernate.ddl-auto=validate` once Flyway owns the schema (fails at start if entities and tables disagree, instead of altering anything) | 3, staging first |
| The tool may not wipe a database | `spring.flyway.clean-disabled=true` (default in recent versions; keep it explicit), never `flyway clean` outside a `_test` database | 3 |
| No silent reordering | `spring.flyway.out-of-order=false`, `validate-on-migrate=true`; applied files are immutable (a changed checksum stops the start) | 3 |
| Review gate for dangerous SQL | a pull-request check (a short script in `.github/`) that fails a new migration containing `DROP TABLE`, `DROP COLUMN`, `TRUNCATE`, an unguarded `DELETE` or `UPDATE`, or `ALTER COLUMN ... TYPE`, unless the pull request carries an explicit owner-approved label | 3 |
| Backup before schema release | the release checklist requires a dump and a restore rehearsal for any release containing a migration ([BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md) section 6) | 1 |
| Expand, then contract | destructive changes are split over two releases: first add and dual-write, later remove once nothing reads the old column | 4 onward |
| Rollback is the previous version | migrations are forward-only; a bad one is fixed by a new migration, or by restoring the backup into a new database (section 3.2 of the backup document) | 4 |

## 10. What this audit changed, and what it did not
- Added a read-only way to check the six hand-dependent protections on any environment (`db/manual/schema_protections_verify.sql`, Stage 1 of the plan above), and three local scripts (`scripts/check_manual_sql_order.py`, `check_schema_integrity.py`, `check_backup_restore.py`) that a future migration tool must keep passing.
- Fixed the one verified ordering defect in the manual scripts ([MANUAL_SQL_SCRIPTS.md](MANUAL_SQL_SCRIPTS.md)); a baseline taken after this date does not need to care.
- Did **not** add Flyway or Liquibase, did **not** change `ddl-auto`, did **not** touch production or staging. Stages 2 to 5 await the owner's decision and a rehearsal on a restored copy.
