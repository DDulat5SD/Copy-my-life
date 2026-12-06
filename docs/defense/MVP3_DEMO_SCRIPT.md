# Milestone 3 defense: 15-minute demo script

Official format: **10 minutes of demonstration + 5 minutes of questions**. Product 4 min, Quality 3 min, Repository 3 min, then Q&A 5 min ([MVP3_QA.md](MVP3_QA.md) has the answers). Everything below is based on verified behaviour; where something is **not** verified or **not** available, the script says what to say instead of pretending.

**Timing at a glance:** Product 4:00 + Quality 3:00 + Repository 3:00 = 10:00 of demonstration, then 5:00 of questions = 15:00. The practical step-by-step list for the clean-account demo is in [LIVE_DEMO_CHECKLIST.md](LIVE_DEMO_CHECKLIST.md).

**Before the defense (the human checklist)**
- [ ] Production is up: open https://copymylife-production.up.railway.app and check the Railway deployment is `042aefdc` (commit `a69a8e2`) or newer and SUCCESS.
- [ ] Decide who speaks: Product (frontend / designer), Quality (QA owner), Repository (project manager), backend questions (backend developer). Each member must be able to explain their own area.
- [ ] Have a clean sign-up identity ready: a new name and an e-mail address controlled by a team member. **No pre-filled accounts and no hand-edited database rows are accepted.**
- [ ] Have `docs/CHARTER.md` open: it is **project-derived** (the original Milestone 2 Charter and tier are not available to the team); say so in the first minute.
- [ ] Browser tabs ready: production site, the GitHub repo, the Release page, `docs/qa/test-cases.md`, Issue #12, Pull Requests, Railway (optional).
- [ ] A screen recording is accepted only if production is down for reasons outside the team's control and then caps Beta Stability at 2 of 5 points: keep one as a fallback, but do not plan to use it.

---

## Segment 1: Product demo (4:00)

Goal: show the main user journey live on the production URL, from a clean account.

| Time | Do (on production) | Say |
|---|---|---|
| 0:00 | Open the home page as a visitor. | "CopyMyLife lets people see how others structure their day and copy it. The home page shows site statistics and starter routines." |
| 0:30 | Go to **Explore**: click a category chip, search a keyword, open a public routine. | "Visitors can browse public routines, filter by category and search. A routine shows its activities as a timeline." |
| 1:15 | **Sign up** with the clean identity (name, e-mail, strong password). Complete or skip the two-step profile setup. | "Sign-up validates every field. After it, a short setup asks for goals and interests." |
| 1:45 | **Create a routine** (private), add two 1-minute activities. | "A routine is a list of timed activities with duration and repeat days. Overlaps are refused." |
| 2:30 | **Start the routine**, start the first activity, and keep talking for about a minute (an activity can only be completed after its duration), then complete it and skip the second. | "Tracking records Completed, Skipped or Postponed. This feeds progress, streaks and the Rewards." |
| 3:15 | Open **Rewards**, claim the **daily check-in** (production has Rewards on), glance at the Shop (30 items, themes bought with Points only). | "Points and XP come only from using the app; the Shop is never paid for with money." |
| 3:45 | Switch the theme (Original, Autumn, Dark). | "Eight themes in total: three free, five unlockable in the Shop." |

**Only use steps whose result you have seen work.** The signed-in journey above was verified on **staging** (47 + 100 + 28 checks) and, for sign-in, profile, routine and activities, tracking, calendar and a few other steps, on **production** with a dedicated QA account on 2026-12-05 (TC-198 to TC-233). Making a routine public and back, and copying a QA-owned routine, were also run on production (TC-234 to TC-256). The Rewards check-in has **not** been run by the testers: rehearse it once beforehand with the clean account and record the result in `docs/qa/test-cases.md`.

**If a step fails live:** say what you expected, show the error honestly, move on. An undeclared defect found live lowers the Beta Stability score more than an honest report does.

**The charter's acceptance criteria:** the original Charter is not available, so show the project-derived page `docs/CHARTER.md` and say: "The original Milestone 2 Charter and tier are not available to us, so this page is derived from our own SRS: 47 user stories and 140 acceptance criteria. We state no tier. 121 criteria have a manual test, 43 have production evidence, 19 are listed as gaps with the reason." Walk the main flow in the order of the SRS stories US-01 to US-28 (the original scope).

---

## Segment 2: QA and defects (3:00)

| Time | Show | Say |
|---|---|---|
| 0:00 | `docs/qa/test-cases.md` on GitHub. | "Our test table has 328 cases. The original Week 10 table had 15 cases. Week 13 rebuilt it from the SRS: 48 cases on production. Week 14 added cases for every story: 121 of the 140 acceptance criteria have a manual test, 19 are listed as gaps with the reason." |
| 0:45 | The totals section of the table. | "Production and staging are never mixed. Production: 43 PASS, 0 BLOCKED (TC-41 passed after one authorized purchase), plus 21 read-only checks and signed-in QA-account runs (125 PASS). Staging: 47 + 100 + 28 checks all PASS. Nothing in the 48-case table is BLOCKED any more: the cases that were blocked in Week 13 for lack of a production QA account were run with dedicated QA accounts, and five cases passed on staging only and are counted that way. Mail flows and administrator functions were not run end to end, and we do not count staging as production." |
| 1:30 | Issue #12 and the label situation. | "GitHub issues: one, #12, severity Minor (label `Minor`, title `[Minor]`), closed by PR #13. No Critical and no Major exists. Only the `Minor` label was created because no other severity is in use." |
| 2:00 | **Bug story TC-10**, in order (below). | "One real bug from discovery to production." |

**TC-10, discovery to production (all verified):**
1. 2026-12-05, Week 13 production run: after a wrong password, submitting the empty form kept the old "Invalid email or password" next to the new field errors. Recorded as TC-10 FAIL (Minor).
2. Issue #12 `[Minor] Login keeps stale error after empty submit`.
3. Fix: 4 lines in `login.html` plus a static regression test that fails without the fix. Pull Request #13, merged as `c927eb8`.
4. Staging redeployed automatically; retest in Chrome: PASS (deployment `b1a2245f`).
5. The same change in the production repository: PR #1 merged as `a69a8e2`, Railway deployment `042aefdc` SUCCESS.
6. Production retest in Chrome: PASS; 94 of 94 static files match the repository.

---

## Segment 3: Repository (3:00)

| Time | Show | Say |
|---|---|---|
| 0:00 | README: description, features, screenshots, stack, run instructions, deployment table. | "A stranger can run the project from the README; it also lists the verified production and staging deployment sources." |
| 0:45 | Branches and Pull Requests (`#1` to `#22`: 21 PRs, one still open). | "Work goes through branches and pull requests: the baseline synchronisation (#10), documentation, the bug fix (#13). Being honest: the PRs were opened and merged by the same account and GitHub shows no recorded reviews; the team approval happened outside GitHub." |
| 1:30 | Code freeze record: README section, `docs/qa/code-freeze-announcement.md`. | "Freeze date 5 December 2026. After it only a baseline alignment, documentation and one logged bug fix were merged. The date is reported as team-confirmed; we do not have minutes." |
| 2:00 | Release page `v0.9.2-beta` (published pre-release) and its notes. | "The Beta is tagged and published with notes that list the blocked tests and known limitations. Tags do not deploy anything." |
| 2:30 | Architecture: README diagram, `docs/ERD_CURRENT.md`, `docs/BASELINE_SYNC.md`. | "Spring Boot backend serving static HTML/CSS/JS, PostgreSQL (40 tables), a private Python AI service, Railway production and staging. The original ERD image shows 13 tables and is outdated; the current model is generated from the live schema." |

---

## Segment 4: Questions (5:00)

Questions go to any member about their own area. See [MVP3_QA.md](MVP3_QA.md) for prepared, verified answers. Rule: **the person who did the work answers**.

---

## Limitations to state openly (do not hide them)
1. **Signed-in tests on production** are strong but not complete: dedicated QA accounts passed 125 steps (including follow, like and comment between two QA accounts); mail and administrator cases were not run (the Shop purchase was verified once) ([runbook](../qa/production-qa-runbook.md)).
2. **Milestone 2 Charter and tier**: not available to the team; `docs/CHARTER.md` is project-derived and states no tier and no instructor approval.
3. **Features beyond the documented SRS** (US-29 to US-46) are documented but are not claimed as agreed Milestone 2 scope.
4. **Video posts** (US-47) are not implemented (accepted limitation); Halloween cover images were removed on purpose (US-41 Partial).
5. **Mail-dependent flows** (password reset, e-mail change) and **administrator functions** were not exercised end to end on production. The Shop purchase was verified once (one Streak Freeze, QA account) and a grant was needed to afford it.
6. **Rewards are off on staging** (flags unset); on production they are on.
7. **No recorded GitHub reviews** (0 on 21 PRs) and **19 of 140 acceptance criteria without a manual test case**. Only the `Minor` severity label exists (no other severity has an issue).
8. Firefox and Safari were not tested.
