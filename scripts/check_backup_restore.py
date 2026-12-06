"""Backup and restore drill on a SYNTHETIC local database (audit 2026-12-06, database safety).

Builds cml_backup_src_test from the reference schema plus the hand-written scripts, fills it with made-up rows, takes a
custom-format pg_dump, validates the archive, restores it into a NEW database (cml_backup_restore_test) and compares the two:
row counts of every table, the structure signature (columns, constraints, indexes, triggers, sequences) and the append-only
trigger. It also restores a plain-SQL dump. Nothing real is read; production is never contacted.

Run:  python scripts/check_backup_restore.py --host 127.0.0.1 --port 5432 --user postgres [--bin "C:/Program Files/PostgreSQL/18/bin"]
Refuses non-local hosts. Passwords come from PGPASSWORD. The role must be a superuser.
"""
import argparse
import os
import subprocess
import sys
import tempfile
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_manual_sql_order as base  # noqa: E402

SRC, DST, DST2 = "cml_backup_src_test", "cml_backup_restore_test", "cml_backup_plain_test"
failures = []

SEED = """
INSERT INTO users(id,banned,email,name,password,role,username) VALUES
 (1,false,'a@synthetic.test','A','x','USER','a'),(2,false,'b@synthetic.test','B','x','ADMIN','b');
INSERT INTO routines(average_rating,deleted,is_public,rating_count,title,user_id) VALUES (0,false,true,0,'r',1);
INSERT INTO reward_accounts(user_id,created_at,points_balance,time_zone,updated_at,xp_total) VALUES (1,now(),50,'UTC',now(),30);
INSERT INTO reward_transactions(created_at,idempotency_key,local_date,points_delta,type,xp_delta,user_id)
 VALUES (now(),'k1',current_date,10,'CHECK_IN',0,1),(now(),'k2',current_date,0,'ADMIN_GRANT',0,1);
INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),true,'A','HEAD',1);
INSERT INTO admin_reward_actions(id,action_type,admin_user_id,created_at,points_delta,reason,request_key,target_user_id,xp_delta)
 VALUES (1,'GRANT_POINTS',2,now(),5,'synthetic grant','rk1',1,0);
INSERT INTO user_follows(created_at,follower_id,following_id) VALUES (now(),1,2);
"""

SIGNATURE = """
SELECT 'col', table_name||'.'||column_name||':'||data_type||':'||is_nullable FROM information_schema.columns WHERE table_schema='public'
UNION ALL SELECT 'con', conrelid::regclass||'.'||conname||':'||pg_get_constraintdef(oid) FROM pg_constraint WHERE connamespace='public'::regnamespace
UNION ALL SELECT 'idx', indexdef FROM pg_indexes WHERE schemaname='public'
UNION ALL SELECT 'trg', tgrelid::regclass||'.'||tgname FROM pg_trigger WHERE NOT tgisinternal
UNION ALL SELECT 'seq', sequencename FROM pg_sequences WHERE schemaname='public'
ORDER BY 1,2
"""


def check(ok, msg):
    print(("PASS  " if ok else "FAIL  ") + msg)
    if not ok:
        failures.append(msg)


def tool(name):
    return os.path.join(ARGS.bin, name) if ARGS.bin else name


def run(cmd):
    env = dict(os.environ, PGCLIENTENCODING="UTF8", PGOPTIONS="-c lc_messages=C")
    t = time.time()
    r = subprocess.run(cmd, capture_output=True, text=True, env=env, encoding="utf-8", errors="replace")
    return r.returncode, r.stdout.strip(), r.stderr.strip(), time.time() - t


def conn():
    return ["-h", ARGS.host, "-p", str(ARGS.port), "-U", ARGS.user]


def counts(db):
    rc, tables, _ = base.psql(None, db, sql="SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY 1")[:3]
    parts = " UNION ALL ".join(f"SELECT '{t}', count(*) FROM {t}" for t in tables.split())
    return base.psql(None, db, sql=parts + " ORDER BY 1")[1]


def signature(db):
    return base.psql(None, db, sql=SIGNATURE)[1]


def main():
    global ARGS
    p = argparse.ArgumentParser()
    p.add_argument("--host", default="127.0.0.1")
    p.add_argument("--port", type=int, default=5432)
    p.add_argument("--user", default="postgres")
    p.add_argument("--bin", default="")
    ARGS = p.parse_args()
    ARGS.psql = tool("psql")
    base.ARGS = ARGS
    if ARGS.host not in ("127.0.0.1", "localhost", "::1"):
        sys.exit("refusing to run against a non-local host")

    for d in (SRC, DST, DST2):
        base.psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {d}")
    base.psql(None, "postgres", sql=f"CREATE DATABASE {SRC}")
    tmp = tempfile.mkdtemp(prefix="cml_backup_")
    try:
        check(base.psql(None, SRC, file=base.REFERENCE, single=False)[0] == 0, "synthetic source: reference schema loaded")
        for n in ("users_email_unique", "rewards_items", "rewards_admin"):
            check(base.psql(None, SRC, file=os.path.join(base.MANUAL, n + ".sql"))[0] == 0, f"synthetic source: {n}.sql applied")
        check(base.psql(None, SRC, sql=SEED)[0] == 0, "synthetic source: made-up rows inserted")
        src_counts, src_sig = counts(SRC), signature(SRC)

        # 1. custom-format dump, validate, restore to a new database
        dump = os.path.join(tmp, "src.dump")
        rc, _, err, secs = run([tool("pg_dump"), *conn(), "-d", SRC, "-Fc", "--no-owner", "--no-privileges", "-f", dump])
        check(rc == 0 and os.path.getsize(dump) > 0, f"pg_dump -Fc succeeded ({os.path.getsize(dump)} bytes, {secs:.1f}s)")
        rc, lst, err, _ = run([tool("pg_restore"), "--list", dump])
        check(rc == 0 and "TABLE DATA" in lst, "pg_restore --list reads the archive and finds table data")
        base.psql(None, "postgres", sql=f"CREATE DATABASE {DST}")
        rc, _, err, secs = run([tool("pg_restore"), *conn(), "-d", DST, "--no-owner", "--no-privileges", "--exit-on-error", dump])
        check(rc == 0, f"pg_restore into a NEW database succeeded ({secs:.1f}s)" + ("" if rc == 0 else " " + err[:150]))
        check(counts(DST) == src_counts, "row counts of every table are identical after restore")
        check(signature(DST) == src_sig, "structure signature (columns, constraints, indexes, triggers, sequences) is identical")

        # 2. the restored copy still enforces the hand-written protections
        rc, _, err = base.psql(None, DST, sql="UPDATE admin_reward_actions SET reason='tampered'")[:3]
        check(rc != 0 and "append-only" in err, "restored database still refuses UPDATE of the admin audit trail")
        rc, _, err = base.psql(None, DST, sql="INSERT INTO users(id,banned,email,name,password,role) VALUES (3,false,'A@SYNTHETIC.TEST','c','x','USER')")[:3]
        check(rc != 0 and "users_email_lower_uq" in err, "restored database still refuses a case-variant e-mail")
        rc, _, err = base.psql(None, DST, sql="INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),true,'B','HEAD',1)")[:3]
        check(rc != 0 and "ux_user_reward_items_equipped_slot" in err, "restored database still refuses a second equipped item in a slot")
        rc, out, err = base.psql(None, DST, sql="INSERT INTO routines(average_rating,deleted,is_public,rating_count,title,user_id) VALUES (0,false,true,0,'new',1) RETURNING id")[:3]
        check(rc == 0 and out.split()[0].isdigit() and int(out.split()[0]) == 2, f"identity sequences continue after restore (the made-up routine had id 1; next id {out.split()[0] if out else '?'})")

        # 3. plain SQL dump, restored with ON_ERROR_STOP in one transaction
        plain = os.path.join(tmp, "src.sql")
        rc, _, err, _ = run([tool("pg_dump"), *conn(), "-d", SRC, "--no-owner", "--no-privileges", "-f", plain])
        check(rc == 0, "pg_dump (plain SQL) succeeded")
        base.psql(None, "postgres", sql=f"CREATE DATABASE {DST2}")
        rc, _, err = base.psql(None, DST2, file=plain, single=True)[:3]
        check(rc == 0, "plain dump restores in one transaction with ON_ERROR_STOP" + ("" if rc == 0 else " " + err[:150]))
        check(counts(DST2) == src_counts and signature(DST2) == src_sig, "plain-SQL restore is identical to the source")

        # 4. a corrupted archive is detected
        bad = os.path.join(tmp, "bad.dump")
        data = bytearray(open(dump, "rb").read())
        data[len(data) // 2:len(data) // 2 + 64] = b"\x00" * 64
        open(bad, "wb").write(data)
        base.psql(None, "postgres", sql="DROP DATABASE IF EXISTS cml_backup_bad_test")
        base.psql(None, "postgres", sql="CREATE DATABASE cml_backup_bad_test")
        rc, _, err, _ = run([tool("pg_restore"), *conn(), "-d", "cml_backup_bad_test", "--exit-on-error", bad])
        check(rc != 0, "a damaged archive is refused by pg_restore (restore validation is meaningful)")
        base.psql(None, "postgres", sql="DROP DATABASE IF EXISTS cml_backup_bad_test")
    finally:
        for d in (SRC, DST, DST2):
            base.psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {d}")
        for f in os.listdir(tmp):
            os.remove(os.path.join(tmp, f))
        os.rmdir(tmp)

    print(f"\n{'all checks passed' if not failures else str(len(failures)) + ' check(s) FAILED'}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
