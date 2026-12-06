-- Rewards 1.0, Phase 3: the shop, purchases, owned items and equipment (RewardShopService).
--
-- NOT run automatically. Run after rewards_ledger.sql and rewards_streak.sql. Additive only:
-- one new table, one new nullable column, one index; no existing row is changed or removed.
--
-- With spring.jpa.hibernate.ddl-auto=update the application creates the table and the column on
-- start (whether app.rewards.enabled is true or false). Two things it does NOT do, and this
-- script does:
--
--  1. On a database where reward_transactions already exists (Phase 1 or 2), Hibernate keeps its
--     old reward_transactions_type_check, which only allows CHECK_IN, ROUTINE_80 and
--     ROUTINE_100. Until it is widened below, every purchase and every automatic Freeze fails
--     there. A fresh database gets the full list from Hibernate.
--  2. Hibernate cannot express a partial unique index: ux_user_reward_items_equipped_slot keeps
--     a member to one equipped item per cosmetic slot even if two requests raced. The service
--     already enforces this under the user's row lock; the index is the database's backstop.
--
-- user_reward_items           permanent items a member owns: one row per (user, item), with its
--                             cosmetic slot and whether it is equipped. Kept for good.
-- reward_transactions.item_code   the item a PURCHASE bought (text, so history outlives
--                                 catalog changes). PURCHASE rows carry a negative Points delta;
--                                 their idempotency key is "PURCHASE:" + the request's
--                                 Idempotency-Key. FREEZE_USED rows record automatic Freezes.
--
-- Order-safe: step 1 only ever widens the check; see the DO block at the end.
--
-- Rollback: the previous release ignores the new table, column and index, so going back needs
-- no database step. Do not narrow the type check again while PURCHASE or FREEZE_USED rows exist.
-- To remove the shop for good (only after going back; this loses every owned item):
--   DROP TABLE user_reward_items;
--   ALTER TABLE reward_transactions DROP COLUMN item_code;
-- Safe to run more than once.

CREATE TABLE IF NOT EXISTS user_reward_items (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    item_code VARCHAR(40) NOT NULL,
    slot VARCHAR(20) NOT NULL,
    acquired_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    equipped BOOLEAN NOT NULL,
    CONSTRAINT uk_user_reward_items_user_item UNIQUE (user_id, item_code),
    CONSTRAINT fk_user_reward_items_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_user_reward_items_equipped_slot
    ON user_reward_items (user_id, slot) WHERE equipped;

ALTER TABLE reward_transactions ADD COLUMN IF NOT EXISTS item_code VARCHAR(40);

-- Widen the type check only when it does not yet allow PURCHASE and FREEZE_USED. A check that
-- is already wider (the administrator types from rewards_admin.sql, or a fresh Hibernate schema)
-- is left alone, so running this script again later never narrows it (audit 2026-12-06, F-03).
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'reward_transactions_type_check'
          AND conrelid = 'reward_transactions'::regclass
          AND pg_get_constraintdef(oid) LIKE '%PURCHASE%'
          AND pg_get_constraintdef(oid) LIKE '%FREEZE_USED%') THEN
        ALTER TABLE reward_transactions DROP CONSTRAINT IF EXISTS reward_transactions_type_check;
        ALTER TABLE reward_transactions ADD CONSTRAINT reward_transactions_type_check
            CHECK (type IN ('CHECK_IN', 'ROUTINE_80', 'ROUTINE_100', 'PURCHASE', 'FREEZE_USED'));
    END IF;
END
$$;
