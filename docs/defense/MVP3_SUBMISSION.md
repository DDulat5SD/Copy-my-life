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
| Charter status page | `/docs/CHARTER.md` (**project-derived**; the original Charter and tier are not available): https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/CHARTER.md | HTTP 200 |
| SRS (every story Done, Partial or Deferred) | `/docs/SRS.md`: https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/SRS.md | HTTP 200 |
| Traceability matrix | https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/Traceability_Table.md | HTTP 200 |
| GitHub Issues (severity) | https://github.com/DDulat5SD/Copy-my-life/issues?q=is%3Aissue (one issue, #12, labels `bug` and `Minor`, closed by PR #13) | HTTP 200 |
| Pull Requests | https://github.com/DDulat5SD/Copy-my-life/pulls?q=is%3Apr | HTTP 200 |
| Defense documents | `/docs/defense/`: MVP3_DEMO_SCRIPT.md, MVP3_QA.md, MVP3_SUBMISSION.md | HTTP 200 on `main` (merged; latest PR #22, merge `9b4fedd`) |
| Test account instructions | see below | |
| Staging URL (reference) | https://copymylife-staging-staging.up.railway.app | HTTP 200 |

All links above point to `main`, which contains the defense documents, the QA folder and the Charter page.

## Test account instructions (the form says "if login is needed")
Login is needed for most features, and **no shared test account exists**: the defense demo starts from a clean account created live. Sign-up needs only a name, an e-mail address and a strong password (no e-mail confirmation). If the instructor wants a pre-made account, create one dedicated QA account with an address controlled by a team member, save its credentials outside the repository, and write them **only** in the Moodle text box, never in Git.

## Known limitations to list in the submission
1. Signed-in features were verified on staging and by automated tests; on production dedicated QA accounts passed 125 steps (TC-198 to TC-328), including follow, like and comment between two QA accounts. No original case remains BLOCKED (TC-41 passed after one authorized Streak Freeze purchase with a project-owner grant); mail and administrator cases were not run; copy and visibility were tested on QA-owned routines only; see `docs/qa/production-qa-runbook.md`.
2. The team does not have the original Milestone 2 Charter or an assigned-tier document; `/docs/CHARTER.md` is project-derived from the SRS and states no tier and no instructor approval.
3. User stories US-29 to US-46 were implemented beyond the documented SRS and are not claimed as agreed scope; US-47 (video posts) is Deferred; US-41 (Halloween covers) is Partial.
4. Mail-dependent flows and administrator functions were not exercised end to end on production; the Shop purchase was verified once (one item, one QA account, with an owner grant of Points).
5. No recorded GitHub reviews on the pull requests (0 on 21), and 19 of 140 acceptance criteria have no manual test case (reasons in the traceability matrix). Only the `Minor` severity label exists because no Critical or Major issue exists.
6. Chrome only; Firefox and Safari not tested.

## Checklist for the Project Manager (before pressing Submit)
Done and verified (2026-12-05): [x] production URL answers 200 and the deployment is SUCCESS (`042aefdc`); [x] release `v0.9.2-beta` is published as a pre-release; [x] `/docs/qa/test-cases.md` has 328 cases and 43 PASS / 5 staging-only / 0 BLOCKED on the 48-case table; [x] `SRS.md` marks all 47 stories (45 Done, 1 Partial, 1 Deferred); [x] `CHARTER.md` is project-derived and honest; [x] Issue #12 carries `Minor`; [x] defense documents are on `main`; [x] no credentials in the repository.

Still to do by a person:
- [ ] Copy the **subject-line format** from the SOE 205 syllabus (not available to this work) and use it.
- [ ] Create the **Google Drive link or file** and paste the submission text below (this work cannot create it or submit it).
- [ ] Decide whether the text should say that the original Charter and tier are not available (suggested: yes, it is already in the text).
- [ ] Open the production site once more on the day (200, deployment SUCCESS).
- [ ] Rehearse the clean-account demo on production the day before ([LIVE_DEMO_CHECKLIST.md](LIVE_DEMO_CHECKLIST.md)), including the Rewards check-in.
- [ ] Decide what to do with the open PR #2 (`Add Zamanbek role description`).
- [ ] Submit **before the defense**; keep a screenshot of the Moodle confirmation.

Optional manual work that needs a person, a credential or an authorization this work does not have:
| Task | Needs | Closes |
|---|---|---|
| Browser Cancel / setup checks on a QA account | A person at a browser (do not paste credentials into tools) | US-03-AC2, US-18-AC2, US-42-AC1, US-42-AC2 |
| Administrator checks (ban, edit or hide content, grants) | An administrator account and explicit authorization | US-02-AC5, US-25-AC1, US-25-AC3, US-44-AC1, US-44-AC2, US-46-AC1, US-46-AC2 |
| Mail flows (reset, e-mail change) | A mailbox controlled by the team and an authorized production mail send | US-29-AC4, US-30-AC4 |
| Streak across days and Freeze use | The QA account over several calendar days with a missed day | US-28-AC3, US-28-AC4 |

## Submission-ready text (paste into Moodle or into the Google Drive file; **not submitted**)
Replace the bracketed parts. The subject line must follow the course syllabus, which is not available here: **[SUBJECT LINE FROM THE SOE 205 SYLLABUS]**

```
Team: CopyMyLife   |   Project Manager: [name]   |   Milestone 3 (Week 14)

1. Production URL of the Beta product:
   https://copymylife-production.up.railway.app
2. Repository (README.md): https://github.com/DDulat5SD/Copy-my-life
   Beta release tag: v0.9.2-beta (published pre-release, release notes list the known limitations)
   https://github.com/DDulat5SD/Copy-my-life/releases/tag/v0.9.2-beta
3. Test table with production results: /docs/qa/test-cases.md
   https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/qa/test-cases.md
   QA folder: /docs/qa  https://github.com/DDulat5SD/Copy-my-life/tree/main/docs/qa
4. GitHub Issues (severity labels): https://github.com/DDulat5SD/Copy-my-life/issues?q=is%3Aissue
5. SRS (45 Done, 1 Partial, 1 Deferred): /docs/SRS.md
   https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/SRS.md
6. Case status page: /docs/CHARTER.md (project-derived; the original Charter and tier are not available)
   https://github.com/DDulat5SD/Copy-my-life/blob/main/docs/CHARTER.md

Test account: none is needed to open the site. The demo starts from a clean account created live (name, e-mail, strong password; no e-mail confirmation).

Results: 328 test cases documented. Production, 48-case table: 43 PASS, 5 passed on staging only, 0 blocked, 0 failing now (TC-10, a Minor sign-in message bug, failed at the first run, was fixed in PR #13 and re-tested on production). 121 of 140 acceptance criteria have a manual test; 19 are listed as gaps with reasons.

Known limitations: the team does not have the original Milestone 2 Charter or an assigned-tier document, so CHARTER.md is project-derived from our SRS and states no tier; stories US-29 to US-46 were built beyond the documented SRS and are not claimed as agreed scope; US-47 (video posts) is Deferred and US-41 is Partial; mail flows and administrator functions were not tested end to end on production; no recorded GitHub reviews on pull requests; Chrome only.
```

## Mandatory items that are genuinely missing or unverified (as of 2026-12-05)
| Item | State | Who can close it |
|---|---|---|
| Original Milestone 2 Charter and the assigned **tier** | **Not available to the team** (confirmed 2026-12-05). `CHARTER.md` is project-derived; no tier, no approval is claimed. The grader may still judge against the original | Project Manager: decide whether to tell the instructor in the Moodle text (suggested) or attach the original if it turns up |
| Written instructor approval of any scope change since Milestone 2 | **No record.** US-29 to US-46 are outside the documented SRS | Project Manager: attach the approval if it exists, otherwise state the stories are extra |
| Moodle subject-line format | **Unknown** (the SOE 205 syllabus is not on this computer) | Project Manager |
| The Moodle / Google Drive submission itself | **Not made** (nothing was submitted by this work) | Project Manager, before the defense |
| Reviewed PRs from every member | **0 reviews on 21 PRs**; 20 PRs by one account; two members with commits opened no PR | Team: cannot be created retroactively; state it honestly. PR #2 is still open |
| 19 acceptance criteria without a manual test | Documented gaps (mail, administrator, features that cannot be run safely) | Team: run them, or state them |
