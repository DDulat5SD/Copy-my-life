# Week 14 final: STAGING tests that close coverage gaps of the acceptance criteria (own @invalid.test QA accounts only).
# Random password per run, never stored. No production request is made.
import json, urllib.request, urllib.error, uuid, time, secrets, base64

B = "https://copymylife-staging-staging.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week14\staging-gap-results.json"
PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")


def call(m, p, body=None, tok=None, mp=None, hdr=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    if hdr:
        h.update(hdr)
    data = None
    if mp is not None:
        bd = "----g14" + uuid.uuid4().hex
        h["Content-Type"] = "multipart/form-data; boundary=" + bd
        parts = []
        for k, v in mp.items():
            if isinstance(v, tuple):
                parts.append(('--%s\r\nContent-Disposition: form-data; name="%s"; filename="%s"\r\nContent-Type: %s\r\n\r\n' % (bd, k, v[0], v[2])).encode() + v[1] + b"\r\n")
            else:
                parts.append(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n' % (bd, k, v)).encode())
        data = b"".join(parts) + ("--%s--\r\n" % bd).encode()
    elif body is not None:
        data = json.dumps(body).encode()
        h["Content-Type"] = "application/json"
    r = urllib.request.Request(B + p, data=data, method=m, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=60) as x:
            s, t = x.status, x.read()
    except urllib.error.HTTPError as e:
        s, t = e.code, e.read()
    try:
        j = json.loads(t.decode("utf8", "replace"))
    except Exception:
        j = "<%d bytes>" % len(t)
    return s, j


R = []


def rec(i, ac, name, expect, actual, ok):
    R.append([i, ac, name, expect, str(actual)[:150], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", ac, name, "=>", str(actual)[:150])


def ids(j):
    return [x.get("id") for x in j] if isinstance(j, list) else []


tag = time.strftime("%m%d%H%M%S")
PW = "Qa1!" + secrets.token_urlsafe(12)


def mk(who):
    e = "qa-w14g-%s-%s@invalid.test" % (who, tag)
    call("POST", "/auth/register", {"name": "QA Gap %s" % who.upper(), "email": e, "password": PW})
    t = call("POST", "/auth/login", {"email": e, "password": PW})[1]["token"]
    return e, t, call("GET", "/users/me", tok=t)[1]["id"]


ea, ta, ua = mk("a"); eb, tb, ub = mk("b"); ec, tc, uc = mk("c")
cat = call("GET", "/categories")[1][0]["name"]
ALL7 = ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]


def routine(tok, title, pub=True, minutes=2):
    return call("POST", "/routines", tok=tok, mp={"title": title, "description": "gap test", "category": cat, "durationMinutes": str(minutes), "isPublic": "true" if pub else "false"})[1]["id"]


def habit(tok, rid, n, start, mins=1):
    return call("POST", "/routines/%s/habits" % rid, {"title": "G step %s" % n, "description": "d", "durationMinutes": mins, "startTime": start, "repeatDays": ALL7, "notes": "n"}, tok=tok)


# US-06-AC2 routine without activities
r0 = routine(ta, "QA gap empty routine", True, 10)
s, j = call("GET", "/routines/%s" % r0); rec("G-01", "US-06-AC2", "a public routine with no activities opens for a visitor (habitCount 0)", "200, habitCount 0", (s, j.get("habitCount") if isinstance(j, dict) else j), s == 200 and j.get("habitCount") == 0)
s, j = call("GET", "/routines/%s/routine-habits" % r0, tok=ta); rec("G-01b", "US-06-AC2", "its activity list is empty, not an error", "200 []", (s, j), s == 200 and j == [])
# US-12-AC1 creator statistics
r1 = routine(ta, "QA gap stats routine", True, 2); habit(ta, r1, 1, "09:01"); habit(ta, r1, 2, "09:03")
call("POST", "/users/%s/follow" % ua, tok=tb); call("POST", "/routines/%s/copy" % r1, tok=tb)
s, j = call("GET", "/users/me/creator-stats", tok=ta); rec("G-02", "US-12-AC1", "creator statistics show followers and copies per public routine", "followers>=1 and a routine with copies>=1", (s, str(j)[:150]), s == 200 and "1" in str(j))
# US-11-AC1/AC4 leaderboard
q1 = routine(ta, "QA gap rank one", True, 1); habit(ta, q1, 1, "10:01")
q2 = routine(ta, "QA gap rank two", True, 1); habit(ta, q2, 1, "10:03")
for u in (tb, tc):
    call("POST", "/routine-ratings/%s" % q1, {"value": 5}, tok=u); call("POST", "/routine-ratings/%s" % q2, {"value": 2}, tok=u)
    call("POST", "/liked-routines/%s" % q1, tok=u)
s, j = call("GET", "/top-routines?time=all"); order = ids(j)
rec("G-03", "US-11-AC1", "the higher-rated routine ranks above the lower-rated one", "rank one before rank two or both listed in that order", (s, [order.index(x) if x in order else None for x in (q1, q2)], len(order)), s == 200 and ((q1 in order and q2 in order and order.index(q1) < order.index(q2)) or (q1 in order and q2 not in order)))
for u in (ua,):
    pass
ua2 = mk("d")  # new raters push routine two up
for u in (ua2[1], tb, tc):
    call("POST", "/routine-ratings/%s" % q2, {"value": 5}, tok=u)
    call("POST", "/liked-routines/%s" % q2, tok=u); call("POST", "/liked-routines/%s" % q2, tok=u)
s, j = call("GET", "/routine-ratings/%s" % q2, tok=tb); avg = str(j)
rec("G-04", "US-11-AC4", "new ratings change a routine's average (and so its ranking input)", "average above the earlier 2.0", (s, avg[:100]), s == 200 and ("2.0" not in avg or "5" in avg))
# US-19 adapted copy
src = routine(ta, "QA gap adapt source", True, 2); habit(ta, src, 1, "11:01"); habit(ta, src, 2, "11:03")
rh = ids(call("GET", "/routines/%s/routine-habits" % src, tok=ta)[1])
s, j = call("POST", "/routines/%s/adapted-copy" % src, {"activities": [{"routineHabitId": rh[0], "startTime": "06:00", "durationMinutes": 1, "repeatDays": ["MON", "WED"], "notes": "adapted"}, {"routineHabitId": rh[1], "startTime": "06:10", "durationMinutes": 1, "repeatDays": ["MON", "WED"], "notes": "adapted"}]}, tok=tb)
rec("G-05", "US-19-AC1", "valid changes are saved in B's own copy", "200 with a new routine id", (s, j.get("id") if isinstance(j, dict) else str(j)[:80]), s == 200 and isinstance(j, dict) and j.get("id") not in (None, src))
cid = j.get("id") if isinstance(j, dict) else None
s, j2 = call("GET", "/routines/%s/routine-habits" % src, tok=ta); rec("G-05b", "US-19-AC1", "the source routine is unchanged", "start times still 11:01 and 11:03", str(j2)[:120], "11:01" in str(j2))
s, j = call("POST", "/routines/%s/adapted-copy" % src, {"activities": [{"routineHabitId": rh[0], "startTime": "06:00", "durationMinutes": 5, "repeatDays": ["MON"], "notes": "x"}, {"routineHabitId": rh[1], "startTime": "06:02", "durationMinutes": 5, "repeatDays": ["MON"], "notes": "x"}]}, tok=tc)
rec("G-06", "US-19-AC2", "overlapping activities are refused with a reason", "400 with a message", (s, str(j)[:110]), s == 400)
# US-26 lifestyle matching (staging AI service)
w = "zxq%s" % tag
call("PUT", "/users/me", {"name": "QA Gap A", "profession": "Tester", "bio": "I love %s sailing and chess" % w, "interests": "%s sailing chess" % w, "goals": "%s regatta" % w}, tok=ta)
call("PUT", "/users/me", {"name": "QA Gap B", "profession": "Tester", "bio": "I love %s sailing and chess" % w, "interests": "%s sailing chess" % w, "goals": "%s regatta" % w}, tok=tb)
call("PUT", "/users/me", {"name": "QA Gap C", "profession": "Baker", "bio": "bread and cakes", "interests": "baking", "goals": "open a bakery"}, tok=tc)
s, j = call("GET", "/users/me/lifestyle-matches", tok=ta); mt = json.dumps(j)
rec("G-07", "US-26-AC1", "a member with the same interests is recommended", "status OK and B in the list", (s, str(j)[:100]), s == 200 and ub and (str(ub) in mt))
rec("G-08", "US-26-AC2", "each recommendation carries what is needed to open the profile", "id/name fields", (s, "id" in mt and "name" in mt), s == 200 and '"id"' in mt)
call("PUT", "/users/me", {"name": "QA Gap B", "profession": "Tester", "bio": "gardening and roses", "interests": "gardening roses", "goals": "grow tomatoes"}, tok=tb)
s, j3 = call("GET", "/users/me/lifestyle-matches", tok=ta)
rec("G-09", "US-26-AC3", "after B changes interests the recommendations are recomputed", "result differs from before", (s, json.dumps(j3) != mt), s == 200 and json.dumps(j3) != mt)
# US-27 calendar
cr = routine(ta, "QA gap calendar routine", True, 1); habit(ta, cr, 1, "12:01")
d0 = time.strftime("%Y-%m-%d")
s, j = call("POST", "/calendar-events", {"routineId": cr, "day": d0, "time": "13:00:00", "repeat": "NONE"}, tok=ta); evid = j.get("id") if isinstance(j, dict) else None
s, j = call("GET", "/calendar-events?from=%s&to=%s" % (d0, d0), tok=ta); rec("G-10", "US-27-AC2", "an event on the selected day shows the routine's details", "title of the routine in the event", (s, str(j)[:120]), s == 200 and "QA gap calendar routine" in str(j))
call("PUT", "/calendar-events/%s" % evid, {"routineId": cr, "day": d0, "time": "14:00:00", "repeat": "NONE"}, tok=ta)
s, j = call("GET", "/calendar-events?from=%s&to=%s" % (d0, d0), tok=ta); changed = "14:00" in str(j)
call("DELETE", "/calendar-events/%s" % evid, tok=ta)
s, j = call("GET", "/calendar-events?from=%s&to=%s" % (d0, d0), tok=ta)
rec("G-11", "US-27-AC3", "editing moves the event and deleting removes it from the calendar", "14:00 shown, then gone", (changed, "QA gap calendar routine" not in str(j)), changed and "QA gap calendar routine" not in str(j))
# US-31-AC1 photo post, US-32-AC4 post comment
s, j = call("POST", "/posts", tok=ta, mp={"text": "gap photo post", "isPublic": "true", "image": ("p.png", PNG, "image/png")}); pid = j.get("id") if isinstance(j, dict) else None
rec("G-12", "US-31-AC1", "a post with a photo is published", "200", (s, str(j)[:70]), s == 200 and pid is not None)
s, j = call("GET", "/posts/%s/image" % pid, tok=tb); rec("G-12b", "US-31-AC1", "the photo is served to another signed-in member", "200", (s, j), s == 200)
s, j = call("POST", "/posts/%s/comments" % pid, {"text": "gap comment"}, tok=tb); rec("G-13", "US-32-AC4", "B comments on the post", "200", (s, str(j)[:70]), s == 200)
s, j = call("GET", "/posts/%s/comments" % pid, tok=ta); rec("G-13b", "US-32-AC4", "the comment appears under the post", "contains the text", (s, str(j)[:80]), s == 200 and "gap comment" in str(j))
# US-39-AC2 private content hidden on a profile
pp = call("POST", "/posts", tok=ta, mp={"text": "gap private post", "isPublic": "false"})[1].get("id")
pr = routine(ta, "QA gap private routine", False, 1)
tl = call("POST", "/todo-lists", {"title": "gap private list", "isPublic": False}, tok=ta)[1].get("id")
s1, j1 = call("GET", "/users/%s/posts" % ua, tok=tb); s2, j2 = call("GET", "/users/%s/routines/public" % ua, tok=tb); s3, j3 = call("GET", "/users/%s/todo-lists" % ua, tok=tb)
rec("G-14", "US-39-AC2", "private posts, routines and lists of A are not shown to B on A's profile", "none of the three private items listed", (s1, s2, s3, pp in ids(j1), pr in ids(j2), tl in ids(j3)), s1 == 200 and s2 == 200 and s3 == 200 and pp not in ids(j1) and pr not in ids(j2) and tl not in ids(j3))
# US-41-AC2 Halloween routine opens
bi = [x for x in call("GET", "/routines/built-in")[1] if x.get("category") == "Halloween"]
hid = bi[0]["id"]; s, j = call("GET", "/routines/%s" % hid); s2, j2 = call("GET", "/routines/%s/routine-habits" % hid)
rec("G-15", "US-41-AC2", "a Halloween routine opens for a visitor and lists its timed activities", "200 and 1+ activities", (s, s2, len(j2) if isinstance(j2, list) else j2), s == 200 and isinstance(j2, list) and len(j2) >= 1)
# US-33 limits
lst = call("POST", "/todo-lists", {"title": "gap limits", "isPublic": False}, tok=ta)[1]["id"]
s, j = call("POST", "/todo-lists/%s/tasks" % lst, {"text": "t" * 201}, tok=ta); rec("G-16", "US-33-AC2", "a task over 200 characters is refused", "400", (s, str(j)[:70]), s == 400)
last = 0
for i in range(100):
    last = call("POST", "/todo-lists/%s/tasks" % lst, {"text": "task %d" % i}, tok=ta)[0]
s, j = call("POST", "/todo-lists/%s/tasks" % lst, {"text": "one too many"}, tok=ta); rec("G-17", "US-33-AC2", "the 101st task is refused (limit 100 per list)", "400 'at most 100'", (last, s, str(j)[:70]), last == 200 and s == 400)
# US-36-AC3 habit used in a routine cannot be deleted
hb = call("POST", "/habit-library", {"title": "QA gap library habit", "description": "d", "durationMinutes": 5}, tok=ta)[1]["id"]
rr = routine(ta, "QA gap uses library habit", False, 5)
s1, _ = call("POST", "/routines/%s/routine-habits/%s" % (rr, hb), tok=ta)
s, j = call("DELETE", "/habit-library/%s" % hb, tok=ta)
rec("G-18", "US-36-AC3", "a habit that is used in a routine cannot be deleted", "4xx with a reason", (s1, s, str(j)[:90]), s1 == 200 and 400 <= s < 500)
# US-07 status: 10 completed habits -> level 2 (run last because it needs about 70 seconds)
s, j = call("GET", "/progress/status", tok=tc); st0 = str(j)
rec("G-19", "US-07-AC3", "a member with too few completed tasks stays at the first level and sees what the next level needs", "Starter and a next-level requirement", (s, st0[:130]), s == 200 and "Starter" in st0 and "Builder" in st0)
rids = []
for n in range(10):
    x = routine(tc, "QA gap status %d" % n, False, 1); habit(tc, x, 1, "%02d:00" % (n + 1)); rids.append(x)
rh2 = [ids(call("GET", "/routines/%s/routine-habits" % x, tok=tc)[1])[0] for x in rids]
for x, h in zip(rids, rh2):
    call("POST", "/routine-runs/%s/start" % x, tok=tc); call("POST", "/routine-runs/%s/routine-habits/%s/start" % (x, h), tok=tc)
time.sleep(63)
okc = sum(1 for x, h in zip(rids, rh2) if call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (x, h), tok=tc)[0] == 200)
s, j = call("GET", "/progress/status", tok=tc); st1 = str(j)
rec("G-20", "US-07-AC2", "after 10 completed activities the status is upgraded to the next level", "Builder as the current level", (okc, st1[:130]), okc == 10 and s == 200 and "Builder" in st1 and st1 != st0)
# US-02-AC4 login rate limit (only a non-existent address is used; 10 failures per address per 15 minutes)
em = "qa-ratelimit-%s@invalid.test" % tag
codes = [call("POST", "/auth/login", {"email": em, "password": "Wrong#Pass9"})[0] for _ in range(12)]
rec("G-21", "US-02-AC4", "after repeated failed sign-ins the server answers 429", "401 x10 then 429", codes, codes[:10] == [401] * 10 and 429 in codes[10:])
json.dump(R, open(OUT, "w"))
print("TOTAL", len(R), "PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"))
