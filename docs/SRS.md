# Software Requirements Specification — CopyMyLife

**Course:** SOE 205 Capstone Project  
**Team size:** 4 (UI/UX Designer, Frontend Developer 1, Frontend Developer 2, Backend Developer)

> **Revision, Week 14 (2026-12-05):** this audit checked every user story against the code of this repository (`main` at `c927eb8`), added the stories US-29 to US-47 for functionality that was implemented but undocumented (or documented but not implemented), numbered every acceptance criterion (`US-nn-ACm`), and recorded implementation status separately from QA status. The original 28 stories keep their IDs and text; criteria added later are marked. See [Traceability_Table.md](Traceability_Table.md), [qa/test-cases.md](qa/test-cases.md) and [FEATURE_INVENTORY.md](FEATURE_INVENTORY.md).

---

## 1. Introduction 

### 1.1 Purpose
This document describes the functional and non-functional requirements for **CopyMyLife**, a social web platform for sharing and copying productive daily routines. It is intended for the development team, the course instructor, and anyone reviewing the project scope.

### 1.2 Product Overview
CopyMyLife is an Instagram-like platform focused on productivity. Users publish their lives — daily routines, to-do lists, photos, and videos — to show how they organize their time. Other users follow them, watch their routines, and copy either a full routine or single habits into their own schedule, adapt it to their life, and track how consistently they follow it.

### 1.3 Problem Statement
Today, almost everyone's life is visible online, and people often look at successful or productive people for inspiration. However, social media shows only the results, not the actual schedule behind them. There is no simple way to see *how* someone structures their day and to turn that into a personal plan. CopyMyLife solves this by making routines visible, copyable, and trackable.

### 1.4 Scope
**In scope:** accounts and profiles, publishing routines and media posts, following creators, a personal feed, exploring and searching routines, copying and adapting routines/habits, to-do lists, habit tracking with progress statistics, rewards (Points, XP, Smart Streak, and a rewards shop), privacy settings, and admin moderation.

**Out of scope (this version):** selling or paid content, advertising, direct messaging, live streaming, native mobile apps.

### 1.5 Definitions
| Term | Meaning |
|------|---------|
| Routine | A set of timed activities for a day or week (e.g. "06:00 — Wake up, 06:15 — Run 5 km") |
| Habit / Activity | A single item inside a routine with time, duration, and repeat days |
| Post | A photo or video with a caption published by a user |
| Creator | A user who publishes public routines and posts that others follow |
| Copy | Creating a personal, editable duplicate of someone else's public routine or habit |
| Streak | Number of consecutive days a habit was completed |

---

## 2. User Roles

| Role | Description | Main permissions |
|------|-------------|------------------|
| **Visitor** | A person who opened the site without an account | Browse Explore, view public routines and profiles, search, register |
| **User (Follower)** | A registered user who follows others and tries to repeat their rhythm of life | Everything a Visitor can do + follow creators, copy routines/habits, create own routines and to-do lists, track habits, like, comment, save |
| **Creator (Influencer)** | A registered user who publishes their life publicly and is followed by others. Any User becomes a Creator by publishing public content | Everything a User can do + publish public routines, photo/video posts, see follower statistics |
| **Administrator** | A member of the platform team (developers/moderators) | Manage public content, categories, and reported posts; hide or remove inappropriate content; manage user accounts |

---

## 3. Functional Requirements

User stories are grouped into epics. Acceptance criteria use the **Given / When / Then** format.

### Epic 1: Account & Profile

**US-01. Create Account**  
As a visitor, I want to create a CopyMyLife account so that I can save routines, build my own schedule, and track habits.
- **US-01-AC1** Given the email is not registered, when the visitor submits valid data, then the account is created and the user enters the authenticated area.
- **US-01-AC2** Given an account with this email already exists, when the visitor submits, then no account is created and a clear duplicate-email message is shown.
- **US-01-AC3** Given required fields are missing or invalid, when the visitor submits, then the form is not accepted and validation shows what to correct.
- **US-01-AC4** Given a name over the allowed length or a password that does not meet the four password rules, when the visitor submits, then it is refused. *(added in the Week 14 audit; verified)*

**US-02. Sign In and Sign Out**  
As a registered user, I want to sign in securely and sign out when I finish so that my personal routine data remains protected.
- **US-02-AC1** Given valid credentials, when the user signs in, then protected pages become available.
- **US-02-AC2** Given incorrect credentials, when the user signs in, then login is rejected and no sensitive account details are revealed.
- **US-02-AC3** Given the user is authenticated, when they select Sign out, then the session ends and protected pages require login again.
- **US-02-AC4** Given repeated failed sign-ins, when the limit is reached, then the server answers 429 and asks the user to wait. *(added in the Week 14 audit; verified)*
- **US-02-AC5** Given a banned account, when the user signs in, then sign-in is refused. *(added in the Week 14 audit; verified)*

**US-03. Personal Profile**  
As a user, I want to create and edit my profile with a name, photo, interests, goals, and short bio so that my account represents me.
- **US-03-AC1** Given the user edits valid fields, when they save, then the profile is updated and the values remain after refresh.
- **US-03-AC2** Given the user is editing, when they select Cancel, then the original data remains unchanged.
- **US-03-AC3** Given an empty name, when the user saves, then the save is refused with a reason. *(added in the Week 14 audit; verified)*

**US-27. Weekly Routine Calendar**  
As a user, I want to see my daily routines in a weekly calendar so that I can easily organize my schedule and keep track of my planned activities.
- **US-27-AC1** Given the user has added routines, when they open the weekly calendar, then the system displays their routines on the corresponding days.
- **US-27-AC2** Given the user selects a day, when they click on a routine, then they can view its details.
- **US-27-AC3** Given the user adds, edits, or deletes a routine, when they open the calendar, then the changes are reflected automatically.

### Epic 2: Discovery

**US-04. Explore Public Routines**  
As a visitor or user, I want to browse public routines from different people and categories so that I can discover useful lifestyle ideas.
- **US-04-AC1** Given at least one public routine exists, when the visitor opens Explore, then public routines are displayed and private routines are not shown.
- **US-04-AC2** Given no public routines exist, when the visitor opens Explore, then a clear empty state is shown and the page does not fail.
- **US-04-AC3** Given a very long search text (over 100 characters), when the user searches, then the request is refused with a reason. *(added in the Week 14 audit; verified)*

**US-05. Search and Filter**  
As a visitor or user, I want to search and filter profiles and routines by name, profession, category, goal, or habit type so that I can find relevant routines quickly.
- **US-05-AC1** Given matching public content exists, when the user enters a keyword, then matching results are returned and the search can be cleared.
- **US-05-AC2** Given nothing matches, when the user searches, then a no-results message is shown and filters can be reset.

**US-06. Routine Details and Timeline**  
As a visitor or user, I want to view a routine as a clear day or week timeline so that I can understand what a person does, when, and how often.
- **US-06-AC1** Given a routine has timed activities, when the user opens it, then activities appear in chronological order with duration and repeat pattern visible.
- **US-06-AC2** Given a routine has no activities, when the user opens it, then a clear empty state is shown.
  
**US-26. AI-Powered Lifestyle Matching**  
As a user, I want AI to help me find people whose lifestyles are most similar to mine, so that I can discover users I might not be able to find through regular search.
- **US-26-AC1** Given the user has a profile and daily routine, when they use AI matching, then the system recommends people with similar lifestyles.
- **US-26-AC2** Given the AI finds matching users, when the recommendations are displayed, then the user can view their profiles and daily routines.
- **US-26-AC3** Given the user updates their interests or routine, when they use AI matching again, then the recommendations are updated accordingly.

  **US-11. Routine Leaderboard**  
As a user, I want to discover the best routines based on likes and ratings so that I can easily find popular and highly rated routines.

- **US-11-AC1** Given users have liked and rated routines, when the system calculates their rankings, then the highest-rated routines are displayed at the top.
- **US-11-AC2** Given the user opens the "Top Routines" section, when they select a category such as Morning, Afternoon, or Evening, then the system displays the best routines in that category.
- **US-11-AC3** Given the user wants to explore routines without selecting a category, when they open "Top Routines", then the system displays the best routines overall.
- **US-11-AC4** Given a routine receives new likes or ratings, when the rankings are updated, then its position may change.

### Epic 3: Content Sharing (Creator)

**US-08. Create Personal Routine**  
As a user, I want to create my own routine by adding activities with time, duration, repeat days, and notes so that I can organize my daily and weekly life.
- **US-08-AC1** Given the user enters valid activity data, when they save, then the routine is created and remains after refresh.
- **US-08-AC2** Given required fields are missing, when the user saves, then creation is blocked and validation explains what is missing.
- **US-08-AC3** Given a blank title or a title over the limit, when the user saves, then creation is refused. *(added in the Week 14 audit; verified)*

**US-09. Manage Habits and Activities**  
As a user, I want to add, edit, reorder, pause, and delete activities so that my routine stays accurate when my schedule changes.
- **US-09-AC1** Given the user owns an activity, when they edit and save, then changes are stored and remain after refresh.
- **US-09-AC2** Given the user owns an activity, when they confirm deletion, then it is removed and no longer appears.
- **US-09-AC3** Given two activities that overlap in time, when the user saves the second, then it is refused ("Overlaps with ..."). *(added in the Week 14 audit; verified)*

**US-12. Creator Statistics**  
As a creator, I want to see how many followers I have and how many times my routines were copied so that I understand how useful my content is to others.
- **US-12-AC1** Given the creator has public routines, when they open their statistics, then follower count and copy count per routine are shown.
- **US-12-AC2** Given no one has followed or copied yet, when they open statistics, then zero values are shown without errors.

### Epic 4: Social Interaction

**US-13. Follow a Creator**  
As a user, I want to follow and unfollow creators so that I can keep up with the people whose lifestyle I want to repeat.
- **US-13-AC1** Given the user views a creator's profile, when they select Follow, then the creator is added to their following list and the follower count increases by one.
- **US-13-AC2** Given the user already follows the creator, when they select Unfollow, then the creator is removed and the count decreases.

**US-15. Like and Comment**  
As a user, I want to like and comment on routines so that I can support creators and ask questions about their schedule.
- **US-15-AC1** Given the user is authenticated, when they like a post, then the like count increases and liking again removes the like.
- **US-15-AC2** Given the user writes a non-empty comment, when they submit, then it appears under the post with their name.
- **US-15-AC3** Given the user is a visitor, when they try to like or comment, then they are asked to sign in.

**US-16. Save Routines**  
As a user, I want to bookmark routines and posts so that I can come back to them later without copying them yet.
- **US-16-AC1** Given the user saves a routine, when they open "Saved", then it appears in the list.
- **US-16-AC2** Given a saved routine becomes private, when the user opens "Saved", then it is no longer accessible.

**US-10. Community-Based Routine Categorization**  
As a user, I want to vote for the category that best fits a routine after liking and rating it so that routines are categorized based on the community's opinion.

- **US-10-AC1** Given the user has liked and rated a routine, when they select a category, then their vote is recorded.
- **US-10-AC2** Given the voting period has ended, when the system counts all votes, then the routine is automatically assigned to the category with the most votes.
- **US-10-AC3** Given the user has already voted for a routine, when they try to vote again, then the system prevents duplicate voting.

  **US-14. Friend System**  
As a user, I want to send and receive friend requests so that I can connect with other users on the platform.

- **US-14-AC1** Given the user visits another user's profile, when they click "Add Friend", then a friend request is sent.
- **US-14-AC2** Given the user receives a friend request, when they accept it, then both users are added to each other's friend lists.
- **US-14-AC3** Given the user receives a friend request, when they decline it, then the request is removed.
- **US-14-AC4** Given two users are already friends, when one of them clicks "Remove Friend", then they are removed from each other's friend lists.

### Epic 5: Copying Routines

**US-17. Copy Full Routine**  
As a user, I want to save another person's complete public routine into my routine's favourites so that I can use it as a template instead of starting from zero.
- **US-17-AC1** Given the user views a public routine, when they select Copy Routine, then a personal copy is created and the original remains unchanged.
- **US-17-AC2** Given the routine is private, when the user attempts to copy it, then the copy is blocked and private content is not exposed.
- **US-17-AC3** Given a routine that does not exist, when the user copies it, then the copy is refused (404). *(added in the Week 14 audit; verified)*

**US-18. Copy a Single Habit**  
As a user, I want to copy one habit from another public routine so that I can improve my schedule without copying the whole routine.
- **US-18-AC1** Given the user views a public habit, when they select Copy Habit, then it is added to their chosen routine and the rest of the source routine is not copied.
- **US-18-AC2** Given the copy action started, when the user cancels, then nothing is added.

**US-19. Adapt a Copied Routine**  
As a user, I want to change the time, duration, frequency, and repeat days of copied activities before saving so that the routine fits my real schedule.
- **US-19-AC1** Given valid changes, when the user saves, then the adjusted values are saved in the personal copy and the source stays unchanged.
- **US-19-AC2** Given invalid values, when the user saves, then saving is blocked and validation identifies the problem.

### Epic 6: Tracking & Progress
**US-07. Progress Status**  
As a user, I want to see my status based on completed tasks so that I can track my progress and stay motivated.
- **US-07-AC1** Given the user has completed a certain number of tasks, when they view their profile, then their current status is displayed.
- **US-07-AC2** Given the user reaches the requirements for the next status, when the system updates their progress, then their status is automatically upgraded.
- **US-07-AC3** Given the user has not completed enough tasks, when they check their status, then they remain at their current level and can see the requirements for the next status.

**US-20. Daily Habit Tracking**  
As a user, I want to mark planned activities as completed, skipped, or postponed so that I can see how consistently I follow my routine.
- **US-20-AC1** Given a planned activity for today, when the user marks it Completed, then the status is stored and today's tracker updates.
- **US-20-AC2** Given a planned activity, when the user selects Skipped or Postponed, then the status is stored and remains after refresh.
- **US-20-AC3** Given an activity whose planned duration has not passed, when the user marks it Completed, then it is refused; and a routine can only be started when its activities add up to the routine's duration. *(added in the Week 14 audit; verified)*

**US-21. Progress and Streaks**  
As a user, I want to see completion percentage, active streaks, and weekly progress so that I understand how consistent I am.
- **US-21-AC1** Given tracking records exist, when the user opens Progress, then percentage and streaks reflect stored records.
- **US-21-AC2** Given no tracking records exist, when the user opens Progress, then a zero/empty state is shown without incorrect statistics.

**US-22. Routine Reminders**  
As a user, I want to receive reminders for upcoming activities so that I am less likely to forget my routine.
- **US-22-AC1** Given reminders are enabled, when the activity time approaches, then a reminder about that activity is shown.
- **US-22-AC2** Given reminders are disabled, when the activity time comes, then no reminder is sent.

**US-28. Rewards and Shop**  
As a user, I want to earn Points and XP for following my routines, keep a Smart Streak, and spend Points in a rewards shop so that I stay motivated to follow my routine every day.
- **US-28-AC1** Given the user fully completes a planned routine, when the day's progress is saved, then Points and XP are added, the level updates if enough XP is reached, and the entry appears in the rewards history.
- **US-28-AC2** Given the user has not checked in today, when they claim the daily check-in, then Points are added once and a second claim on the same day is refused.
- **US-28-AC3** Given the user completes a planned routine on consecutive planned days, when a day is completed, then the Smart Streak grows by one and rest days do not break it.
- **US-28-AC4** Given the user misses a planned day and owns a Streak Freeze, when the day ends, then a Freeze is used automatically and the streak is kept.
- **US-28-AC5** Given the user has enough Points and the required level, when they buy an item, then Points are charged once, the item appears in the inventory and can be equipped.
- **US-28-AC6** Given the user lacks Points or the required level, when they try to buy, then the purchase is blocked and the reason is shown.

### Epic 7: Privacy & Moderation

**US-23. Privacy Settings**  
As a user, I want to make my routines, to-do lists, and posts public or private so that I control who can see and copy them.
- **US-23-AC1** Given the user owns a public routine, when they set it to Private, then other users can no longer view or copy it, but the owner still can.
- **US-23-AC2** Given the user does not own the routine, when they try to change visibility, then the action is blocked.

**US-24. Report Content**  
As a user, I want to report a post, comment, or routine that is inappropriate so that the platform stays safe.
- **US-24-AC1** Given the user selects Report and chooses a reason, when they submit, then the report is sent to administrators and a confirmation is shown.
- **US-24-AC2** Given the user already reported this item, when they try again, then a message says it was already reported.
- **US-24-AC3** Given an unknown reason, when the user reports, then the report is refused. *(added in the Week 14 audit; verified)*

**US-25. Admin Content Management**  
As an administrator, I want to create, edit, hide, and remove public profiles, categories, posts, and routine data, and review reports, so that content remains organized and appropriate.
- **US-25-AC1** Given an authenticated administrator, when they edit or hide content, then changes are stored and the public view reflects them.
- **US-25-AC2** Given a non-admin user, when they attempt an admin action, then permission is denied and content remains unchanged.
- **US-25-AC3** Given an administrator, when they review users, comments or habits, they can ban or unban members (see US-46), remove comments and manage habits; Rewards administration is US-44. *(added in the Week 14 audit; verified)*

### Epic 8: Functionality added after the original SRS (Week 14 audit)

These stories describe functionality that exists in the code but had no user story, plus one documented feature that was never built (US-47). They are **not** presented as part of the original instructor-approved Milestone 2 scope (see section 8). Their IDs continue after US-28 and no existing ID was changed.

**US-29. Reset a Forgotten Password**  
As a registered user, I want to reset my password by e-mail when I forget it so that I can regain access to my account.
- **US-29-AC1** Given any e-mail address, when the user asks for a reset, then the answer is the same generic message whether or not an account exists ("If an account uses this email, a reset link is on its way. It expires in 1 hour.").
- **US-29-AC2** Given an invalid or expired reset token, when the user submits a new password, then it is refused with "Invalid reset token" or "Reset token has expired".
- **US-29-AC3** Given a new password that does not meet the four password rules, when the user submits, then it is refused.
- **US-29-AC4** Given a valid link from the e-mail, when the user sets a strong password, then the password changes and the user signs in with it.

**US-30. Change the Sign-in E-mail with Confirmation**  
As a user, I want to change my sign-in e-mail address only after confirming it so that nobody can take over my account by changing the address.
- **US-30-AC1** Given a wrong current password, when the user asks to change the e-mail, then it is refused ("Your current password is not correct") and the sign-in e-mail stays the same.
- **US-30-AC2** Given an invalid new address or the user's own address, when the user submits, then it is refused.
- **US-30-AC3** Given an invalid or expired confirmation link (valid 30 minutes), when it is opened, then the e-mail is not changed.
- **US-30-AC4** Given the confirmation link from the new address, when it is opened in time, then the sign-in e-mail changes and the user must sign in again.

**US-31. Publish and Manage Posts**  
As a user, I want to publish a post with text and an optional photo and edit, hide or delete it so that I can share my life beyond routines.
- **US-31-AC1** Given a signed-in user, when they publish text (up to 2,000 characters) and/or a photo, then the post is created, public or private as chosen.
- **US-31-AC2** Given no text and no photo, or text over 2,000 characters, when the user publishes, then it is refused with a reason.
- **US-31-AC3** Given the owner edits, hides or deletes a post, when they save, then the change is stored and a private post is no longer visible to others.
- **US-31-AC4** Given another member, when they try to edit a post, then it is refused.
- **US-31-AC5** Given a visitor who is not signed in, when they open a post, then access is refused (posts need sign-in).

**US-32. Community Feed and Post Likes**  
As a user, I want a community feed of public posts that I can sort and like so that I can follow what others share.
- **US-32-AC1** Given public posts exist, when a signed-in user opens the feed, then public posts are listed and private ones are not.
- **US-32-AC2** Given an unknown sort value, when the feed is requested, then it is refused ("Choose latest, popular or following").
- **US-32-AC3** Given a signed-in user likes a post, when they like it again, then the like is removed.
- **US-32-AC4** Given a signed-in user writes a comment on a post, when they submit, then it appears under the post.

**US-33. To-do Lists**  
As a user, I want to keep to-do lists with tasks and choose whether each list is public or private so that I can organise tasks beside my routines.
- **US-33-AC1** Given a title of 1 to 100 characters, when the user creates a list, then it is stored (private by default).
- **US-33-AC2** Given an empty title, a title over 100 characters, an empty task or a task over 200 characters, when the user saves, then it is refused with a reason.
- **US-33-AC3** Given a task, when the user marks it done, then the state is stored.
- **US-33-AC4** Given a private list, when another member opens it, then access is refused; the owner can delete it.

**US-34. Rate a Routine**  
As a user, I want to rate a routine from 1 to 5 stars so that I can say how useful it was and help others find good routines.
- **US-34-AC1** Given a signed-in user, when they choose 1 to 5 stars, then the rating is saved and the routine's average updates.
- **US-34-AC2** Given a value below 1 or above 5, when the user rates, then it is refused ("Rating must be between 1 and 5").
- **US-34-AC3** Given a visitor, when they try to rate, then access is refused.

**US-35. Rate the Website**  
As a user, I want to rate the website so that the team can see how satisfied people are, and I want visitors to see the average.
- **US-35-AC1** Given a signed-in user, when they rate the site from 1 to 5, then the rating is stored once per user and the average updates.
- **US-35-AC2** Given a value outside 1 to 5, when the user rates, then it is refused.

**US-36. Reusable Habit Library and Saved Habits**  
As a user, I want a library of my own habits and a list of habits saved from other routines so that I can reuse them in my routines.
- **US-36-AC1** Given a title and duration, when the user creates a habit, then it appears in their library; without a title it is refused.
- **US-36-AC2** Given a habit that is in someone's public routine, when another user saves it, then it is listed under their saved habits and can be removed; a habit that is only in a private library cannot be saved.
- **US-36-AC3** Given a habit that is used in a routine or has completion history, when the owner tries to delete or change it, then it is refused with a reason; an unused habit can be deleted.

**US-37. Reply to and Like Comments**  
As a user, I want to reply to a comment and like comments so that I can discuss a routine and support useful answers.
- **US-37-AC1** Given a comment, when a signed-in user replies, then the reply appears under it.
- **US-37-AC2** Given a comment, when a user likes it, then the like is stored and can be removed.
- **US-37-AC3** Given a comment written by someone else, when a user tries to delete it, then it is refused.

**US-38. Personal AI Routine Assistant**  
As a user, I want an assistant that plans a day, reviews my routines, shows planned versus measured durations and summarises my day so that I can improve my schedule.
- **US-38-AC1** Given one sentence, when the user asks for a quick fill, then the form values are returned.
- **US-38-AC2** Given a signed-in user, when they open their planning preferences or the daily summary, then they are returned.
- **US-38-AC3** Given a visitor, when they use the assistant, then access is refused.

**US-39. View a Public Profile**  
As a visitor or user, I want to open another person's public profile so that I can see their public routines and decide whether to follow them.
- **US-39-AC1** Given a visitor, when they open a profile, then name, bio and public routines are shown.
- **US-39-AC2** Given private routines, posts or lists, when anyone but the owner opens the profile, then they are not shown.

**US-40. Delete My Account**  
As a user, I want to delete my own account when I have not used it yet so that I can leave without leaving data behind.
- **US-40-AC1** Given an account without activity, when its owner deletes it, then the account is removed and it can no longer sign in.
- **US-40-AC2** Given an account with routines, posts or other activity, when its owner deletes it, then it is refused and nothing is deleted.
- **US-40-AC3** Given another member's account, when a user tries to delete it, then it is refused.

**US-41. Seasonal Halloween Routines**  
As a visitor or user, I want to browse a set of Halloween routines so that I can find seasonal ideas.
- **US-41-AC1** Given the built-in routines, when a visitor opens Explore, then a Halloween category with its routines is available.
- **US-41-AC2** Given a Halloween routine, when a visitor opens it, then its timeline is shown.
- **US-41-AC3** Given the cover images, when the routines are shown, then each has its cover image.

**US-42. Profile Setup after Sign-up**  
As a new user, I want a short two-step setup after signing up where I pick my goals and interests, and a home page that offers to create my first routine, so that I can start quickly.
- **US-42-AC1** Given a new account, when sign-up succeeds, then the two-step setup opens and step 1 offers the goals.
- **US-42-AC2** Given the user finishes, when they save, then all four fields are stored once and shown on the profile; Skip keeps the account and saves nothing.
- **US-42-AC3** Given a visitor opens the setup page, when the page loads, then it is served without signing in.

**US-43. Choose a Website Theme**  
As a user, I want to switch the site between the Original, Autumn and Dark themes so that I can read it comfortably.
- **US-43-AC1** Given the theme switch, when the user picks a free theme, then the whole site uses it and the choice is remembered in the browser.
- **US-43-AC2** Given a premium theme, when the user does not own it, then it is not available.
- **US-43-AC3** Given all eight themes, when a page loads, then every stylesheet is served.

**US-44. Administrator Rewards Management**  
As an administrator, I want to grant Points or XP, gift Shop items and correct earlier grants, with a reason and an audit trail, so that I can fix mistakes and reward members safely.
- **US-44-AC1** Given the admin switch is on and a reason of 5 to 300 characters, when an administrator grants Points or XP or gifts an item, then the change is made once (idempotency key) and recorded.
- **US-44-AC2** Given a correction, when an administrator corrects an action, then the opposite entry is added; each action can be corrected once and balances never go negative.
- **US-44-AC3** Given a non-administrator or a switched-off flag, when the admin Rewards API is called, then it is refused.

**US-45. Home Page with Starter Routines and Site Statistics**  
As a visitor or user, I want a home page that explains the site, shows starter routines and shows site statistics so that I understand what CopyMyLife offers.
- **US-45-AC1** Given a visitor, when they open the home page, then site statistics and starter routines are shown.
- **US-45-AC2** Given a signed-in user, when they open the home page, then the create-routine card is shown.

**US-46. Ban and Unban Members**  
As an administrator, I want to ban and unban members and list all accounts so that abusive accounts cannot sign in or publish.
- **US-46-AC1** Given an administrator bans a member, when that member signs in, then sign-in is refused.
- **US-46-AC2** Given a banned author, when others browse, then that author's routines are not shown.
- **US-46-AC3** Given a non-administrator, when they call the ban API, then it is refused.

**US-47. Publish Video Posts**  
As a user, I want to publish a video post up to 50 MB so that I can show my day in motion.
- **US-47-AC1** Given a video up to 50 MB, when the user publishes it, then it uploads in under 10 seconds and plays in the post.

---

## 4. Non-Functional Requirements

| ID | Category | Requirement |
|----|----------|-------------|
| NFR-01 | Performance | Main, Explore, and Profile pages load in under **3 seconds** on a normal home internet connection. |
| NFR-02 | Performance | Search results appear in under **2 seconds**. |
| NFR-03 | Performance | Users can upload photos up to **5 MB** and videos up to **50 MB**; an upload finishes in under **10 seconds**. |
| NFR-04 | Security | Passwords are stored in hashed form, never as plain text. |
| NFR-05 | Security | Only signed-in users can create, edit, or copy routines, and private content is visible only to its owner. |
| NFR-06 | Usability | A new user can register and create their first routine in under **10 minutes** without help. |
| NFR-07 | Usability | The site is usable on both phones and laptops (screen width from **360 px**). |
| NFR-08 | Compatibility | The site works correctly in the latest versions of **Chrome** and **Firefox**. |

---

## 5. Constraints

| Area | Constraint |
|------|-----------|
| Team | 4 members: UI/UX Designer, Frontend Developer 1, Frontend Developer 2, Backend Developer |
| UI/UX design | Figma (design completed) |
| Frontend | HTML, CSS |
| Backend | Java, Spring Boot |
| Database | PostgreSQL |
| Media storage | Railway persistent volume |
| Hosting | Railway |
| Timeline | 6 iterations, 27.09.2026 – 06.12.2026 (two-week iterations) |
| Business | The platform is free; no selling, paid subscriptions, or ads in this version. Rewards shop items (including Premium themes) are bought only with Points earned in the app, never with real money |
| Platform | Web only (desktop and mobile browsers); no native apps |

### Current status
- **Completed for Milestone 1:** SRS, ERD, traceability table, GitHub setup, and initial UI/UX prototype.
- **Implementation status (Week 14 audit):** 47 user stories: 45 Done, 1 Partial (US-41), 1 Deferred (US-47); see [7. Implementation Status](#7-implementation-status). Implementation status is kept separate from QA execution status, which is in [Traceability_Table.md](Traceability_Table.md).
- **Deployment:** the application runs on Railway in separate production and staging environments.
- **Known gaps:** video posts (NFR-03) and the formal measurement of the performance and usability targets; see [Release scope](#release-scope).

---

## 6. Prioritization (MoSCoW)

| Story | Title | Epic | Estimate (/10) | Priority | Status |
|-------|-------|------|:--------------:|----------|--------|
| US-01 | Create Account | Account & Profile | 4 | **Must** | Done |
| US-02 | Sign In and Sign Out | Account & Profile | 4 | **Must** | Done |
| US-03 | Personal Profile | Account & Profile | 4 | **Must** | Done |
| US-04 | Explore Public Routines | Discovery | 4 | **Must** | Done |
| US-06 | Routine Details and Timeline | Discovery | 5 | **Must** | Done |
| US-08 | Create Personal Routine | Content Sharing | 6 | **Must** | Done |
| US-09 | Manage Habits and Activities | Content Sharing | 5 | **Must** | Done |
| US-13 | Follow a Creator | Social Interaction | 4 | **Must** | Done |
| US-17 | Copy Full Routine | Copying Routines | 7 | **Must** | Done |
| US-20 | Daily Habit Tracking | Tracking & Progress | 6 | **Must** | Done |
| US-23 | Privacy Settings | Privacy & Moderation | 5 | **Must** | Done |
| US-27 | Weekly Routine Calendar | Account & Profile | 6 | **Must** | Done |
| US-15 | Like and Comment | Social Interaction | 5 | **Must** | Done |
| US-05 | Search and Filter | Discovery | 5 | Should | Done |
| US-18 | Copy a Single Habit | Copying Routines | 5 | Should | Done |
| US-19 | Adapt a Copied Routine | Copying Routines | 7 | Should | Done |
| US-21 | Progress and Streaks | Tracking & Progress | 6 | Should | Done |
| US-25 | Admin Content Management | Privacy & Moderation | 6 | Should | Done |
| US-26 | AI-Powered Lifestyle Matching | Discovery | 5 | Should | Done |
| US-10 | Community-Based Routine Categorization | Social Interaction | 6 | Should | Done |
| US-14 | Friend System | Social Interaction | 6 | Should | Done |
| US-11 | Routine Leaderboard | Discovery | 4 | Should | Done |
| US-16 | Save Routines | Social Interaction | 3 | Could | Done |
| US-12 | Creator Statistics | Content Sharing | 4 | Could | Done |
| US-22 | Routine Reminders | Tracking & Progress | 6 | Could | Done |
| US-24 | Report Content | Privacy & Moderation | 3 | Could | Done |
| US-07 | Progress Status | Tracking & Progress | 5 | Could | Done |
| US-28 | Rewards and Shop | Tracking & Progress | 7 | Could | Done |
| US-29 | Reset a Forgotten Password | Account & Profile | - | Not prioritised (added Week 14) | Done |
| US-30 | Change the Sign-in E-mail with Confirmation | Account & Profile | - | Not prioritised (added Week 14) | Done |
| US-31 | Publish and Manage Posts | Content Sharing | - | Not prioritised (added Week 14) | Done |
| US-32 | Community Feed and Post Likes | Social Interaction | - | Not prioritised (added Week 14) | Done |
| US-33 | To-do Lists | Content Sharing | - | Not prioritised (added Week 14) | Done |
| US-34 | Rate a Routine | Social Interaction | - | Not prioritised (added Week 14) | Done |
| US-35 | Rate the Website | Social Interaction | - | Not prioritised (added Week 14) | Done |
| US-36 | Reusable Habit Library and Saved Habits | Content Sharing | - | Not prioritised (added Week 14) | Done |
| US-37 | Reply to and Like Comments | Social Interaction | - | Not prioritised (added Week 14) | Done |
| US-38 | Personal AI Routine Assistant | Discovery | - | Not prioritised (added Week 14) | Done |
| US-39 | View a Public Profile | Discovery | - | Not prioritised (added Week 14) | Done |
| US-40 | Delete My Account | Account & Profile | - | Not prioritised (added Week 14) | Done |
| US-41 | Seasonal Halloween Routines | Discovery | - | Not prioritised (added Week 14) | Partial |
| US-42 | Profile Setup after Sign-up | Account & Profile | - | Not prioritised (added Week 14) | Done |
| US-43 | Choose a Website Theme | Account & Profile | - | Not prioritised (added Week 14) | Done |
| US-44 | Administrator Rewards Management | Privacy & Moderation | - | Not prioritised (added Week 14) | Done |
| US-45 | Home Page with Starter Routines and Site Statistics | Discovery | - | Not prioritised (added Week 14) | Done |
| US-46 | Ban and Unban Members | Privacy & Moderation | - | Not prioritised (added Week 14) | Done |
| US-47 | Publish Video Posts | Content Sharing | - | Not prioritised (added Week 14) | Deferred |


**Won't have (this version):** direct messaging, live streaming, paid content or subscriptions, advertising, native iOS/Android apps.

**Summary:** 13 Must · 9 Should · 6 Could · 5 Won't features among the original 28 stories. The 19 stories added in Week 14 (US-29 to US-47) were never prioritised by the team and are listed as such.

---

## 7. Implementation Status

Status as of the Week 14 audit (2026-12-05), checked against the code in this repository (`main` at `c927eb8`) and its automated tests; it was first written in Week 12.
**Done** means every acceptance criterion above is implemented and exercised by the named tests.
All of them ran in GitHub Actions against a real PostgreSQL database, with a check that fails the
run if any test class is skipped (pull request #5, all checks passed, merged as `0b7b192`).
Since then they run before every production release (`.github/workflows/release.yml`) and can be run
locally as described in the README. Test classes are under
`src/test/java/com/copymylife/copymylife/`; browser checks are in `src/test/e2e/`.

| Story | Status | Evidence |
|-------|--------|----------|
| US-01 Create Account | Done | `POST /auth/register`. `AccountIdentityRegressionTest`: new account with server-assigned id, duplicate e-mail rejected and the original untouched, invalid data refused. `UiPolishRegressionTest`: the sign-up form explains each mistake under its field. |
| US-02 Sign In and Sign Out | Done | `POST /auth/login` and `/auth/logout` (the token is revoked). `AuthProfilePrivacyRegressionTest`, `JwtTokenIntegrityRegressionTest`. |
| US-03 Personal Profile | Done | Name, username, profession, bio, interests, goals and photo (`ProfileUpdateRequest`). `AuthProfilePrivacyRegressionTest`: the whole profile is saved and survives a refresh, the browser edits with Save, Cancel and refresh, photo upload, unsafe photos refused. |
| US-27 Weekly Routine Calendar | Done | Calendar events with repeats and single-occurrence changes. `WeeklyCalendarRegressionTest`. |
| US-04 Explore Public Routines | Done | `ExplorePublicRoutinesRegressionTest`: only public routines are listed; the empty case. `explore-empty-check.mjs`. |
| US-05 Search and Filter | Done | `SearchAndFilterRegressionTest`: search by keyword, the author's profession and goal, and the habits in a routine; no-results message and reset. |
| US-06 Routine Details and Timeline | Done | `GuestRoutineViewRegressionTest`: a visitor sees the timeline; an empty routine shows an empty state. |
| US-26 AI-Powered Lifestyle Matching | Done | Python AI service (`ai/`, `POST /match`). `LifestyleMatchingRegressionTest`: changed interests or routines change the recommendations; `LifestyleMatchingAiIntegrationTest` runs against the real Python service. Needs the AI service to be running. |
| US-11 Routine Leaderboard | Done | Top Routines overall, by category and by time of day. `RoutineLeaderboardRegressionTest`. |
| US-08 Create Personal Routine | Done | `RoutineScheduleRegressionTest`: a routine is created with every field and survives a refresh; invalid routines are refused with a reason. |
| US-09 Manage Habits and Activities | Done | `ManageActivitiesRegressionTest`, `HabitManagementRegressionTest`: edit, reorder, pause and delete; changes survive a refresh. |
| US-12 Creator Statistics | Done | Follower count and copies per public routine, zero values without errors. `CreatorStatisticsRegressionTest`; `docs/us-12-creator-statistics.md`. |
| US-13 Follow a Creator | Done | `UserFollowRegressionTest`, `FollowingListRegressionTest`: follow and unfollow update the list and the follower count. |
| US-15 Like and Comment | Done | Likes and comments on routines and posts. `LikeAndCommentRegressionTest`: a like adds one, pressing Like again removes it (the browser check `like-comment-check.mjs` unlikes both a post and a routine), comments are stored with the author's name, a visitor is asked to sign in. |
| US-16 Save Routines | Done | Saved routines and saved posts. `SavedPostsRegressionTest`: a saved post made private is no longer accessible. Saved routines are filtered through the same access rule (`SavedRoutineService` uses `RoutineAccessService.canViewRoutine`). `docs/us-16-saved-posts.md`. |
| US-10 Community-Based Routine Categorization | Done | `CommunityCategoryVotingRegressionTest`: the first vote opens a seven-day period, the category with the most votes is assigned when it ends, one vote per user. |
| US-14 Friend System | Done | `FriendSystemRegressionTest`: send, accept (both lists), decline (request removed), remove a friend for both. |
| US-17 Copy Full Routine | Done | `RoutineCopyRegressionTest`: a public routine is copied with its habits as the copier's own records; a private or deleted routine cannot be copied. |
| US-18 Copy a Single Habit | Done | `CopySingleHabitRegressionTest`: only that activity is copied into the chosen routine; Cancel adds nothing. |
| US-19 Adapt a Copied Routine | Done | `AdaptCopiedRoutineRegressionTest`: adjusted values are saved in the copy, the source never changes, invalid times and durations are refused. |
| US-07 Progress Status | Done | Status levels from completed habits. `ProgressStatusServiceTest`, `ProgressAndStreaksRegressionTest`; `docs/us-07-progress-status.md`. |
| US-20 Daily Habit Tracking | Done | `TodaysRoutineRunRegressionTest`: Completed, Skipped and Postponed are stored and survive a reload. `DailyHabitTrackingRegressionTest`. |
| US-21 Progress and Streaks | Done | `ProgressAndStreaksRegressionTest`, `ProgressHistoryTest`: completion percentage, per-habit and overall streaks, empty state. |
| US-22 Routine Reminders | Done | In-app reminders before timed activities and calendar routines (`reminders.js`, `POST /reminders/due`); none while reminders are off. `RoutineRemindersRegressionTest`, `ReminderScheduleTest`; `docs/us-22-routine-reminders.md`. Shown only while a signed-in page is open; no e-mail or push. |
| US-28 Rewards and Shop | Done | Rewards section in the profile (`rewards.js`); the server decides prices, levels and limits (`RewardRules`). `GET /rewards/me`, `GET /rewards/streak`, `GET /rewards/shop`, `POST /rewards/shop/{code}/purchase` (idempotent: a retry is never charged twice), `GET /rewards/inventory`, `PUT`/`DELETE /rewards/inventory/{code}/equip`, `GET /rewards/transactions`. Tests: `RewardsRegressionTest`, `RewardsShopV2RegressionTest`, `RewardsPurchaseConcurrencyRegressionTest`, `RewardRulesTest`, `RewardServiceTest`, `RewardShopServiceTest`, `StreakRulesTest`, `StreakServiceTest`, `StreakActiveDayTest`, `RewardTimeZoneTest`, `RewardsHiddenWhenOffRegressionTest`, `RewardsShownWhenOnRegressionTest`, `RewardsVisibilityBrowserCheck`; browser checks `rewards-shop-v2-check.mjs`, `rewards-visibility-check.mjs`. |
| US-23 Privacy Settings | Done | `PrivacySettingsRegressionTest`: a routine made private can no longer be viewed or copied by others but still by its owner; only the owner can change visibility. Also to-do lists and posts. |
| US-24 Report Content | Done | Reports on users, comments, routines, posts and post comments; a second report says it was already reported. `ReportContentRegressionTest`; `docs/us-24-report-content.md`. |
| US-25 Admin Content Management | Done | Administrator area (`/admin-api/**`, role `ADMIN`) for profiles, routines, posts, categories and reports. `AdminContentManagementRegressionTest`. |
| US-29 Reset a Forgotten Password | Done | `POST /auth/forgot-password`, `POST /auth/reset-password` (`AuthController`, `PasswordResetService`, entity `PasswordResetToken`); pages `forgot-password.html`, `reset-password.html`; e-mail through Mailjet. Tests: `AuthProfilePrivacyRegressionTest`, `JwtTokenIntegrityRegressionTest`, `WebsiteRemediationRegressionTest`, `AccountIdentityRegressionTest`. |
| US-30 Change the Sign-in E-mail with Confirmation | Done | `POST /users/me/email-change`, `POST /auth/confirm-email-change` (`UserController`, `AuthController`, `EmailChangeService`, entity `EmailChangeRequest`); page `confirm-email.html`. Tests: `AccountIdentityRegressionTest`, `WebsiteRemediationRegressionTest`. |
| US-31 Publish and Manage Posts | Done | `POST/PUT/DELETE /posts`, `GET /posts`, `GET /posts/{id}`, `GET /posts/{id}/image` (`PostController`, `PostService`, entity `Post`); pages `posts.html`, `community.html`. Tests: `SavedPostsRegressionTest`, `ProfileSectionsRegressionTest`, `UserProfilePublicContentRegressionTest`, `AdminContentManagementRegressionTest`, `PostFeedServiceTest`. |
| US-32 Community Feed and Post Likes | Done | `GET /posts/feed` (sort latest, popular or following; pages of at most 20), `POST/DELETE /posts/{id}/like`, post comments (`PostController`, `PostService`, entities `PostLike`, `PostComment`); page `community.html`. Tests: `PostFeedServiceTest`, `LikeAndCommentRegressionTest`, `SavedPostsRegressionTest`. |
| US-33 To-do Lists | Done | `/todo-lists` and `/todo-lists/{id}/tasks` (`TodoListController`, `TodoListService`, entities `TodoList`, `TodoTask`); page `todo-lists.html`. Tests: `ProfileSectionsRegressionTest`, `PrivacySettingsRegressionTest`, `UserProfilePublicContentRegressionTest`, `SearchAndFilterRegressionTest`. |
| US-34 Rate a Routine | Done | `POST/GET /routine-ratings/{routineId}` (`RoutineRatingController`, `RoutineRatingService`, entity `RoutineRating`); stars on `routine.html`. Tests: `CommunityCategoryVotingRegressionTest`, `RoutineLeaderboardRegressionTest`, `CreatorStatisticsRegressionTest`, `Qa2AuditFixesStaticTest` (star labels). |
| US-35 Rate the Website | Done | `GET/POST /site-ratings`, `GET /site-stats` (`SiteRatingController`, `SiteStatsController`, entity `SiteRating`); rating widget `site-rating.js`; the home page shows the average and counts. Tests: Only `AdminContentManagementRegressionTest` touches `/site-stats`; no automated test of `/site-ratings` (coverage gap). |
| US-36 Reusable Habit Library and Saved Habits | Done | `/habit-library` (`HabitLibraryController`, `HabitLibraryService`), `/saved-habits/{habitId}` (`SavedHabitController`), entities `Habit`, `SavedHabit`; profile sections My Habits and Saved habits. Tests: `HabitManagementRegressionTest`, `RoutineCopyRegressionTest`, `RoutineScheduleRegressionTest`, `PrivateRoutineAccessRegressionTest`. |
| US-37 Reply to and Like Comments | Done | `POST /routine-comments/{routineId}` (with `parentId`), `POST/DELETE /routine-comments/{commentId}/like`, `DELETE /routine-comments/{commentId}` (`RoutineCommentController`, entity `RoutineCommentLike`). Tests: `RoutineCommentLikeServiceTest`, `LikeAndCommentRegressionTest`. |
| US-38 Personal AI Routine Assistant | Done | `/assistant/*` (`RoutineAssistantController`; quick fill by word patterns, not an LLM; similar-routine ranking calls the private AI service); `assistant.js`; profile sections `#ai-*`; see `docs/ai-routine-assistant-v1.md`. Tests: `RoutineAssistantRegressionTest`, `RequestParserTest`, `RoutinePlanningEngineTest`, `RoutineReviewEngineTest`, `HabitDurationAnalyzerTest`, `DailySummaryEngineTest`; browser check `assistant-check.mjs`. |
| US-39 View a Public Profile | Done | `GET /users/{id}/profile`, `GET /users/{id}/routines/public`, `GET /users/{id}/posts`, `GET /users/{id}/todo-lists` (`UserController`); page `user-profile.html`. Tests: `UserProfilePublicContentRegressionTest`, `UserFollowRegressionTest`, `FollowingListRegressionTest`. |
| US-40 Delete My Account | Done | `DELETE /users/{id}` (`UserController`, `UserService`: refused with 409 when the account has routines, posts or other activity). Tests: `AuthProfilePrivacyRegressionTest`, `FollowingListRegressionTest`, `ProfileSectionsRegressionTest`, `UserFollowRegressionTest`. |
| US-41 Seasonal Halloween Routines | Partial | Built-in category "Halloween" (`HalloweenRoutineCatalog`, `ExploreRoutineSeeder`), `halloween-routine.html`, `halloween-theme.css`, Explore chip. Tests: `HalloweenRoutineCatalogTest`, `ExplorePublicRoutinesRegressionTest`, `GuestRoutineViewRegressionTest`, `Qa2AuditFixesStaticTest`. |
| US-42 Profile Setup after Sign-up | Done | `onboarding.html`, `onboarding.css`, profile presets in `profile-options.js`; home page create card (`main.html`). Tests: `OnboardingProfileHomeRegressionTest`, `UiPolishRegressionTest`; browser check `onboarding-profile-home-check.mjs`. |
| US-43 Choose a Website Theme | Done | `theme.js`, `theme.css` (Original, Autumn, Dark); the five premium themes (Aurora, Ocean, Sakura, Cyberpunk, Nebula) are Shop items, see US-28. Tests: `Qa2AuditFixesStaticTest` (contrast on all eight themes), `AuroraThemeServiceTest`, `UiPolishRegressionTest`. |
| US-44 Administrator Rewards Management | Done | `/admin-api/rewards/*` (`AdminRewardController`, `AdminRewardService`, entity `AdminRewardAction`); page `admin-rewards.html`; switched on only by `app.rewards.admin.grants.enabled`. Tests: `AdminRewardsRegressionTest`, `AdminRewardsGrantsOffRegressionTest`, `AdminRewardsSwitchedOffRegressionTest`; browser check `admin-rewards-check.mjs`. |
| US-45 Home Page with Starter Routines and Site Statistics | Done | `main.html`, `index.html`, `GET /site-stats` (rating, routines, users, creators), `GET /routines/built-in` (43 built-in routines). Tests: `OnboardingProfileHomeRegressionTest` (home shows the create card and three built-in routines), `AdminContentManagementRegressionTest`. |
| US-46 Ban and Unban Members | Done | `GET /admin-api/users`, `PUT /admin-api/users/{id}/ban` and `/unban` (`AdminUserController`); a banned user cannot sign in (`UserService`) and the routines of banned authors are hidden (`RoutineAccessService`). Tests: `AdminContentManagementRegressionTest`, `BannedAuthorRoutineVisibilityRegressionTest`, `AuthProfilePrivacyRegressionTest`. |
| US-47 Publish Video Posts | Deferred | Not implemented. Posts accept images up to 5 MB only (`PostService`); NFR-03 (video up to 50 MB) is not met.. Tests: None. |

### Release scope

- **User stories:** 47 in total. Original 28: 28 Done (13 of 13 Must, 9 of 9 Should, 6 of 6 Could). Added in Week 14: 17 Done, 1 Partial (US-41, cover images), 1 Deferred (US-47, video posts). **No Must-have requirement is unfinished.**
- **Outside the user stories:**
  - *Video posts* (mentioned in 1.2 and NFR-03) are not supported: posts take images up to 5 MB (now US-47, Deferred).
  - *NFR-01, NFR-02, NFR-06* (load times, search time, first-routine time) have not been measured formally.
  - *E-mail* is used only for password reset.
- **Won't have:** unchanged (direct messaging, live streaming, paid content, advertising, native apps).

---

## 8. Scope classification of the user stories (Week 14)

The team confirmed (2026-12-05) that it **does not have the original Milestone 2 Charter or an assigned-tier document**. This document therefore cannot say which stories were in an instructor-approved Milestone 2 scope, and no tier is claimed; [CHARTER.md](CHARTER.md) is a project-derived page built from this SRS and the test evidence.

| Stories | Classification |
|---|---|
| US-01 to US-28 | **Documented SRS scope.** They were written in the SRS before the implementation and are implemented as documented. Their membership in the instructor-approved Milestone 2 scope is *not verified*. |
| US-29 to US-46 | **Additional features implemented outside the documented SRS.** No evidence of instructor approval exists. They are documented for completeness and are not claimed as Milestone 2 or Milestone 3 graded scope. The code freeze (from 2026-12-05) means they were not added after it; their dates are in the Git history. |
| US-47 | **Documented but never implemented** (video posts: 1.2 and NFR-03). Deferred. |

## 9. Known documentation and evidence gaps

- The original Milestone 2 Charter and tier are missing (above).
- Several acceptance criteria can only be tested with real e-mail delivery, an administrator account, or the Rewards switches turned on; they are covered by automated tests only and are listed as manual gaps in [Traceability_Table.md](Traceability_Table.md).
- US-35 (website rating) has no automated test; it was verified by manual requests on staging only.
- Signed-in behaviour was run on production with dedicated QA accounts on 2026-12-05 (TC-198 to TC-328); mail flows and administrator functions were not run end to end: see [qa/test-cases.md](qa/test-cases.md).
