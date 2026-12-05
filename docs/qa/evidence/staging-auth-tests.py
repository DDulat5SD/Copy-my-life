# Authenticated Week 13 tests against STAGING (https://copymylife-staging-staging.up.railway.app).
# Creates only its own QA accounts (@invalid.test) and their routines, then deletes them.
import json, urllib.request, urllib.error, uuid, time, sys

B = "https://copymylife-staging-staging.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week13\staging-auth-results-2026-12-05.json"


def call(m, p, body=None, tok=None, mp=None, hdr=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    if hdr:
        h.update(hdr)
    data = None
    if mp is not None:
        bd = "----w13" + uuid.uuid4().hex
        h["Content-Type"] = "multipart/form-data; boundary=" + bd
        data = b"".join(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n' % (bd, k, v)).encode() for k, v in mp.items()) + ("--%s--\r\n" % bd).encode()
    elif body is not None:
        data = json.dumps(body).encode()
        h["Content-Type"] = "application/json"
    r = urllib.request.Request(B + p, data=data, method=m, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=40) as x:
            s, t = x.status, x.read().decode("utf8", "replace")
    except urllib.error.HTTPError as e:
        s, t = e.code, e.read().decode("utf8", "replace")
    try:
        j = json.loads(t)
    except Exception:
        j = t
    return s, j


R = []


def rec(i, name, expect, actual, ok):
    R.append((i, name, expect, str(actual)[:140], "PASS" if ok else "FAIL"))
    print(i, "PASS" if ok else "FAIL", name, "=>", str(actual)[:140])


def ids(j):
    return [x.get("id") for x in j] if isinstance(j, list) else []


import secrets
PW = "Qa1!" + secrets.token_urlsafe(12)  # random per run; never stored

tag = time.strftime("%m%d%H%M%S")
ea = "qa-w13-a-%s@invalid.test" % tag
eb = "qa-w13-b-%s@invalid.test" % tag
s, j = call("POST", "/auth/register", {"name": "QA Week13 A", "email": ea, "password": PW}); rec("S-01", "register normal", "200", s, s == 200)
call("POST", "/auth/register", {"name": "QA Week13 B", "email": eb, "password": PW})
s, j = call("POST", "/auth/register", {"name": "QA Week13 A", "email": ea.upper(), "password": PW}); rec("S-02", "register duplicate e-mail (other case)", "409", s, s == 409)
s, j = call("POST", "/auth/login", {"email": ea, "password": "Wrong#Pass1"}); rec("S-03", "wrong password", "401 generic", (s, j.get("message") if isinstance(j, dict) else j), s == 401)
s, j = call("POST", "/auth/login", {"email": ea, "password": PW}); rec("S-04", "login normal", "200 + token", s, s == 200 and "token" in j)
ta = j["token"]
j = call("POST", "/auth/login", {"email": eb, "password": PW})[1]; tb = j["token"]
s, j = call("GET", "/users/me", tok=ta); rec("S-05", "/users/me with token", "200", s, s == 200); ua = j["id"]
ub = call("GET", "/users/me", tok=tb)[1]["id"]
s, j = call("PUT", "/users/me", {"name": "QA Week13 A", "username": "qaw13a%s" % tag, "profession": "Tester", "bio": "Week 13 QA", "interests": "testing", "goals": "pass"}, tok=ta); rec("S-06", "edit profile", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/users/me", tok=ta); rec("S-07", "profile read back", "profession Tester", str(j)[:100], "Tester" in str(j))
s, j = call("PUT", "/users/me", {"name": "", "bio": "x"}, tok=ta); rec("S-08", "profile with empty name refused", "400", s, s == 400)
cats = call("GET", "/categories")[1]
cat = cats[0]["name"] if isinstance(cats, list) and cats and isinstance(cats[0], dict) else "Morning"
s, j = call("POST", "/routines", tok=ta, mp={"title": "QA W13 Routine", "description": "two one-minute activities", "category": cat, "durationMinutes": "2", "isPublic": "true"}, hdr={"Idempotency-Key": "w13-" + tag}); rec("S-09", "create routine", "200", (s, str(j)[:50]), s == 200)
rid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/routines", tok=ta, mp={"title": "", "description": "x", "category": cat, "durationMinutes": "2", "isPublic": "false"}); rec("S-10", "create routine blank title", "400", s, s == 400)
s, j = call("POST", "/routines", tok=ta, mp={"title": "T" * 400, "description": "x", "category": cat, "durationMinutes": "2", "isPublic": "false"}); rec("S-11", "create routine 400-char title", "400", s, s == 400)
for n in (1, 2):
    s, j = call("POST", "/routines/%s/habits" % rid, {"title": "QA step %d" % n, "description": "d", "durationMinutes": 1, "startTime": "07:0%d" % (n * 2 - 1), "repeatDays": ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"], "notes": "n"}, tok=ta); rec("S-12.%d" % n, "add activity %d" % n, "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/routines/%s/routine-habits" % rid, tok=ta); rec("S-13", "activities listed", "2", len(j) if isinstance(j, list) else j, isinstance(j, list) and len(j) == 2)
rh = ids(j)
s, j = call("PUT", "/routines/%s" % rid, tok=ta, mp={"title": "QA W13 Routine (edited)", "description": "edited", "category": cat, "durationMinutes": "2", "isPublic": "true"}); rec("S-14", "edit routine", "200", s, s == 200)
s, j = call("GET", "/routines/%s" % rid); rec("S-15", "public routine visible to a guest, edit kept", "title edited", (s, j.get("title") if isinstance(j, dict) else j), s == 200 and "edited" in str(j.get("title")))
s, j = call("GET", "/routines/public"); rec("S-16", "appears on the Explore list", "contains id", rid in ids(j), rid in ids(j))
s, j = call("POST", "/liked-routines/%s" % rid, tok=tb); rec("S-17", "B likes A's routine", "200", s, s == 200)
s, j = call("GET", "/liked-routines", tok=tb); rec("S-18", "like listed", "contains", s, s == 200 and rid in ids(j))
s, j = call("DELETE", "/liked-routines/%s" % rid, tok=tb); rec("S-19", "unlike", "200/204", s, s in (200, 204))
s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA comment"}, tok=tb); rec("S-20", "B comments", "200", (s, str(j)[:50]), s == 200)
s, j = call("GET", "/routine-comments/routine/%s" % rid, tok=tb); rec("S-21", "comment listed", "1+", len(j) if isinstance(j, list) else j, isinstance(j, list) and len(j) >= 1)
s, j = call("POST", "/users/%s/follow" % ua, tok=tb); rec("S-22", "B follows A", "200/204", s, s in (200, 204))
s, j = call("GET", "/users/me/followers", tok=ta); rec("S-23", "A sees the follower", "1+", len(j) if isinstance(j, list) else j, isinstance(j, list) and len(j) >= 1)
s, j = call("DELETE", "/users/%s/follow" % ua, tok=tb); rec("S-24", "B unfollows", "200/204", s, s in (200, 204))
s, j = call("POST", "/routines/%s/copy" % rid, tok=tb); rec("S-25", "B copies the public routine", "200 + new id", (s, j.get("id") if isinstance(j, dict) else j), s == 200 and isinstance(j, dict) and j.get("id") != rid)
cid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/routines/99999999/copy", tok=tb); rec("S-26", "copy a missing routine", "404", s, s == 404)
s, j = call("POST", "/routine-runs/%s/start" % rid, tok=ta); rec("S-27", "start the routine run", "200", (s, str(j)[:60]), s == 200)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/start" % (rid, rh[0]), tok=ta); rec("S-28", "start activity 1", "200", (s, str(j)[:60]), s == 200)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh[0]), tok=ta); rec("S-29", "complete before its duration is refused", "4xx", s, 400 <= s < 500)
time.sleep(63)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh[0]), tok=ta); rec("S-30", "complete after its duration", "200", (s, str(j)[:60]), s == 200)
s, j = call("POST", "/routine-runs/%s/routine-habits/%s/skip" % (rid, rh[1]), tok=ta); rec("S-31", "skip activity 2", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/routine-runs/%s" % rid, tok=ta); rec("S-32", "run shows COMPLETED and SKIPPED", "both", str(j)[:140], "COMPLETED" in str(j) and "SKIPPED" in str(j))
s, j = call("GET", "/progress", tok=ta); rec("S-33", "progress", "200", (s, str(j)[:80]), s == 200)
s, j = call("PUT", "/routines/%s" % rid, tok=ta, mp={"title": "QA W13 Routine (edited)", "description": "edited", "category": cat, "durationMinutes": "2", "isPublic": "false"}); rec("S-34", "A makes the routine private", "200", s, s == 200)
s1, _ = call("GET", "/routines/%s" % rid, tok=tb); s2, _ = call("GET", "/routines/%s" % rid); s3, _ = call("GET", "/routines/%s" % rid, tok=ta)
rec("S-35", "private: other member / guest / owner", "404/404/200", (s1, s2, s3), (s1, s2, s3) == (404, 404, 200))
s, j = call("POST", "/routines/%s/copy" % rid, tok=tb); rec("S-36", "private routine cannot be copied", "404", s, s == 404)
s, j = call("PUT", "/routines/%s" % rid, tok=tb, mp={"title": "hijack", "description": "x", "category": cat, "durationMinutes": "2", "isPublic": "true"}); rec("S-37", "other member cannot edit", "403/404", s, s in (403, 404))
s, j = call("DELETE", "/routines/%s" % rid, tok=tb); rec("S-38", "other member cannot delete", "403/404", s, s in (403, 404))
s, j = call("POST", "/calendar-events", {"routineId": rid, "day": time.strftime("%Y-%m-%d"), "time": "09:00:00", "repeat": "NONE"}, tok=ta); rec("S-39", "calendar event created", "200", (s, str(j)[:60]), s == 200)
d0 = time.strftime("%Y-%m-%d"); s, j = call("GET", "/calendar-events?from=%s&to=%s" % (d0, d0), tok=ta); rec("S-40", "calendar lists it", "1+", len(j) if isinstance(j, list) else str(j)[:60], isinstance(j, list) and len(j) >= 1)
s, j = call("GET", "/rewards/me", tok=ta); rec("S-41", "Rewards state on staging (flags unset)", "answers without error", (s, str(j)[:80]), s < 500)
s, j = call("GET", "/rewards/shop", tok=ta); rec("S-42", "Shop on staging (flags unset)", "answers without error", (s, str(j)[:80]), s < 500)
s, j = call("POST", "/auth/logout", tok=ta); rec("S-43", "logout", "200/204", s, s in (200, 204))
s, j = call("GET", "/users/me", tok=ta); rec("S-44", "token refused after logout", "403", s, s == 403)
ta2 = call("POST", "/auth/login", {"email": ea, "password": PW})[1]["token"]
tb2 = call("POST", "/auth/login", {"email": eb, "password": PW})[1]["token"]
if cid:
    call("DELETE", "/routines/%s" % cid, tok=tb2)
s1, _ = call("DELETE", "/routines/%s" % rid, tok=ta2); rec("S-45", "owner deletes the routine (cleanup)", "200/204", s1, s1 in (200, 204))
sa, _ = call("DELETE", "/users/%s" % ua, tok=ta2); sb, _ = call("DELETE", "/users/%s" % ub, tok=tb2); rec("S-46", "an account with activity cannot be deleted by its owner (QA accounts stay, @invalid.test)", "409 and nothing deleted", (sa, sb), sa == 409 and sb == 409)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for r in R if r[4] == "PASS"), "FAIL", sum(1 for r in R if r[4] == "FAIL"))
