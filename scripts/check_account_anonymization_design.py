"""Tests docs/security/reference/account_anonymization_design.sql on a LOCAL instance (security and privacy audit 2026-12-06).

Builds a synthetic member X through the real API (profile, avatar, routines, habit, comments, posts, to-do list, follows,
friend request, ratings, reports, reminders, calendar) plus a second member Y who interacts with X's content, then runs the
design SQL for X on the _test database and checks: nothing X typed or X's e-mail remains in any text column, X can no longer
sign in, Y's own data is intact, public pages still answer, the foreign keys held, and a second run changes nothing.

Run:  python scripts/check_account_anonymization_design.py --base http://127.0.0.1:18082 --psql <psql> --db-port 55433 --db-user <u> --db <name>_test
Refuses non-local URLs and databases whose names do not end in _test. The design is NOT applied anywhere else.
"""
import argparse
import os
import re
import subprocess
import sys
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import security_probe as sp  # noqa: E402

FAIL = []
sys.stdout.reconfigure(errors="replace")


def check(ok, text):
    print(("PASS  " if ok else "FAIL  ") + text)
    if not ok:
        FAIL.append(text)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--base", required=True)
    p.add_argument("--psql", default="psql")
    p.add_argument("--db-port", type=int, default=5432)
    p.add_argument("--db-user", default="postgres")
    p.add_argument("--db", required=True)
    a = p.parse_args()
    if not re.match(r"^https?://(127\.0\.0\.1|localhost)(:\d+)?$", a.base) or not a.db.endswith("_test"):
        sys.exit("refusing: local instance and a *_test database only")
    sp.BASE, sp.ARGS = a.base.rstrip("/"), a
    sql_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs", "security", "reference", "account_anonymization_design.sql")

    M = "ZZX" + uuid.uuid4().hex[:6]
    X, Y = sp.register("anonx"), sp.register("anony")
    H = lambda m, path, t, **k: sp.http(m, path, token=t, **k)
    mp = lambda title, pub, d=None: sp.multipart({"title": title, "description": d or f"{M} desc", "category": "Fitness", "durationMinutes": "10", "isPublic": pub}, {})
    H("PUT", "/users/me", X["token"], json_body={"name": f"{M} Name", "username": M.lower(), "profession": f"{M} prof", "bio": f"{M} bio", "interests": f"{M} i", "goals": f"{M} g"})
    body, ct = sp.multipart({}, {"image": ("a.png", "image/png", sp.PNG)})
    H("POST", "/users/me/avatar", X["token"], data=body, ctype=ct)
    body, ct = mp(f"{M} public", "true")
    rx = H("POST", "/routines", X["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex}).json()["id"]
    body, ct = mp(f"{M} private", "false")
    H("POST", "/routines", X["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex})
    body, ct = mp("Y routine", "true", "Y description")
    ry = H("POST", "/routines", Y["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex}).json()["id"]
    hid = H("POST", f"/routines/{rx}/habits", X["token"], json_body={"title": f"{M} habit", "description": f"{M} hd", "durationMinutes": 5}).json()["id"]
    H("POST", f"/routines/{rx}/routine-habits/{hid}", X["token"])
    H("POST", f"/routine-comments/{ry}", X["token"], json_body={"text": f"{M} comment on Y"})
    H("POST", f"/routine-comments/{rx}", Y["token"], json_body={"text": f"Y {M[3:]} comment on X routine"})
    H("POST", f"/routine-ratings/{ry}", X["token"], json_body={"value": 5})
    H("POST", f"/liked-routines/{ry}", X["token"])
    H("POST", f"/saved-routines/{ry}", X["token"])
    body, ct = sp.multipart({"text": f"{M} post", "isPublic": "true"}, {"image": ("a.png", "image/png", sp.PNG)})
    px = H("POST", "/posts", X["token"], data=body, ctype=ct).json()["id"]
    H("POST", f"/posts/{px}/comments", Y["token"], json_body={"text": f"Y {M[3:]} comment on X post"})
    body, ct = sp.multipart({"text": "Y post", "isPublic": "true"}, {})
    py = H("POST", "/posts", Y["token"], data=body, ctype=ct).json()["id"]
    H("POST", f"/posts/{py}/comments", X["token"], json_body={"text": f"{M} comment on Y post"})
    H("POST", f"/posts/{py}/like", X["token"])
    tl = H("POST", "/todo-lists", X["token"], json_body={"title": f"{M} list", "isPublic": True}).json()["id"]
    H("POST", f"/todo-lists/{tl}/tasks", X["token"], json_body={"text": f"{M} task"})
    H("POST", f"/users/{Y['id']}/follow", X["token"])
    H("POST", f"/users/{X['id']}/follow", Y["token"])
    H("POST", f"/friends/request/{Y['id']}", X["token"])
    H("POST", "/site-ratings", X["token"], json_body={"value": 4})
    H("POST", f"/reports/routines/{ry}", X["token"], json_body={"reason": "SPAM", "details": f"{M} report details"})
    H("POST", f"/reports/users/{X['id']}", Y["token"], json_body={"reason": "SPAM", "details": "Y reports X"})
    H("PUT", "/reminders/settings", X["token"], json_body={"enabled": True})
    H("POST", "/calendar-events", X["token"], json_body={"routineId": rx, "day": "2026-12-08", "time": "09:00", "repeat": "NONE"})
    sp.psql(f"INSERT INTO password_reset_token(token, user_id, expires_at) VALUES ('{'c' * 64}', {X['id']}, now() + interval '1 hour')")

    text_cols = sp.psql("select table_name||'.'||column_name from information_schema.columns where table_schema='public' "
                        "and data_type in ('character varying','text') order by 1").split()

    def holders(needle):
        found = []
        for tc in text_cols:
            t, c = tc.split(".")
            if int(sp.psql(f"select count(*) from {t} where {c} ilike '%{needle}%'")):
                found.append(tc)
        return found

    def y_counts():
        return sp.psql(f"select (select count(*) from routines where user_id={Y['id']}),(select count(*) from posts where user_id={Y['id']}),"
                       f"(select count(*) from routine_comments where user_id={Y['id']}),"
                       f"(select count(*) from users where id={Y['id']} and banned=false)")

    before_marker = holders(M)
    check(len(before_marker) >= 8, f"before: X's text is in {len(before_marker)} columns ({', '.join(before_marker[:4])}...)")
    check(bool(holders(X["email"])), "before: X's e-mail is stored")
    y_before = y_counts()

    def run_design(uid):
        cmd = [sp.ARGS.psql, "-h", "127.0.0.1", "-p", str(a.db_port), "-U", a.db_user, "-d", a.db, "-X", "-q", "-v", "ON_ERROR_STOP=1",
               "-v", f"uid={uid}", "-f", sql_file]
        r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", env=dict(os.environ, PGOPTIONS="-c lc_messages=C"))
        return r.returncode, r.stderr

    adm = sp.register("anonadm")
    sp.psql(f"UPDATE users SET role='ADMIN' WHERE id={adm['id']}")
    rc, err = run_design(adm["id"])
    check(rc != 0 and "not an ordinary member" in err, "the design refuses an administrator account")

    rc, err = run_design(X["id"])
    check(rc == 0, "the design runs without error on X" + ("" if rc == 0 else f" ({err.strip()[-160:]})"))
    check(holders(M) == [], f"after: nothing X typed remains in any text column {holders(M)}")
    check(holders(X["email"]) == [], f"after: X's e-mail is stored nowhere {holders(X['email'])}")
    check(sp.psql(f"select name||'|'||email||'|'||coalesce(username,'-')||'|'||coalesce(bio,'-')||'|'||coalesce(avatar_url,'-') from users where id={X['id']}")
          == f"Deleted member|deleted-{X['id']}@deleted.invalid|-|-|-", "after: the profile is a tombstone")
    check(y_counts() == y_before, f"after: Y's own routines, posts, comments and account are intact ({y_before})")
    check(int(sp.psql(f"select count(*) from routine_comments where text = 'Y {M[3:]} comment on X routine'")) == 1, "after: Y's comment on X's routine still exists")
    check(int(sp.psql(f"select count(*) from routines where user_id={X['id']} and deleted and not is_public")) == 2, "after: X's two routines are hidden shells (still referenced by Y's data)")
    check(int(sp.psql(f"select count(*) from posts where user_id={X['id']}")) == 0 and int(sp.psql(f"select count(*) from post_comments where text = 'Y {M[3:]} comment on X post'")) == 0,
          "after: X's post and the comments under it are gone")
    check(sp.http("GET", "/users/me", token=X["token"]).status in (401, 403), "after: X's old token is refused")
    check(sp.http("POST", "/auth/login", json_body={"email": X["email"], "password": sp.PASSWORD}, xff=sp.fresh_ip()).status == 401, "after: X cannot sign in")
    check(sp.http("GET", f"/users/{X['id']}/profile").status == 404, "after: X's profile is not public")
    check(sp.http("GET", f"/routines/{rx}", token=Y["token"]).status in (200, 404), "after: X's routine page answers without an error")
    for path in ("/routines/public", "/posts/feed?sort=latest&page=0&size=20", "/users/search?query=Probe", "/routines", f"/routines/{ry}", "/friends", "/users/me/followers"):
        r = sp.http("GET", path, token=Y["token"])
        check(r.status == 200, f"after: Y can still open {path} ({r.status})")
    check(sp.http("GET", f"/users/{Y['id']}/profile").status == 200, "after: Y's public profile is unaffected")
    snap = sp.psql("select (select count(*) from users),(select count(*) from routines),(select count(*) from routine_comments where deleted)")
    rc, err = run_design(X["id"])
    check(rc == 0 and sp.psql("select (select count(*) from users),(select count(*) from routines),(select count(*) from routine_comments where deleted)") == snap,
          "a second run succeeds and changes nothing")
    print(f"\n{'all checks passed' if not FAIL else str(len(FAIL)) + ' check(s) FAILED'}")
    sys.exit(1 if FAIL else 0)


if __name__ == "__main__":
    main()
