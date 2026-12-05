-- Admin Rewards Management: read-only checks, after rewards_admin.sql and for monitoring after
-- the grants are switched on (alongside rewards_verify.sql).
--
-- NOT run automatically, and it changes nothing: every statement is a SELECT. Run it with psql
-- against the database; each query says what it should return.

-- ---------------------------------------------------------------- Part C: the schema

-- C1. The audit table exists. Expect 1 row.
SELECT table_name FROM information_schema.tables
WHERE table_schema = 'public' AND table_name = 'admin_reward_actions';

-- C2. The ledger accepts the administrator types. Expect one row whose definition lists
--     ADMIN_GRANT, ADMIN_CORRECTION, ADMIN_GIFT and ADMIN_GIFT_REVOKE next to the five earlier types.
SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'reward_transactions_type_check';

-- C3. The audit constraints. Expect 5 rows: admin_reward_actions_action_type_check,
--     ck_admin_reward_actions_amounts, ck_admin_reward_actions_reason,
--     uk_admin_reward_actions_corrects, uk_admin_reward_actions_request.
SELECT conname FROM pg_constraint
WHERE conrelid = 'admin_reward_actions'::regclass AND contype IN ('c', 'u')
ORDER BY conname;

-- C4. Append-only. Expect 2 rows: trg_admin_reward_actions_no_change, trg_admin_reward_actions_no_truncate.
SELECT tgname FROM pg_trigger
WHERE tgrelid = 'admin_reward_actions'::regclass AND NOT tgisinternal
ORDER BY tgname;

-- C5. The admin indexes. Expect 5 rows.
SELECT indexname FROM pg_indexes
WHERE indexname IN ('idx_admin_reward_actions_target', 'idx_admin_reward_actions_admin',
                    'idx_admin_reward_actions_created', 'idx_reward_transactions_created',
                    'idx_reward_transactions_local_date')
ORDER BY indexname;

-- ---------------------------------------------------------------- Part D: the data

-- D1. Every action's ledger row is there and says the same. Expect 0 rows. (Members whose account
--     was deleted are left out: their ledger went with them, their audit rows stay.)
SELECT a.id, a.action_type, a.transaction_id
FROM admin_reward_actions a
JOIN users u ON u.id = a.target_user_id
LEFT JOIN reward_transactions t ON t.id = a.transaction_id AND t.user_id = a.target_user_id
WHERE t.id IS NULL
   OR t.points_delta <> a.points_delta
   OR t.xp_delta <> a.xp_delta
   OR t.item_code IS DISTINCT FROM a.item_code
   OR t.type <> CASE
        WHEN a.action_type IN ('GRANT_POINTS', 'GRANT_XP') THEN 'ADMIN_GRANT'
        WHEN a.action_type = 'GIFT_ITEM' THEN 'ADMIN_GIFT'
        WHEN a.item_code IS NOT NULL THEN 'ADMIN_GIFT_REVOKE'
        ELSE 'ADMIN_CORRECTION' END;

-- D2. Every administrator ledger row has exactly one action. Expect 0 rows.
SELECT t.id, t.user_id, t.type, COUNT(a.id) AS actions
FROM reward_transactions t
LEFT JOIN admin_reward_actions a ON a.transaction_id = t.id
WHERE t.type IN ('ADMIN_GRANT', 'ADMIN_CORRECTION', 'ADMIN_GIFT', 'ADMIN_GIFT_REVOKE')
GROUP BY t.id, t.user_id, t.type
HAVING COUNT(a.id) <> 1;

-- D3. A correction takes back exactly what it corrects, for the same member, and never corrects
--     a correction. Expect 0 rows.
SELECT c.id AS correction, o.id AS original
FROM admin_reward_actions c
LEFT JOIN admin_reward_actions o ON o.id = c.corrects_action_id
WHERE c.action_type = 'CORRECTION'
  AND (o.id IS NULL
       OR o.action_type = 'CORRECTION'
       OR o.target_user_id <> c.target_user_id
       OR c.points_delta <> -o.points_delta
       OR c.xp_delta <> -o.xp_delta
       OR c.item_code IS DISTINCT FROM o.item_code);

-- D4. The latest administrator actions, for a look after switching the grants on.
SELECT a.id, a.created_at, a.admin_user_id, a.target_user_id, a.action_type, a.points_delta, a.xp_delta,
       a.item_code, a.corrects_action_id
FROM admin_reward_actions a
ORDER BY a.created_at DESC, a.id DESC
LIMIT 20;
