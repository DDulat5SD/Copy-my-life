-- Read-only check of the protections that only hand-run SQL provides (database safety audit 2026-12-06).
--
-- NOT run automatically, and it changes nothing: every statement is a SELECT. Run it with psql against the
-- environment you want to check (staging first, then production by its owner):
--   psql -v ON_ERROR_STOP=1 -f db/manual/schema_protections_verify.sql "<connection string>"
-- Each query returns one row: the check name and PASS or MISSING (and the reason). Any MISSING row means a script
-- from MANUAL_SQL_SCRIPTS.md has not been applied to that database (or was applied in a way that undid it).
--
-- A fresh database created by Hibernate lacks the first three; a database that ran rewards_items.sql after
-- rewards_admin.sql before 2026-12-06 may lack the fourth (the ledger check narrowed to five types).

SELECT 'P1 users_email_lower_uq (case-insensitive unique e-mail)' AS check_name,
       CASE WHEN EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'users_email_lower_uq'
                         AND indexdef ILIKE '%UNIQUE%lower%')
            THEN 'PASS' ELSE 'MISSING: run users_email_unique.sql' END AS result;

SELECT 'P2 ux_user_reward_items_equipped_slot (one equipped item per slot)',
       CASE WHEN EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'ux_user_reward_items_equipped_slot'
                         AND indexdef ILIKE '%UNIQUE%WHERE%')
            THEN 'PASS' ELSE 'MISSING: run rewards_items.sql' END;

SELECT 'P3 admin_reward_actions append-only triggers (UPDATE/DELETE and TRUNCATE refused)',
       CASE WHEN (SELECT count(*) FROM pg_trigger
                  WHERE tgrelid = to_regclass('public.admin_reward_actions') AND NOT tgisinternal
                    AND tgname IN ('trg_admin_reward_actions_no_change', 'trg_admin_reward_actions_no_truncate')) = 2
            THEN 'PASS' ELSE 'MISSING: run rewards_admin.sql' END;

SELECT 'P4 reward_transactions_type_check allows all nine ledger types',
       CASE WHEN (SELECT count(*) FROM unnest(ARRAY['CHECK_IN', 'ROUTINE_80', 'ROUTINE_100', 'PURCHASE', 'FREEZE_USED',
                                                    'ADMIN_GRANT', 'ADMIN_CORRECTION', 'ADMIN_GIFT', 'ADMIN_GIFT_REVOKE']) AS t(name)
                  JOIN pg_constraint c ON c.conname = 'reward_transactions_type_check'
                   AND c.conrelid = to_regclass('public.reward_transactions')
                   AND pg_get_constraintdef(c.oid) LIKE '%''' || t.name || '''%') = 9
            THEN 'PASS' ELSE 'MISSING: run rewards_admin.sql (after rewards_items.sql)' END;

SELECT 'P5 uk_friendships_pair (one friendship per unordered pair; created at application start)',
       CASE WHEN EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = 'uk_friendships_pair')
            THEN 'PASS' ELSE 'MISSING: the startup class FriendshipPairIndex skipped it (rows hold both directions of a pair) or has not run' END;

SELECT 'P6 report constraints (chk_reports_target and one active report per person and content)',
       CASE WHEN EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_reports_target')
             AND (SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' AND indexname LIKE 'uk_reports_active_%') >= 1
            THEN 'PASS' ELSE 'MISSING: created by the startup class ReportConstraints; check the application log' END;
