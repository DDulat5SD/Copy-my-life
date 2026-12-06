# Account deletion: what happens today and a tested design

Written 2026-12-06 by the security and privacy audit. Sections 1 to 3 describe **verified behaviour of the code on this branch**, observed on a local instance with synthetic accounts. Sections 4 to 6 are a **design that was tested on a throwaway database but is not implemented in the application and not applied anywhere**. Nothing here was run against production or staging, and no real member was deleted. This document is not a legal statement; what a member is entitled to is a decision for the project owner with qualified advice ([DATA_RETENTION.md](DATA_RETENTION.md)).

## 1. Today's behaviour (verified)
`DELETE /users/{id}` (called by the profile page) deletes the member's own `users` row and lets PostgreSQL decide the rest.

| Member has | Result | Evidence |
|---|---|---|
| nothing but the account | **204**, row gone, the token stops working | probe `an account with no content`; `AccountDeletionSecurityRegressionTest` |
| a pending e-mail change | removed first, then **204** | `UserService.deleteById` |
| an unused password-reset link | **409 before this audit** ("still has routines, posts or other activity"), **204 now** (the link is removed with the account) | regression test, RED on the previous code |
| one routine (or any row in the 18 tables below) | **409**, "Nothing was deleted" | probe; regression test |
| only posts | **204**, posts and the comments, likes and saves under them are deleted by cascade; **the post's image file stays on disk** | probe: post row gone, file unreferenced |
| an avatar | **204**, **the avatar file stays on disk and is still served** to anyone who has its address | probe |
| another member's account | **403** | probe |

Other facts:
- Deleting needs only a valid token. The current password is **not** asked (compare the e-mail change, which asks). A stolen token can delete an account that has no content (SP-08).
- The database has 37 foreign keys to `users`: **19 cascade** (Rewards account, ledger, items, streak days, posts, post comments and likes, saved posts, to-do lists, follows, reminders, assistant data, category votes, comment likes, revoked tokens) and **18 are `NO ACTION`**, so any row in these tables refuses the deletion: `calendar_events`, `email_change_requests`, `friendships` (2 columns), `habit_completions`, `habits`, `liked_routines`, `password_reset_token`, `reports` (3 columns: reported, reporter, reviewer), `routine_comments`, `routine_completions`, `routine_ratings`, `routines`, `saved_habits`, `saved_routines`, `site_ratings`. In practice **any member who has created a routine, left a comment or rating, saved something or sent a friend request cannot delete their account**, and the answer tells them so.
- `admin_reward_actions` has no foreign keys by design: after any deletion it still holds the numeric member id and the administrator's reason text (the table refuses `UPDATE` and `DELETE`).
- Uploaded files are not touched by a deletion, and a **replaced or cleared avatar is never deleted either**: after changing the photo, the previous file is still served anonymously at its old address (verified, SP-02).
- Soft deletion exists for routines and routine comments (`deleted = true`) and for hiding by an administrator (`hidden_at`, `profile_hidden_at`). A soft-deleted row keeps its text in the database.

## 2. Does the existing deletion remove all necessary records?
**No.** It removes the account only when nothing else refers to it, it does not remove files, and it keeps pseudonymous rows in `admin_reward_actions`. For most real members it does not delete anything. There is no erasure procedure, no export function, no retention period and no waiting period in the product. This is the same conclusion as finding S2 and database finding DB-06.

## 3. What this audit changed in the code (small, non-destructive, tested)
- An unused password-reset row no longer blocks the deletion (it holds only a hash and is worthless without the account).
- Unused, expired reset rows are purged when anyone requests a reset.
No other behaviour changed. A complete deletion was **not** implemented, because it destroys data irreversibly and needs the owner's decisions in section 5.

## 4. Tested design: tombstone, do not delete the user row
File: [reference/account_anonymization_design.sql](reference/account_anonymization_design.sql) (design only).

Why a tombstone: the 18 `NO ACTION` keys, the other members' comments and ratings on this member's routines, and the append-only audit table all refer to the user row. Deleting it either fails or destroys other people's data. Keeping the row but removing everything personal satisfies both.

What the script does for one ordinary member, in one transaction:
1. deletes password-reset links, e-mail-change requests and revoked-token rows;
2. deletes the member's posts (with others' comments, likes and saves under them), post comments, to-do lists and tasks, saves, likes, follows, friendships, reminders, assistant data, ratings of the site, completions, calendar events, category votes, comment likes, and (decision D2) the Rewards account, ledger, items and streak days;
3. turns the member's routines into hidden empty shells (`deleted`, not public, title "Deleted routine", description and image removed), blanks habit titles and descriptions and schedule notes, and replaces the member's routine comments with "[removed]";
4. removes the reporter's free text from reports they filed, keeping the moderation history;
5. rewrites the profile: name "Deleted member", unusable unique e-mail, no username, bio, goals, interests, profession or photo, an invalid password hash, banned, profile hidden, token version increased (every held token stops working).
It refuses administrators and is safe to run twice.

**Tested** by [scripts/check_account_anonymization_design.py](../../scripts/check_account_anonymization_design.py) on a local instance: a synthetic member X is created through the real API (profile, avatar, two routines, habit, comments on both sides, posts with image, to-do list, follows, a friend request, ratings, two reports, reminders, a calendar event, a reset link) next to a second member Y who interacts with X. After the design runs for X: 24 of 24 checks pass, including
- the marker text X typed appears in **no** text column of any table (it was in 16 before);
- X's e-mail appears in no table;
- Y's routines, posts, routine comments and account are unchanged, and Y's comment on X's routine still exists;
- X's token and password stop working, X's profile answers 404, X's routine answers without error;
- eight pages and lists that Y uses (public routines, the community feed, search, own routines, friends, followers, a routine page, Y's profile) still answer 200;
- a second run changes nothing; an administrator account is refused.

**Not covered by the SQL** (a real implementation must add them):
- **Files:** the avatar, the post images and routine images. They must be deleted after the commit, only when the path matches the stored pattern `/uploads/{avatars|posts|routines}/<uuid>.<ext>` and no other row names the same file. The same cleanup is needed when an avatar or image is **replaced**, not only on deletion.
- **Backups and dumps** still contain the member until they age out ([DATA_RETENTION.md](DATA_RETENTION.md)).
- **Third parties:** Mailjet may keep the addresses it mailed; their retention is theirs.
- **`admin_reward_actions`** keeps ids and the administrator's reason text (decision D5).
- Aggregates: deleting the member's routine ratings or likes would change other routines' averages, so ratings are kept.

## 5. Decisions the project owner must make before anything is built
| # | Decision | Default in the design |
|---|---|---|
| D1 | What happens to public routines others have copied, rated or commented on: empty shell, or keep the routine under "Deleted member" | empty shell |
| D2 | Erase Rewards history, or keep it pseudonymously | erase (ledger, items, streaks) |
| D3 | How long to keep reports about a member (abuse history) | keep, remove the reporter's text |
| D4 | A waiting period before the erasure runs (for example 14 days, cancelled by signing in) and how a member is warned | none in the SQL; recommended |
| D5 | The append-only admin audit rows with the administrator's reasons | keep; reasons must not contain personal data (administrators need guidance) |
| D6 | Whether deletion asks for the current password (recommended, as the e-mail change does) | not in the code today |
| D7 | Whether a member can export their data first | not implemented |

## 6. Implementation plan (not started; each step is separately reviewable)
1. Owner answers D1 to D7 and the retention table in [DATA_RETENTION.md](DATA_RETENTION.md).
2. Add a file-cleanup helper that deletes a stored avatar, post or routine image when it is replaced, cleared or its owner is erased (with the "no other reference" rule). Test on a temporary upload directory. This also closes SP-02.
3. Implement the tombstone as a Java service (`AccountErasureService`), calling the statements of the design in one transaction, then the file cleanup after commit; require the current password; end all sessions.
4. Replace the misleading 409 text; show the member what will be removed and what is kept.
5. Add an administrator-visible record that an erasure happened (id and date only).
6. Rehearse on a restored backup copy ([BACKUP_AND_RECOVERY.md](../database/BACKUP_AND_RECOVERY.md) section 7), then staging, then production, with a fresh dump taken first.
7. Write the member-facing text (what is deleted, what is kept, how long backups last) into the privacy notice.
Do not combine this with a schema change: the design needs none.

## 7. Operating rules until then
- A request to erase a member is a **manual, reviewed task** for the owner, run on a restored copy first. Never `DELETE FROM users` on a live database.
- Do not tell members their data is erased unless the steps above were done for them.
