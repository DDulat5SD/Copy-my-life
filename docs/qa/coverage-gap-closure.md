# Coverage-gap closure (Week 14 final)

On 2026-12-05 the traceability matrix recorded **42** acceptance criteria without any manual test case. This page shows, for every one of them, what happened. **Having a test case is not the same as a PASS**: all new cases ran on **staging** only; none is a production PASS.

| Result | Count |
|---|---|
| Gaps closed with a staging manual check (a test case now exists and PASSED on staging) | 19 |
| Gaps that remain, each with a recorded reason (not testable manually here, or needs an account, mailbox or switch that does not exist) | 23 |
| Acceptance criteria with at least one manual test case after this work | 117 of 140 |
| Criteria still without a manual test (recorded limitations, automated tests named) | 23 |

## Closed (staging)

| Criterion | Requirement (short) | Test cases | Environment |
|---|---|---|---|
| US-02-AC4 | Given repeated failed sign-ins, when the limit is reached, then the server answers 429 and asks... | TC-194 | staging (production: BLOCKED, no QA account) |
| US-06-AC2 | Given a routine has no activities, when the user opens it, then a clear empty state is shown.... | TC-170, TC-171, TC-195 | staging (production: BLOCKED, no QA account) |
| US-07-AC2 | Given the user reaches the requirements for the next status, when the system updates their prog... | TC-193 | staging (production: BLOCKED, no QA account) |
| US-07-AC3 | Given the user has not completed enough tasks, when they check their status, then they remain a... | TC-192 | staging (production: BLOCKED, no QA account) |
| US-11-AC1 | Given users have liked and rated routines, when the system calculates their rankings, then the ... | TC-173 | staging (production: BLOCKED, no QA account) |
| US-11-AC4 | Given a routine receives new likes or ratings, when the rankings are updated, then its position... | TC-174 | staging (production: BLOCKED, no QA account) |
| US-12-AC1 | Given the creator has public routines, when they open their statistics, then follower count and... | TC-172 | staging (production: BLOCKED, no QA account) |
| US-19-AC1 | Given valid changes, when the user saves, then the adjusted values are saved in the personal co... | TC-175, TC-176 | staging (production: BLOCKED, no QA account) |
| US-19-AC2 | Given invalid values, when the user saves, then saving is blocked and validation identifies the... | TC-177 | staging (production: BLOCKED, no QA account) |
| US-26-AC1 | Given the user has a profile and daily routine, when they use AI matching, then the system reco... | TC-178 | staging (production: BLOCKED, no QA account) |
| US-26-AC2 | Given the AI finds matching users, when the recommendations are displayed, then the user can vi... | TC-179 | staging (production: BLOCKED, no QA account) |
| US-26-AC3 | Given the user updates their interests or routine, when they use AI matching again, then the re... | TC-180 | staging (production: BLOCKED, no QA account) |
| US-27-AC2 | Given the user selects a day, when they click on a routine, then they can view its details.... | TC-181 | staging (production: BLOCKED, no QA account) |
| US-27-AC3 | Given the user adds, edits, or deletes a routine, when they open the calendar, then the changes... | TC-182 | staging (production: BLOCKED, no QA account) |
| US-32-AC4 | Given a signed-in user writes a comment on a post, when they submit, then it appears under the ... | TC-185, TC-186 | staging (production: BLOCKED, no QA account) |
| US-39-AC2 | Given private routines, posts or lists, when anyone but the owner opens the profile, then they ... | TC-187 | staging (production: BLOCKED, no QA account) |
| US-41-AC2 | Given a Halloween routine, when a visitor opens it, then its timeline is shown.... | TC-188 | staging (production: BLOCKED, no QA account) |
| US-43-AC1 | Given the theme switch, when the user picks a free theme, then the whole site uses it and the c... | TC-196 | staging (production: BLOCKED, no QA account) |
| US-45-AC2 | Given a signed-in user, when they open the home page, then the create-routine card is shown.... | TC-197 | staging (production: BLOCKED, no QA account) |

## Remaining limitations (no manual test)

| Criterion | Requirement (short) | Why no manual test, and what covers it instead |
|---|---|---|
| US-02-AC5 | Given a banned account, when the user signs in, then sign-in is refused.... | A banned account needs an administrator to ban it. BLOCKED (no admin account). Automated: `AuthProfilePrivacyRegressionTest`, `AdminContentManagementRegressionTest`. |
| US-03-AC2 | Given the user is editing, when they select Cancel, then the original data remains unchanged.... | Cancel in the profile editor is a browser interaction that sends no request. Not run manually. Automated browser check `auth-profile-check.mjs` (`AuthProfilePrivacyRegressionTest`). |
| US-04-AC2 | Given no public routines exist, when the visitor opens Explore, then a clear empty state is sho... | Needs an environment with no public routines, impossible on shared data. Automated: `ExplorePublicRoutinesRegressionTest`, `explore-empty-check.mjs`. |
| US-10-AC2 | Given the voting period has ended, when the system counts all votes, then the routine is automa... | The voting period lasts seven days, so the automatic assignment cannot be waited for manually. Automated: `CommunityCategoryVotingRegressionTest`. |
| US-18-AC2 | Given the copy action started, when the user cancels, then nothing is added.... | Cancel in the copy dialog is a browser interaction that sends no request. Not run manually. Automated: `CopySingleHabitRegressionTest`, `copy-habit-check.mjs`. |
| US-25-AC1 | Given an authenticated administrator, when they edit or hide content, then changes are stored a... | Needs an administrator account. BLOCKED on production and staging. Automated: `AdminContentManagementRegressionTest`. |
| US-25-AC3 | Given an administrator, when they review users, comments or habits, they can ban or unban membe... | Needs an administrator account. BLOCKED. Automated: `AdminContentManagementRegressionTest`. |
| US-28-AC1 | Given the user fully completes a planned routine, when the day's progress is saved, then Points... | Rewards are off on staging; a production run would change Rewards data. BLOCKED. Automated: Rewards test classes listed in the SRS. |
| US-28-AC2 | Given the user has not checked in today, when they claim the daily check-in, then Points are ad... | Same: the daily check-in needs Rewards on. Covered by the production runbook step PQ-32/33 (needs `--allow-rewards`). Automated: `RewardsRegressionTest`. |
| US-28-AC3 | Given the user completes a planned routine on consecutive planned days, when a day is completed... | Smart Streak needs planned days over time. BLOCKED. Automated: `StreakRulesTest`, `StreakServiceTest`. |
| US-28-AC4 | Given the user misses a planned day and owns a Streak Freeze, when the day ends, then a Freeze ... | Streak Freeze needs a purchased Freeze and a missed day. BLOCKED. Automated: `StreakServiceTest`, `RewardsShopV2RegressionTest`. |
| US-28-AC6 | Given the user lacks Points or the required level, when they try to buy, then the purchase is b... | Needs Rewards on; refusal paths on production would use a real account. BLOCKED. Automated: `RewardsShopV2RegressionTest`, `RewardsPurchaseConcurrencyRegressionTest`. |
| US-29-AC4 | Given a valid link from the e-mail, when the user sets a strong password, then the password cha... | Needs real e-mail delivery to a mailbox the project owner controls. BLOCKED. Automated: `AuthProfilePrivacyRegressionTest`, `JwtTokenIntegrityRegressionTest`. |
| US-30-AC4 | Given the confirmation link from the new address, when it is opened in time, then the sign-in e... | Needs real e-mail delivery. BLOCKED. Automated: `AccountIdentityRegressionTest`, `WebsiteRemediationRegressionTest`. |
| US-41-AC3 | Given the cover images, when the routines are shown, then each has its cover image.... | NOT MET in this repository: the ten Halloween cover images were removed on purpose (not redistributable); letter placeholders are shown. Known limitation. |
| US-42-AC1 | Given a new account, when sign-up succeeds, then the two-step setup opens and step 1 offers the... | The two-step setup is a browser flow. A manual Chrome run was not done. Automated browser check `onboarding-profile-home-check.mjs` (`OnboardingProfileHomeRegressionTest`). |
| US-42-AC2 | Given the user finishes, when they save, then all four fields are stored once and shown on the ... | Same: browser flow, automated only. |
| US-43-AC2 | Given a premium theme, when the user does not own it, then it is not available.... | Premium themes depend on owning Shop items; Rewards are off on staging. BLOCKED. Automated: `AuroraThemeServiceTest`, `CosmeticsServiceTest`. |
| US-44-AC1 | Given the admin switch is on and a reason of 5 to 300 characters, when an administrator grants ... | Needs an administrator account and the Rewards switches. BLOCKED. Automated: `AdminRewardsRegressionTest`. |
| US-44-AC2 | Given a correction, when an administrator corrects an action, then the opposite entry is added;... | Same. Automated: `AdminRewardsRegressionTest`. |
| US-46-AC1 | Given an administrator bans a member, when that member signs in, then sign-in is refused.... | Needs an administrator account. BLOCKED. Automated: `AdminContentManagementRegressionTest`. |
| US-46-AC2 | Given a banned author, when others browse, then that author's routines are not shown.... | Needs an administrator to ban an author. Automated: `BannedAuthorRoutineVisibilityRegressionTest`. |
| US-47-AC1 | Given a video up to 50 MB, when the user publishes it, then it uploads in under 10 seconds and ... | Not implemented; nothing to test (US-47 is Deferred). |

The new cases are TC-170 to TC-197 in [test-cases.md](test-cases.md) (scripts and results in `evidence/`). The signed-in production run that would turn BLOCKED into real results is described in [production-qa-runbook.md](production-qa-runbook.md).

## Update after the production Rewards rules run (2026-12-05)
Three of the 23 remaining criteria were closed on **production** with a dedicated QA account (TC-317 to TC-328, 12 of 12 PASS): **US-28-AC1** (a completed planned routine earns Points and XP), **US-28-AC2** (a second check-in adds nothing) and **US-43-AC2** (an unowned premium theme is not available). **121 of 140** criteria now have a manual test and **19** remain, each with its reason: US-02-AC5, US-46-AC1, US-46-AC2 and US-25-AC3 (need an administrator ban or edit), US-44-AC1 and US-44-AC2 (administrator Rewards grants), US-29-AC4 and US-30-AC4 (real e-mail delivery), US-28-AC3 and US-28-AC4 (need several calendar days or a missed day), US-10-AC2 (voting period must end), US-25-AC1 (administrator edit), US-03-AC2, US-18-AC2, US-42-AC1 and US-42-AC2 (browser UI actions; testing them needs a browser session, and this work does not paste credentials into a browser tool), US-04-AC2 (needs a state with no public routines), US-41-AC3 (not met on purpose) and US-47-AC1 (not implemented). The historical numbers above (19 closed of 42, 23 remaining) are kept.
