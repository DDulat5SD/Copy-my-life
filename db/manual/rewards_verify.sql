-- Rewards 1.0: read-only checks, for before Rewards is switched on and for monitoring after.
--
-- NOT run automatically, and it changes nothing: every statement is a SELECT. Run it with psql
-- against the database; each query says what it should return.
--
-- Part A: the schema (after the application has started once with this release, and after
--         rewards_ledger.sql, rewards_streak.sql, rewards_items.sql and rewards_active_days.sql
--         have run, in that order).
-- Part B: the data (any time; while Rewards is on, run it daily).

-- ---------------------------------------------------------------- Part A: the schema

-- A1. The five Rewards tables exist. Expect 5 rows.
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN ('reward_accounts', 'reward_transactions', 'streak_active_days', 'streak_days', 'user_reward_items')
ORDER BY table_name;

-- A2. The ledger accepts all five types. Expect one row whose definition lists CHECK_IN,
--     ROUTINE_80, ROUTINE_100, PURCHASE and FREEZE_USED. If PURCHASE or FREEZE_USED is
--     missing, run rewards_items.sql before switching Rewards on: purchases and automatic
--     Freezes would fail.
SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'reward_transactions_type_check';

-- A3. The account checks. Expect 4 rows: ck_reward_accounts_points, _xp, _streak, _freezes.
SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint
WHERE conrelid = 'reward_accounts'::regclass AND contype = 'c' AND conname LIKE 'ck_reward_accounts_%'
ORDER BY conname;

-- A4. The unique keys that make grants, settled days and owned items happen once.
--     Expect 4 rows: uk_reward_transactions_user_key, uk_streak_active_days_user_date,
--     uk_streak_days_user_date, uk_user_reward_items_user_item.
SELECT conname FROM pg_constraint
WHERE conname IN ('uk_reward_transactions_user_key', 'uk_streak_active_days_user_date', 'uk_streak_days_user_date',
                  'uk_user_reward_items_user_item')
ORDER BY conname;

-- A5. One equipped item per slot, the database's backstop (rewards_items.sql adds it; the
--     application never does). Expect 1 row.
SELECT indexname, indexdef FROM pg_indexes WHERE indexname = 'ux_user_reward_items_equipped_slot';

-- A6. The run snapshot column. Expect 1 row.
SELECT column_name FROM information_schema.columns
WHERE table_name = 'routine_completions' AND column_name = 'planned_step_ids';

-- ---------------------------------------------------------------- Part B: the data

-- B1. Every balance equals its ledger: Points and XP are only ever changed with a ledger row.
--     Expect 0 rows. Any row is a bug or a manual edit to look into.
SELECT a.user_id, a.points_balance, COALESCE(SUM(t.points_delta), 0) AS ledger_points,
       a.xp_total, COALESCE(SUM(t.xp_delta), 0) AS ledger_xp
FROM reward_accounts a
LEFT JOIN reward_transactions t ON t.user_id = a.user_id
GROUP BY a.user_id, a.points_balance, a.xp_total
HAVING a.points_balance <> COALESCE(SUM(t.points_delta), 0)
    OR a.xp_total <> COALESCE(SUM(t.xp_delta), 0);

-- B2. Freezes held equal Freezes bought or given by an administrator, minus Freezes used or
--     taken back by an administrator (rewards_admin.sql). Expect 0 rows.
SELECT a.user_id, a.freeze_count,
       COUNT(*) FILTER (WHERE t.type IN ('PURCHASE', 'ADMIN_GIFT') AND t.item_code = 'STREAK_FREEZE') AS received,
       COUNT(*) FILTER (WHERE t.type = 'FREEZE_USED'
                           OR (t.type = 'ADMIN_GIFT_REVOKE' AND t.item_code = 'STREAK_FREEZE')) AS gone
FROM reward_accounts a
LEFT JOIN reward_transactions t ON t.user_id = a.user_id
GROUP BY a.user_id, a.freeze_count
HAVING a.freeze_count <> COUNT(*) FILTER (WHERE t.type IN ('PURCHASE', 'ADMIN_GIFT') AND t.item_code = 'STREAK_FREEZE')
                       - COUNT(*) FILTER (WHERE t.type = 'FREEZE_USED'
                                             OR (t.type = 'ADMIN_GIFT_REVOKE' AND t.item_code = 'STREAK_FREEZE'));

-- B3. Every owned permanent item was paid for once, or given once by an administrator and not
--     taken back (rewards_admin.sql). Expect 0 rows.
SELECT i.user_id, i.item_code,
       COUNT(t.id) FILTER (WHERE t.type IN ('PURCHASE', 'ADMIN_GIFT'))
           - COUNT(t.id) FILTER (WHERE t.type = 'ADMIN_GIFT_REVOKE') AS acquired
FROM user_reward_items i
LEFT JOIN reward_transactions t ON t.user_id = i.user_id AND t.item_code = i.item_code
                               AND t.type IN ('PURCHASE', 'ADMIN_GIFT', 'ADMIN_GIFT_REVOKE')
GROUP BY i.user_id, i.item_code
HAVING COUNT(t.id) FILTER (WHERE t.type IN ('PURCHASE', 'ADMIN_GIFT'))
           - COUNT(t.id) FILTER (WHERE t.type = 'ADMIN_GIFT_REVOKE') <> 1;

-- B4. No day earned more than the rules allow: at most one check-in, and routine Points for at
--     most two routines, 30 each. Expect 0 rows.
SELECT user_id, local_date,
       COUNT(*) FILTER (WHERE type = 'CHECK_IN') AS check_ins,
       COUNT(DISTINCT routine_id) FILTER (WHERE type IN ('ROUTINE_80', 'ROUTINE_100')) AS routines,
       SUM(points_delta) FILTER (WHERE type IN ('ROUTINE_80', 'ROUTINE_100')) AS routine_points
FROM reward_transactions
GROUP BY user_id, local_date
HAVING COUNT(*) FILTER (WHERE type = 'CHECK_IN') > 1
    OR COUNT(DISTINCT routine_id) FILTER (WHERE type IN ('ROUTINE_80', 'ROUTINE_100')) > 2
    OR SUM(points_delta) FILTER (WHERE type IN ('ROUTINE_80', 'ROUTINE_100')) > 60;

-- B5. The Streak never outgrows the completed days it stands on. Expect 0 rows.
SELECT a.user_id, a.streak_current, a.streak_settled_through, MAX(d.local_date) AS last_row,
       COUNT(*) FILTER (WHERE d.status = 'COMPLETED') AS completed_days
FROM reward_accounts a
LEFT JOIN streak_days d ON d.user_id = a.user_id
GROUP BY a.user_id, a.streak_current, a.streak_settled_through
HAVING a.streak_current > COUNT(*) FILTER (WHERE d.status = 'COMPLETED');

-- B6. A day seen planned is never settled as a rest day. Expect 0 rows.
SELECT d.user_id, d.local_date, d.status
FROM streak_days d
JOIN streak_active_days a ON a.user_id = d.user_id AND a.local_date = d.local_date
WHERE d.status = 'REST';

-- B7. A day's activity, for watching the first days after switching Rewards on.
SELECT local_date, type, COUNT(*) AS rows, SUM(points_delta) AS points, SUM(xp_delta) AS xp
FROM reward_transactions
WHERE local_date >= CURRENT_DATE - 7
GROUP BY local_date, type
ORDER BY local_date DESC, type;
