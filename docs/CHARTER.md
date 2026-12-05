# Milestone 2 Charter: case status page (PROVISIONAL)

**Status: provisional. The original Milestone 2 Charter and the assigned tier were NOT FOUND**, so nothing below states an original acceptance criterion or a tier. This page must be completed from the original charter before the Milestone 3 defense.

## What was searched
- Both repositories (`DDulat5SD/Copy-my-life`, `Elsico12/CopyMyLife`): all branches, every file name and commit message in the Git history, for "charter", "milestone" and "tier": no charter file or commit exists.
- Local folders (Downloads, project directories) for files named charter or milestone: only the instructor's `SOE205_Assignment.docx` (weekly assignments) and `SOE205_MVP3-2.docx` (Milestone 3 requirements) exist; they describe the process but contain neither this team's charter nor its tier.

## What Milestone 3 requires of this page
One page, `docs/CHARTER.md`: the Milestone 2 charter with the **final result of each criterion**. The case and tier from Milestone 2 stay the same; any scope change since then needs the instructor's written approval. No approval of a scope change exists in the repository, so none is claimed.

## Charter criteria and final results (to be completed)

| # | Original acceptance criterion (copy exactly from the charter) | Final result | Environment | Evidence | Limitation |
|---|---|---|---|---|---|
| 1 | NOT AVAILABLE: original charter missing | - | - | - | - |

## What can already be stated from evidence (not a substitute for the charter)
- The team's own acceptance criteria are the 140 numbered criteria `US-nn-ACm` in [SRS.md](SRS.md) (47 stories: 45 Done, 1 Partial, 1 Deferred). Their coverage is in [Traceability_Table.md](Traceability_Table.md): 98 criteria have a manual test case (including staging-only and production read-only evidence), 42 are recorded gaps.
- **Production** (first run on `1fbd518`, TC-10 and 21 read-only checks on `a69a8e2`, 2026-12-05): 30 PASS (29 + TC-10 after the fix), 0 FAIL now, 13 BLOCKED, 5 PASS on staging only; 21 of 21 read-only checks PASS. Signed-in criteria have **not** been exercised on production.
- **Staging** (commit `c927eb8`): 47 of 47 signed-in checks and 100 of 100 Week 14 story checks PASS, with Rewards switched off.
- Unfinished or limited items, stated honestly: video posts not implemented (US-47), Halloween cover images removed (US-41), mail flows and administrator functions untested end to end, Chrome only.
- Features added after the documented SRS (US-29 to US-46) are marked as outside the documented scope and are not claimed as agreed case scope.

## Action required
Provide the original Milestone 2 charter text and tier (from the instructor's Moodle page or the team's submission), copy its criteria into the table above, and fill the *Final result* column from the test table. Do not fill it from this page's interim summary.
