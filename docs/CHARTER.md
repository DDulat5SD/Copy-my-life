# Milestone 2 Charter: case status page (project-derived)

**Status: project-derived, not the original.** The team confirmed on 2026-12-05 that it **does not have the original Milestone 2 Charter or an assigned-tier document**. This page does **not** reproduce it, does **not** state or assume a tier, and does **not** claim any instructor approval of the scope or of any scope change. It states what the team itself documented (the [SRS](SRS.md), written for the course) and the final result of each of those criteria from the project's own evidence. If the original Charter is ever obtained, its criteria replace the table below in the same format; until then this page is honest about what it is.

## The case, in the team's own words
CopyMyLife is a web platform on which people explore, copy and track daily routines and habits: a visitor browses public routines; a member creates routines made of timed activities, tracks them, copies a routine or a single habit and adapts it, follows other members and takes part (likes, comments, ratings), with Rewards and a Shop for engagement (source: the Week 1 project information and [SRS.md](SRS.md) section 1). The 7-day challenge idea from Week 1 is **not** a feature of the application.

## Final result of the team's own acceptance criteria
| Scope | Stories | Criteria | With a manual test | With production evidence | Final result |
|---|---|---|---|---|---|
| **Original SRS scope** (US-01 to US-28) | 28 | 82 | 73 | 29 | All implemented as documented (all Done); 9 criteria are covered by automated tests only |
| **Added after the SRS** (US-29 to US-46, Week 14 audit; **not claimed as agreed scope**) | 18 | 57 | 48 | 14 | 17 Done, US-41 Partial |
| **Total** | 46 | 139 | 121 | 43 | 45 Done, 1 Partial; 13 of 13 Must-have stories Done |

US-47 (video posts) is a historical, out-of-scope entry: never built, not counted in this table.

Per-story results are in the appendix; per-criterion results (every `US-nn-ACm` with its test cases and evidence) are in [Traceability_Table.md](Traceability_Table.md). A criterion's **production** evidence is a result on the production site (read-only checks or dedicated QA accounts); staging and automated results are counted separately.

## Criteria without a manual test (18) and criteria not met
- **US-02-AC5**: needs an administrator ban
- **US-03-AC2**: browser Cancel action; automated only
- **US-04-AC2**: needs a state with no public routines
- **US-10-AC2**: needs the voting period to end; automated only
- **US-18-AC2**: browser Cancel action; automated only
- **US-25-AC1**: needs an administrator account
- **US-25-AC3**: needs an administrator account
- **US-28-AC3**: needs several calendar days (only the first step was seen)
- **US-28-AC4**: needs a missed day with a Freeze
- **US-29-AC4**: needs real e-mail delivery
- **US-30-AC4**: needs real e-mail delivery
- **US-41-AC3**: NOT MET: the ten cover images were removed on purpose (not redistributable); letter placeholders are shown
- **US-42-AC1**: browser setup flow; automated only
- **US-42-AC2**: browser setup flow; automated only
- **US-44-AC1**: needs an administrator account and Rewards grants
- **US-44-AC2**: needs an administrator account
- **US-46-AC1**: needs an administrator ban
- **US-46-AC2**: needs a banned author; automated only

## Test results behind these numbers
- **Production** (deployment `042aefdc`, commit `a69a8e2`, 2026-12-05): 48-case table 43 PASS, 5 PASS on staging only, 0 BLOCKED, 0 current FAIL (TC-10, a Minor sign-in message bug, failed at the first run and is kept as history; fixed by PR #13, Issue #12). 21 of 21 read-only checks PASS. Dedicated QA accounts passed 125 further steps (TC-198 to TC-328), including follow, like, comment, copy, visibility and one Shop purchase. Only QA accounts and their own synthetic data were used.
- **Staging** (commit `c927eb8`): 47 of 47 signed-in checks and 100 of 100 Week 14 story checks PASS, with Rewards switched off.
- 328 test cases are documented in [qa/test-cases.md](qa/test-cases.md). Original sources: the 15 Week 10 cases ([qa/week10-original-test-cases.md](qa/week10-original-test-cases.md)).

## Evidence against the three expectation columns of the Milestone 3 requirements
This maps evidence to the columns of the requirements document. **It does not state which tier was assigned.**
| Area | Evidence found in this repository |
|---|---|
| Production | Working public URL, main flow stable. Production and staging are separate Railway services; secrets are environment variables (`.env.example`; the secret scan finds none in the repository). A tag-triggered release workflow exists, but production currently deploys from the production repository's `main` ([DEPLOY.md](DEPLOY.md)). A rollback procedure is documented; **no rollback test is recorded** here. |
| Testing | Manual table with results on production (above). 1,210 automated tests against a real PostgreSQL and Chrome-driven checks. **No CI on pull requests until 2026-12-06**, when a pull-request workflow with a focused test subset was added ([operations/CI.md](operations/CI.md); its first GitHub run is pending); no load or end-to-end timing results are recorded. |
| Open issues | One issue ever (#12, `Minor`, closed by PR #13). No Critical or Major issue exists. |
| Documentation | README with setup and screenshots; [SRS.md](SRS.md) with a status for every story; [ERD_CURRENT.md](ERD_CURRENT.md); architecture section in the README. **No separate API reference and no decision records were found.** |

## Known limitations (stated honestly)
Video posts are not implemented (US-47, historical and out of scope); Halloween cover images were removed (US-41, Partial); mail flows and administrator functions were not run end to end; the 18 criteria above have no manual test; the pull-request history shows no recorded reviews (0 on 21 PRs); Chrome only; Rewards are off on staging.

## Appendix: per-story result
| Story | Title | SRS status | Criteria | With manual test | With production evidence | Result |
|---|---|---|---|---|---|---|
| US-01 | Create Account | Done | 4 | 4 | 0 | Delivered |
| US-02 | Sign In and Sign Out | Done | 5 | 4 | 2 | Delivered; no manual test for AC5 |
| US-03 | Personal Profile | Done | 3 | 2 | 2 | Delivered; no manual test for AC2 |
| US-04 | Explore Public Routines | Done | 3 | 2 | 1 | Delivered; no manual test for AC2 |
| US-05 | Search and Filter | Done | 2 | 2 | 2 | Delivered |
| US-06 | Routine Details and Timeline | Done | 2 | 2 | 1 | Delivered |
| US-07 | Progress Status | Done | 3 | 3 | 0 | Delivered |
| US-08 | Create Personal Routine | Done | 3 | 3 | 3 | Delivered |
| US-09 | Manage Habits and Activities | Done | 3 | 3 | 1 | Delivered |
| US-10 | Community-Based Routine Categorization | Done | 3 | 2 | 0 | Delivered; no manual test for AC2 |
| US-11 | Routine Leaderboard | Done | 4 | 4 | 2 | Delivered |
| US-12 | Creator Statistics | Done | 2 | 2 | 0 | Delivered |
| US-13 | Follow a Creator | Done | 2 | 2 | 2 | Delivered |
| US-14 | Friend System | Done | 4 | 4 | 0 | Delivered |
| US-15 | Like and Comment | Done | 3 | 3 | 3 | Delivered |
| US-16 | Save Routines | Done | 2 | 2 | 0 | Delivered |
| US-17 | Copy Full Routine | Done | 3 | 3 | 1 | Delivered |
| US-18 | Copy a Single Habit | Done | 2 | 1 | 0 | Delivered; no manual test for AC2 |
| US-19 | Adapt a Copied Routine | Done | 2 | 2 | 0 | Delivered |
| US-20 | Daily Habit Tracking | Done | 3 | 3 | 3 | Delivered |
| US-21 | Progress and Streaks | Done | 2 | 2 | 0 | Delivered |
| US-22 | Routine Reminders | Done | 2 | 2 | 0 | Delivered |
| US-23 | Privacy Settings | Done | 2 | 2 | 1 | Delivered |
| US-24 | Report Content | Done | 3 | 3 | 0 | Delivered |
| US-25 | Admin Content Management | Done | 3 | 1 | 0 | Delivered; no manual test for AC1, AC3 |
| US-26 | AI-Powered Lifestyle Matching | Done | 3 | 3 | 0 | Delivered |
| US-27 | Weekly Routine Calendar | Done | 3 | 3 | 1 | Delivered |
| US-28 | Rewards and Shop | Done | 6 | 4 | 4 | Delivered; no manual test for AC3, AC4 |
| US-29 | Reset a Forgotten Password | Done | 4 | 3 | 0 | Delivered; no manual test for AC4 |
| US-30 | Change the Sign-in E-mail with Confirmation | Done | 4 | 3 | 0 | Delivered; no manual test for AC4 |
| US-31 | Publish and Manage Posts | Done | 5 | 5 | 1 | Delivered |
| US-32 | Community Feed and Post Likes | Done | 4 | 4 | 0 | Delivered |
| US-33 | To-do Lists | Done | 4 | 4 | 1 | Delivered |
| US-34 | Rate a Routine | Done | 3 | 3 | 0 | Delivered |
| US-35 | Rate the Website | Done | 2 | 2 | 0 | Delivered |
| US-36 | Reusable Habit Library and Saved Habits | Done | 3 | 3 | 1 | Delivered |
| US-37 | Reply to and Like Comments | Done | 3 | 3 | 3 | Delivered |
| US-38 | Personal AI Routine Assistant | Done | 3 | 3 | 1 | Delivered |
| US-39 | View a Public Profile | Done | 2 | 2 | 1 | Delivered |
| US-40 | Delete My Account | Done | 3 | 3 | 0 | Delivered |
| US-41 | Seasonal Halloween Routines | Partial | 3 | 2 | 1 | **Partly delivered**; no manual test for AC3 |
| US-42 | Profile Setup after Sign-up | Done | 3 | 1 | 1 | Delivered; no manual test for AC1, AC2 |
| US-43 | Choose a Website Theme | Done | 3 | 3 | 2 | Delivered |
| US-44 | Administrator Rewards Management | Done | 3 | 1 | 1 | Delivered; no manual test for AC1, AC2 |
| US-45 | Home Page with Starter Routines and Site Statistics | Done | 2 | 2 | 1 | Delivered |
| US-46 | Ban and Unban Members | Done | 3 | 1 | 0 | Delivered; no manual test for AC1, AC2 |
| US-47 | Publish Video Posts | Out of scope (historical) | - | - | - | Not counted; never built |
