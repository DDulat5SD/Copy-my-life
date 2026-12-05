# Guest-level recheck on STAGING using the real endpoint paths (a non-existent routine id, so nothing can be changed even if a call were accepted).
import json, urllib.request, urllib.error, uuid

B = "https://copymylife-staging-staging.up.railway.app"


def call(m, p, body=None, mp=None):
    h = {"Accept": "application/json"}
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
        with urllib.request.urlopen(r, timeout=30) as x:
            return x.status
    except urllib.error.HTTPError as e:
        return e.code


rid = 99999999
mp = {"title": "x", "description": "x", "category": "Morning", "durationMinutes": "5", "isPublic": "true"}
tests = [
    ("US-03 PUT /users/me", "PUT", "/users/me", {"name": "x"}, None),
    ("US-27 GET /calendar-events", "GET", "/calendar-events?from=2026-12-01&to=2026-12-07", None, None),
    ("US-27 POST /calendar-events", "POST", "/calendar-events", {"routineId": rid, "day": "2026-12-06", "time": "09:00:00", "repeat": "NONE"}, None),
    ("US-08 POST /routines (multipart)", "POST", "/routines", None, mp),
    ("US-09 POST /routines/34/habits", "POST", "/routines/%d/habits" % rid, {"title": "x", "durationMinutes": 1}, None),
    ("US-09 DELETE /routines/34/routine-habits/1", "DELETE", "/routines/%d/routine-habits/1" % rid, None, None),
    ("US-13 POST /users/1/follow", "POST", "/users/1/follow", None, None),
    ("US-13 GET /users/me/followers", "GET", "/users/me/followers", None, None),
    ("US-15 POST /liked-routines/34", "POST", "/liked-routines/%d" % rid, None, None),
    ("US-15 POST /routine-comments/34", "POST", "/routine-comments/%d" % rid, {"text": "hi"}, None),
    ("US-17 POST /routines/34/copy", "POST", "/routines/%d/copy" % rid, None, None),
    ("US-20 POST /routine-runs/34/start", "POST", "/routine-runs/%d/start" % rid, None, None),
    ("US-20 GET /progress", "GET", "/progress", None, None),
    ("US-23 PUT /routines/34 (visibility)", "PUT", "/routines/%d" % rid, None, dict(mp, isPublic="false")),
    ("US-23 DELETE /routines/34", "DELETE", "/routines/%d" % rid, None, None),
    ("Rewards GET /rewards/shop", "GET", "/rewards/shop", None, None),
    ("Rewards POST purchase", "POST", "/rewards/shop/OCEAN_THEME/purchase", {}, None),
    ("Rewards POST check-in", "POST", "/rewards/check-in", {}, None),
]
out = {}
for name, m, p, b, mpart in tests:
    out[name] = call(m, p, b, mpart)
    print(name, "=>", out[name])
# the guest-readable ones
for name, p in (("GET /routine-comments/routine/34 (guest)", "/routine-comments/routine/%d" % rid), ("GET /routines/34 (guest)", "/routines/%d" % rid)):
    out[name] = call("GET", p)
    print(name, "=>", out[name])
json.dump(out, open(r"C:\Users\ASUS\CopyMyLife-audits\week13\staging-guest-recheck-2026-12-05.json", "w"), indent=1)
