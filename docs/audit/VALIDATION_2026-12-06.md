# Validation record, 2026-12-06

What was run for the [repository audit](REPO_AUDIT_2026-12-06.md), where, and what it returned. Everything ran on the author's computer against **isolated local resources**: a throwaway PostgreSQL 18 cluster on `127.0.0.1` (databases whose names end in `_test`) and a jar built from an exported copy of the audited commit. **Nothing was run against production or staging; nothing was deployed; no SQL was run outside the isolated databases.** Credentials used were throwaway test values and are not recorded.

## Results

| # | Check | How | Result |
|---|---|---|---|
| V1 | Markdown relative links and images (`README.md` and every `docs/**/*.md`, `ai/README.md`) | script (below) over the tracked and new files | **289 links checked, 0 broken** after the change; **97 links, 3 broken before** (the three `docs/defense/` links in `README.md` on `origin/main` at `f10516b`) |
| V2 | Restored defense documents identical to history | `git checkout 5a02b71 -- docs/defense`; restore commit contains exactly four files | 4 files, byte-identical to `5a02b71` |
| V3 | Fresh-database schema vs `ERD_CURRENT.md` | jar from the audited commit started once on an **empty** local database; `information_schema.columns` compared with every table block of the ERD | 40 tables, 284 columns, **0 differences** |
| V4 | Fresh-database constraint inventory | `pg_constraint`, `pg_indexes` | 68 foreign keys (29 CASCADE, 4 SET NULL, 35 NO ACTION), 27 unique constraints, 17 checks, 93 indexes, 6 unique indexes from startup classes; **no** `users_email_lower_uq`, **no** `ux_user_reward_items_equipped_slot`, **no** triggers |
| V5 | Seed data on a fresh database | counts after first start | 6 categories, 43 routines |
| V6 | `db/manual` coverage | script over the 29 files and the 40 entities | 24 tables have a `CREATE TABLE`; 16 do not; no script creates a table that is not an entity |
| V7 | API endpoint count | generator vs `grep` of mapping annotations | 210 = 84 GET + 67 POST + 31 PUT + 28 DELETE |
| V8 | API access column vs a running local instance | `python scripts/check_api_access.py http://127.0.0.1:<port>` | **210 of 210** match (19 Public, 191 refused when unauthenticated) |
| V9 | Security headers and unauthenticated status codes (local) | `curl` | `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy`, CSP **report-only**; `/rewards/me` 403, `/admin-api/users` 403, `/admin-api/rewards/config` 401, `/uploads/posts/x.png` 403; wrong login 401 with the generic message; register with a 3-character password 400 **without** a message |
| V10 | QA statistics from the files | `check.py` consistency script (audit folder, outside the repository) | 47 stories (45 Done, 1 Partial, 1 Deferred); 140 acceptance criteria (SRS and matrix identical sets); **328** test cases, none undefined or duplicated; production 48-case table 43 PASS / 5 staging-only / 0 BLOCKED / 0 current FAIL; no TODO left in the SRS |
| V11 | Secret leakage | regex scan (JWT, Bearer, key assignments, PEM, connection strings with passwords, cloud and GitHub tokens) over every tracked and new text file (670) | **0 secrets** in new or changed files. The 51 pattern hits in existing files are the **test-only** Base64 signing keys written into Java test classes (decode to the words "test-only-key..."), documented as test values |
| V12 | AI service tests | `pytest ai/tests` with the model folder and without `CML_AI_TOKEN` | **73 passed** |
| V13 | Full backend suite | `./mvnw verify` on an export of the audited code, `TEST_DB_URL` pointing at an isolated local `*_test` database | see the line below this table |
| V14 | Git state | `git status`, `git diff --stat` | only documentation, one helper script pair under `scripts/` and the generated reference changed; no application code, no resources, no SQL under `db/` changed |
| V15 | Production source comparison | `git ls-tree` of `src`, `ai`, `db` in both repositories (production `origin/main` `a69a8e2`) | identical except ten Halloween JPEGs (production only) and `ai/README.md` |

**V13 result:** `BUILD SUCCESS` in 57 min 18 s: **1,211 tests, 0 failures, 0 errors, 2 skipped** (the two skipped tests are `LifestyleMatchingAiIntegrationTest`, which needs the live AI service and is the one class the report check allows to skip). `python .github/scripts/check_test_reports.py target/surefire-reports src/test/java --allow-skip LifestyleMatchingAiIntegrationTest` then confirmed: 77 test classes, every class ran. The browser (headless Chrome) scripts are part of this run. Earlier notes cite 1,210 tests for the Beta; the one extra test was added with the sign-in fix.

## Not run, and why
- The browser UI of production, the administrator pages and mail flows (need a person, an administrator account or a mailbox; unchanged from [coverage-gap-closure.md](../qa/coverage-gap-closure.md)).
- Any check of the live production schema, backups or Railway settings (no dashboard access, and the audit rules forbid touching production).
- `LifestyleMatchingAiIntegrationTest` (needs the live AI service; the suite's report check allows it to be skipped, as the release workflow does).
- A restore of a real production dump (the dump holds member data and was not opened).

## The link check
```
python scripts/check_links.py        # from the repository root
```
The script is `scripts/check_links.py`; it reads every tracked and untracked `*.md`, ignores code blocks and external URLs, and fails if a relative target does not exist.
