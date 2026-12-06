# Database migration strategy (proposal)

Status: **PROPOSAL, not adopted, nothing implemented.** Hibernate's `ddl-auto=update` is still the only schema mechanism, and this document does not change that. Written 2026-12-06 after reading the entities, the startup classes and `db/manual`.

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
