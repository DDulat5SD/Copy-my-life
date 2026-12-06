"""Schema-integrity probes (audit 2026-12-06, database safety).

Builds ONE throwaway database on a LOCAL PostgreSQL server from docs/database/reference/schema-generated-fresh-db.sql, applies
the hand-written protections (users_email_unique.sql, rewards_items.sql, rewards_admin.sql) and then tries to break every
rule the documentation promises. Each probe runs in its own rolled-back transaction with synthetic rows only.

Run:  python scripts/check_schema_integrity.py --host 127.0.0.1 --port 5432 --user postgres
Creates and drops cml_integrity_test. Refuses non-local hosts. Passwords come from PGPASSWORD.
"""
import argparse
import os
import subprocess
import sys
import threading
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_manual_sql_order as base  # noqa: E402  (shares the psql runner and the file locations)

DB = "cml_integrity_test"
RESULTS = {"pass": 0, "fail": 0}

USERS = ("INSERT INTO users(id,banned,email,name,password,role,username) VALUES "
         "(1,false,'a@probe.test','A','x','USER','a'),(2,false,'b@probe.test','B','x','USER','b')")
ROUTINE = ("INSERT INTO routines(id,average_rating,deleted,is_public,rating_count,title,user_id) "
           "VALUES (10,0,false,true,0,'r',1)")
TX = ("INSERT INTO reward_transactions(created_at,idempotency_key,local_date,points_delta,type,xp_delta,user_id) "
      "VALUES (now(),'{key}',current_date,{pts},'{type}',0,{uid})")
ADMIN = ("INSERT INTO admin_reward_actions(id,action_type,admin_user_id,created_at,points_delta,reason,request_key,"
         "target_user_id,xp_delta) VALUES ({id},'GRANT_POINTS',1,now(),5,'because',{key!r},2,0)")


def run(statements):
    sql = "; ".join(["BEGIN"] + statements + ["ROLLBACK"])
    return base.psql(None, DB, sql=sql)


def probe(name, statements, fail_with=None):
    """fail_with=None: must succeed. Otherwise the last statement must fail and the error must mention fail_with."""
    rc, out, err = run([USERS] + statements)
    if fail_with is None:
        ok, detail = rc == 0, err.splitlines()[0] if err else ""
    else:
        ok, detail = rc != 0 and fail_with.lower() in err.lower(), (err.splitlines()[0] if err else "no error raised")
    RESULTS["pass" if ok else "fail"] += 1
    print(("PASS  " if ok else "FAIL  ") + name + ("" if ok else f"  <- {detail}"))


def race(name, first, second, fail_with):
    """Two real sessions: the first holds its insert open for 2 s; the second must be rejected once the first commits."""
    base.psql(None, DB, sql=USERS)  # committed fixture rows, removed again below
    a_sql = "; ".join(["BEGIN", first, "SELECT pg_sleep(2)", "COMMIT"])
    result = {}

    def session_a():
        result["a"] = base.psql(None, DB, sql=a_sql)

    t = threading.Thread(target=session_a)
    t.start()
    time.sleep(0.7)
    rc_b, _, err_b = base.psql(None, DB, sql=second)
    t.join()
    ok = result["a"][0] == 0 and rc_b != 0 and fail_with.lower() in err_b.lower()
    RESULTS["pass" if ok else "fail"] += 1
    print(("PASS  " if ok else "FAIL  ") + name + ("" if ok else f"  <- a={result['a'][0]} b={rc_b} {err_b[:120]}"))
    base.psql(None, DB, sql="TRUNCATE users, reward_transactions, user_reward_items CASCADE")


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--host", default="127.0.0.1")
    p.add_argument("--port", type=int, default=5432)
    p.add_argument("--user", default="postgres")
    p.add_argument("--psql", default="psql")
    base.ARGS = p.parse_args()
    if base.ARGS.host not in ("127.0.0.1", "localhost", "::1"):
        sys.exit("refusing to run against a non-local host")

    base.psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {DB}")
    rc, _, err = base.psql(None, "postgres", sql=f"CREATE DATABASE {DB}")
    if rc:
        sys.exit("cannot create database: " + err)
    try:
        rc, _, err = base.psql(None, DB, file=base.REFERENCE, single=False)
        if rc:
            sys.exit("reference schema failed: " + err)
        for name in ("users_email_unique", "rewards_items", "rewards_admin"):
            rc, _, err = base.psql(None, DB, file=os.path.join(base.MANUAL, name + ".sql"))
            if rc:
                sys.exit(f"{name}.sql failed: {err}")

        # e-mail
        probe("e-mail differing only by case is rejected (users_email_lower_uq)",
              ["INSERT INTO users(id,banned,email,name,password,role) VALUES (3,false,'A@PROBE.TEST','C','x','USER')"],
              "users_email_lower_uq")
        # reward ledger
        probe("same (user, idempotency key) twice is rejected",
              [TX.format(key="k", pts=10, type="CHECK_IN", uid=1), TX.format(key="k", pts=10, type="CHECK_IN", uid=1)],
              "uk_reward_transactions_user_key")
        probe("same key for two different users is allowed",
              [TX.format(key="k", pts=10, type="CHECK_IN", uid=1), TX.format(key="k", pts=10, type="CHECK_IN", uid=2)])
        probe("ledger rejects an unknown type", [TX.format(key="z", pts=0, type="BOGUS", uid=1)],
              "reward_transactions_type_check")
        for t in base.ALL_TYPES:
            probe(f"ledger accepts {t}", [TX.format(key="t", pts=0, type=t, uid=1)])
        probe("Points balance cannot go negative",
              ["INSERT INTO reward_accounts(user_id,created_at,points_balance,time_zone,updated_at,xp_total) "
               "VALUES (1,now(),-1,'UTC',now(),0)"], "ck_reward_accounts_points")
        probe("a member cannot hold 3 Streak Freezes",
              ["INSERT INTO reward_accounts(user_id,created_at,points_balance,time_zone,updated_at,xp_total,freeze_count) "
               "VALUES (1,now(),0,'UTC',now(),0,3)"], "ck_reward_accounts_freezes")
        # equipment
        item = "INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),{eq},'{code}','HEAD',1)"
        probe("two equipped items in one slot are rejected (ux_user_reward_items_equipped_slot)",
              [item.format(eq="true", code="A"), item.format(eq="true", code="B")], "ux_user_reward_items_equipped_slot")
        probe("one equipped plus one owned item in a slot is allowed",
              [item.format(eq="true", code="A"), item.format(eq="false", code="B")])
        probe("the same item cannot be owned twice",
              [item.format(eq="false", code="A"), item.format(eq="false", code="A")], "uk_user_reward_items_user_item")
        # admin audit trail
        probe("admin action: UPDATE is refused", [ADMIN.format(id=1, key="r1"), "UPDATE admin_reward_actions SET reason='tampered'"],
              "append-only")
        probe("admin action: DELETE is refused", [ADMIN.format(id=1, key="r1"), "DELETE FROM admin_reward_actions"], "append-only")
        probe("admin action: TRUNCATE is refused", [ADMIN.format(id=1, key="r1"), "TRUNCATE admin_reward_actions"], "append-only")
        probe("admin action: request key is unique", [ADMIN.format(id=1, key="r1"), ADMIN.format(id=2, key="r1")],
              "uk_admin_reward_actions_request")
        probe("admin action: a reason shorter than 5 characters is rejected",
              ["INSERT INTO admin_reward_actions(id,action_type,admin_user_id,created_at,points_delta,reason,request_key,"
               "target_user_id,xp_delta) VALUES (1,'GRANT_POINTS',1,now(),5,'no','r2',2,0)"], "ck_admin_reward_actions_reason")
        probe("admin action: a negative grant is rejected",
              ["INSERT INTO admin_reward_actions(id,action_type,admin_user_id,created_at,points_delta,reason,request_key,"
               "target_user_id,xp_delta) VALUES (1,'GRANT_POINTS',1,now(),-5,'because','r3',2,0)"], "ck_admin_reward_actions_amounts")
        # follows and friendships
        follow = "INSERT INTO user_follows(created_at,follower_id,following_id) VALUES (now(),{a},{b})"
        probe("a member cannot follow themselves", [follow.format(a=1, b=1)], "ck_user_follows_not_self")
        probe("the same follow twice is rejected", [follow.format(a=1, b=2), follow.format(a=1, b=2)], "uk_user_follows_pair")
        probe("following in both directions is allowed", [follow.format(a=1, b=2), follow.format(a=2, b=1)])
        friend = "INSERT INTO friendships(created_at,status,receiver_id,sender_id) VALUES (now(),'PENDING',{r},{s})"
        probe("friendship: the reverse pair is rejected (uk_friendships_pair)", [friend.format(r=2, s=1), friend.format(r=1, s=2)],
              "uk_friendships_pair")
        probe("friendship: an unknown status is rejected", ["INSERT INTO friendships(created_at,status,receiver_id,sender_id) "
              "VALUES (now(),'BLOCKED',2,1)"], "friendships_status_check")
        # ownership and referential integrity
        probe("a routine needs an existing owner",
              ["INSERT INTO routines(id,average_rating,deleted,is_public,rating_count,title,user_id) VALUES (11,0,false,true,0,'x',999)"],
              "foreign key")
        probe("a routine cannot be a copy of itself",
              [ROUTINE, "UPDATE routines SET copied_from_id = id WHERE id = 10"], "chk_routines_copied_from_not_self")
        probe("a routine comment needs an existing routine",
              ["INSERT INTO routine_comments(created_at,deleted,text,routine_id,user_id) VALUES (now(),false,'t',999,1)"],
              "foreign key")
        probe("a post comment needs an existing post",
              ["INSERT INTO post_comments(created_at,text,post_id,user_id) VALUES (now(),'t',999,1)"], "foreign key")
        probe("a post needs an existing author",
              ["INSERT INTO posts(created_at,is_public,updated_at,user_id) VALUES (now(),true,now(),999)"], "foreign key")
        probe("a report needs exactly one target of its own type",
              ["INSERT INTO reports(action_taken,created_at,reason,status,type,reported_user_id,reporter_id,reported_routine_id) "
               "VALUES ('NONE',now(),'r','OPEN','USER',2,1,10)"], "chk_reports_target")
        # soft deletion
        probe("a routine can be soft-deleted and stays in the table",
              [ROUTINE, "UPDATE routines SET deleted = true WHERE id = 10",
               "DO $$ BEGIN IF (SELECT count(*) FROM routines WHERE id=10 AND deleted) <> 1 THEN RAISE EXCEPTION 'gone'; END IF; END $$"])
        probe("routines.deleted cannot be NULL", [ROUTINE, "UPDATE routines SET deleted = NULL WHERE id = 10"], "not-null")
        # account deletion
        probe("deleting a member with a routine is restricted by the database", [ROUTINE, "DELETE FROM users WHERE id = 1"],
              "foreign key")
        probe("deleting a member with only cascading rows succeeds and removes them",
              ["INSERT INTO reward_accounts(user_id,created_at,points_balance,time_zone,updated_at,xp_total) VALUES (1,now(),5,'UTC',now(),0)",
               TX.format(key="d", pts=5, type="CHECK_IN", uid=1),
               "INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),true,'A','HEAD',1)",
               "DELETE FROM users WHERE id = 1",
               "DO $$ BEGIN IF (SELECT count(*) FROM reward_transactions WHERE user_id=1)+(SELECT count(*) FROM reward_accounts WHERE user_id=1)"
               "+(SELECT count(*) FROM user_reward_items WHERE user_id=1) <> 0 THEN RAISE EXCEPTION 'orphans'; END IF; END $$"])
        probe("deleting a member leaves the admin audit trail untouched (no foreign keys by design)",
              [ADMIN.format(id=1, key="r9"), "DELETE FROM users WHERE id = 2",
               "DO $$ BEGIN IF (SELECT count(*) FROM admin_reward_actions) <> 1 THEN RAISE EXCEPTION 'lost'; END IF; END $$"])

        # real concurrency: two sessions, the second must lose
        race("race: two sign-ups with the same e-mail (one session commits, the other is rejected)",
             "INSERT INTO users(id,banned,email,name,password,role) VALUES (5,false,'race@probe.test','R','x','USER')",
             "INSERT INTO users(id,banned,email,name,password,role) VALUES (6,false,'RACE@probe.test','R','x','USER')",
             "users_email_lower_uq")
        race("race: the same idempotency key submitted twice at once",
             TX.format(key="same", pts=10, type="CHECK_IN", uid=1),
             TX.format(key="same", pts=10, type="CHECK_IN", uid=1), "uk_reward_transactions_user_key")
        race("race: two equips in one slot at once",
             "INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),true,'A','HEAD',1)",
             "INSERT INTO user_reward_items(acquired_at,equipped,item_code,slot,user_id) VALUES (now(),true,'B','HEAD',1)",
             "ux_user_reward_items_equipped_slot")
    finally:
        base.psql(None, "postgres", sql=f"DROP DATABASE IF EXISTS {DB}")

    print(f"\n{RESULTS['pass']} passed, {RESULTS['fail']} failed")
    sys.exit(1 if RESULTS["fail"] else 0)


if __name__ == "__main__":
    main()
