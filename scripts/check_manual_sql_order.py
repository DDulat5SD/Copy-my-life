"""Regression check for the manual SQL scripts in db/manual (audit 2026-12-06, finding F-03).

Builds throwaway databases on a LOCAL PostgreSQL server from docs/database/reference/schema-generated-fresh-db.sql,
applies the scripts in the documented order and again in other orders, and fails if
  * any apply script errors on a first or second run,
  * reward_transactions_type_check ever stops allowing a type it should allow
    (the original defect: rewards_items.sql run after rewards_admin.sql dropped the four ADMIN_* types),
  * a ledger row of any of the nine types cannot be inserted afterwards.

Run:  python scripts/check_manual_sql_order.py --host 127.0.0.1 --port 5432 --user postgres
Needs psql on PATH (or --psql) and a role that may CREATE and DROP databases. Passwords come from PGPASSWORD.
It creates and drops databases named cml_sqlorder_<n>_test only; it refuses any host that is not local.
"""
import argparse
import os
import subprocess
import sys

ROOT = subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip()
MANUAL = os.path.join(ROOT, "db", "manual")
REFERENCE = os.path.join(ROOT, "docs", "database", "reference", "schema-generated-fresh-db.sql")

ALL_TYPES = ["CHECK_IN", "ROUTINE_80", "ROUTINE_100", "PURCHASE", "FREEZE_USED",
             "ADMIN_GRANT", "ADMIN_CORRECTION", "ADMIN_GIFT", "ADMIN_GIFT_REVOKE"]
FIVE_TYPES = ALL_TYPES[:5]
REWARDS_ORDER = ["rewards_ledger", "rewards_streak", "rewards_items", "rewards_active_days", "rewards_admin"]
LEGACY_THREE = "ALTER TABLE reward_transactions DROP CONSTRAINT reward_transactions_type_check; " \
               "ALTER TABLE reward_transactions ADD CONSTRAINT reward_transactions_type_check " \
               "CHECK (type IN ('CHECK_IN','ROUTINE_80','ROUTINE_100'));"

failures = []


def psql(args, db, sql=None, file=None, single=True):
    cmd = [ARGS.psql, "-h", ARGS.host, "-p", str(ARGS.port), "-U", ARGS.user, "-d", db, "-X", "-q", "-A", "-t",
           "-v", "ON_ERROR_STOP=1"]
    if file:
        cmd += (["--single-transaction"] if single else []) + ["-f", file]
    if sql:
        cmd += ["-c", sql]
    env = dict(os.environ, PGCLIENTENCODING="UTF8", LC_MESSAGES="C", PGOPTIONS="-c lc_messages=C")
    r = subprocess.run(cmd, capture_output=True, text=True, env=env, encoding="utf-8", errors="replace")
    return r.returncode, r.stdout.strip(), r.stderr.strip()


def check(ok, message):
    print(("PASS  " if ok else "FAIL  ") + message)
    if not ok:
        failures.append(message)


def apply(db, name, label):
    rc, _, err = psql(None, db, file=os.path.join(MANUAL, name + ".sql"))
    check(rc == 0, f"{label}: {name}.sql applies" + ("" if rc == 0 else f" ({err.splitlines()[-1] if err else 'error'})"))


def allowed(db):
    """Which of the nine ledger types the database accepts: tried inside a rolled-back transaction."""
    rc, out, err = psql(None, db, sql="SELECT pg_get_constraintdef(oid) FROM pg_constraint "
                                       "WHERE conname='reward_transactions_type_check'")
    definition = out if rc == 0 else ""
    return [t for t in ALL_TYPES if f"'{t}'" in definition]


def insert_each_type(db, label):
    statements = ["BEGIN",
                  "INSERT INTO users(id,banned,email,name,password,role) VALUES (990001,false,'order@check.test','o','x','USER')"]
    for i, t in enumerate(ALL_TYPES):
        statements.append("INSERT INTO reward_transactions(created_at,idempotency_key,local_date,points_delta,type,xp_delta,user_id) "
                          f"VALUES (now(),'k{i}',current_date,0,'{t}',0,990001)")
    statements.append("ROLLBACK")
    rc, _, err = psql(None, db, sql="; ".join(statements))
    check(rc == 0, f"{label}: all nine ledger types can be inserted" + ("" if rc == 0 else f" ({err.splitlines()[-1] if err else ''})"))


def scenario(n, title, legacy, sequence_after, verify=False):
    db = f"cml_sqlorder_{n}_test"
    print(f"\n== {title} ({db})")
    psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {db}")
    rc, _, err = psql(None, "postgres", sql=f"CREATE DATABASE {db}")
    if rc != 0:
        check(False, f"cannot create {db}: {err}")
        return
    try:
        rc, _, err = psql(None, db, file=REFERENCE, single=False)
        check(rc == 0, "reference schema loads")
        if legacy:
            psql(None, db, sql=LEGACY_THREE)
            check(allowed(db) == ALL_TYPES[:3], "legacy start state allows only the three Phase 1 types")
        for step in sequence_after:
            name, expect = step
            apply(db, name, title)
            if expect is not None:
                got = allowed(db)
                check(got == expect, f"after {name}: ledger allows {len(got)} types (expected {len(expect)})")
        final = allowed(db)
        check(final == ALL_TYPES, f"{title}: final check allows all nine types (has {len(final)})")
        insert_each_type(db, title)
        if verify:
            rc, out, err = psql(None, db, file=os.path.join(MANUAL, "schema_protections_verify.sql"), single=False)
            missing = [line for line in out.splitlines() if "MISSING" in line]
            check(rc == 0 and not missing, "schema_protections_verify.sql reports every protection PASS" + (f" ({missing[0][:60]})" if missing else ""))
    finally:
        psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {db}")


def non_verify_scripts():
    names = sorted(f[:-4] for f in os.listdir(MANUAL) if f.endswith(".sql") and "verify" not in f)
    return [n for n in names if n not in REWARDS_ORDER] + REWARDS_ORDER


def main():
    global ARGS
    p = argparse.ArgumentParser()
    p.add_argument("--host", default="127.0.0.1")
    p.add_argument("--port", type=int, default=5432)
    p.add_argument("--user", default="postgres")
    p.add_argument("--psql", default="psql")
    ARGS = p.parse_args()
    if ARGS.host not in ("127.0.0.1", "localhost", "::1"):
        sys.exit("refusing to run against a non-local host")

    # 1. The defect: fresh schema (full check), then the scripts in every order that used to break it.
    scenario(1, "fresh schema, items -> admin -> items -> admin -> items", False,
             [("rewards_items", None), ("rewards_admin", None), ("rewards_items", None),
              ("rewards_admin", None), ("rewards_items", None)])
    # 2. Legacy database: Phase 1 check, documented order, then reruns in both directions.
    scenario(2, "legacy 3-type check, documented order then reruns", True,
             [("rewards_ledger", ALL_TYPES[:3]), ("rewards_streak", ALL_TYPES[:3]), ("rewards_items", FIVE_TYPES),
              ("rewards_active_days", FIVE_TYPES), ("rewards_admin", ALL_TYPES), ("rewards_items", ALL_TYPES),
              ("rewards_admin", ALL_TYPES), ("rewards_items", ALL_TYPES)])
    # 3. Every apply script, twice, in order: nothing may fail on the second run.
    seq = non_verify_scripts()
    scenario(3, "all apply scripts twice, in order", False, [(n, None) for n in seq] + [(n, None) for n in seq], verify=True)

    print()
    if failures:
        print(f"{len(failures)} check(s) FAILED")
        sys.exit(1)
    print("all checks passed")


if __name__ == "__main__":
    main()
