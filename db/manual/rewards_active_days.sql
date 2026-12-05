-- Rewards 1.0, Phase 6A.1: days seen with a routine planned (StreakService.rememberActiveToday).
--
-- NOT run automatically. With spring.jpa.hibernate.ddl-auto=update the application creates this
-- same table on start, whether app.rewards.enabled is true or false; this script documents it and
-- is only needed if that setting is ever turned off. Run after rewards_ledger.sql,
-- rewards_streak.sql and rewards_items.sql. Additive only: one new table; no existing row is
-- changed.
--
-- streak_active_days   one row per (user, local date) on which a routine was seen planned:
--                      before and after every signed-in change, and at the daily check-in. A day
--                      with a row is settled as planned (COMPLETED, FROZEN or MISSED, never REST),
--                      so pausing, removing, re-scheduling or deleting today's routines cannot
--                      turn it into a rest day. Rows are written once and never changed or
--                      removed; (user_id, local_date) is unique. They go with their user.
--
-- Rollback: the previous release ignores the table, so going back needs no database step (days
-- are then judged by the current schedule again, as before). To remove it for good (only after
-- going back): DROP TABLE streak_active_days;
-- Safe to run more than once.

CREATE TABLE IF NOT EXISTS streak_active_days (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    local_date DATE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_streak_active_days_user_date UNIQUE (user_id, local_date),
    CONSTRAINT fk_streak_active_days_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
