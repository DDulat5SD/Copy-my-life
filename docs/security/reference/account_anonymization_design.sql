-- DESIGN ONLY. Not run by the application, not applied to production or staging, not a migration.
-- Security and privacy audit 2026-12-06, docs/security/ACCOUNT_DELETION.md.
--
-- What a safe "delete my account" could do, written as SQL so it can be tested on a throwaway database
-- (scripts/check_account_anonymization_design.py does that with a synthetic member built through the real API).
-- The approach is a TOMBSTONE, not DELETE FROM users: the users row stays, so every NO ACTION foreign key keeps
-- holding, other members' comments and ratings on this member's routines keep their parents, and the append-only
-- admin audit trail is untouched. Everything that identifies the person or that they typed is removed or redacted.
--
-- Decisions the project owner must make first (the script shows the default in each comment):
--   D1 what happens to public routines: tombstone (below) or keep under a "Deleted member" name;
--   D2 whether reward history (ledger, items, streaks) is erased (below) or kept pseudonymously;
--   D3 how long reports about the member are kept (below: kept, with the reporter's free text removed);
--   D4 a waiting period (for example 14 days, member can cancel) before this runs;
--   D5 admin_reward_actions: append-only by design, keeps numeric ids and the administrator's reason text.
--
-- Usage (psql, on a RESTORED COPY or a test database only):
--   psql -v ON_ERROR_STOP=1 -v uid=123 -f account_anonymization_design.sql <database>
-- Safe to run twice for the same member (second run changes nothing). Refuses administrators.

BEGIN;

-- 0. Guard: only an ordinary member. (psql does not substitute :uid inside a $$ body, so it is passed through a setting.)
SELECT set_config('cml.uid', :'uid', true);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM users WHERE id = current_setting('cml.uid')::bigint AND role = 'USER') THEN
        RAISE EXCEPTION 'user % is missing or is not an ordinary member', current_setting('cml.uid');
    END IF;
END
$$;

-- 1. Credentials, sessions and pending links.
DELETE FROM password_reset_token WHERE user_id = :uid;
DELETE FROM email_change_requests WHERE user_id = :uid;
DELETE FROM revoked_tokens WHERE user_id = :uid;

-- 2. Content that only the member could see or that is purely theirs: removed.
DELETE FROM post_comments WHERE user_id = :uid;
DELETE FROM posts WHERE user_id = :uid;              -- others' comments, likes and saves of these posts cascade
DELETE FROM todo_lists WHERE user_id = :uid;         -- tasks cascade
DELETE FROM saved_posts WHERE user_id = :uid;
DELETE FROM post_likes WHERE user_id = :uid;
DELETE FROM saved_routines WHERE user_id = :uid;
DELETE FROM saved_habits WHERE user_id = :uid;
DELETE FROM liked_routines WHERE user_id = :uid;
DELETE FROM routine_comment_likes WHERE user_id = :uid;
DELETE FROM routine_category_votes WHERE user_id = :uid;
DELETE FROM calendar_events WHERE user_id = :uid;
DELETE FROM habit_completions WHERE user_id = :uid;
DELETE FROM routine_completions WHERE user_id = :uid;
DELETE FROM reminder_deliveries WHERE user_id = :uid;
DELETE FROM reminder_settings WHERE user_id = :uid;
DELETE FROM assistant_decisions WHERE user_id = :uid;
DELETE FROM assistant_preferences WHERE user_id = :uid;
DELETE FROM site_ratings WHERE user_id = :uid;
DELETE FROM friendships WHERE sender_id = :uid OR receiver_id = :uid;
DELETE FROM user_follows WHERE follower_id = :uid OR following_id = :uid;
-- D2: rewards erased (accounts, ledger, items, streak days); the admin audit trail is not touched (D5).
DELETE FROM user_reward_items WHERE user_id = :uid;
DELETE FROM reward_transactions WHERE user_id = :uid;
DELETE FROM streak_active_days WHERE user_id = :uid;
DELETE FROM streak_days WHERE user_id = :uid;
DELETE FROM reward_accounts WHERE user_id = :uid;

-- 3. Content other members may have interacted with: kept as an empty shell so their comments, ratings and copies keep
--    a parent. D1: tombstone.
UPDATE routines SET deleted = true, is_public = false, title = 'Deleted routine', description = NULL, image_url = NULL,
                    hidden_at = COALESCE(hidden_at, now())
WHERE user_id = :uid;
UPDATE routine_habits SET notes = NULL
WHERE routine_id IN (SELECT id FROM routines WHERE user_id = :uid);
UPDATE habits SET title = 'Deleted habit', description = NULL WHERE user_id = :uid;
UPDATE routine_comments SET text = '[removed]', deleted = true, deleted_at = COALESCE(deleted_at, now()) WHERE user_id = :uid;

-- 4. Reports: moderation history stays (D3), the reporter's free text goes.
UPDATE reports SET details = NULL WHERE reporter_id = :uid;

-- 5. The profile becomes a tombstone. The password is not a valid BCrypt hash, so nobody can sign in; the token version
--    moves on so any token still held stops working; the address is unusable and unique per row.
UPDATE users SET
    name = 'Deleted member',
    email = 'deleted-' || id || '@deleted.invalid',
    username = NULL,
    bio = NULL,
    goals = NULL,
    interests = NULL,
    profession = NULL,
    avatar_url = NULL,
    password = '!deleted!',
    banned = true,
    profile_hidden_at = COALESCE(profile_hidden_at, now()),
    token_version = COALESCE(token_version, 0) + 1
WHERE id = :uid;

COMMIT;

-- 6. Files are NOT in PostgreSQL. Before step 5 of the real procedure, record these and delete the files after COMMIT:
--      SELECT avatar_url FROM users WHERE id = :uid;
--      SELECT image_url FROM posts WHERE user_id = :uid;
--      SELECT image_url FROM routines WHERE user_id = :uid;
--    Only paths of the form /uploads/{avatars|posts|routines}/<uuid>.<ext> may be deleted, and only when no other row names
--    the same file.
