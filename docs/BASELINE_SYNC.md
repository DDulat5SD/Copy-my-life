# One-time baseline synchronisation with production (Week 13)

> **Historical document (written for baseline `1fbd518`).** Its counts of "12 intentional differences" describe that baseline. When the application source of this repository was compared again with the production repository's `main` (`a69a8e2`) on 2026-12-06, only ten Halloween cover images (production only) and `ai/README.md` differed in `src`, `ai` and `db`. See [operations/OPERATIONS.md](operations/OPERATIONS.md).

> **This is not a bug fix and not a new feature.** It is a one-time baseline alignment that brings this repository's application code up to the version that production already runs. It needs explicit team approval and review under the code freeze (in effect from 2026-12-05).

## Why the repositories differed
Production deploys from the private repository `Elsico12/CopyMyLife`. This repository was created on 2026-11-21 from production commit `0790137` (the integration, PR #4), and later work (Rewards 1.0 and 2.0, the Shop, admin Rewards tools, onboarding/profile/home, the community page, accessibility and QA fixes) was committed and deployed only in the production repository. The Week 13 Beta must point to code that matches what runs in production, so this repository has to catch up first.

- **Source of truth:** `Elsico12/CopyMyLife` commit `1fbd518ee0175c375d9c2a0b088f10dd31f78721` (deployed to production, Railway deployment `c131c959`).
- **Previous baseline of this repository:** `main` at `864da75`.

## Exact comparison (tracked files, by Git blob)
| | Files |
|---|---|
| Tracked files in production `1fbd518` | 579 |
| Tracked files in this repository's `main` before | 482 |
| **Missing here** (in production only) | **132** |
| **Outdated here** (same path, different content) | **126** |
| Identical | 321 |
| Only in this repository (team work) | 35 |

The point where the repositories split is production commit `0790137`. 124 of the 126 outdated files were still byte-identical to `0790137` here, so their only difference is production's newer work; the other 2 (`.gitignore`, `ai/README.md`) are team edits and were kept. Of the 132 missing files, 10 are the Halloween images the team removed on purpose; the other 122 are new since the split. No team change in `src/` was overwritten.

## What this branch changes (commit `f04ba86`)
- **Adds 122 files:** 52 Java classes (Rewards ledger, Shop, inventory, admin Rewards, community, routine comment likes, e-mail change and others), 27 static files (`notice.js/css`, `rewards.js/css`, `admin-rewards.*`, `aurora/ocean/sakura/cyberpunk/nebula.css`, `halloween-theme.css`, onboarding, creator stats and others), 27 test classes, 4 browser checks, 11 `db/manual` scripts and `scripts/generate_dark_theme.py`.
- **Updates 124 files:** 55 Java files, 43 static files (pages, scripts, all eight themes), 21 test classes, `application.properties`, 4 browser checks.
- **Merges 1 file:** `.env.example` gains `APP_REWARDS_ENABLED=false` and `APP_REWARDS_ADMIN_GRANTS_ENABLED=false` (placeholders only).
- Total: 247 files, +58,036 / -1,338 lines.

## What was deliberately NOT copied (12 intentional differences from production)
| Path | Reason |
|---|---|
| 10 files in `src/main/resources/static/img/halloween/*.jpg` | The team removed them on purpose (they could not be redistributed); the pages show letter placeholders. |
| `.gitignore` | This repository's version already contains every rule production has, plus more (keys, dumps, backups). |
| `ai/README.md` | The team's Week 12 path fix is kept. |

## Team work preserved (35 files, untouched)
`README.md`, `docs/` (SRS, DEPLOY, INTEGRATION, RELEASE_NOTES, WEEK13_RELEASE, Traceability table, ERD, UI flow), `.github/workflows/release.yml` and its two scripts, `.env.example` (extended only), and the legacy root and `static/` prototypes (`main.html`, `profile.*`, `forgot-password.*`, `View-routine-page.*`, `static/*`). The Git history is unchanged: the branch is one commit on top of `main`.

## Verification
| Check | Result |
|---|---|
| Tracked source vs production `1fbd518` | 567 of 579 paths byte-identical; the other 12 are the intentional ones above |
| Build with Java 21 (`mvnw clean test`, openjdk 21.0.12) | **BUILD SUCCESS** (compiled and ran) |
| Full test suite, isolated local PostgreSQL 18 (`*_test` database on a throwaway cluster) | **1,210 tests run, 0 failures, 0 errors, 2 skipped** (76 classes, 57 min) |
| The 2 skipped | `LifestyleMatchingAiIntegrationTest` (needs the live private AI service); not counted as passed |
| Application starts | Yes: the Spring context loads in the suite's integration tests |
| Eight themes present | Original, Autumn, Dark in `theme.css`; Aurora, Ocean, Sakura, Cyberpunk, Nebula as separate stylesheets; files present; the UI tests that exercise them pass |
| Rewards, Shop, Admin Rewards | 30 Rewards classes compile; their tests (including the 7 purchase-concurrency tests) pass |
| Security configuration | `SecurityConfig.java` byte-identical to production |
| Secrets and unrelated files | Added lines scanned for tokens, keys, URLs with passwords and private keys: none. The only matches are the test fixture password `Audit#12345` used in tests. No `.env`, dump, jar, log or backup file is included. Developer files of production's working tree (`AdminPasswordGenerator`, `Explore back.html`, `theme.css.before-fix.bak`, the `ExploreRoutineSeeder` edit) are not included. |
| Not covered | Browser tests of Firefox and Safari; a real run against staging (see below) |

## Staging and production protection
Checked read-only in Railway on 2026-12-05:
- Staging services `CopyMyLife-staging` and `copymylife-ai-staging` deploy from **this repository's `main`** (staging environment only). Production's `CopyMyLife` deploys from `Elsico12/CopyMyLife` `main`. Pull-request deployments are off.
- **This branch and its PR change nothing in Railway.** Pushing a branch or opening a PR deploys nothing.
- **Merging to `main` will automatically update staging** (not production). `copymylife-ai-staging` only redeploys if `ai/` changes, and this PR does not change `ai/`.
- Production is unaffected: the `release.yml` production deployment runs only for tags `vMAJOR.MINOR.PATCH`, and no tag is created by this PR.

## Staging validation required after the merge (before any Beta tag)
1. Watch the staging deployment and its startup log: Hibernate adds the new Rewards, calendar-exception, reminder and community tables (additive `ddl-auto=update`; nothing is dropped). Staging has never had these tables.
2. Staging runs with Rewards off (`APP_REWARDS_ENABLED` is not set). To retest Rewards and the Shop on staging, a project owner must set the two flags to `true` on `CopyMyLife-staging` (a staging-only change that needs approval).
3. Repeat the Week 13 production test table on staging, plus: register and sign in with a staging QA account, create, copy and track a routine, check in, open the Shop, switch all eight themes.
4. Only then tag the Beta on the merged commit.

## Approval needed from teammates
1. Accept this one-time synchronisation under the freeze (it is a baseline alignment, not a fix).
2. Review at least: the 12 intentional differences above, `application.properties`, `SecurityConfig.java` (unchanged from production), and the `db/manual` scripts.
3. Approve the staging update that follows the merge, and who sets the staging Rewards flags.
