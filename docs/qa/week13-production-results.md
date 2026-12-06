# Week 13 test summary

> **Status update 2026-12-06.** The first table below is the result of the **first** production pass of 2026-12-05 (13 cases BLOCKED for lack of a QA account) and is kept unchanged as history. The later sections of this file and [test-cases.md](test-cases.md) record how those cases were closed: the **current** result of the 48-case production table is **43 PASS, 5 PASS on staging only, 0 BLOCKED, 0 failing** (TC-10's first failure is kept as history).

Date: 2026-12-05. Full table and evidence: [test-cases.md](test-cases.md), `docs/qa/evidence/`.

## Production (https://copymylife-production.up.railway.app, commit `1fbd518`, deployment `c131c959`)
| Result | Count |
|---|---|
| PASS on production (first run, commit `1fbd518`) | 29 |
| PASS on staging only (guest write requests; wrong paths in the first production pass corrected) | 5 |
| FAIL at the first run | 1 (TC-10: stale sign-in error message, Minor). Fixed in this repository (Issue #12, PR #13) and on production (production repository PR #1, merge `a69a8e2`, deployment `042aefdc`); **retested PASS on production on 2026-12-05** and PASS on staging. The historical FAIL is kept in the test table |
| BLOCKED | 13 (signed-in cases; no production QA account) |
| NOT TESTED | 0 |
| Total | 48 |

No production data was created, changed or deleted; no real account, e-mail or paid AI call was used.

## Staging, latest (commit `c927eb8` = `main` after PR #13, deployment `b1a2245f`, SUCCESS 09:16:46Z, started in 7.1 s, 0 errors, no data writes)
- TC-10 retest in Chrome: PASS. Signed-in suite rerun: 47 of 47 PASS. 94 of 94 static files match; eight themes 200.

## Staging, earlier run (commit `c905736`, deployment `fc538d7e`)
- Deployment SUCCESS (08:31:44Z), started in 7.2 s, 0 errors, no data writes at startup. The staging AI service was skipped (no `ai/` change).
- Signed-in suite with dedicated QA accounts: **47 of 47 PASS**. All 94 static files match the commit; the eight themes load; admin API refuses guests.
- Rewards flags (`APP_REWARDS_ENABLED`, `APP_REWARDS_ADMIN_GRANTS_ENABLED`) are **not set** on staging, so Rewards and the Shop are off there (they answer `enabled: false`). Retesting Rewards 2.0 needs a project owner to set both to `true` on the staging service.

## Automated tests
- Team repository after the synchronisation (PR #10): 1,210 tests, 0 failures, 0 errors, 2 skipped (live AI service), BUILD SUCCESS, Java 21, isolated PostgreSQL 18.

## Week 14 update (2026-12-05)

The 48 production cases above are unchanged. The Week 14 audit added 100 staging checks for the 15 original stories and 19 added stories that the table did not cover (all PASS on staging `c927eb8`; production not tested for them) and numbered every acceptance criterion. See the end of [test-cases.md](test-cases.md) and [../Traceability_Table.md](../Traceability_Table.md). The signed-in cases remain BLOCKED on production.

## Update after the production fix (2026-12-05)

- **Production** now runs `a69a8e2` (deployment `042aefdc`, SUCCESS, started in 7.2 s, 0 errors, no data writes). The deployed `login.html` has the fix; all 94 static files equal this repository's `main`.
- **TC-10: PASS on production** (Chrome). **21 read-only production checks: 21 of 21 PASS** (TC-149 to TC-169, GET only, no account).
- **Production status now:** 30 PASS (29 + TC-10), 13 BLOCKED, 5 PASS on staging only, 0 FAIL; plus the 21 read-only checks. The 13 BLOCKED cases and every signed-in Week 14 case still need a dedicated production QA account.

## Update after the production QA-account run (2026-12-05)

A dedicated account (`QA Week14 Tester`, registered by the project owner) was used on production (deployment `042aefdc`). The runner `production-qa-signed-in.py` ran **without** `--allow-public` and `--allow-rewards`: **36 steps: 31 PASS, 0 FAIL, 5 BLOCKED** (TC-198 to TC-233 in [test-cases.md](test-cases.md)). Eight of the 13 BLOCKED cases (TC-02 owner-executed, TC-07, 13, 14, 16, 26, 28, 36) are now PASS on production; **5 stay BLOCKED**: TC-30 follow, TC-32 like and comment on others (partial evidence), TC-34 copy, TC-38 public toggle (partial evidence), TC-41 Rewards and Shop. Production now stands at 38 PASS, 5 PASS on staging only, 5 BLOCKED, 0 FAIL (TC-10 kept as a historical FAIL). Cleanup is documented in the test table; two library habits could not be deleted (an observation, see the issue review).

## Update after the visibility, copy and read-only Rewards run (2026-12-05)

With the same dedicated account, a new synthetic routine owned by the QA account was made public for about three seconds, opened as a visitor, copied (own routine only), made private again and deleted; Rewards were read with GET requests only. **23 steps, 23 PASS** (TC-234 to TC-256 in [test-cases.md](test-cases.md)). The cleanup was proven on staging first (including a forced failure). TC-34 and TC-38 are now PASS on production **with limited scope** (QA-owned routine, guest visitor). Production now stands at **40 PASS, 5 PASS on staging only, 3 BLOCKED (TC-30 follow, TC-32 like and comment on others, TC-41 Rewards writes and Shop purchase), 0 FAIL** (TC-10 kept as a historical FAIL). Verified afterwards: guest 404 for both QA routines, public list and site statistics unchanged, Rewards ledger unchanged (one earlier CHECK_IN of 10 Points).

## Update after the social-interaction run (2026-12-05)

With two dedicated QA accounts (`QA Week14 Tester` and `QA Week14 Tester 2`), on one new synthetic routine that was public only during the interaction part: follow and unfollow, like and unlike, comment, reply, comment like, removal by the author and refusal for a non-author, plus the error cases (duplicate follow, self-follow, non-existent member, empty and over-long comment, visitors). **40 steps, 40 PASS** (TC-257 to TC-296 in [test-cases.md](test-cases.md)). The cleanup was proven on staging first (including a forced failure) and verified independently afterwards. TC-30 and TC-32 are now **PASS on production**. Production now stands at **42 PASS, 5 PASS on staging only, 1 BLOCKED (TC-41 Rewards writes and Shop purchase), 0 FAIL** (TC-10 kept as a historical FAIL).

## Update after the Rewards and Shop run (2026-12-05)

The project owner authorized a purchase test with the dedicated QA account. The cheapest item is **Streak Freeze at 400 Points**; the account has **10** (one check-in), so it is **390 Points short**. No balance was edited and no administrator Points were awarded. The remaining checks passed on production: **14 steps: 13 PASS, 1 BLOCKED** (TC-297 to TC-310): the Shop, balance and history are readable; refused purchases (not enough Points, level-locked, missing or malformed key, unknown item, visitor) and an unowned equip are refused with the right reason; a repeated refused request with the same key is harmless; nothing was charged or written. The successful purchase, its deduction, the purchase record and the inventory entry are **BLOCKED**, so **TC-41 stays BLOCKED**. Automated evidence for the success path: 92 local Rewards tests, 0 failures. Production now stands at 42 PASS, 5 PASS on staging only, 1 BLOCKED, 0 FAIL.

## Update after the authorized purchase (2026-12-05)

The project owner granted 1000 Points to the QA account (ledger `ADMIN_GRANT` +1000) and authorized one purchase. Starting balance 1010, Streak Freeze 400 Points. **One** Streak Freeze was bought with one unique Idempotency-Key: balance **1010 -> 610** (exactly 400), **exactly one** new `PURCHASE` ledger row of -400, the Freeze in the inventory (0 -> 1, not equipped or consumed), and a replay with the same key changed nothing (**6 steps, 6 PASS**, TC-311 to TC-316). **TC-41 is now PASS on production**; the earlier BLOCKED results stay as history. Production now stands at **43 PASS, 5 PASS on staging only, 0 BLOCKED, 0 FAIL** (TC-10 kept as a historical FAIL). The QA account keeps 610 Points and one unused Streak Freeze.
