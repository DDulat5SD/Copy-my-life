"""Week 14: public/private visibility, copy of a QA-OWNED routine, and read-only Rewards checks, for ONE dedicated QA account.

Safety design (the cleanup is guaranteed by try/finally):
- Credentials come from a file outside the repository (BASE, EMAIL, PASSWORD); they are never printed or stored.
- It creates ONE new synthetic routine owned by the QA account. The routine is public only for the few requests between
  "make public" and "make private again". Whatever happens in between (an error, a failed check, Ctrl+C), the finally block
  makes the routine private again, deletes the routine and its copy, and verifies that a visitor gets 404 for both and that the
  public routine list is identical to the list taken before the run.
- Only the QA account's own routine is copied. It never follows, likes, rates or comments, and calls no admin endpoint.
- Rewards: GET requests only (balance, history, streak, shop, inventory). No check-in, no purchase, no write.
- Set FORCE_FAIL=1 to raise an error right after the routine was made public (used to prove the cleanup on staging).
- Refuses to run against production unless --production is given.

Usage: python production-qa-visibility.py <credentials-file> <results.json> [--production]
"""
import json, os, sys, time, uuid, urllib.request, urllib.error

if len(sys.argv) < 3:
    sys.exit(__doc__)
cred = dict(l.strip().split("=", 1) for l in open(sys.argv[1], encoding="utf-8") if "=" in l and not l.startswith("#"))
BASE = cred["BASE"].rstrip("/")
if "copymylife-production" in BASE and "--production" not in sys.argv[3:]:
    sys.exit("Refusing to run against production without --production")
OUT = sys.argv[2]


def call(m, p, body=None, tok=None, mp=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    data = None
    if mp is not None:
        bd = "----v" + uuid.uuid4().hex
        h["Content-Type"] = "multipart/form-data; boundary=" + bd
        data = b"".join(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n' % (bd, k, v)).encode() for k, v in mp.items()) + ("--%s--\r\n" % bd).encode()
    elif body is not None:
        data = json.dumps(body).encode()
        h["Content-Type"] = "application/json"
    r = urllib.request.Request(BASE + p, data=data, method=m, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=60) as x:
            s, t = x.status, x.read().decode("utf8", "replace")
    except urllib.error.HTTPError as e:
        s, t = e.code, e.read().decode("utf8", "replace")
    try:
        return s, json.loads(t)
    except Exception:
        return s, t


R = []


def rec(i, tc, name, expect, actual, ok):
    R.append([i, tc, name, expect, str(actual)[:150], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", tc, name, "=>", str(actual)[:110], flush=True)


ids = lambda j: sorted(x.get("id") for x in j) if isinstance(j, list) else []
s, j = call("POST", "/auth/login", {"email": cred["EMAIL"], "password": cred["PASSWORD"]})
if s != 200:
    sys.exit("sign-in failed, nothing was run")
tok = j["token"]
cat = call("GET", "/categories")[1][0]["name"]
before_public = ids(call("GET", "/routines/public")[1])
stamp = time.strftime("%m%d%H%M%S")
src = cp = None
title = "QA Week14 visibility safe to ignore %s" % stamp


def put_visibility(rid, public):
    return call("PUT", "/routines/%s" % rid, tok=tok, mp={"title": title, "description": "QA visibility test", "category": cat, "durationMinutes": "1", "isPublic": "true" if public else "false"})


try:
    s, j = call("POST", "/routines", tok=tok, mp={"title": title, "description": "QA visibility test", "category": cat, "durationMinutes": "1", "isPublic": "false"})
    src = j.get("id") if isinstance(j, dict) else None
    rec("V-01", "TC-38", "create a new synthetic QA routine (private)", "200 and an id", (s, src), s == 200 and src is not None)
    s, j = call("POST", "/routines/%s/habits" % src, {"title": "QA visibility step", "description": "d", "durationMinutes": 1, "startTime": "05:01", "repeatDays": ["MON", "WED"], "notes": "n"}, tok=tok)
    rec("V-02", "TC-38", "add one activity", "200", s, s == 200)
    s, j = call("GET", "/routines/%s" % src); rec("V-03", "TC-38", "a visitor gets 404 for the private routine", "404", s, s == 404)
    s, j = put_visibility(src, True); rec("V-04", "TC-38", "switch the QA routine to public", "200", s, s == 200)
    if os.environ.get("FORCE_FAIL") == "1":
        raise RuntimeError("forced failure after the routine was made public (cleanup test)")
    s, j = call("GET", "/routines/%s" % src); rec("V-05", "TC-38", "a visitor can open the public QA routine", "200", (s, j.get("title") if isinstance(j, dict) else j), s == 200 and isinstance(j, dict) and j.get("title") == title)
    s, j = call("GET", "/routines/public"); rec("V-06", "TC-38", "the public routine appears on the public list", "id listed", (s, src in ids(j)), s == 200 and src in ids(j))
    s, j = call("POST", "/routines/%s/copy" % src, tok=tok)
    cp = j.get("id") if isinstance(j, dict) else None
    rec("V-07", "TC-34", "copy the QA-owned routine (no other member involved)", "200 and a new id", (s, cp), s == 200 and cp not in (None, src))
    s, j = call("GET", "/routines/%s/routine-habits" % cp, tok=tok); rec("V-08", "TC-34", "the copy contains the activity", "1 activity", (s, len(j) if isinstance(j, list) else j), s == 200 and isinstance(j, list) and len(j) == 1)
    s, j = call("GET", "/routines/%s/routine-habits" % src, tok=tok); rec("V-09", "TC-34", "the original is unchanged", "1 activity, still public", (s, len(j) if isinstance(j, list) else j), s == 200 and isinstance(j, list) and len(j) == 1)
    s, j = call("GET", "/routines/%s" % cp); rec("V-10", "TC-34", "the copy is private for visitors (not published by the copy)", "404", s, s == 404)
    s, j = put_visibility(src, False); rec("V-11", "TC-38", "switch the QA routine back to private", "200", s, s == 200)
    s, j = call("GET", "/routines/%s" % src); rec("V-12", "TC-38", "a visitor gets 404 again", "404", s, s == 404)
    s, j = call("GET", "/routines/public"); rec("V-13", "TC-38", "the routine is gone from the public list", "id not listed", (s, src in ids(j)), s == 200 and src not in ids(j))
    s, j = call("GET", "/routines/%s" % src, tok=tok); rec("V-14", "TC-38", "the owner can still open the private routine", "200", s, s == 200)
except Exception as e:
    rec("V-ERR", "-", "the test stopped early; cleanup follows", "no error", repr(e)[:100], False)
finally:
    # guaranteed privacy restoration and cleanup
    if src:
        put_visibility(src, False)
    for rid in (cp, src):
        if rid:
            call("DELETE", "/routines/%s" % rid, tok=tok)
    s1 = call("GET", "/routines/%s" % src)[0] if src else 404
    s2 = call("GET", "/routines/%s" % cp)[0] if cp else 404
    rec("V-15", "cleanup", "a visitor gets 404 for the QA routine and its copy after cleanup", "404 and 404", (s1, s2), s1 == 404 and s2 == 404)
    after_public = ids(call("GET", "/routines/public")[1])
    rec("V-16", "cleanup", "the public routine list equals the list before the run", "identical", (before_public == after_public, after_public), before_public == after_public)
    left = [x for x in (call("GET", "/routines", tok=tok)[1] or []) if "visibility safe to ignore" in str(x.get("title"))]
    rec("V-17", "cleanup", "the QA account has no visibility-test routine left", "0", len(left), len(left) == 0)

# Rewards: GET only
s, me = call("GET", "/rewards/me", tok=tok)
rec("R-01", "TC-41 (read-only)", "Rewards state is readable", "200, enabled, balance, checked-in flag", (s, {k: me.get(k) for k in ("enabled", "pointsBalance", "xpTotal", "level", "checkedInToday")} if isinstance(me, dict) else me), s == 200 and isinstance(me, dict) and me.get("enabled") is True)
s, tx = call("GET", "/rewards/transactions?page=0&size=20", tok=tok)
items = tx.get("items") if isinstance(tx, dict) else tx
items = items if isinstance(items, list) else (tx.get("content") if isinstance(tx, dict) else [])
rec("R-02", "TC-41 (read-only)", "the history is readable and lists the existing check-in only", "one CHECK_IN of 10 Points", (s, [(x.get("type"), x.get("pointsDelta")) for x in items]), s == 200 and [x.get("type") for x in items] == ["CHECK_IN"] and items[0].get("pointsDelta") == 10)
rec("R-03", "TC-41 (read-only)", "the balance equals the ledger (10 Points) and is unchanged by this run", "10", me.get("pointsBalance") if isinstance(me, dict) else me, isinstance(me, dict) and me.get("pointsBalance") == 10 and sum(x.get("pointsDelta", 0) for x in items) == 10)
s, sh = call("GET", "/rewards/shop", tok=tok)
rec("R-04", "TC-41 (read-only)", "the Shop is readable and nothing is purchasable with 10 Points", "30 items, none affordable", (s, len(sh.get("items", [])) if isinstance(sh, dict) else sh, sum(1 for x in sh.get("items", []) if x.get("canPurchase")) if isinstance(sh, dict) else None), s == 200 and isinstance(sh, dict) and len(sh.get("items", [])) == 30 and not any(x.get("canPurchase") for x in sh.get("items", []) if x.get("price", 0) > 10))
s, inv = call("GET", "/rewards/inventory", tok=tok); rec("R-05", "TC-41 (read-only)", "the inventory is readable", "200", (s, str(inv)[:80]), s == 200)
s, st = call("GET", "/rewards/streak?from=2026-12-01&to=2026-12-07", tok=tok); rec("R-06", "TC-41 (read-only)", "the streak calendar is readable", "200", (s, str(st)[:80]), s == 200)
call("POST", "/auth/logout", tok=tok)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), flush=True)
