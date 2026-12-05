-- Rewards 1.0, Phase 1: Points, XP and the Rewards level (RewardService).
--
-- NOT run automatically. With spring.jpa.hibernate.ddl-auto=update the application creates these
-- same tables and the new column on start, whether app.rewards.enabled is true or false; this
-- script documents them and is only needed if that setting is ever turned off.
-- Additive only: two new tables and one new nullable column. No existing row is changed.
--
-- reward_accounts      one row per member: Points balance, total XP, the time zone reward days
--                      are counted in. Never below zero (check constraints).
-- reward_transactions  the ledger: one row per grant. (user_id, idempotency_key) is unique, so a
--                      check-in or a routine milestone is recorded once however often it is asked
--                      for. routine_id and routine_completion_id are plain ids without foreign
--                      keys, so history stays when a routine or run is deleted.
-- routine_completions.planned_step_ids
--                      the routine_habits ids a run planned when it started; reward progress
--                      counts only these. Null on older runs, which earn nothing.
-- Rows of both new tables go with their user (ON DELETE CASCADE).
--
-- Rollback: the previous release ignores the tables and the column, so going back needs no
-- database step. To remove them for good (only after going back; this loses all Points and XP):
--   DROP TABLE reward_transactions;
--   DROP TABLE reward_accounts;
--   ALTER TABLE routine_completions DROP COLUMN planned_step_ids;
-- Safe to run more than once.

CREATE TABLE IF NOT EXISTS reward_accounts (
    user_id BIGINT PRIMARY KEY,
    points_balance BIGINT NOT NULL,
    xp_total BIGINT NOT NULL,
    time_zone VARCHAR(64) NOT NULL,
    zone_changed_at TIMESTAMP(6) WITH TIME ZONE,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_reward_accounts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_reward_accounts_points CHECK (points_balance >= 0),
    CONSTRAINT ck_reward_accounts_xp CHECK (xp_total >= 0)
);

CREATE TABLE IF NOT EXISTS reward_transactions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    points_delta INTEGER NOT NULL,
    xp_delta INTEGER NOT NULL,
    local_date DATE NOT NULL,
    routine_id BIGINT,
    routine_completion_id BIGINT,
    idempotency_key VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_reward_transactions_user_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT fk_reward_transactions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_reward_transactions_user_date ON reward_transactions (user_id, local_date);

ALTER TABLE routine_completions ADD COLUMN IF NOT EXISTS planned_step_ids VARCHAR(4000);
