# Data inventory and retention

Written 2026-12-06 by the security and privacy audit. Column 3 of each table says what the **code does today** (verified from the source and a local instance). Column 4 is a **proposal for the project owner to decide**, not a commitment and not a statement of any legal requirement. **No retention period is promised anywhere in the product today**, no privacy policy exists in the repository, and this document does not claim compliance with any law. Before publishing a policy, have someone qualified in the applicable law review it.

## 1. Personal data stored in PostgreSQL
| Data | Where | Kept today | Proposal to decide |
|---|---|---|---|
| E-mail address | `users.email` (lower-cased, unique) | until the account is deleted; **never for accounts with content** (see [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md)) | tombstone to `deleted-<id>@deleted.invalid` on erasure |
| Name, username, profession, bio, interests, goals | `users` | same | removed on erasure |
| Password hash (BCrypt) | `users.password` | same | invalidated on erasure |
| Photo address and the photo file | `users.avatar_url`, `/uploads/avatars` | **file kept forever**, even after replacement or deletion | delete the file when replaced, cleared or erased |
| Role, ban flag, profile-hidden flag, token version | `users` | same | keep the flags on a tombstone |
| Routines, habits, notes, schedules, run history | `routines`, `habits`, `routine_habits`, `routine_completions`, `habit_completions`, `calendar_events`, `streak_*` | until the account is deleted (blocked if any exists) | shells for shared routines, delete the rest |
| Posts, post images, comments, likes, saved items | `posts`, `post_comments`, `post_likes`, `saved_*`, `/uploads/posts` | posts cascade with the account; **image files stay** | delete files with the post and on erasure |
| To-do lists and tasks | `todo_lists`, `todo_tasks` | cascade with the account | same |
| Follows, friendships, friend requests | `user_follows` (cascade), `friendships` (**blocks deletion**) | until the account is deleted | delete on erasure |
| Ratings of routines and of the site, likes | `routine_ratings`, `site_ratings`, `liked_routines` | **block deletion** | keep routine ratings (they feed averages), delete the rest |
| Reports filed and received, moderator notes | `reports` | **block deletion** (3 columns) | keep the moderation history, remove the reporter's free text (D3) |
| Rewards: Points, XP, ledger, items, streaks | `reward_*`, `user_reward_items`, `streak_*` | cascade with the account | erase (D2) |
| Administrator actions on Rewards | `admin_reward_actions` (no foreign keys, append-only) | forever; holds member ids and the administrator's reason text | keep; tell administrators not to put personal data in reasons (D5) |
| Reset and e-mail-change links | `password_reset_token`, `email_change_requests` | hashes only; reset links expire after 1 hour and unused expired ones are now purged when anyone asks for a reset; e-mail-change rows are replaced by the next request and removed with the account | unchanged |
| Signed-out token fingerprints | `revoked_tokens` | until the token would have expired (24 h), then purged on the next sign-out | unchanged |
| Reminder and assistant settings and history | `reminder_*`, `assistant_*` | cascade with the account | erase |
| Rate-limit counters | memory only | lost on restart | unchanged |

No payment data, no government identifiers, no precise location and no date of birth are stored. Time zones are stored for Rewards (`reward_accounts.time_zone`).

## 2. Files outside the database
| Files | Folder | Kept today | Served how |
|---|---|---|---|
| Avatars | `/app/uploads/avatars` | forever; replaced and cleared avatars remain | **public**, anyone with the address (`/uploads/**` is open by design so pages can show photos) |
| Post images | `/app/uploads/posts` | deleted when the post is deleted or its image removed; **not** deleted when the account cascades the post away | only through `GET /posts/{id}/image` after the privacy check; direct URLs answer 403 |
| Routine images | `/app/uploads/routines` | forever | public |
Backups of this volume: **unknown** ([BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) section 9).

## 3. Who can see personal data
- **Public (visitors and members):** name, username, profession, bio, interests, goals, photo, public routines, public posts, public to-do lists, comments, follower and following counts, equipped cosmetics. Never the e-mail (verified by probe on profile, search, comments and feeds).
- **The member:** everything about themselves, including the e-mail.
- **Administrators:** all member e-mails (`/users`, `/admin-api/users`), all content including private, reports, Rewards history. There is no role below "administrator" and no logging of administrators' reads. Who holds `ADMIN` is recorded nowhere except the database ([SECURITY_AND_PRIVACY.md](SECURITY_AND_PRIVACY.md) S8).
- **Mailjet** receives each recipient address and the text of reset and e-mail-change messages. **Railway** hosts the database, the files and the logs. **Google Fonts and two image hosts** receive the visitor's IP address from the browser on some pages.
- **The AI service** (first party) receives profile and routine text for matching and returns scores; it stores nothing.

## 4. Logs
Application logs are Railway's. Searches of the code found no log call that prints a password, a token or an e-mail address; reset and e-mail-change failures log only the member id and the provider's error message, which could contain the recipient address. Retention of Railway logs is Railway's setting and **unknown** here.

## 5. Proposed retention schedule (for the owner to accept, change or reject)
| Data | Proposed period | Needs |
|---|---|---|
| Active account data | while the account exists | none |
| After a deletion request | tombstone at once (or after a waiting period D4); files within 24 hours | the implementation plan in [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md) |
| Inactive accounts | no automatic deletion proposed; decide whether to warn and delete after N years | owner decision |
| Reset links | 1 hour, purged at the next request (done) | none |
| Reports | 12 months after resolution, then remove personal text | owner decision (D3) |
| Admin Rewards audit | keep while the product runs | owner decision (D5) |
| Database dumps | per [BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) section 9: weekly 4 weeks, monthly 3 months, delete the rest | owner decision; a deleted member stays in older dumps until they expire, and a restored dump must be re-erased |
| Railway and Mailjet logs | provider settings | owner checks and records the values |

## 6. Gaps to close before a public privacy notice
1. Decide D1 to D7 in [ACCOUNT_DELETION.md](ACCOUNT_DELETION.md) and implement erasure and file cleanup.
2. Write the notice: what is collected, why, who receives it (Mailjet, Railway, Google Fonts, image hosts), how long, how to ask for deletion and who answers.
3. Decide whether to self-host fonts and the home-page images to stop sending visitors' addresses to third parties.
4. Record the Railway log and backup settings here, with the date and the person who checked them.
