"""Signed-in QA run for ONE dedicated QA account (Week 14 / Milestone 3).

Safety design
- Credentials are read from a file OUTSIDE the repository (KEY=VALUE lines: BASE, EMAIL, PASSWORD). They are never printed or stored.
- Everything created belongs to the QA account and is deleted at the end (routines, posts, to-do lists, library habits). The account itself stays:
  an account with activity cannot be deleted by its owner, an administrator must remove it afterwards.
- It never touches another member's data: no follow, no copy of someone else's routine, no rating or comment on someone else's content,
  no site rating (that would change a public statistic), no purchase, no account deletion, no admin call.
- Steps that change something other people could see are OFF unless explicitly allowed:
    --allow-public   makes one QA routine public for a few seconds (US-23 privacy, US-17 copy of an own public routine)
    --allow-rewards  claims the daily check-in of the QA account (+10 Points on that account only)
- It refuses to run against production unless --production is also given.

Usage:  python production-qa-signed-in.py <credentials-file> <results.json> [--production] [--allow-public] [--allow-rewards]
"""
import json, sys, time, uuid, urllib.request, urllib.error

if len(sys.argv) < 3:
    sys.exit(__doc__)
cred = dict(l.strip().split("=", 1) for l in open(sys.argv[1], encoding="utf-8") if "=" in l and not l.startswith("#"))
BASE = cred["BASE"].rstrip("/")
FLAGS = set(sys.argv[3:])
if "copymylife-production" in BASE and "--production" not in FLAGS:
    sys.exit("Refusing to run against production without --production")
OUT = sys.argv[2]


def call(m, p, body=None, tok=None, mp=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    data = None
    if mp is not None:
        bd = "----qa" + uuid.uuid4().hex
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
    R.append([i, tc, name, expect, str(actual)[:140], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", tc, name, "=>", str(actual)[:100])


def blocked(i, tc, name, why):
    R.append([i, tc, name, "-", why, "BLOCKED"])
    print(i, "BLOCKED", tc, name, "=>", why)


ids = lambda j: [x.get("id") for x in j] if isinstance(j, list) else []
s, j = call("POST", "/auth/login", {"email": cred["EMAIL"], "password": cred["PASSWORD"]})
rec("PQ-01", "TC-07", "sign in with the QA account", "200 and a token", s, s == 200 and isinstance(j, dict) and "token" in j)
if s != 200:
    json.dump(R, open(OUT, "w")); sys.exit("sign-in failed, nothing else was run")
tok = j["token"]
me = call("GET", "/users/me", tok=tok)[1]
cat = call("GET", "/categories")[1][0]["name"]
D7 = ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]
mine = {"routines": [], "posts": [], "lists": [], "habits": []}
stamp = time.strftime("%m%d%H%M%S")

s, j = call("PUT", "/users/me", {"name": me["name"], "username": me.get("username"), "profession": "QA tester", "bio": "QA Week14, safe to ignore", "interests": "testing", "goals": "verify"}, tok=tok)
rec("PQ-02", "TC-14", "edit the QA profile", "200", s, s == 200)
s, j = call("GET", "/users/me", tok=tok); rec("PQ-03", "TC-14", "profile read back after the save", "profession QA tester", j.get("profession") if isinstance(j, dict) else j, isinstance(j, dict) and j.get("profession") == "QA tester")
s, j = call("PUT", "/users/me", {"name": "", "bio": "x"}, tok=tok); rec("PQ-04", "TC-14", "an empty name is refused", "400", s, s == 400)

s, j = call("POST", "/routines", tok=tok, mp={"title": "QA Week14 safe to ignore %s" % stamp, "description": "QA", "category": cat, "durationMinutes": "2", "isPublic": "false"})
rec("PQ-05", "TC-26", "create a private routine", "200", s, s == 200 and isinstance(j, dict)); rid = j.get("id") if isinstance(j, dict) else None
if rid:
    mine["routines"].append(rid)
s, j = call("POST", "/routines", tok=tok, mp={"title": "", "description": "x", "category": cat, "durationMinutes": "2", "isPublic": "false"}); rec("PQ-06", "TC-27", "a blank title is refused", "400", s, s == 400)
for n in (1, 2):
    s, j = call("POST", "/routines/%s/habits" % rid, {"title": "QA step %d" % n, "description": "d", "durationMinutes": 1, "startTime": "08:0%d" % (n * 2 - 1), "repeatDays": D7, "notes": "n"}, tok=tok)
    rec("PQ-07.%d" % n, "TC-28", "add activity %d" % n, "200", s, s == 200)
rh = ids(call("GET", "/routines/%s/routine-habits" % rid, tok=tok)[1]); rec("PQ-08", "TC-28", "both activities are listed", "2", len(rh), len(rh) == 2)
s, j = call("PUT", "/routines/%s" % rid, tok=tok, mp={"title": "QA Week14 edited %s" % stamp, "description": "QA", "category": cat, "durationMinutes": "2", "isPublic": "false"}); rec("PQ-09", "TC-28", "edit the routine", "200", s, s == 200)
s, j = call("GET", "/routines/%s" % rid); rec("PQ-10", "TC-38", "a private routine is hidden from a visitor", "404", s, s == 404)

s, j = call("POST", "/routine-runs/%s/start" % rid, tok=tok); rec("PQ-11", "TC-36", "start the routine run", "200", s, s == 200)
call("POST", "/routine-runs/%s/routine-habits/%s/start" % (rid, rh[0]), tok=tok)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh[0]), tok=tok); rec("PQ-12", "TC-36", "completing before the duration is refused", "4xx", s, 400 <= s < 500)
time.sleep(63)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh[0]), tok=tok); rec("PQ-13", "TC-36", "complete after the duration", "200", s, s == 200)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/skip" % (rid, rh[1]), tok=tok); rec("PQ-14", "TC-36", "skip the second activity", "200", s, s == 200)
s, j = call("GET", "/routine-runs/%s" % rid, tok=tok); rec("PQ-15", "TC-36", "the run shows COMPLETED and SKIPPED", "both", str(j)[:100], "COMPLETED" in str(j) and "SKIPPED" in str(j))
d0 = time.strftime("%Y-%m-%d")
s, j = call("POST", "/calendar-events", {"routineId": rid, "day": d0, "time": "09:00:00", "repeat": "NONE"}, tok=tok); rec("PQ-16", "TC-16", "add a calendar event", "200", s, s == 200); ev = j.get("id") if isinstance(j, dict) else None
s, j = call("GET", "/calendar-events?from=%s&to=%s" % (d0, d0), tok=tok); rec("PQ-17", "TC-16", "the event is listed", "contains the routine", s, s == 200 and "QA Week14" in str(j))
if ev:
    call("DELETE", "/calendar-events/%s" % ev, tok=tok)
s, j = call("POST", "/liked-routines/%s" % rid, tok=tok); rec("PQ-18", "TC-32", "a member cannot like their own routine (product rule; a real like needs a second QA account)", "4xx with a reason", (s, str(j)[:70]), 400 <= s < 500)
s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA comment"}, tok=tok); rec("PQ-19", "TC-32", "comment on the QA routine (own content only)", "200", s, s == 200)
s, j = call("POST", "/routine-comments/%s" % rid, {"text": ""}, tok=tok); rec("PQ-20", "TC-32", "an empty comment is refused", "400", s, s == 400)

s, j = call("POST", "/posts", tok=tok, mp={"text": "QA Week14 post, safe to ignore", "isPublic": "false"}); rec("PQ-21", "US-31", "create a private post", "200", s, s == 200); mine["posts"].append(j.get("id") if isinstance(j, dict) else None)
s, j = call("POST", "/todo-lists", {"title": "QA Week14 list", "isPublic": False}, tok=tok); rec("PQ-22", "US-33", "create a private to-do list", "200", s, s == 200); mine["lists"].append(j.get("id") if isinstance(j, dict) else None)
s, j = call("POST", "/habit-library", {"title": "QA Week14 habit", "description": "d", "durationMinutes": 5}, tok=tok); rec("PQ-23", "US-36", "create a library habit", "200", s, s == 200); mine["habits"].append(j.get("id") if isinstance(j, dict) else None)
s, j = call("PUT", "/reminders/settings", {"enabled": True, "leadMinutes": 10}, tok=tok); rec("PQ-24", "US-22", "switch reminders on", "200", s, s == 200); call("PUT", "/reminders/settings", {"enabled": False}, tok=tok)
s, j = call("POST", "/assistant/parse", {"text": "Study for 1 hour at 6"}, tok=tok); rec("PQ-25", "US-38", "assistant quick fill (word patterns, no paid call)", "200", s, s == 200)
s, j = call("GET", "/progress", tok=tok); rec("PQ-26", "US-21", "progress readable", "200", s, s == 200)
s, j = call("GET", "/rewards/me", tok=tok); rec("PQ-27", "US-28", "Rewards state readable", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/rewards/shop", tok=tok); rec("PQ-28", "US-28", "Shop readable", "200 with items", (s, len(j.get("items", [])) if isinstance(j, dict) else j), s == 200)

if "--allow-public" in FLAGS and rid:
    call("PUT", "/routines/%s" % rid, tok=tok, mp={"title": "QA Week14 edited %s" % stamp, "description": "QA", "category": cat, "durationMinutes": "2", "isPublic": "true"})
    s, j = call("GET", "/routines/%s" % rid); rec("PQ-29", "TC-38", "made public: a visitor can open it", "200", s, s == 200)
    s, j = call("POST", "/routines/%s/copy" % rid, tok=tok); rec("PQ-30", "TC-34", "copy the QA routine (own public routine only)", "200 and a new id", (s, j.get("id") if isinstance(j, dict) else j), s == 200 and isinstance(j, dict)); mine["routines"].append(j.get("id") if isinstance(j, dict) else None)
    call("PUT", "/routines/%s" % rid, tok=tok, mp={"title": "QA Week14 edited %s" % stamp, "description": "QA", "category": cat, "durationMinutes": "2", "isPublic": "false"})
    s, j = call("GET", "/routines/%s" % rid); rec("PQ-31", "TC-38", "made private again: hidden from a visitor", "404", s, s == 404)
else:
    blocked("PQ-29", "TC-38/TC-34", "make public, copy, make private again", "needs --allow-public (a QA routine is public for a few seconds)")
if "--allow-rewards" in FLAGS:
    s, j = call("POST", "/rewards/check-in", {}, tok=tok); rec("PQ-32", "TC-41", "daily check-in (Points added when Rewards are on; answers enabled=false when they are off)", "granted true, or enabled false", (s, str(j)[:80]), s == 200 and isinstance(j, dict) and (j.get("granted") is True or j.get("enabled") is False))
    s, j = call("POST", "/rewards/check-in", {}, tok=tok); rec("PQ-33", "TC-41", "a second check-in the same day adds nothing", "granted false", (s, str(j)[:80]), (s == 200 and isinstance(j, dict) and j.get("granted") is False) or s >= 400)
else:
    blocked("PQ-32", "TC-41", "daily check-in", "needs --allow-rewards (changes the QA account's Points)")
blocked("PQ-34", "TC-30/TC-34/TC-32", "follow, copy or comment on ANOTHER member's content", "would affect a real member; needs a second QA account")
blocked("PQ-35", "TC-41", "buy a Shop item", "needs Points beyond a new account's; payment-like; needs explicit authorization or an admin grant")
blocked("PQ-36", "US-29/30", "password reset and e-mail change end to end", "needs a mailbox controlled by the project owner")

# cleanup: only what this run created
for r_ in mine["routines"]:
    if r_:
        call("DELETE", "/routines/%s" % r_, tok=tok)
for p_ in mine["posts"]:
    if p_:
        call("DELETE", "/posts/%s" % p_, tok=tok)
for l_ in mine["lists"]:
    if l_:
        call("DELETE", "/todo-lists/%s" % l_, tok=tok)
for h_ in mine["habits"]:
    if h_:
        call("DELETE", "/habit-library/%s" % h_, tok=tok)
s, j = call("POST", "/auth/logout", tok=tok); rec("PQ-37", "TC-13", "sign out", "200/204", s, s in (200, 204))
s, j = call("GET", "/users/me", tok=tok); rec("PQ-38", "TC-13", "the token is refused after sign-out", "403", s, s == 403)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), "BLOCKED", sum(1 for x in R if x[5] == "BLOCKED"))
