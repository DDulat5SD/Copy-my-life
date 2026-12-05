# Week 13 production test summary

Date: 2026-12-05 · URL: https://copymylife-production.up.railway.app · Commit `1fbd518` · Deployment `c131c959` (SUCCESS).
Full table: [test-cases.md](test-cases.md). Raw evidence: `production-api-run-2026-12-05.txt`, `production-api-results-2026-12-05.json`.

| Result | Count |
|---|---|
| PASS | 34 |
| FAIL | 1 (TC-10: stale sign-in error message, Minor) |
| BLOCKED | 13 (need an approved QA account) |
| NOT TESTED | 0 |
| Total | 48 |

- All 13 Must-have stories have at least one passing edge case on production (empty fields, wrong format, very long text, duplicate e-mail, wrong password, logged-out access to protected pages).
- No production data was created, changed or deleted. No real user account was used; no e-mail was sent; no paid AI call was made.
- The 13 BLOCKED rows are the normal signed-in cases. They are covered by the automated suite (1,209 tests: 1,207 passed, 0 failed, 2 skipped) and by browser checks on an isolated local copy, but have not been run on production.
- Post-deployment checks on 2026-12-05: 94 of 94 deployed static files match the commit; no database change (row counts equal the pre-release backup apart from one ordinary first check-in); no startup errors.
- Only failure: TC-10. Fix prepared (`0b6f321`, branch `fix/login-stale-error-banner`), not yet pushed, reviewed or deployed.
