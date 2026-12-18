# CopyMyLife Traceability Table

This table maps the user interface fields and actions to the corresponding database entities and attributes in the ERD.

| Screen / UI | Interface Field / Action | Database Table | Database Attribute |
|---|---|---|---|
| Sign Up | Full name | users | name |
| Sign Up | Email | users | email |
| Sign Up | Password | users | password |
| Login | Email | users | email |
| Login | Password | users | password |
| Edit Profile | Name | users | name |
| Edit Profile | Username | users | username |
| Edit Profile | Bio | users | bio |
| Edit Profile | Avatar | users | avatar_url |
| Create Routine | Title | routines | title |
| Create Routine | Description | routines | description |
| Create Routine | Category | routines | category |
| Create Routine | Duration | routines | duration_minutes |
| Create Routine | Public checkbox | routines | is_public |
| Create Routine | Image | routines | image_url |
| Create Routine | Current user | routines | user_id |
| Create Habit | Habit name | habits | title |
| Create Habit | Description | habits | description |
| Create Habit | Duration | habits | duration_minutes |
| Create Habit | Selected routine | habits | routine_id |
| Calendar | Routine | calendar_events | routine_id |
| Calendar | Day | calendar_events | start_date |
| Calendar | Time | calendar_events | start_time |
| Calendar | Repeat | calendar_events | repeat_type |
| Calendar | Current user | calendar_events | user_id |
| Routine Details | Comment | routine_comments | text |
| Routine Details | Rating | routine_ratings | value |
| Routine Details | Like | liked_routines | user_id, routine_id |
| Routine Details | Save | saved_routines | user_id, routine_id |
| Habit | Save habit | saved_habits | user_id, habit_id |
| Habit Tracker | Complete habit | habit_completions | user_id, habit_id, completed_date |
| Routine Tracker | Complete routine | routine_completions | user_id, routine_id, completed_date |
| Site Rating | Rating | site_ratings | value |
| Forgot Password | Reset token | password_reset_token | token |
| Forgot Password | Token owner | password_reset_token | user_id |
| Forgot Password | Expiration | password_reset_token | expires_at |

---

## User story traceability matrix (Week 14)

Generated from the code of this repository's `main`, `docs/SRS.md` and the test evidence in [qa/test-cases.md](qa/test-cases.md). **Implementation status** and **QA execution status** are separate: a story can be Done and still have BLOCKED production tests. Environments are never mixed: *Production* = the Week 13 table (48 cases, first run on commit `1fbd518`; TC-10 and the QA-account run on `a69a8e2`, deployment `042aefdc`), the 21 read-only checks TC-149 to TC-169 (GET only) and the signed-in QA-account run TC-198 to TC-233; *Staging* = the signed-in runs on `c927eb8` (47 + 100 + 28 checks); *Local* = the automated suite of this repository (1,210 tests, 0 failed, 2 skipped live-AI tests, run before PR #10; later changes: `login.html` and one static test, 79 related tests also passed on the production source). Production PASS counts below are guest or read-only evidence plus the signed-in QA-account run of 2026-12-05 (TC-198 to TC-233); the signed-in cases that need another member, an administrator, Rewards operations, a public toggle or a mailbox are still BLOCKED.

| Story | Title | Role | Impl. status | Implementation evidence | ACs | Test case IDs | QA: Production | QA: Staging | QA: Local (automated) | Notes |
|---|---|---|---|---|---|---|---|---|---|---|
| US-01 | Create Account | visitor | Done | `POST /auth/register`. `AccountIdentityRegressionTest`: new account with server-assigned id, duplicate e-mail rejected and the original untouched, invalid data refused. `UiPolishRegressionTest`: the sign-up form explains... | 4 | TC-02, S-01, TC-06, S-02, TC-03, TC-04, TC-05 | PASS 6; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 2 of 2 checks | Automated: AccountIdentityRegressionTest, UiPolishRegressionTest | every AC has a manual test case |
| US-02 | Sign In and Sign Out | registered user | Done | `POST /auth/login` and `/auth/logout` (the token is revoked). `AuthProfilePrivacyRegressionTest`, `JwtTokenIntegrityRegressionTest`. | 5 | TC-07, S-04, S-05, TC-198, TC-08, TC-09, TC-10, S-03, TC-13, TC-11, TC-12, S-43, S-44, TC-232, TC-233, TC-194 | PASS 11; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 6 of 6 checks | Automated: AuthProfilePrivacyRegressionTest, JwtTokenIntegrityRegressionTest | 1 of 5 ACs have no manual test (automated only or untested): AC5. TC-10 FAIL at the first production run, PASS on production after the fix (`042aefdc`) |
| US-03 | Personal Profile | user | Done | Name, username, profession, bio, interests, goals and photo (`ProfileUpdateRequest`). `AuthProfilePrivacyRegressionTest`: the whole profile is saved and survives a refresh, the browser edits with Save, Cancel and refresh... | 3 | TC-14, S-06, S-07, TC-199, TC-200, S-08, TC-201 | PASS 6; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: AuthProfilePrivacyRegressionTest | 1 of 3 ACs have no manual test (automated only or untested): AC2 |
| US-04 | Explore Public Routines | visitor or user | Done | `ExplorePublicRoutinesRegressionTest`: only public routines are listed; the empty case. `explore-empty-check.mjs`. | 3 | TC-18, S-16, TC-21, TC-161 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 1 of 1 checks | Automated: ExplorePublicRoutinesRegressionTest | 1 of 3 ACs have no manual test (automated only or untested): AC2 |
| US-05 | Search and Filter | visitor or user | Done | `SearchAndFilterRegressionTest`: search by keyword, the author's profession and goal, and the habits in a routine; no-results message and reset. | 2 | TC-19, TC-115, TC-116, TC-159, TC-20, TC-160 | PASS 9; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 2 of 2 checks | Automated: SearchAndFilterRegressionTest | every AC has a manual test case |
| US-06 | Routine Details and Timeline | visitor or user | Done | `GuestRoutineViewRegressionTest`: a visitor sees the timeline; an empty routine shows an empty state. | 2 | TC-24, S-15, TC-156, TC-170, TC-171, TC-195 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: GuestRoutineViewRegressionTest | every AC has a manual test case |
| US-07 | Progress Status | user | Done | Status levels from completed habits. `ProgressStatusServiceTest`, `ProgressAndStreaksRegressionTest`; `docs/us-07-progress-status.md`. | 3 | TC-126, TC-193, TC-192 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 3 of 3 checks | Automated: ProgressStatusServiceTest, ProgressAndStreaksRegressionTest | every AC has a manual test case |
| US-08 | Create Personal Routine | user | Done | `RoutineScheduleRegressionTest`: a routine is created with every field and survives a refresh; invalid routines are refused with a reason. | 3 | TC-26, S-09, TC-202, TC-27, S-10, S-11, TC-203 | PASS 4; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: RoutineScheduleRegressionTest | every AC has a manual test case |
| US-09 | Manage Habits and Activities | user | Done | `ManageActivitiesRegressionTest`, `HabitManagementRegressionTest`: edit, reorder, pause and delete; changes survive a refresh. | 3 | TC-28, S-12, S-13, S-14, TC-204, TC-205, TC-206, TC-207, S-45 | PASS 5, PASS (staging only) 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 4 checks | Automated: ManageActivitiesRegressionTest, HabitManagementRegressionTest | every AC has a manual test case |
| US-10 | Community-Based Routine Categorization | user | Done | `CommunityCategoryVotingRegressionTest`: the first vote opens a seven-day period, the category with the most votes is assigned when it ends, one vote per user. | 3 | TC-120, TC-121, TC-122 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 4 of 4 checks | Automated: CommunityCategoryVotingRegressionTest | 1 of 3 ACs have no manual test (automated only or untested): AC2 |
| US-11 | Routine Leaderboard | user | Done | Top Routines overall, by category and by time of day. `RoutineLeaderboardRegressionTest`. | 4 | TC-173, TC-118, TC-44, TC-164, TC-165, TC-117, TC-163, TC-174 | PASS 4; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: RoutineLeaderboardRegressionTest | every AC has a manual test case |
| US-12 | Creator Statistics | creator | Done | Follower count and copies per public routine, zero values without errors. `CreatorStatisticsRegressionTest`; `docs/us-12-creator-statistics.md`. | 2 | TC-172, TC-131 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 2 of 2 checks | Automated: CreatorStatisticsRegressionTest | every AC has a manual test case |
| US-13 | Follow a Creator | user | Done | `UserFollowRegressionTest`, `FollowingListRegressionTest`: follow and unfollow update the list and the follower count. | 2 | TC-30, S-22, S-23, TC-260, TC-261, TC-262, S-24, TC-289, TC-290 | PASS 13; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: UserFollowRegressionTest, FollowingListRegressionTest | every AC has a manual test case |
| US-14 | Friend System | user | Done | `FriendSystemRegressionTest`: send, accept (both lists), decline (request removed), remove a friend for both. | 4 | TC-108, TC-109, TC-110, TC-111, TC-113, TC-114, TC-112 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 7 of 7 checks | Automated: FriendSystemRegressionTest | every AC has a manual test case |
| US-15 | Like and Comment | user | Done | Likes and comments on routines and posts. `LikeAndCommentRegressionTest`: a like adds one, pressing Like again removes it (the browser check `like-comment-check.mjs` unlikes both a post and a routine), comments are store... | 3 | TC-32, S-17, S-18, S-19, TC-268, TC-269, TC-270, TC-284, TC-285, S-20, S-21, TC-103, TC-217, TC-218, TC-274, TC-275, TC-280, TC-33, TC-273, TC-282 | PASS 19, PASS (staging only) 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 6 of 6 checks | Automated: LikeAndCommentRegressionTest | every AC has a manual test case |
| US-16 | Save Routines | user | Done | Saved routines and saved posts. `SavedPostsRegressionTest`: a saved post made private is no longer accessible. Saved routines are filtered through the same access rule (`SavedRoutineService` uses `RoutineAccessService.ca... | 2 | TC-72, TC-73, TC-74, TC-68, TC-69, TC-70 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 6 of 6 checks | Automated: SavedPostsRegressionTest | every AC has a manual test case |
| US-17 | Copy Full Routine | user | Done | `RoutineCopyRegressionTest`: a public routine is copied with its habits as the copier's own records; a private or deleted routine cannot be copied. | 3 | TC-34, S-25, TC-240, TC-241, TC-242, S-36, TC-35, S-26 | PASS 6; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: RoutineCopyRegressionTest | every AC has a manual test case |
| US-18 | Copy a Single Habit | user | Done | `CopySingleHabitRegressionTest`: only that activity is copied into the chosen routine; Cancel adds nothing. | 2 | TC-123, TC-124 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 3 of 3 checks | Automated: CopySingleHabitRegressionTest | 1 of 2 ACs have no manual test (automated only or untested): AC2 |
| US-19 | Adapt a Copied Routine | user | Done | `AdaptCopiedRoutineRegressionTest`: adjusted values are saved in the copy, the source never changes, invalid times and durations are refused. | 2 | TC-175, TC-176, TC-177 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 3 of 3 checks | Automated: AdaptCopiedRoutineRegressionTest | every AC has a manual test case |
| US-20 | Daily Habit Tracking | user | Done | `TodaysRoutineRunRegressionTest`: Completed, Skipped and Postponed are stored and survive a reload. `DailyHabitTrackingRegressionTest`. | 3 | TC-36, S-30, TC-209, TC-211, S-31, S-32, TC-212, TC-213, S-29, TC-210 | PASS 7, PASS (staging only) 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 6 of 6 checks | Automated: TodaysRoutineRunRegressionTest, DailyHabitTrackingRegressionTest | every AC has a manual test case |
| US-21 | Progress and Streaks | user | Done | `ProgressAndStreaksRegressionTest`, `ProgressHistoryTest`: completion percentage, per-habit and overall streaks, empty state. | 2 | S-33, TC-127 | PASS 2; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 2 of 2 checks | Automated: ProgressAndStreaksRegressionTest, ProgressHistoryTest | every AC has a manual test case |
| US-22 | Routine Reminders | user | Done | In-app reminders before timed activities and calendar routines (`reminders.js`, `POST /reminders/due`); none while reminders are off. `RoutineRemindersRegressionTest`, `ReminderScheduleTest`; `docs/us-22-routine-reminder... | 2 | TC-128, TC-129, TC-130 | PASS 2; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: RoutineRemindersRegressionTest, ReminderScheduleTest | every AC has a manual test case |
| US-23 | Privacy Settings | user | Done | `PrivacySettingsRegressionTest`: a routine made private can no longer be viewed or copied by others but still by its owner; only the owner can change visibility. Also to-do lists and posts. | 2 | TC-38, S-34, S-35, TC-208, TC-236, TC-237, TC-238, TC-239, TC-244, TC-245, TC-246, TC-247, TC-39, S-37, S-38 | PASS 12, PASS (staging only) 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: PrivacySettingsRegressionTest | every AC has a manual test case |
| US-24 | Report Content | user | Done | Reports on users, comments, routines, posts and post comments; a second report says it was already reported. `ReportContentRegressionTest`; `docs/us-24-report-content.md`. | 3 | TC-132, TC-133, TC-134 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 3 of 3 checks | Automated: ReportContentRegressionTest | every AC has a manual test case |
| US-25 | Admin Content Management | administrator | Done | Administrator area (`/admin-api/**`, role `ADMIN`) for profiles, routines, posts, categories and reports. `AdminContentManagementRegressionTest`. | 3 | TC-42 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | NOT RUN (BLOCKED: no staging admin account / Rewards off) | Automated: AdminContentManagementRegressionTest | 2 of 3 ACs have no manual test (automated only or untested): AC1, AC3 |
| US-26 | AI-Powered Lifestyle Matching | user | Done | Python AI service (`ai/`, `POST /match`). `LifestyleMatchingRegressionTest`: changed interests or routines change the recommendations; `LifestyleMatchingAiIntegrationTest` runs against the real Python service. Needs the ... | 3 | TC-178, TC-179, TC-180 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 4 of 4 checks | Automated: LifestyleMatchingRegressionTest, LifestyleMatchingAiIntegrationTest | every AC has a manual test case |
| US-27 | Weekly Routine Calendar | user | Done | Calendar events with repeats and single-occurrence changes. `WeeklyCalendarRegressionTest`. | 3 | TC-16, S-39, S-40, TC-214, TC-215, TC-181, TC-182 | PASS 4, PASS (staging only) 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: WeeklyCalendarRegressionTest | every AC has a manual test case |
| US-28 | Rewards and Shop | user | Done | Rewards section in the profile (`rewards.js`); the server decides prices, levels and limits (`RewardRules`). `GET /rewards/me`, `GET /rewards/streak`, `GET /rewards/shop`, `POST /rewards/shop/{code}/purchase` (idempotent... | 6 | TC-41, TC-299, TC-300, TC-301, TC-303, TC-306, TC-307, TC-309, TC-311, TC-312, TC-313, TC-314, TC-315, TC-316, TC-323, TC-324, TC-325, TC-326, TC-327, TC-328, TC-317, TC-318 | TC-41 PASS after one authorized purchase (TC-311 to TC-316); other signed-in cases that need an administrator or a mailbox remain BLOCKED | PASS 1 of 1 checks | Automated: RewardsRegressionTest, RewardsShopV2RegressionTest, RewardsPurchaseConcurrencyRegressionTest, RewardRulesTest, RewardServiceTest, RewardShopServiceTest | 2 of 6 ACs have no manual test (automated only or untested): AC3 (consecutive days; only the first step 0 -> 1 was observed), AC4 (needs a missed day). Rewards are off on staging (flags unset) |
| US-29 | Reset a Forgotten Password | registered user | Done | `POST /auth/forgot-password`, `POST /auth/reset-password` (`AuthController`, `PasswordResetService`, entity `PasswordResetToken`); pages `forgot-password.html`, `reset-password.html`; e-mail through Mailjet. Tests: `Auth... | 4 | TC-49, TC-50, TC-51, TC-52 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: AuthProfilePrivacyRegressionTest, JwtTokenIntegrityRegressionTest, WebsiteRemediationRegressionTest, AccountIdentityRegressionTest | 1 of 4 ACs have no manual test (automated only or untested): AC4. Added Week 14, outside the documented SRS |
| US-30 | Change the Sign-in E-mail with Confirmation | user | Done | `POST /users/me/email-change`, `POST /auth/confirm-email-change` (`UserController`, `AuthController`, `EmailChangeService`, entity `EmailChangeRequest`); page `confirm-email.html`. Tests: `AccountIdentityRegressionTest`,... | 4 | TC-53, TC-56, TC-54, TC-55 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: AccountIdentityRegressionTest, WebsiteRemediationRegressionTest | 1 of 4 ACs have no manual test (automated only or untested): AC4. Added Week 14, outside the documented SRS |
| US-31 | Publish and Manage Posts | user | Done | `POST/PUT/DELETE /posts`, `GET /posts`, `GET /posts/{id}`, `GET /posts/{id}/image` (`PostController`, `PostService`, entity `Post`); pages `posts.html`, `community.html`. Tests: `SavedPostsRegressionTest`, `ProfileSectio... | 5 | TC-57, TC-183, TC-184, TC-219, TC-58, TC-59, TC-61, TC-62, TC-71, TC-63, TC-60 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 10 of 10 checks | Automated: SavedPostsRegressionTest, ProfileSectionsRegressionTest, UserProfilePublicContentRegressionTest, AdminContentManagementRegressionTest, PostFeedServiceTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-32 | Community Feed and Post Likes | user | Done | `GET /posts/feed` (sort latest, popular or following; pages of at most 20), `POST/DELETE /posts/{id}/like`, post comments (`PostController`, `PostService`, entities `PostLike`, `PostComment`); page `community.html`. Test... | 4 | TC-64, TC-65, TC-66, TC-67, TC-185, TC-186 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 6 of 6 checks | Automated: PostFeedServiceTest, LikeAndCommentRegressionTest, SavedPostsRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-33 | To-do Lists | user | Done | `/todo-lists` and `/todo-lists/{id}/tasks` (`TodoListController`, `TodoListService`, entities `TodoList`, `TodoTask`); page `todo-lists.html`. Tests: `ProfileSectionsRegressionTest`, `PrivacySettingsRegressionTest`, `Use... | 4 | TC-75, TC-220, TC-76, TC-77, TC-79, TC-189, TC-190, TC-78, TC-80, TC-81, TC-82 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 10 of 10 checks | Automated: ProfileSectionsRegressionTest, PrivacySettingsRegressionTest, UserProfilePublicContentRegressionTest, SearchAndFilterRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-34 | Rate a Routine | user | Done | `POST/GET /routine-ratings/{routineId}` (`RoutineRatingController`, `RoutineRatingService`, entity `RoutineRating`); stars on `routine.html`. Tests: `CommunityCategoryVotingRegressionTest`, `RoutineLeaderboardRegressionT... | 3 | TC-83, TC-86, TC-84, TC-85, TC-87 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 5 of 5 checks | Automated: CommunityCategoryVotingRegressionTest, RoutineLeaderboardRegressionTest, CreatorStatisticsRegressionTest, Qa2AuditFixesStaticTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-35 | Rate the Website | user | Done | `GET/POST /site-ratings`, `GET /site-stats` (`SiteRatingController`, `SiteStatsController`, entity `SiteRating`); rating widget `site-rating.js`; the home page shows the average and counts. Tests: Only `AdminContentManag... | 2 | TC-88, TC-90, TC-89 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: AdminContentManagementRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS. No automated test of /site-ratings |
| US-36 | Reusable Habit Library and Saved Habits | user | Done | `/habit-library` (`HabitLibraryController`, `HabitLibraryService`), `/saved-habits/{habitId}` (`SavedHabitController`), entities `Habit`, `SavedHabit`; profile sections My Habits and Saved habits. Tests: `HabitManagement... | 3 | TC-91, TC-92, TC-93, TC-221, TC-95, TC-94, TC-96, TC-97, TC-98, TC-191 | PASS 2; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 9 of 9 checks | Automated: HabitManagementRegressionTest, RoutineCopyRegressionTest, RoutineScheduleRegressionTest, PrivateRoutineAccessRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-37 | Reply to and Like Comments | user | Done | `POST /routine-comments/{routineId}` (with `parentId`), `POST/DELETE /routine-comments/{commentId}/like`, `DELETE /routine-comments/{commentId}` (`RoutineCommentController`, entity `RoutineCommentLike`). Tests: `RoutineC... | 3 | TC-99, TC-276, TC-277, TC-100, TC-101, TC-278, TC-279, TC-102, TC-283 | PASS 6; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: RoutineCommentLikeServiceTest, LikeAndCommentRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-38 | Personal AI Routine Assistant | user | Done | `/assistant/*` (`RoutineAssistantController`; quick fill by word patterns, not an LLM; similar-routine ranking calls the private AI service); `assistant.js`; profile sections `#ai-*`; see `docs/ai-routine-assistant-v1.md... | 3 | TC-104, TC-223, TC-105, TC-106, TC-107 | PASS 2; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 4 of 4 checks | Automated: RoutineAssistantRegressionTest, RequestParserTest, RoutinePlanningEngineTest, RoutineReviewEngineTest, HabitDurationAnalyzerTest, DailySummaryEngineTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-39 | View a Public Profile | visitor or user | Done | `GET /users/{id}/profile`, `GET /users/{id}/routines/public`, `GET /users/{id}/posts`, `GET /users/{id}/todo-lists` (`UserController`); page `user-profile.html`. Tests: `UserProfilePublicContentRegressionTest`, `UserFoll... | 2 | TC-137, TC-138, TC-157, TC-158, TC-187 | PASS 3; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 3 of 3 checks | Automated: UserProfilePublicContentRegressionTest, UserFollowRegressionTest, FollowingListRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-40 | Delete My Account | user | Done | `DELETE /users/{id}` (`UserController`, `UserService`: refused with 409 when the account has routines, posts or other activity). Tests: `AuthProfilePrivacyRegressionTest`, `FollowingListRegressionTest`, `ProfileSectionsR... | 3 | TC-141, TC-142, TC-139, TC-140 | NOT RUN on production (not covered by the QA-account run: needs another member, an administrator, Rewards flags, a public toggle or a mailbox) | PASS 4 of 4 checks | Automated: AuthProfilePrivacyRegressionTest, FollowingListRegressionTest, ProfileSectionsRegressionTest, UserFollowRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-41 | Seasonal Halloween Routines | visitor or user | Partial | Built-in category "Halloween" (`HalloweenRoutineCatalog`, `ExploreRoutineSeeder`), `halloween-routine.html`, `halloween-theme.css`, Explore chip. Tests: `HalloweenRoutineCatalogTest`, `ExplorePublicRoutinesRegressionTest... | 3 | TC-143, TC-149, TC-188 | PASS 1 | PASS 2 of 2 checks | Automated: HalloweenRoutineCatalogTest, ExplorePublicRoutinesRegressionTest, GuestRoutineViewRegressionTest, Qa2AuditFixesStaticTest | 1 of 3 ACs have no manual test (automated only or untested): AC3. Added Week 14, outside the documented SRS. Cover images removed from this repository on purpose |
| US-42 | Profile Setup after Sign-up | new user | Done | `onboarding.html`, `onboarding.css`, profile presets in `profile-options.js`; home page create card (`main.html`). Tests: `OnboardingProfileHomeRegressionTest`, `UiPolishRegressionTest`; browser check `onboarding-profile... | 3 | TC-144, TC-152 | PASS 1 | PASS 1 of 1 checks | Automated: OnboardingProfileHomeRegressionTest, UiPolishRegressionTest | 2 of 3 ACs have no manual test (automated only or untested): AC1, AC2. Added Week 14, outside the documented SRS |
| US-43 | Choose a Website Theme | user | Done | `theme.js`, `theme.css` (Original, Autumn, Dark); the five premium themes (Aurora, Ocean, Sakura, Cyberpunk, Nebula) are Shop items, see US-28. Tests: `Qa2AuditFixesStaticTest` (contrast on all eight themes), `AuroraThem... | 3 | TC-196, TC-145, TC-153, TC-319, TC-320, TC-321, TC-322 | PASS 1 | PASS 2 of 2 checks | Automated: Qa2AuditFixesStaticTest, AuroraThemeServiceTest, UiPolishRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-44 | Administrator Rewards Management | administrator | Done | `/admin-api/rewards/*` (`AdminRewardController`, `AdminRewardService`, entity `AdminRewardAction`); page `admin-rewards.html`; switched on only by `app.rewards.admin.grants.enabled`. Tests: `AdminRewardsRegressionTest`, ... | 3 | TC-146, TC-167 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 1 of 1 checks | Automated: AdminRewardsRegressionTest, AdminRewardsGrantsOffRegressionTest, AdminRewardsSwitchedOffRegressionTest | 2 of 3 ACs have no manual test (automated only or untested): AC1, AC2. Added Week 14, outside the documented SRS |
| US-45 | Home Page with Starter Routines and Site Statistics | visitor or user | Done | `main.html`, `index.html`, `GET /site-stats` (rating, routines, users, creators), `GET /routines/built-in` (43 built-in routines). Tests: `OnboardingProfileHomeRegressionTest` (home shows the create card and three built-... | 2 | TC-147, TC-148, TC-150, TC-151, TC-197 | PASS 2 | PASS 3 of 3 checks | Automated: OnboardingProfileHomeRegressionTest, AdminContentManagementRegressionTest | every AC has a manual test case. Added Week 14, outside the documented SRS |
| US-46 | Ban and Unban Members | administrator | Done | `GET /admin-api/users`, `PUT /admin-api/users/{id}/ban` and `/unban` (`AdminUserController`); a banned user cannot sign in (`UserService`) and the routines of banned authors are hidden (`RoutineAccessService`). Tests: `A... | 3 | TC-146 | PASS 1; remaining signed-in cases BLOCKED (admin, Rewards writes or mailbox needed) | PASS 1 of 1 checks | Automated: AdminContentManagementRegressionTest, BannedAuthorRoutineVisibilityRegressionTest, AuthProfilePrivacyRegressionTest | 2 of 3 ACs have no manual test (automated only or untested): AC1, AC2. Added Week 14, outside the documented SRS |
| US-47 | Publish Video Posts (historical, out of scope; not counted) | user | Out of scope | Not implemented. Posts accept images up to 5 MB only (`PostService`); NFR-03 (video up to 50 MB) is not met.. Tests: None. | 1 | none | NOT APPLICABLE (not implemented) | NOT APPLICABLE (not implemented) | no automated test | Not implemented; no test exists |

## Acceptance-criteria coverage

Every acceptance criterion is listed with its manual test cases (production `TC-01` to `TC-48` and `TC-149` to `TC-169`; staging `S-nn` from the first signed-in run and `TC-49` to `TC-148` from the Week 14 staging run) or an explicit coverage gap. Automated tests are listed per story above; the suite maps to stories at class level, not criterion by criterion. A criterion shown as covered may be covered only by a staging test or a production read-only check, as its test IDs show; none of these proves the signed-in behaviour on production.

| Criterion | Manual test cases | Coverage |
|---|---|---|
| US-01-AC1 | TC-02, S-01 | manual test |
| US-01-AC2 | TC-06, S-02 | manual test |
| US-01-AC3 | TC-03, TC-04, TC-05 | manual test |
| US-01-AC4 | TC-04, TC-05 | manual test |
| US-02-AC1 | TC-07, S-04, S-05, TC-198 | manual test; production evidence (read-only checks or QA-account runs) |
| US-02-AC2 | TC-08, TC-09, TC-10, S-03 | manual test |
| US-02-AC3 | TC-13, TC-11, TC-12, S-43, S-44, TC-232, TC-233 | manual test; production evidence (read-only checks or QA-account runs) |
| US-02-AC4 | TC-194 | manual test; Automated only (`RequestRateLimiterTest`, `WebsiteRemediationRegressionTest`); manual gap (would lock real accounts); staging check: 10 failed sign-ins for one address, then HTTP 429 |
| US-02-AC5 | - | **GAP: no manual test.** Automated only; see US-46 |
| US-03-AC1 | TC-14, S-06, S-07, TC-199, TC-200 | manual test; production evidence (read-only checks or QA-account runs) |
| US-03-AC2 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-03-AC3 | S-08, TC-201 | manual test; production evidence (read-only checks or QA-account runs) |
| US-04-AC1 | TC-18, S-16 | manual test |
| US-04-AC2 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-04-AC3 | TC-21, TC-161 | manual test; production evidence (read-only checks or QA-account runs) |
| US-05-AC1 | TC-19, TC-115, TC-116, TC-159 | manual test; production evidence (read-only checks or QA-account runs) |
| US-05-AC2 | TC-20, TC-160 | manual test; production evidence (read-only checks or QA-account runs) |
| US-06-AC1 | TC-24, S-15, TC-156 | manual test; production evidence (read-only checks or QA-account runs) |
| US-06-AC2 | TC-170, TC-171, TC-195 | manual test |
| US-07-AC1 | TC-126 | manual test |
| US-07-AC2 | TC-193 | manual test |
| US-07-AC3 | TC-192 | manual test |
| US-08-AC1 | TC-26, S-09, TC-202 | manual test; production evidence (read-only checks or QA-account runs) |
| US-08-AC2 | TC-27, S-10, S-11, TC-203 | manual test; production evidence (read-only checks or QA-account runs) |
| US-08-AC3 | S-10, S-11, TC-203 | manual test; production evidence (read-only checks or QA-account runs) |
| US-09-AC1 | TC-28, S-12, S-13, S-14, TC-204, TC-205, TC-206, TC-207 | manual test; production evidence (read-only checks or QA-account runs) |
| US-09-AC2 | S-45 | manual test |
| US-09-AC3 | S-12 | manual test; Observed on staging; automated tests cover scheduling rules |
| US-10-AC1 | TC-120 | manual test |
| US-10-AC2 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-10-AC3 | TC-121, TC-122 | manual test |
| US-11-AC1 | TC-173 | manual test |
| US-11-AC2 | TC-118, TC-44, TC-164, TC-165 | manual test; production answers the category filters but returns no ranked routines (no timed routines exist there), so ranking by category is not demonstrated; production evidence (read-only checks or QA-account runs) |
| US-11-AC3 | TC-117, TC-163 | manual test; production evidence (read-only checks or QA-account runs) |
| US-11-AC4 | TC-174 | manual test |
| US-12-AC1 | TC-172 | manual test |
| US-12-AC2 | TC-131 | manual test |
| US-13-AC1 | TC-30, S-22, S-23, TC-260, TC-261, TC-262 | manual test; production evidence (read-only checks or QA-account runs) |
| US-13-AC2 | S-24, TC-289, TC-290 | manual test; production evidence (read-only checks or QA-account runs) |
| US-14-AC1 | TC-108, TC-109 | manual test |
| US-14-AC2 | TC-110, TC-111 | manual test |
| US-14-AC3 | TC-113, TC-114 | manual test |
| US-14-AC4 | TC-112 | manual test |
| US-15-AC1 | TC-32, S-17, S-18, S-19, TC-268, TC-269, TC-270, TC-284, TC-285 | manual test; production evidence (read-only checks or QA-account runs) |
| US-15-AC2 | S-20, S-21, TC-103, TC-217, TC-218, TC-274, TC-275, TC-280 | manual test; production evidence: own content only (no other member's routine was touched); production evidence (read-only checks or QA-account runs) |
| US-15-AC3 | TC-33, TC-273, TC-282 | manual test; production evidence (read-only checks or QA-account runs) |
| US-16-AC1 | TC-72, TC-73, TC-74, TC-68, TC-69 | manual test |
| US-16-AC2 | TC-70 | manual test |
| US-17-AC1 | TC-34, S-25, TC-240, TC-241, TC-242 | manual test; production evidence (read-only checks or QA-account runs) |
| US-17-AC2 | S-36, TC-35 | manual test |
| US-17-AC3 | S-26 | manual test |
| US-18-AC1 | TC-123, TC-124 | manual test |
| US-18-AC2 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-19-AC1 | TC-175, TC-176 | manual test |
| US-19-AC2 | TC-177 | manual test |
| US-20-AC1 | TC-36, S-30, TC-209, TC-211 | manual test; production evidence: a private QA routine; no Rewards milestone was reached (one of two activities completed); production evidence (read-only checks or QA-account runs) |
| US-20-AC2 | S-31, S-32, TC-212, TC-213 | manual test; production evidence (read-only checks or QA-account runs) |
| US-20-AC3 | S-29, TC-210 | manual test; production evidence (read-only checks or QA-account runs) |
| US-21-AC1 | S-33 | manual test |
| US-21-AC2 | TC-127 | manual test |
| US-22-AC1 | TC-128, TC-129 | manual test |
| US-22-AC2 | TC-130 | manual test |
| US-23-AC1 | TC-38, S-34, S-35, TC-208, TC-236, TC-237, TC-238, TC-239, TC-244, TC-245, TC-246, TC-247 | manual test; production evidence: a QA-owned routine was private (visitor 404), public (visitor 200, listed), private again (visitor 404, delisted); only a guest visitor was tested, not another signed-in member; production evidence (read-only checks or QA-account runs) |
| US-23-AC2 | TC-39, S-37, S-38 | manual test |
| US-24-AC1 | TC-132 | manual test |
| US-24-AC2 | TC-133 | manual test |
| US-24-AC3 | TC-134 | manual test |
| US-25-AC1 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-25-AC2 | TC-42 | manual test |
| US-25-AC3 | - | **GAP: no manual test.** Automated only (`AdminContentManagementRegressionTest`); admin account needed: BLOCKED |
| US-26-AC1 | TC-178 | manual test |
| US-26-AC2 | TC-179 | manual test |
| US-26-AC3 | TC-180 | manual test |
| US-27-AC1 | TC-16, S-39, S-40, TC-214, TC-215 | manual test; production evidence (read-only checks or QA-account runs) |
| US-27-AC2 | TC-181 | manual test |
| US-27-AC3 | TC-182 | manual test |
| US-28-AC1 | TC-323, TC-324, TC-325, TC-326, TC-327, TC-328 | manual test; **production** (QA account B): a planned one-activity routine was completed and earned +30 Points and +30 XP, with two history rows (ROUTINE_80 and ROUTINE_100); the level stays 1 below 100 XP, so "the level updates" was only checked as the XP-to-level rule |
| US-28-AC2 | TC-317, TC-318 | manual test; **production** (QA account B): the second check-in of the day answered 200 with `granted: false` and 0 Points, the balance and history did not change (not an error status) |
| US-28-AC3 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-28-AC4 | - | **GAP: no manual test.** Covered by the automated tests of the story only |
| US-28-AC5 | TC-41, TC-297, TC-298, TC-302, TC-304, TC-305, TC-308, TC-311, TC-312, TC-313, TC-314, TC-315, TC-316 | manual test; **production**: one authorized Streak Freeze purchase (balance 1010 -> 610, exactly one PURCHASE of -400, one Freeze in the inventory) and a replay with the same Idempotency-Key that changed nothing; refusals and a harmless retry of a refused request were verified earlier (TC-297 to TC-310). History: TC-41 was BLOCKED before the grant |
| US-28-AC6 | TC-299, TC-300, TC-301, TC-303, TC-306, TC-307, TC-309 | manual test; **production**: not enough Points and a level-locked item are refused with the reason, an unknown item and a visitor are refused, and nothing is charged or written (the Shop UI text was not checked in a browser) |
| US-29-AC1 | TC-49, TC-50 | manual test |
| US-29-AC2 | TC-51 | manual test; Expiry: automated only |
| US-29-AC3 | TC-52 | manual test; On staging the invalid token was refused first; the password rule itself is covered by automated tests only |
| US-29-AC4 | - | **GAP: no manual test.** Needs real e-mail delivery (staging mail is disabled): manual gap; automated tests cover it |
| US-30-AC1 | TC-53, TC-56 | manual test |
| US-30-AC2 | TC-54 | manual test; "That is already your email": automated only |
| US-30-AC3 | TC-55 | manual test |
| US-30-AC4 | - | **GAP: no manual test.** Needs real e-mail delivery: manual gap; automated tests cover it |
| US-31-AC1 | TC-57, TC-183, TC-184, TC-219 | manual test; Photo upload: automated only; production evidence (read-only checks or QA-account runs) |
| US-31-AC2 | TC-58, TC-59 | manual test |
| US-31-AC3 | TC-61, TC-62, TC-71 | manual test |
| US-31-AC4 | TC-63 | manual test |
| US-31-AC5 | TC-60 | manual test |
| US-32-AC1 | TC-64 | manual test |
| US-32-AC2 | TC-65 | manual test |
| US-32-AC3 | TC-66, TC-67 | manual test |
| US-32-AC4 | TC-185, TC-186 | manual test; Post comments: automated only (`LikeAndCommentRegressionTest`); manual gap |
| US-33-AC1 | TC-75, TC-220 | manual test; production evidence (read-only checks or QA-account runs) |
| US-33-AC2 | TC-76, TC-77, TC-79, TC-189, TC-190 | manual test; Over 200 characters and the 100-task limit: automated only |
| US-33-AC3 | TC-78, TC-80 | manual test |
| US-33-AC4 | TC-81, TC-82 | manual test |
| US-34-AC1 | TC-83, TC-86 | manual test |
| US-34-AC2 | TC-84, TC-85 | manual test |
| US-34-AC3 | TC-87 | manual test |
| US-35-AC1 | TC-88, TC-90 | manual test; One rating per user is enforced by the schema; no automated test |
| US-35-AC2 | TC-89 | manual test |
| US-36-AC1 | TC-91, TC-92, TC-93, TC-221 | manual test; production evidence (read-only checks or QA-account runs) |
| US-36-AC2 | TC-95, TC-94, TC-96, TC-97 | manual test |
| US-36-AC3 | TC-98, TC-191 | manual test; Refusal rules: automated only |
| US-37-AC1 | TC-99, TC-276, TC-277 | manual test; production evidence (read-only checks or QA-account runs) |
| US-37-AC2 | TC-100, TC-101, TC-278, TC-279 | manual test; production evidence (read-only checks or QA-account runs) |
| US-37-AC3 | TC-102, TC-283 | manual test; production evidence (read-only checks or QA-account runs) |
| US-38-AC1 | TC-104, TC-223 | manual test; production evidence (read-only checks or QA-account runs) |
| US-38-AC2 | TC-105, TC-106 | manual test; Plan generation, review and apply: automated only |
| US-38-AC3 | TC-107 | manual test |
| US-39-AC1 | TC-137, TC-138, TC-157, TC-158 | manual test; production check shows the profile and public routines are readable by a visitor; production evidence (read-only checks or QA-account runs) |
| US-39-AC2 | TC-187 | manual test; Automated only (`UserProfilePublicContentRegressionTest`); manual gap |
| US-40-AC1 | TC-141, TC-142 | manual test |
| US-40-AC2 | TC-139 | manual test; Limitation: such an account can only be removed by an administrator |
| US-40-AC3 | TC-140 | manual test |
| US-41-AC1 | TC-143, TC-149 | manual test; production evidence (read-only checks or QA-account runs) |
| US-41-AC2 | TC-188 | manual test; Automated only; manual gap |
| US-41-AC3 | - | **GAP: no manual test.** NOT MET in this repository: the ten cover images were removed on purpose (not redistributable); letter placeholders are shown. Production serves its own copies |
| US-42-AC1 | - | **GAP: no manual test.** Automated browser test only; manual gap |
| US-42-AC2 | - | **GAP: no manual test.** Automated only; manual gap |
| US-42-AC3 | TC-144, TC-152 | manual test; production evidence (read-only checks or QA-account runs) |
| US-43-AC1 | TC-196 | manual test; Browser behaviour: automated and Week 13 Chrome checks; no new manual case |
| US-43-AC2 | TC-319, TC-320, TC-321, TC-322 | manual test; **production**: an unowned premium theme is locked in the Shop, cannot be equipped (409) or bought (409), and no active premium theme is offered |
| US-43-AC3 | TC-145, TC-153 | manual test; production evidence (read-only checks or QA-account runs) |
| US-44-AC1 | - | **GAP: no manual test.** Administrator and Rewards flags needed: BLOCKED on production, NOT RUN on staging (no admin account, flags off); automated tests cover it |
| US-44-AC2 | - | **GAP: no manual test.** Same limitation; automated only |
| US-44-AC3 | TC-146, TC-167 | manual test; Guest refusal checked on staging; the switched-off case is automated; guest GET requests are refused on production; the switched-off case is automated only; production evidence (read-only checks or QA-account runs) |
| US-45-AC1 | TC-147, TC-148, TC-150, TC-151 | manual test; production evidence (read-only checks or QA-account runs) |
| US-45-AC2 | TC-197 | manual test; Automated only; manual gap |
| US-46-AC1 | - | **GAP: no manual test.** BLOCKED on production, NOT RUN on staging (no admin account); automated only |
| US-46-AC2 | - | **GAP: no manual test.** Automated only (`BannedAuthorRoutineVisibilityRegressionTest`) |
| US-46-AC3 | TC-146 | manual test |
| US-47-AC1 | - | **Historical, out of scope; not counted in the totals.** Not implemented; no test exists. Documented in the SRS scope (1.2) and NFR-03 but never built; accepted limitation K-7 |

**Totals (release scope, US-47 excluded):** 139 acceptance criteria in 46 stories (45 Done, 1 Partial: US-41; 13 of 13 Must-have Done); 121 have at least one manual test case (including staging-only and production read-only evidence), 18 are recorded gaps (automated tests only, or not testable without e-mail delivery, an administrator account or the Rewards switches, or not implemented). 43 criteria have production evidence: read-only checks TC-149 to TC-169 for US-02-AC1, US-02-AC3, US-03-AC1, US-03-AC3, US-04-AC3, US-05-AC1, US-05-AC2, US-06-AC1, US-08-AC1, US-08-AC2, US-08-AC3, US-09-AC1, US-11-AC2, US-11-AC3, US-13-AC1, US-13-AC2, US-15-AC1, US-15-AC2, US-15-AC3, US-17-AC1, US-20-AC1, US-20-AC2, US-20-AC3, US-23-AC1, US-27-AC1, US-28-AC1, US-28-AC2, US-28-AC5, US-28-AC6, US-31-AC1, US-33-AC1, US-36-AC1, US-37-AC1, US-37-AC2, US-37-AC3, US-38-AC1, US-39-AC1, US-41-AC1, US-42-AC3, US-43-AC2, US-43-AC3, US-44-AC3, US-45-AC1, plus the Week 13 production cases TC-01 to TC-48.

## Interface-to-database additions (Week 14)

The table at the top of this file is the Milestone 1 mapping. These rows were added from the current entities in `src/main/java/com/copymylife/copymylife/model`; the full current diagram is in [ERD_CURRENT.md](ERD_CURRENT.md).

| Screen / UI | Interface field / action | Database table | Database attribute |
|---|---|---|---|
| Profile / Edit Profile | Profession, interests, goals | users | profession, interests, goals |
| Create Post | Text | posts | text |
| Create Post | Photo | posts | image_url |
| Create Post | Public checkbox | posts | is_public |
| Post | Like | post_likes | user_id, post_id |
| Post | Comment | post_comments | text |
| Post | Save | saved_posts | user_id, post_id |
| To-do Lists | List title | todo_lists | title |
| To-do Lists | Public checkbox | todo_lists | is_public |
| To-do Lists | Task text / done | todo_tasks | text, done |
| Routine Details | Reply to a comment | routine_comments | parent_comment_id |
| Routine Details | Like a comment | routine_comment_likes | user_id, comment_id |
| Friends | Send / accept / decline request | friendships | sender_id, receiver_id, status |
| Follow | Follow / unfollow | user_follows | follower_id, following_id |
| Routine Details | Category vote | routine_category_votes | user_id, routine_id, category_id |
| Report | Reason and details | reports | reason, details, status |
| Reminders | On/off and lead time | reminder_settings | enabled, lead_minutes |
| Change e-mail | New address, confirmation link | email_change_requests | new_email, token_hash, expires_at |
| Rewards | Points and XP | reward_accounts | points_balance, xp_total |
| Rewards | History | reward_transactions | type, points_delta, xp_delta, item_code |
| Rewards | Smart Streak and Freezes | reward_accounts | streak_current, streak_best, freeze_count |
| Shop | Purchase / equip | user_reward_items | item_code, equipped, slot |
| Admin Rewards | Grant / gift / correct | admin_reward_actions | action_type, reason, points_delta, xp_delta |
| Assistant | Planning preferences | assistant_preferences | wake_time, sleep_time, intensity, focus_block_minutes, commitments |
| Admin | Ban / unban | users | banned |
