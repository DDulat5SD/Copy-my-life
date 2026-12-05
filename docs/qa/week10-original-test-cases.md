# Week 10 manual QA table: the original evidence (found 2026-12-05)

Earlier Week 13 and Week 14 documents in this repository said that no Week 10 manual test table existed. That was true of **both repositories** but not of the team's files: a 15-page PDF named `CopyMyLife.pdf` (6.4 MB) exists in the project owner's local Downloads folder and is the original **Week 10 manual QA evidence**. This page records what could be verified about it. The PDF itself is **not** committed: its screenshots show a test e-mail address and it is large.

## What the file is
- Header on every page: `COPYMYLIFE | WEEK 10 / MANUAL QA`, page counter `01 / 15` to `15 / 15`, footer "15 TEST CASES".
- One test case per page: ID `TC-nn`, title, category, a green **PASS** badge, two screenshots (browser frame showing `copymylife-production.up.railway.app`), and three boxes **TEST / EXPECTED / ACTUAL**.
- The PDF is image-only (no text layer) and no OCR or PDF-rendering tool was available, so only what could be read on screen is recorded below.

## What was verified (read from the rendered pages)
| W10 ID | Title | Category | Test | Expected | Actual | Result |
|---|---|---|---|---|---|---|
| W10-TC-01 | Successful registration | Authentication | Sign up with a new valid email and password. | A new account becomes available. | New user profile opened successfully. | PASS |
| W10-TC-02 | Duplicate email rejected | Authentication | Register again with an existing email. | (not read) | (not read) | PASS (badge) |
| W10-TC-03 | Login with valid credentials | (not read) | (not read) | (not read) | (not read) | PASS (badge; title from the page thumbnail) |
| W10-TC-04 | Incorrect password blocked | (not read) | (not read) | (not read) | (not read) | PASS (badge; title from the thumbnail) |
| W10-TC-05 | Unauthorized profile access | (not read) | (not read) | (not read) | (not read) | PASS (badge; title from the thumbnail) |
| W10-TC-06 | Routine created successfully | (not read) | (not read) | (not read) | (not read) | PASS (badge; title from the thumbnail) |
| W10-TC-07 to W10-TC-15 | not read | | | | | **not verified** |

## Important limits
- Pages 7 to 15 and most of the TEST / EXPECTED / ACTUAL text of pages 2 to 6 were **not read**. Nothing here is a statement about them beyond what is shown.
- **ID collision:** the PDF's `TC-01` to `TC-15` are *not* the `TC-01` to `TC-48` of [test-cases.md](test-cases.md) (a different table written in Week 13). To avoid confusion the original IDs are written `W10-TC-nn` here. The two tables do not contain the same cases.
- The Week 10 cases were run on the **production URL** in Week 10 and passed; they are historical evidence of the state at that time, not of the current deployment.
- The Week 10 table has 15 cases; the course asks for every acceptance criterion to be covered (`140` criteria: see [Traceability_Table.md](../Traceability_Table.md)).

## Action for a team member
Open `CopyMyLife.pdf` and transcribe pages 3 to 15 (ID, title, TEST, EXPECTED, ACTUAL, result) into the table above, or export the source table the PDF was generated from. Do not commit the PDF without checking its screenshots for personal data.
