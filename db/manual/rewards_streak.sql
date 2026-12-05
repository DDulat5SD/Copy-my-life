-- Rewards 1.0, Phase 2: Smart Streak and automatic Freeze (StreakService).
--
-- NOT run automatically. With spring.jpa.hibernate.ddl-auto=update the application creates the
-- table and the new columns on start, whether app.rewards.enabled is true or false. Run after
-- rewards_ledger.sql. Additive only: one new table and five new columns; no existing row is
-- changed.
--
-- ddl-auto=update adds new columns to an existing reward_accounts table, but never new check
-- constraints: on a database where Phase 1's reward_accounts already exists, the two checks
-- below are added only by this script. A fresh database gets them from Hibernate.
--
-- streak_days   one row per settled day of a user: COMPLETED, REST, MISSED or FROZEN, and
--               whether a routine was planned. Written once, never changed;
--               (user_id, local_date) is unique.
-- reward_accounts.streak_current / streak_best      the Smart Streak now and its best ever
-- reward_accounts.freeze_count                      Freezes held, 0 to 2
-- reward_accounts.streak_started_on                 the first day the Streak counts (no
--                                                   history before it is settled or protected)
-- reward_accounts.streak_settled_through            the last day settled for good
--
-- Rollback: the previous release ignores them, so going back needs no database step. To remove
-- them for good (only after going back; this loses every Streak and Freeze):
--   DROP TABLE streak_days;
--   ALTER TABLE reward_accounts DROP CONSTRAINT IF EXISTS ck_reward_accounts_streak,
--       DROP CONSTRAINT IF EXISTS ck_reward_accounts_freezes,
--       DROP COLUMN streak_current, DROP COLUMN streak_best, DROP COLUMN freeze_count,
--       DROP COLUMN streak_started_on, DROP COLUMN streak_settled_through;
-- Safe to run more than once.

CREATE TABLE IF NOT EXISTS streak_days (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    local_date DATE NOT NULL,
    status VARCHAR(10) NOT NULL,
    scheduled BOOLEAN NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_streak_days_user_date UNIQUE (user_id, local_date),
    CONSTRAINT fk_streak_days_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

ALTER TABLE reward_accounts ADD COLUMN IF NOT EXISTS streak_current INTEGER NOT NULL DEFAULT 0;
ALTER TABLE reward_accounts ADD COLUMN IF NOT EXISTS streak_best INTEGER NOT NULL DEFAULT 0;
ALTER TABLE reward_accounts ADD COLUMN IF NOT EXISTS freeze_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE reward_accounts ADD COLUMN IF NOT EXISTS streak_started_on DATE;
ALTER TABLE reward_accounts ADD COLUMN IF NOT EXISTS streak_settled_through DATE;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_reward_accounts_streak') THEN
        ALTER TABLE reward_accounts ADD CONSTRAINT ck_reward_accounts_streak
            CHECK (streak_current >= 0 AND streak_best >= streak_current);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_reward_accounts_freezes') THEN
        ALTER TABLE reward_accounts ADD CONSTRAINT ck_reward_accounts_freezes
            CHECK (freeze_count BETWEEN 0 AND 2);
    END IF;
END $$;
