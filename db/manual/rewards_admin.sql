-- Admin Rewards Management (AdminRewardService, admin-rewards.html): administrators grant Points or
-- XP to one member, give one member a shop item, or take such an action back; every action is kept
-- in admin_reward_actions.
--
-- NOT run automatically. Run after rewards_ledger.sql, rewards_streak.sql, rewards_items.sql and
-- rewards_active_days.sql, with psql -v ON_ERROR_STOP=1 --single-transaction. Additive only: one
-- new table, its indexes and trigger, two new indexes on reward_transactions, and a wider check;
-- no existing row is changed or removed. Safe to run again.
--
-- With spring.jpa.hibernate.ddl-auto=update the application creates admin_reward_actions and the
-- indexes on start. Two things it does NOT do, and this script does:
--
--  1. On a database where reward_transactions already exists, Hibernate keeps its old
--     reward_transactions_type_check, which does not allow ADMIN_GRANT, ADMIN_CORRECTION,
--     ADMIN_GIFT or ADMIN_GIFT_REVOKE. Until it is widened below, every administrator grant,
--     gift and correction fails (and is rolled back). Members' own Rewards are not affected.
--  2. The trigger that keeps admin_reward_actions append-only: UPDATE, DELETE and TRUNCATE are
--     refused, so the audit history cannot be edited or removed through the database either.
--
-- Switch the grants on (APP_REWARDS_ADMIN_GRANTS_ENABLED=true) only after this script has run.
--
-- admin_reward_actions   one row per administrator action: who did it (admin_user_id), for whom
--                        (target_user_id), what (action_type, the Points/XP deltas or item_code),
--                        why (reason), the request's Idempotency-Key (request_key, unique: a repeated
--                        or simultaneous submission is recorded once), the reward_transactions row it
--                        wrote (transaction_id) and, for a correction, the action it takes back
--                        (corrects_action_id, unique: each action is corrected at most once).
--                        The ids are plain ids without foreign keys, so the history outlives them.

CREATE TABLE IF NOT EXISTS admin_reward_actions (
    id BIGSERIAL PRIMARY KEY,
    admin_user_id BIGINT NOT NULL,
    target_user_id BIGINT NOT NULL,
    action_type VARCHAR(20) NOT NULL,
    points_delta INTEGER NOT NULL,
    xp_delta INTEGER NOT NULL,
    item_code VARCHAR(40),
    reason VARCHAR(300) NOT NULL,
    request_key VARCHAR(64) NOT NULL,
    transaction_id BIGINT,
    corrects_action_id BIGINT,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_admin_reward_actions_request UNIQUE (request_key),
    CONSTRAINT uk_admin_reward_actions_corrects UNIQUE (corrects_action_id),
    CONSTRAINT admin_reward_actions_action_type_check
        CHECK (action_type IN ('GRANT_POINTS', 'GRANT_XP', 'GIFT_ITEM', 'CORRECTION')),
    CONSTRAINT ck_admin_reward_actions_reason CHECK (length(btrim(reason)) >= 5),
    CONSTRAINT ck_admin_reward_actions_amounts CHECK (
        (action_type = 'GRANT_POINTS' AND points_delta > 0 AND xp_delta = 0 AND item_code IS NULL)
        OR (action_type = 'GRANT_XP' AND xp_delta > 0 AND points_delta = 0 AND item_code IS NULL)
        OR (action_type = 'GIFT_ITEM' AND points_delta = 0 AND xp_delta = 0 AND item_code IS NOT NULL)
        OR (action_type = 'CORRECTION' AND points_delta <= 0 AND xp_delta <= 0 AND corrects_action_id IS NOT NULL))
);

CREATE INDEX IF NOT EXISTS idx_admin_reward_actions_target ON admin_reward_actions (target_user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_admin_reward_actions_admin ON admin_reward_actions (admin_user_id, created_at);
CREATE INDEX IF NOT EXISTS idx_admin_reward_actions_created ON admin_reward_actions (created_at);

-- The admin lists: newest ledger rows, and one reward day across all members.
CREATE INDEX IF NOT EXISTS idx_reward_transactions_created ON reward_transactions (created_at);
CREATE INDEX IF NOT EXISTS idx_reward_transactions_local_date ON reward_transactions (local_date);

-- 1. The ledger accepts the four administrator types (and still every earlier one).
-- Replaced only when one of the four administrator types is missing, so a second run changes nothing.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'reward_transactions_type_check'
          AND conrelid = 'reward_transactions'::regclass
          AND pg_get_constraintdef(oid) LIKE '%ADMIN_GRANT%'
          AND pg_get_constraintdef(oid) LIKE '%ADMIN_CORRECTION%'
          AND pg_get_constraintdef(oid) LIKE '%ADMIN_GIFT_REVOKE%'
          AND pg_get_constraintdef(oid) LIKE '%ADMIN_GIFT%') THEN
        ALTER TABLE reward_transactions DROP CONSTRAINT IF EXISTS reward_transactions_type_check;
        ALTER TABLE reward_transactions ADD CONSTRAINT reward_transactions_type_check
            CHECK (type IN ('CHECK_IN', 'ROUTINE_80', 'ROUTINE_100', 'PURCHASE', 'FREEZE_USED',
                            'ADMIN_GRANT', 'ADMIN_CORRECTION', 'ADMIN_GIFT', 'ADMIN_GIFT_REVOKE'));
    END IF;
END
$$;

-- 2. Append-only.
CREATE OR REPLACE FUNCTION admin_reward_actions_append_only() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'admin_reward_actions is append-only: % is not allowed', TG_OP;
END
$$;

CREATE OR REPLACE TRIGGER trg_admin_reward_actions_no_change
    BEFORE UPDATE OR DELETE ON admin_reward_actions
    FOR EACH ROW EXECUTE FUNCTION admin_reward_actions_append_only();

CREATE OR REPLACE TRIGGER trg_admin_reward_actions_no_truncate
    BEFORE TRUNCATE ON admin_reward_actions
    FOR EACH STATEMENT EXECUTE FUNCTION admin_reward_actions_append_only();
