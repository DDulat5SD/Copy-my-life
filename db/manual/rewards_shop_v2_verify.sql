-- Rewards 2.0 (50 levels, 30 Shop items): read-only checks. Changes nothing; safe to run at any
-- time, as often as wanted, before and after the release.
--
-- Rewards 2.0 needs NO migration. The catalog lives in code (RewardItem, catalog version 2), and
-- the database stores item codes and slots as plain text: user_reward_items.item_code VARCHAR(40),
-- user_reward_items.slot VARCHAR(20), reward_transactions.item_code and
-- admin_reward_actions.item_code VARCHAR(40), with no CHECK on their values. The longest new code
-- (NORTHERN_LIGHTS_BACKGROUND, 26) and the new slot (PROFILE_BACKGROUND, 18) fit. The one-equipped-
-- per-slot index ux_user_reward_items_equipped_slot is on (user_id, slot) WHERE equipped, so it
-- covers the new slot too. Levels are computed in code from xp_total, which is never rewritten.
-- No ledger type, account column or constraint changes, so Hibernate (ddl-auto=update) has
-- nothing to create either.
--
-- Rollback: the previous release ignores items it does not know (CosmeticsService and the
-- inventory skip unknown codes and list them by code), so going back needs no database step.
--
-- Run (read only):  psql -X -v ON_ERROR_STOP=1 -f db/manual/rewards_shop_v2_verify.sql
-- E checks list problems: each should return 0 rows. F1 is a snapshot to compare before/after.

-- E1. The stored columns are wide enough for every code and slot. Expect 0 rows.
SELECT table_name, column_name, character_maximum_length
FROM information_schema.columns
WHERE table_schema = current_schema()
  AND ((table_name IN ('user_reward_items', 'reward_transactions', 'admin_reward_actions')
        AND column_name = 'item_code' AND character_maximum_length < 26)
    OR (table_name = 'user_reward_items' AND column_name = 'slot' AND character_maximum_length < 18));

-- E2. No CHECK constraint limits item codes or slots (one would refuse the new items). Expect 0 rows.
SELECT conrelid::regclass AS table_name, conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE contype = 'c'
  AND conrelid::regclass::text IN ('user_reward_items', 'reward_transactions', 'admin_reward_actions')
  AND pg_get_constraintdef(oid) ~* '(item_code|slot)[)]*(::[a-z ]+)?[)]*\s*(=\s*ANY|=\s*''|IN\s*\()';

-- E3. The one-equipped-item-per-slot index is there and valid. Expect 0 rows.
SELECT 'ux_user_reward_items_equipped_slot missing or invalid' AS problem
WHERE NOT EXISTS (
    SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
    WHERE c.relname = 'ux_user_reward_items_equipped_slot' AND i.indisunique AND i.indisvalid);

-- E4. Every owned item is in the catalog and stored in its own slot. Expect 0 rows.
SELECT u.user_id, u.item_code, u.slot, c.slot AS catalog_slot
FROM user_reward_items u LEFT JOIN (VALUES
        ('STREAK_FREEZE', NULL, 400, 1),
        ('NEON_FRAME', 'PROFILE_FRAME', 700, 3),
        ('ELITE_BADGE', 'BADGE', 900, 5),
        ('ANIMATED_USERNAME', 'USERNAME_EFFECT', 1200, 7),
        ('AURORA_THEME', 'THEME', 1500, 10),
        ('EMBER_FRAME', 'PROFILE_FRAME', 950, 6),
        ('FROST_FRAME', 'PROFILE_FRAME', 1150, 9),
        ('EMERALD_FRAME', 'PROFILE_FRAME', 1500, 12),
        ('GALAXY_FRAME', 'PROFILE_FRAME', 2400, 20),
        ('DIAMOND_FRAME', 'PROFILE_FRAME', 4300, 35),
        ('EXPLORER_BADGE', 'BADGE', 1050, 8),
        ('FOCUS_MASTER_BADGE', 'BADGE', 1600, 14),
        ('LEGEND_BADGE', 'BADGE', 2500, 22),
        ('CHAMPION_BADGE', 'BADGE', 3700, 32),
        ('MYTHIC_BADGE', 'BADGE', 6200, 45),
        ('GRADIENT_NAME', 'USERNAME_EFFECT', 1400, 10),
        ('TYPEWRITER_NAME', 'USERNAME_EFFECT', 2100, 18),
        ('HOLOGRAPHIC_NAME', 'USERNAME_EFFECT', 3400, 28),
        ('COSMIC_NAME', 'USERNAME_EFFECT', 5400, 42),
        ('GOLDEN_SPARKLE_NAME', 'USERNAME_EFFECT', 6800, 47),
        ('SUNSET_BACKGROUND', 'PROFILE_BACKGROUND', 800, 4),
        ('OCEAN_WAVES_BACKGROUND', 'PROFILE_BACKGROUND', 1300, 11),
        ('SAKURA_GARDEN_BACKGROUND', 'PROFILE_BACKGROUND', 1950, 17),
        ('NIGHT_CITY_BACKGROUND', 'PROFILE_BACKGROUND', 3200, 27),
        ('NORTHERN_LIGHTS_BACKGROUND', 'PROFILE_BACKGROUND', 4700, 38),
        ('ROYAL_PALACE_BACKGROUND', 'PROFILE_BACKGROUND', 5700, 44),
        ('OCEAN_THEME', 'THEME', 2000, 15),
        ('SAKURA_THEME', 'THEME', 2700, 23),
        ('CYBERPUNK_THEME', 'THEME', 3900, 33),
        ('NEBULA_THEME', 'THEME', 7500, 50)
) AS c(item_code, slot, price, required_level) ON c.item_code = u.item_code
WHERE c.item_code IS NULL OR c.slot IS DISTINCT FROM u.slot;

-- E5. At most one equipped item per member and slot. Expect 0 rows.
SELECT user_id, slot, COUNT(*) AS equipped
FROM user_reward_items WHERE equipped
GROUP BY user_id, slot HAVING COUNT(*) > 1;

-- E6. Every purchase, gift and gift taken back names a catalog item, and every purchase paid
-- exactly its catalog price (Rewards 1.0 prices are unchanged). Expect 0 rows.
SELECT t.user_id, t.id, t.type, t.item_code, t.points_delta, c.price
FROM reward_transactions t LEFT JOIN (VALUES
        ('STREAK_FREEZE', NULL, 400, 1),
        ('NEON_FRAME', 'PROFILE_FRAME', 700, 3),
        ('ELITE_BADGE', 'BADGE', 900, 5),
        ('ANIMATED_USERNAME', 'USERNAME_EFFECT', 1200, 7),
        ('AURORA_THEME', 'THEME', 1500, 10),
        ('EMBER_FRAME', 'PROFILE_FRAME', 950, 6),
        ('FROST_FRAME', 'PROFILE_FRAME', 1150, 9),
        ('EMERALD_FRAME', 'PROFILE_FRAME', 1500, 12),
        ('GALAXY_FRAME', 'PROFILE_FRAME', 2400, 20),
        ('DIAMOND_FRAME', 'PROFILE_FRAME', 4300, 35),
        ('EXPLORER_BADGE', 'BADGE', 1050, 8),
        ('FOCUS_MASTER_BADGE', 'BADGE', 1600, 14),
        ('LEGEND_BADGE', 'BADGE', 2500, 22),
        ('CHAMPION_BADGE', 'BADGE', 3700, 32),
        ('MYTHIC_BADGE', 'BADGE', 6200, 45),
        ('GRADIENT_NAME', 'USERNAME_EFFECT', 1400, 10),
        ('TYPEWRITER_NAME', 'USERNAME_EFFECT', 2100, 18),
        ('HOLOGRAPHIC_NAME', 'USERNAME_EFFECT', 3400, 28),
        ('COSMIC_NAME', 'USERNAME_EFFECT', 5400, 42),
        ('GOLDEN_SPARKLE_NAME', 'USERNAME_EFFECT', 6800, 47),
        ('SUNSET_BACKGROUND', 'PROFILE_BACKGROUND', 800, 4),
        ('OCEAN_WAVES_BACKGROUND', 'PROFILE_BACKGROUND', 1300, 11),
        ('SAKURA_GARDEN_BACKGROUND', 'PROFILE_BACKGROUND', 1950, 17),
        ('NIGHT_CITY_BACKGROUND', 'PROFILE_BACKGROUND', 3200, 27),
        ('NORTHERN_LIGHTS_BACKGROUND', 'PROFILE_BACKGROUND', 4700, 38),
        ('ROYAL_PALACE_BACKGROUND', 'PROFILE_BACKGROUND', 5700, 44),
        ('OCEAN_THEME', 'THEME', 2000, 15),
        ('SAKURA_THEME', 'THEME', 2700, 23),
        ('CYBERPUNK_THEME', 'THEME', 3900, 33),
        ('NEBULA_THEME', 'THEME', 7500, 50)
) AS c(item_code, slot, price, required_level) ON c.item_code = t.item_code
WHERE t.type IN ('PURCHASE', 'ADMIN_GIFT', 'ADMIN_GIFT_REVOKE')
  AND (c.item_code IS NULL OR (t.type = 'PURCHASE' AND t.points_delta <> -c.price));

-- E7. No balance below zero and no Freeze count above two (the account checks). Expect 0 rows.
SELECT user_id, points_balance, xp_total, freeze_count
FROM reward_accounts
WHERE points_balance < 0 OR xp_total < 0 OR freeze_count NOT BETWEEN 0 AND 2;

-- F1. A snapshot to compare before and after the release: it must not change by deploying.
SELECT (SELECT COUNT(*) FROM reward_accounts) AS accounts,
       (SELECT COALESCE(SUM(points_balance), 0) FROM reward_accounts) AS points_held,
       (SELECT COALESCE(SUM(xp_total), 0) FROM reward_accounts) AS xp_total,
       (SELECT COALESCE(SUM(freeze_count), 0) FROM reward_accounts) AS freezes_held,
       (SELECT COUNT(*) FROM reward_transactions) AS ledger_rows,
       (SELECT COUNT(*) FROM user_reward_items) AS owned_items,
       (SELECT COUNT(*) FROM user_reward_items WHERE equipped) AS equipped_items,
       (SELECT COUNT(*) FROM admin_reward_actions) AS admin_actions,
       (SELECT md5(COALESCE(string_agg(user_id || ':' || points_balance || ':' || xp_total || ':' || freeze_count
                                       || ':' || streak_current || ':' || streak_best, ',' ORDER BY user_id), ''))
        FROM reward_accounts) AS accounts_md5;
