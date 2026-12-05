# Week 13 test summary

Date: 2026-12-05. Full table and evidence: [test-cases.md](test-cases.md), `docs/qa/evidence/`.

## Production (https://copymylife-production.up.railway.app, commit `1fbd518`, deployment `c131c959`)
| Result | Count |
|---|---|
| PASS on production | 29 |
| PASS on staging only (guest write requests; wrong paths in the first production pass corrected) | 5 |
| FAIL | 1 (TC-10: stale sign-in error message, Minor; fix `e4b02f0` is a separate PR) |
| BLOCKED | 13 (signed-in cases; no production QA account) |
| NOT TESTED | 0 |
| Total | 48 |

No production data was created, changed or deleted; no real account, e-mail or paid AI call was used.

## Staging (https://copymylife-staging-staging.up.railway.app, commit `c905736`, deployment `fc538d7e`)
- Deployment SUCCESS (08:31:44Z), started in 7.2 s, 0 errors, no data writes at startup. The staging AI service was skipped (no `ai/` change).
- Signed-in suite with dedicated QA accounts: **47 of 47 PASS**. All 94 static files match the commit; the eight themes load; admin API refuses guests.
- Rewards flags (`APP_REWARDS_ENABLED`, `APP_REWARDS_ADMIN_GRANTS_ENABLED`) are **not set** on staging, so Rewards and the Shop are off there (they answer `enabled: false`). Retesting Rewards 2.0 needs a project owner to set both to `true` on the staging service.

## Automated tests
- Team repository after the synchronisation (PR #10): 1,210 tests, 0 failures, 0 errors, 2 skipped (live AI service), BUILD SUCCESS, Java 21, isolated PostgreSQL 18.
