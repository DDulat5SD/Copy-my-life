# API reference

The JSON API served by the Spring Boot backend (the same origin serves the pages). Written 2026-12-06 from the controllers and `SecurityConfig` of `main` (commit `f10516b`). The endpoint tables at the end are **generated** by [scripts/generate_api_reference.py](../../scripts/generate_api_reference.py); the sections before them are hand-written and were checked against the source and against a local test instance (never production).

For full request/response field lists read the `dto` classes (`src/main/java/com/copymylife/copymylife/dto`) and the services; this page lists the contract that matters to a client and the errors a client must handle. There is no OpenAPI document.

## Conventions
- **Base URL:** `https://copymylife-production.up.railway.app` (production), `https://copymylife-staging-staging.up.railway.app` (staging; Rewards off, mail disabled), `http://localhost:8080` (local).
- **Format:** JSON bodies (`Content-Type: application/json`), except file uploads (`multipart/form-data`). Dates are ISO-8601; times `HH:MM[:SS]`; days `MON`..`SUN`.
- **Authentication:** `Authorization: Bearer <token>` from `POST /auth/login` or `POST /auth/register`. Tokens last 24 hours; there is no refresh endpoint. See [SYSTEM_ARCHITECTURE.md](SYSTEM_ARCHITECTURE.md#3-authentication-and-authorization).
- **Access column in the tables below:** *Public* needs no token; *Signed in* needs any valid token; *Administrator* needs role ADMIN; *Signed in (role USER)* is `/reports/**`. A method may add its own owner or visibility rule (for example a private routine answers as not found to others).
- **CSRF:** disabled (stateless, bearer-token API). **CORS:** no CORS configuration; the API is meant for same-origin use.

## Error responses

| Status | When | Body |
|---|---|---|
| 400 | validation failure, bad parameter, `IllegalArgumentException` | `{"message": "..."}` for most services; field errors from sign-up as `{"field": "email", "message": "..."}`; **bean-validation failures** (for example a password shorter than 8 characters, a blank field) come back as Spring's default `{"timestamp","status":400,"error":"Bad Request","path"}` **without a message** |
| 401 | wrong e-mail or password (`/auth/login`); no token on `/admin-api/rewards/**` | `{"message": "Invalid email or password. Please try again."}` (same text whether the e-mail exists or not) |
| 403 | no or invalid token on any other protected path (**not 401**); token valid but not allowed (another member's resource, non-admin on `/admin-api/**`, banned member, `/uploads/posts/**`) | empty or `{"timestamp","status":403,...}` |
| 404 | unknown item, or content you may not see | `{"message": ...}` or Spring error body |
| 409 | conflicts: e-mail already registered (`/auth/register`, empty body), Rewards refusals (not enough Points, level, owned, limit, key reused), account that cannot be deleted | `{"message": ...}` / `{"timestamp","status","error","message","path"}` |
| 413 | image above 5 MB | `{"message": "This image is too large. The maximum size is 5 MB."}` |
| 415 | upload is not a real JPEG, PNG, GIF or WebP | `{"message": "Only JPEG, PNG, WebP or GIF images can be uploaded."}` |
| 429 | rate limit | `{"message": ..., "retryAfterSeconds": n}` with header `Retry-After` |

## Authentication endpoints (`/auth`, all public)

| Call | Request | Success | Important errors |
|---|---|---|---|
| `POST /auth/register` | `{name (max 255), email, password (min 8, rules in PasswordRules)}` | `200 {token, user}` (signed in at once; **no e-mail confirmation**) | 400 field message; 409 e-mail exists; 429 more than 10 per address per hour |
| `POST /auth/login` | `{email, password}` | `200 {token, user}` | 401 generic message; 429 after 10 failed attempts per e-mail in 15 minutes or 30 attempts per address in 5 minutes (`Retry-After`) |
| `POST /auth/logout` | header `Authorization` | `204` no body; the token's SHA-256 is stored as revoked | a missing header is also `204` (nothing to revoke) |
| `POST /auth/forgot-password` | `{email}` | `200 {message}` with the same text whether or not an account exists ("If an account uses this email, a reset link is on its way. It expires in 1 hour."); the link is e-mailed through Mailjet | 429 (10 per address, 3 per e-mail per hour) |
| `POST /auth/reset-password` | `{token, newPassword}` | `200 {message: "Password reset successfully"}`; raises `token_version`, so all older tokens stop working | 400 invalid or expired token |
| `POST /auth/confirm-email-change` | `{token}` | `200` and the new address becomes the sign-in e-mail (works signed in or not: the link proves the address) | 400 invalid or expired (30 minutes) |

## Rewards and Shop (`/rewards`, signed in; behaviour depends on `APP_REWARDS_ENABLED`)

| Call | Notes |
|---|---|
| `GET /rewards/me` | `{enabled, pointsBalance, xpTotal, level, maxLevel, levelProgressPercent, today, timeZone, checkedInToday, todayPoints, routineSlotsUsed, routineSlotsPerDay, streakCurrent, streakBest, freezes, maxFreezes, ...}`; `enabled:false` when the feature is off |
| `POST /rewards/check-in` | once per local day: `200 {enabled, granted:true, pointsAwarded:10, pointsBalance, xpTotal}`. A **second call the same day is not an error**: `200` with `granted:false`, `pointsAwarded:0` and nothing changes (production check TC-319) |
| `GET /rewards/shop`, `GET /rewards/inventory`, `GET /rewards/streak` | catalog of 30 items with `owned`, `canPurchase`, `blockedReason`; owned items and equipped slots; streak calendar |
| `POST /rewards/shop/{code}/purchase` | **header `Idempotency-Key` required**, 8 to 64 characters from `A-Za-z0-9_-`. `200 {itemCode, replayed, pointsSpent, pointsBalance, freezes, owned}`. Same key again: the first result with `replayed:true`, no second charge. Errors: `400` missing or malformed key; `404` unknown item; `409` not enough Points, level too low, already owned, Freeze limit (2), the key was used for another item, Rewards off |
| `PUT /rewards/inventory/{code}/equip`, `DELETE ...` | `409 "You do not own ..."` if not owned; `400` for Streak Freezes (they are used automatically) |
| `GET /rewards/transactions?page&size&only` | the member's own ledger |

## Administrator Rewards API (`/admin-api/rewards`, role ADMIN)
`GET config|overview|users|users/{id}|transactions|actions`; `POST users/{id}/grants` (Points or XP, max 1000 Points and 2500 XP per grant, **reason of at least 5 characters**), `POST users/{id}/gifts`, `POST actions/{id}/corrections`. Each POST takes an `Idempotency-Key`; the body is limited to 4 096 bytes and requests are rate-limited. Grants work only while `APP_REWARDS_ADMIN_GRANTS_ENABLED=true` and Rewards are on, and every action is stored in the append-only `admin_reward_actions` (if `rewards_admin.sql` was run). Without a token this API answers **401**, everything else under `/admin-api` answers 403.

## Uploads and images
- `POST /users/me/avatar` (field `image`) and post image uploads: at most 5 MB (request 6 MB); content is checked by **file signature** (JPEG `FFD8FF`, PNG, GIF87a/89a, RIFF/WEBP), decoded with ImageIO, and must match the declared type; stored under a random UUID name. Files are served from `/uploads/**` by `UploadServingFilter`; `/uploads/posts/**` is denied outright, and post images only come from `GET /posts/{id}/image`, which applies the post's privacy.
- Image URL fields (`ImageUrlPolicy`): control characters are refused, `data:image/(png|jpeg|gif|webp)` URLs and scheme-less paths are accepted, and other schemes are checked against an allow-list (see the class). The same rule exists in `safe-dom.js` for the browser.

## AI-backed endpoints
`GET /users/me/lifestyle-matches` (Find Similar People) and the routine assistant endpoints (`/assistant/...`, see the table) are limited to 30 requests per member per minute; when the AI service is unreachable they answer that it is unavailable and nothing else is affected. The AI service's own API (`GET /health`, `POST /match`, `POST /similar`, header `X-AI-Token`) is private and described in [ai/README.md](../../ai/README.md).

## Pages that are not API
Static pages (`/main.html`, `/Explore.html`, `/admin-*.html`, ...) are public files; an administrator page shows no data without an administrator token because the `/admin-api` calls fail.

## Regenerating the tables
```
python scripts/generate_api_reference.py
```
It rewrites only the block between the markers below. To check the "Access" column against a **running local instance** (a throwaway `*_test` database, never staging or production): `python scripts/check_api_access.py http://127.0.0.1:8080`; on 2026-12-06 all 210 endpoints matched (an unauthenticated request is refused exactly when the table says the endpoint is not Public; the check does not distinguish ADMIN from USER). When `SecurityConfig` changes, update `ACCESS_RULES` in the script (the classification is a copy of the rules, not read from the class) and re-read the result.

<!-- BEGIN GENERATED -->
<!-- GENERATED by scripts/generate_api_reference.py from the controllers at commit 1313f8d. Do not edit the tables by hand; edit the script or the controller. -->

## Endpoint tables (generated)

210 endpoints in 38 controllers. Access is the rule of `SecurityConfig` that applies to the path; "Signed in" means any valid token (a method may add its own checks, for example owner-only). Input lists what the handler declares; it is not a full schema.


### Authentication (`AuthController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| POST | `/auth/confirm-email-change` | `confirmEmailChange` | Public | JSON body |
| POST | `/auth/forgot-password` | `forgotPassword` | Public | JSON body |
| POST | `/auth/login` | `login` | Public | JSON body |
| POST | `/auth/logout` | `logout` | Public | header Authorization |
| POST | `/auth/register` | `register` | Public | JSON body |
| POST | `/auth/reset-password` | `resetPassword` | Public | JSON body |

### Members and profile (`UserController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/users` | `getUsers` | Administrator |  |
| GET | `/users/me` | `getMyProfile` | Signed in |  |
| PUT | `/users/me` | `updateMyProfile` | Signed in | JSON body |
| POST | `/users/me/avatar` | `uploadAvatar` | Signed in | file image |
| GET | `/users/me/creator-stats` | `getMyCreatorStats` | Signed in |  |
| POST | `/users/me/email-change` | `requestEmailChange` | Signed in | JSON body |
| GET | `/users/me/followers` | `getMyFollowers` | Signed in |  |
| GET | `/users/me/following` | `getMyFollowing` | Signed in |  |
| GET | `/users/search` | `searchUsers` | Public | query query |
| DELETE | `/users/{id}` | `deleteUser` | Signed in |  |
| GET | `/users/{id}` | `getUser_ID` | Signed in |  |
| PUT | `/users/{id}` | `updateUser` | Signed in | JSON body |
| DELETE | `/users/{id}/follow` | `unfollowUser` | Signed in |  |
| POST | `/users/{id}/follow` | `followUser` | Signed in |  |
| GET | `/users/{id}/profile` | `getUserProfile` | Public (public profile) |  |
| GET | `/users/{id}/routines/public` | `getUserPublicRoutines` | Public |  |

### Reports (member side) (`UserReportController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| POST | `/reports/comments/{commentId}` | `reportComment` | Signed in (role USER) | JSON body |
| GET | `/reports/mine` | `getMyReports` | Signed in (role USER) |  |
| POST | `/reports/post-comments/{commentId}` | `reportPostComment` | Signed in (role USER) | JSON body |
| POST | `/reports/posts/{postId}` | `reportPost` | Signed in (role USER) | JSON body |
| POST | `/reports/routines/{routineId}` | `reportRoutine` | Signed in (role USER) | JSON body |
| POST | `/reports/users/{userId}` | `reportUser` | Signed in (role USER) | JSON body |

### Routines (`RoutineController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routines` | `getMyRoutines` | Signed in |  |
| POST | `/routines` | `createRoutine` | Signed in | header Idempotency-Key, query title, query description, query category, query durationMinutes, query isPublic, query imageUrl, file image |
| GET | `/routines/built-in` | `getBuiltInRoutines` | Public |  |
| GET | `/routines/public` | `getPublicRoutines` | Public |  |
| GET | `/routines/search` | `searchRoutines` | Public (public and built-in routines only) | query q, query category |
| DELETE | `/routines/{id}` | `deleteRoutine` | Signed in |  |
| GET | `/routines/{id}` | `getRoutineById` | Public (private routines are hidden by the service) |  |
| PUT | `/routines/{id}` | `updateRoutine` | Signed in | query title, query description, query category, query durationMinutes, query isPublic, query imageUrl, file image |
| POST | `/routines/{id}/adapted-copy` | `copyAdaptedRoutine` | Signed in | JSON body |
| POST | `/routines/{id}/copy` | `copyRoutine` | Signed in |  |

### Activities inside a routine (`RoutineHabitController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routines/{routineId}/routine-habits` | `getHabits` | Public (private routines are hidden by the service) |  |
| PUT | `/routines/{routineId}/routine-habits/order` | `reorderHabits` | Signed in | JSON body |
| POST | `/routines/{routineId}/routine-habits/{habitId}` | `addHabit` | Signed in |  |
| DELETE | `/routines/{routineId}/routine-habits/{routineHabitId}` | `removeHabit` | Signed in |  |
| PUT | `/routines/{routineId}/routine-habits/{routineHabitId}` | `updateSchedule` | Signed in | JSON body |
| POST | `/routines/{routineId}/routine-habits/{routineHabitId}/copy` | `copyHabit` | Signed in | JSON body |
| POST | `/routines/{routineId}/routine-habits/{routineHabitId}/pause` | `pauseHabit` | Signed in |  |
| POST | `/routines/{routineId}/routine-habits/{routineHabitId}/resume` | `resumeHabit` | Signed in |  |

### Habits (`HabitController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routines/{routineId}/habits` | `getHabits` | Signed in |  |
| POST | `/routines/{routineId}/habits` | `createHabit` | Signed in | JSON body |
| DELETE | `/routines/{routineId}/habits/{habitId}` | `deleteHabit` | Signed in |  |
| GET | `/routines/{routineId}/habits/{habitId}` | `getHabitById` | Signed in |  |
| PUT | `/routines/{routineId}/habits/{habitId}` | `updateHabit` | Signed in | JSON body |

### Personal habit library (`HabitLibraryController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/habit-library` | `getAll` | Signed in |  |
| POST | `/habit-library` | `create` | Signed in | JSON body |
| DELETE | `/habit-library/{habitId}` | `delete` | Signed in |  |
| GET | `/habit-library/{habitId}` | `getById` | Signed in |  |
| PUT | `/habit-library/{habitId}` | `update` | Signed in | JSON body |

### Running a routine (tracking) (`RoutineRunController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routine-runs/active` | `getActiveRun` | Signed in |  |
| GET | `/routine-runs/{routineId}` | `getCurrentRun` | Signed in |  |
| POST | `/routine-runs/{routineId}/routine-habits/{routineHabitId}/complete` | `completeHabit` | Signed in |  |
| POST | `/routine-runs/{routineId}/routine-habits/{routineHabitId}/postpone` | `postponeHabit` | Signed in |  |
| POST | `/routine-runs/{routineId}/routine-habits/{routineHabitId}/skip` | `skipHabit` | Signed in |  |
| POST | `/routine-runs/{routineId}/routine-habits/{routineHabitId}/start` | `startHabit` | Signed in |  |
| POST | `/routine-runs/{routineId}/start` | `startRoutine` | Signed in |  |
| POST | `/routine-runs/{routineId}/stop` | `stopRoutine` | Signed in |  |

### Progress (`ProgressController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/progress` | `getProgress` | Signed in | query period, query date |
| GET | `/progress/status` | `getStatus` | Signed in |  |

### Calendar (`CalendarEventController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/calendar-events` | `getWeek` | Signed in | query from, query to |
| POST | `/calendar-events` | `create` | Signed in | JSON body |
| DELETE | `/calendar-events/{id}` | `delete` | Signed in | query scope, query date |
| PUT | `/calendar-events/{id}` | `update` | Signed in | query scope, query date, JSON body |

### Categories (`CategoryController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/categories` | `getCategories` | Public |  |

### Community category voting (`CategoryVoteController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routines/{routineId}/category-vote` | `getVote` | Signed in |  |
| POST | `/routines/{routineId}/category-vote` | `vote` | Signed in | JSON body |

### Top routines (`TopRoutineController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/top-routines` | `getTopRoutines` | Public | query period, query sort, query category, query time |

### Routine comments (`RoutineCommentController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routine-comments/commented-routines` | `getCommentedRoutines` | Signed in |  |
| GET | `/routine-comments/routine/{routineId}` | `getRoutineComments` | Signed in |  |
| DELETE | `/routine-comments/{commentId}` | `deleteComment` | Signed in |  |
| DELETE | `/routine-comments/{commentId}/like` | `unlikeComment` | Signed in |  |
| POST | `/routine-comments/{commentId}/like` | `likeComment` | Signed in |  |
| POST | `/routine-comments/{routineId}` | `addComment` | Signed in | JSON body |

### Routine ratings (`RoutineRatingController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/routine-ratings/{routineId}` | `getRating` | Signed in |  |
| POST | `/routine-ratings/{routineId}` | `rateRoutine` | Signed in | JSON body |

### Routine likes (`LikedRoutineController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/liked-routines` | `getLikedRoutines` | Signed in |  |
| DELETE | `/liked-routines/{routineId}` | `removeLikedRoutine` | Signed in |  |
| POST | `/liked-routines/{routineId}` | `likeRoutine` | Signed in |  |

### Saved routines (`SavedRoutineController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/saved-routines` | `getSavedRoutines` | Signed in |  |
| DELETE | `/saved-routines/{routineId}` | `removeSavedRoutine` | Signed in |  |
| POST | `/saved-routines/{routineId}` | `saveRoutine` | Signed in |  |

### Saved habits (`SavedHabitController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/saved-habits` | `getSavedHabits` | Signed in |  |
| DELETE | `/saved-habits/{habitId}` | `removeSavedHabit` | Signed in |  |
| POST | `/saved-habits/{habitId}` | `saveHabit` | Signed in |  |

### Saved posts (`SavedPostController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/saved-posts` | `list` | Signed in |  |
| DELETE | `/saved-posts/{postId}` | `remove` | Signed in |  |
| POST | `/saved-posts/{postId}` | `save` | Signed in |  |

### Posts (`PostController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/posts` | `getMine` | Signed in |  |
| POST | `/posts` | `create` | Signed in | query text, query isPublic, query image |
| GET | `/posts/feed` | `feed` | Signed in | query sort, query page, query size |
| DELETE | `/posts/{id}` | `delete` | Signed in |  |
| GET | `/posts/{id}` | `get` | Signed in |  |
| PUT | `/posts/{id}` | `update` | Signed in | query text, query isPublic, query image, query removeImage |
| GET | `/posts/{id}/comments` | `comments` | Signed in |  |
| POST | `/posts/{id}/comments` | `addComment` | Signed in | JSON body |
| DELETE | `/posts/{id}/comments/{commentId}` | `deleteComment` | Signed in |  |
| GET | `/posts/{id}/image` | `image` | Signed in |  |
| DELETE | `/posts/{id}/like` | `unlike` | Signed in |  |
| POST | `/posts/{id}/like` | `like` | Signed in |  |
| GET | `/users/{userId}/posts` | `getPublicOf` | Signed in |  |

### To-do lists (`TodoListController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/todo-lists` | `getMine` | Signed in |  |
| POST | `/todo-lists` | `create` | Signed in | JSON body |
| DELETE | `/todo-lists/{id}` | `delete` | Signed in |  |
| GET | `/todo-lists/{id}` | `get` | Signed in |  |
| PUT | `/todo-lists/{id}` | `update` | Signed in | JSON body |
| POST | `/todo-lists/{id}/tasks` | `addTask` | Signed in | JSON body |
| DELETE | `/todo-lists/{id}/tasks/{taskId}` | `deleteTask` | Signed in |  |
| PUT | `/todo-lists/{id}/tasks/{taskId}` | `updateTask` | Signed in | JSON body |
| GET | `/users/{userId}/todo-lists` | `getPublicOf` | Signed in |  |

### Friends (`FriendshipController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/friends` | `getFriends` | Signed in |  |
| POST | `/friends/request/{receiverId}` | `sendFriendRequest` | Signed in |  |
| GET | `/friends/requests` | `getIncomingRequests` | Signed in |  |
| GET | `/friends/requests/sent` | `getSentRequests` | Signed in |  |
| DELETE | `/friends/requests/{requestId}` | `cancelFriendRequest` | Signed in |  |
| PUT | `/friends/requests/{requestId}/accept` | `acceptFriendRequest` | Signed in |  |
| PUT | `/friends/requests/{requestId}/reject` | `rejectFriendRequest` | Signed in |  |
| DELETE | `/friends/{friendUserId}` | `removeFriend` | Signed in |  |

### Reminders (`ReminderController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| POST | `/reminders/due` | `claimDue` | Signed in |  |
| GET | `/reminders/settings` | `getSettings` | Signed in |  |
| PUT | `/reminders/settings` | `updateSettings` | Signed in | JSON body |
| GET | `/reminders/upcoming` | `upcoming` | Signed in |  |

### Website rating (`SiteRatingController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/site-ratings` | `getRating` | Signed in |  |
| POST | `/site-ratings` | `rate` | Signed in | JSON body |

### Site statistics (`SiteStatsController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/site-stats` | `getStats` | Public |  |

### Rewards and Shop (`RewardController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| POST | `/rewards/check-in` | `checkIn` | Signed in |  |
| GET | `/rewards/inventory` | `inventory` | Signed in |  |
| DELETE | `/rewards/inventory/{code}/equip` | `unequip` | Signed in |  |
| PUT | `/rewards/inventory/{code}/equip` | `equip` | Signed in |  |
| GET | `/rewards/me` | `me` | Signed in |  |
| GET | `/rewards/shop` | `shop` | Signed in |  |
| POST | `/rewards/shop/{code}/purchase` | `purchase` | Signed in | header Idempotency-Key |
| GET | `/rewards/streak` | `streak` | Signed in |  |
| GET | `/rewards/transactions` | `transactions` | Signed in | query page, query size, query only |

### AI: lifestyle matching (`LifestyleMatchingController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/users/me/lifestyle-matches` | `findMatches` | Signed in |  |

### AI: routine assistant (`RoutineAssistantController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/assistant/insights/durations` | `durations` | Signed in | query routineId |
| POST | `/assistant/insights/durations/{routineHabitId}/keep` | `keep` | Signed in | JSON body |
| POST | `/assistant/parse` | `parse` | Signed in | JSON body |
| POST | `/assistant/plans` | `generate` | Signed in | JSON body |
| POST | `/assistant/plans/save` | `save` | Signed in | JSON body |
| GET | `/assistant/preferences` | `getPreferences` | Signed in |  |
| PUT | `/assistant/preferences` | `savePreferences` | Signed in | JSON body |
| POST | `/assistant/routines/{routineId}/changes/apply` | `applyChanges` | Signed in | JSON body |
| POST | `/assistant/routines/{routineId}/changes/preview` | `previewChanges` | Signed in | JSON body |
| GET | `/assistant/routines/{routineId}/review` | `review` | Signed in |  |
| PUT | `/assistant/runs/{runId}/habits/{routineHabitId}/actual-minutes` | `actualMinutes` | Signed in | JSON body |
| GET | `/assistant/summary` | `summary` | Signed in |  |

### Redirects (`AiAssistantRedirectController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/assistant.html` | `assistant` | Public (page or asset) | query review |
| GET | `/lifestyle-matches.html` | `lifestyleMatches` | Public (page or asset) |  |

### Admin: members (`AdminUserController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/users` | `getUsers` | Administrator |  |
| GET | `/admin-api/users/me` | `getAdmin` | Administrator |  |
| PUT | `/admin-api/users/{userId}/ban` | `ban` | Administrator |  |
| PUT | `/admin-api/users/{userId}/unban` | `unban` | Administrator |  |

### Admin: profiles (`AdminProfileController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/profiles/{userId}` | `getProfile` | Administrator |  |
| PUT | `/admin-api/profiles/{userId}` | `editProfile` | Administrator | JSON body |
| DELETE | `/admin-api/profiles/{userId}/details` | `removeProfileDetails` | Administrator |  |
| PUT | `/admin-api/profiles/{userId}/hide` | `hideProfile` | Administrator |  |
| PUT | `/admin-api/profiles/{userId}/unhide` | `unhideProfile` | Administrator |  |

### Admin: routines (`AdminRoutineController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/routines` | `getRoutines` | Administrator |  |
| DELETE | `/admin-api/routines/{routineId}` | `deleteRoutine` | Administrator |  |
| GET | `/admin-api/routines/{routineId}` | `getRoutineDetails` | Administrator |  |
| PUT | `/admin-api/routines/{routineId}` | `editRoutine` | Administrator | JSON body |
| GET | `/admin-api/routines/{routineId}/available-habits` | `getAvailableHabits` | Administrator |  |
| GET | `/admin-api/routines/{routineId}/habits` | `getRoutineHabits` | Administrator |  |
| POST | `/admin-api/routines/{routineId}/habits/create` | `createAndAddHabit` | Administrator | JSON body |
| POST | `/admin-api/routines/{routineId}/habits/{habitId}` | `addExistingHabit` | Administrator |  |
| DELETE | `/admin-api/routines/{routineId}/habits/{routineHabitId}` | `removeHabit` | Administrator |  |
| PUT | `/admin-api/routines/{routineId}/hide` | `hideRoutine` | Administrator |  |
| PUT | `/admin-api/routines/{routineId}/unhide` | `unhideRoutine` | Administrator |  |

### Admin: habits (`AdminHabitController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/habits` | `getAllHabits` | Administrator |  |
| POST | `/admin-api/habits` | `createHabit` | Administrator | JSON body |
| DELETE | `/admin-api/habits/{habitId}` | `deleteHabit` | Administrator |  |
| GET | `/admin-api/habits/{habitId}` | `getHabitDetails` | Administrator |  |
| PUT | `/admin-api/habits/{habitId}` | `updateHabit` | Administrator | JSON body |

### Admin: comments (`AdminCommentController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/comments` | `getAllComments` | Administrator | query userId, query routineId, query deleted |
| DELETE | `/admin-api/comments/{commentId}` | `deleteComment` | Administrator |  |
| GET | `/admin-api/comments/{commentId}` | `getComment` | Administrator |  |

### Admin: posts (`AdminPostController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/posts` | `getPosts` | Administrator |  |
| DELETE | `/admin-api/posts/{postId}` | `removePost` | Administrator |  |
| PUT | `/admin-api/posts/{postId}` | `editPost` | Administrator | JSON body |
| PUT | `/admin-api/posts/{postId}/hide` | `hidePost` | Administrator |  |
| PUT | `/admin-api/posts/{postId}/unhide` | `unhidePost` | Administrator |  |

### Admin: categories (`AdminCategoryController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/categories` | `getCategories` | Administrator |  |
| POST | `/admin-api/categories` | `createCategory` | Administrator | JSON body |
| DELETE | `/admin-api/categories/{categoryId}` | `removeCategory` | Administrator |  |
| PUT | `/admin-api/categories/{categoryId}` | `renameCategory` | Administrator | JSON body |

### Admin: reports (`AdminReportController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/reports` | `getReports` | Administrator |  |
| GET | `/admin-api/reports/{reportId}` | `getReport` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/ban-user` | `banReportedUser` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/hide-post` | `hideReportedPost` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/hide-routine` | `hideReportedRoutine` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/remove-comment` | `removeReportedComment` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/remove-post` | `removeReportedPost` | Administrator |  |
| POST | `/admin-api/reports/{reportId}/remove-post-comment` | `removeReportedPostComment` | Administrator |  |
| PUT | `/admin-api/reports/{reportId}/status` | `changeStatus` | Administrator | JSON body |

### Admin: Rewards grants (`AdminRewardController`)

| Method | Path | Handler | Access | Input |
|---|---|---|---|---|
| GET | `/admin-api/rewards/actions` | `actions` | Administrator | query adminId, query userId, query type, query transactionId, query page, query size |
| POST | `/admin-api/rewards/actions/{actionId}/corrections` | `correct` | Administrator | header Idempotency-Key, JSON body |
| GET | `/admin-api/rewards/config` | `config` | Administrator |  |
| GET | `/admin-api/rewards/overview` | `overview` | Administrator |  |
| GET | `/admin-api/rewards/transactions` | `transactions` | Administrator | query userId, query type, query transactionId, query page, query size |
| GET | `/admin-api/rewards/users` | `search` | Administrator | query q, query page, query size |
| GET | `/admin-api/rewards/users/{userId}` | `member` | Administrator |  |
| POST | `/admin-api/rewards/users/{userId}/gifts` | `gift` | Administrator | header Idempotency-Key, JSON body |
| POST | `/admin-api/rewards/users/{userId}/grants` | `grant` | Administrator | header Idempotency-Key, JSON body |
<!-- END GENERATED -->
