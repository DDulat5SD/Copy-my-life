-- Read-only checks after the website remediation release (email_change_requests.sql or Hibernate).
-- Every statement is a SELECT; nothing is changed. G1-G3 should each return 0 rows; H1 is a snapshot.

-- G1. The table and its three constraints exist (one row per missing one).
SELECT expected.name AS missing
FROM (VALUES ('uk_email_change_requests_user'), ('uk_email_change_requests_token'), ('fk_email_change_requests_user')) AS expected(name)
WHERE NOT EXISTS (
    SELECT 1 FROM pg_constraint c
    JOIN pg_class t ON t.oid = c.conrelid
    WHERE t.relname = 'email_change_requests' AND c.conname = expected.name
);

-- G2. No request belongs to a missing account (the foreign key makes this impossible).
SELECT r.id
FROM email_change_requests r
LEFT JOIN users u ON u.id = r.user_id
WHERE u.id IS NULL;

-- G3. Every stored token is a 64-character hex hash, never a usable token.
SELECT r.id
FROM email_change_requests r
WHERE r.token_hash !~ '^[0-9a-f]{64}$';

-- H1. Snapshot: accounts and pending changes (counts only, no addresses).
SELECT (SELECT count(*) FROM users) AS accounts,
       (SELECT count(*) FROM email_change_requests) AS pending_email_changes,
       (SELECT count(*) FROM email_change_requests WHERE expires_at < now()) AS expired_email_changes,
       (SELECT count(*) FROM password_reset_token) AS reset_links;
