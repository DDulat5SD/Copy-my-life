# Milestone 2 Charter: case status page (PROVISIONAL)

**Status: provisional. The original Milestone 2 Charter and the assigned tier were NOT FOUND**, so nothing below states an original acceptance criterion or a tier. This page must be completed from the original charter before the Milestone 3 defense.

## What was searched (updated 2026-12-05, final pass)
- Both repositories (`DDulat5SD/Copy-my-life`, `Elsico12/CopyMyLife`): all branches, every file name and commit message in the Git history, for "charter", "milestone" and "tier": no charter file or commit exists.
- Local folders and files by name and by text (docx, md, txt): Downloads, Documents, Desktop, the audit folders and both project folders. Found and read:
  - `SOE205_Assignment.docx` (weekly assignments) and `SOE205_MVP3-2.docx` (Milestone 3 requirements): process documents, no team charter, no tier.
  - `SOE 205 week 1.docx` and `SOE 205 week 1-2.docx`: the **Week 1 project info** (problem statement, proposed solution, tech stack, team roles and rules). This is the earliest statement of the project idea (explore, copy and track routines and habits; copy one habit or a whole routine and adapt it; simple challenges such as following a routine for 7 days). It is **not** a Milestone 2 charter and has no acceptance criteria or tier.
  - `CopyMyLife.pdf` (15 pages) and `CopyMyLife_files.zip`: the **Week 10 manual QA evidence** (15 test cases) and the saved web-page assets; see [qa/week10-original-test-cases.md](qa/week10-original-test-cases.md). Not a charter.
- Not reachable from here: the course's Moodle pages and Google Drive. **The Milestone 2 Charter is most likely there.**

## What Milestone 3 requires of this page
One page, `docs/CHARTER.md`: the Milestone 2 charter with the **final result of each criterion**. The case and tier from Milestone 2 stay the same; any scope change since then needs the instructor's written approval. No approval of a scope change exists in the repository, so none is claimed.

## Charter criteria and final results (to be completed)

| # | Original acceptance criterion (copy exactly from the charter) | Final result | Environment | Evidence | Limitation |
|---|---|---|---|---|---|
| 1 | NOT AVAILABLE: original charter missing | - | - | - | - |

## What can already be stated from evidence (not a substitute for the charter)
- The team's own acceptance criteria are the 140 numbered criteria `US-nn-ACm` in [SRS.md](SRS.md) (47 stories: 45 Done, 1 Partial, 1 Deferred). Their coverage is in [Traceability_Table.md](Traceability_Table.md): 118 criteria have a manual test case (including staging-only and production read-only evidence), 22 are recorded gaps.
- **Production** (first run on `1fbd518`; TC-10, 21 read-only checks and signed-in QA-account runs on `a69a8e2` / deployment `042aefdc`, 2026-12-05): 43 PASS of the 48 cases (29 + TC-10 after the fix + 13 unblocked; TC-34 and TC-38 with limited scope: a QA-owned routine and a guest visitor), 0 FAIL now, 0 BLOCKED (TC-41 passed after the project owner granted 1000 Points to the QA account and authorized one Streak Freeze purchase: 1010 -> 610 Points, one ledger row, one Freeze, replay harmless), 5 PASS on staging only; 21 of 21 read-only checks PASS; the signed-in runs gave 113 PASS and 5 BLOCKED (not authorized in that run) plus 1 BLOCKED before the grant. Only dedicated QA accounts and their own synthetic data were used.
- **Staging** (commit `c927eb8`): 47 of 47 signed-in checks and 100 of 100 Week 14 story checks PASS, with Rewards switched off.
- Unfinished or limited items, stated honestly: video posts not implemented (US-47), Halloween cover images removed (US-41), mail flows and administrator functions untested end to end, Chrome only.
- Features added after the documented SRS (US-29 to US-46) are marked as outside the documented scope and are not claimed as agreed case scope.

## Exact missing source
The Milestone 2 submission or the instructor's approved case page: the document that states **the team's case, its acceptance criteria and its tier (Foundation, Advanced or Expert)**. Obtain it from Moodle (the Milestone 2 assignment page or its feedback) or from the team's Google Drive submission, copy its criteria into the table above and fill the *Final result* column from the test table. Until then this page stays **PROVISIONAL**; no tier is claimed, none can be inferred, and no scope change is claimed as approved.

Note for the defense: the Week 1 project statement lists a *7-day challenge* idea ("follow this routine for 7 days"). There is no such feature in the application or the SRS; if the charter promised it, it is an unmet item to declare honestly.
