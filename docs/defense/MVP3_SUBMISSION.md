# Milestone 3 submission package (Moodle)

**Status: prepared, NOT submitted.** No Moodle or Google Drive submission has been made and no evidence of one exists. The Project Manager submits the link before the defense (official instruction: "the link to a Google Drive link/file in Moodle ... with the production URL, repository link, release tag, and the paths to /docs/qa and /docs/CHARTER.md; the subject line follows the format in the course syllabus"). The syllabus subject-line format was not available here: copy it from the course syllabus. Late submissions are reduced under the Late/Non-Submission Policy.

## Information to submit
| Item | Value | Verified 2026-12-05 |
|---|---|---|
| Production URL | https://copymylife-production.up.railway.app | HTTP 200; deployment `042aefdc` SUCCESS on `a69a8e2` |
| Team GitHub repository | https://github.com/DDulat5SD/Copy-my-life | HTTP 200 |
| Beta release (tag `v0.9.2-beta`, published pre-release) | https://github.com/DDulat5SD/Copy-my-life/releases/tag/v0.9.2-beta | HTTP 200 |
| README | https://github.com/DDulat5SD/Copy-my-life/blob/main/README.md | HTTP 200 |
| Test table with production results | `/docs/qa/test-cases.md`: https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/qa/test-cases.md | HTTP 200 |
| QA folder | `/docs/qa`: https://github.com/DDulat5SD/Copy-my-life/tree/main/docs/qa | |
| Charter status page | `/docs/CHARTER.md` (**provisional**): https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/CHARTER.md | HTTP 200 |
| SRS (every story Done, Partial or Deferred) | `/docs/SRS.md`: https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/SRS.md | HTTP 200 |
| Traceability matrix | https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/Traceability_Table.md | HTTP 200 |
| GitHub Issues (severity) | https://github.com/DDulat5SD/Copy-my-life/issues?q=is%3Aissue (one issue, #12, Minor, closed) | HTTP 200 |
| Pull Requests | https://github.com/DDulat5SD/Copy-my-life/pulls?q=is%3Apr | HTTP 200 |
| Defense documents | `/docs/defense/`: MVP3_DEMO_SCRIPT.md, MVP3_QA.md, MVP3_SUBMISSION.md | **exist after the defense-documents PR is merged** (404 before) |
| Test account instructions | see below | |
| Staging URL (reference) | https://copymylife-staging-staging.up.railway.app | HTTP 200 |

Links that point to `main` for the defense documents work only after the PR containing them is merged; until then they are on the branch `docs/week14-final-defense`.

## Test account instructions (the form says "if login is needed")
Login is needed for most features, and **no shared test account exists**: the defense demo starts from a clean account created live. Sign-up needs only a name, an e-mail address and a strong password (no e-mail confirmation). If the instructor wants a pre-made account, create one dedicated QA account with an address controlled by a team member, save its credentials outside the repository, and write them **only** in the Moodle text box, never in Git.

## Known limitations to list in the submission
1. Signed-in features were verified on staging and by automated tests; on production dedicated QA accounts passed 107 steps (TC-198 to TC-310), including follow, like and comment between two QA accounts. One original case remains BLOCKED (TC-41: the successful Shop purchase; the QA account is 390 Points short of the cheapest item and an administrator grant is not authorized; refusals and retry safety passed); mail and administrator cases were not run; copy and visibility were tested on QA-owned routines only; see `docs/qa/production-qa-runbook.md`.
2. The Milestone 2 Charter and tier have not been located; `/docs/CHARTER.md` is provisional and states no tier.
3. User stories US-29 to US-46 were implemented beyond the documented SRS and are not claimed as agreed scope; US-47 (video posts) is Deferred; US-41 (Halloween covers) is Partial.
4. Mail-dependent flows, administrator functions and Rewards purchases were not exercised end to end on production.
5. No recorded GitHub reviews on the pull requests and no severity labels yet.
6. Chrome only; Firefox and Safari not tested.

## Checklist before pressing Submit
- [ ] The defense-documents PR is merged (links above resolve).
- [ ] Production deployment is SUCCESS and the site opens.
- [ ] The production signed-in run was done or its absence is stated in the submission text.
- [ ] The Charter page is completed from the original charter, or the "provisional" status is stated.
- [ ] Severity labels exist and Issue #12 carries `Minor`.
- [ ] The subject line follows the syllabus format.
- [ ] Submitted by the Project Manager before the defense; keep a screenshot of the Moodle confirmation as evidence.
