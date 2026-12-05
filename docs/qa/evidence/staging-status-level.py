# US-07-AC2 on STAGING: 10 completed activities, one after another (only one routine run can be active at a time), then the status must upgrade.
import json, time, secrets, urllib.request, urllib.error

B = "https://copymylife-staging-staging.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week14\staging-status-level-results.json"


def call(m, p, body=None, tok=None, mp=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    data = None
    if mp is not None:
        import uuid
        bd = "----s" + uuid.uuid4().hex
        h["Content-Type"] = "multipart/form-data; boundary=" + bd
        data = b"".join(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n' % (bd, k, v)).encode() for k, v in mp.items()) + ("--%s--\r\n" % bd).encode()
    elif body is not None:
        data = json.dumps(body).encode(); h["Content-Type"] = "application/json"
    r = urllib.request.Request(B + p, data=data, method=m, headers=h)
    try:
        with urllib.request.urlopen(r, timeout=60) as x:
            s, t = x.status, x.read().decode("utf8", "replace")
    except urllib.error.HTTPError as e:
        s, t = e.code, e.read().decode("utf8", "replace")
    try:
        return s, json.loads(t)
    except Exception:
        return s, t


pw = "Qa1!" + secrets.token_urlsafe(12); e = "qa-w14-level-%s@invalid.test" % time.strftime("%m%d%H%M%S")
call("POST", "/auth/register", {"name": "QA Level", "email": e, "password": pw})
tok = call("POST", "/auth/login", {"email": e, "password": pw})[1]["token"]
cat = call("GET", "/categories")[1][0]["name"]
before = call("GET", "/progress/status", tok=tok)[1]
done = 0
for n in range(10):
    rid = call("POST", "/routines", tok=tok, mp={"title": "QA level %d" % n, "description": "d", "category": cat, "durationMinutes": "1", "isPublic": "false"})[1]["id"]
    call("POST", "/routines/%s/habits" % rid, {"title": "L%d" % n, "description": "d", "durationMinutes": 1, "startTime": "%02d:00" % (n + 1), "repeatDays": ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"], "notes": "n"}, tok=tok)
    rh = call("GET", "/routines/%s/routine-habits" % rid, tok=tok)[1][0]["id"]
    s1, _ = call("POST", "/routine-runs/%s/start" % rid, tok=tok); s2, _ = call("POST", "/routine-runs/%s/routine-habits/%s/start" % (rid, rh), tok=tok)
    time.sleep(62)
    s3, _ = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh), tok=tok)
    done += 1 if s3 == 200 else 0
    print(n, s1, s2, s3, flush=True)
after = call("GET", "/progress/status", tok=tok)[1]
ok = done == 10 and isinstance(after, dict) and after.get("level") == 2
res = [["G-20", "US-07-AC2", "after 10 completed activities (one after another) the status is upgraded to the next level", "level 2 Builder", "(completed %d, before %s, after %s)" % (done, str(before)[:60], str(after)[:110]), "PASS" if ok else "FAIL"]]
json.dump(res, open(OUT, "w")); print(res, flush=True)
