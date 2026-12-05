# Week 14: read-only guest checks on STAGING that complete staging-week14-tests.py (appends to its results file).
import json, urllib.request, urllib.error

B = "https://copymylife-staging-staging.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week13\staging-week14-results.json"


def get(p, method="GET"):
    r = urllib.request.Request(B + p, method=method, headers={"Accept": "application/json"})
    try:
        with urllib.request.urlopen(r, timeout=30) as x:
            return x.status, x.read().decode("utf8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf8", "replace")


R = json.load(open(OUT))
R = [x for x in R if not x[0] in ("N-91", "N-92", "N-93", "N-94", "N-95", "N-96")]


def rec(i, story, name, expect, actual, ok):
    R.append([i, story, name, expect, str(actual)[:150], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", story, name, "=>", str(actual)[:150])


s, t = get("/routines/built-in"); d = json.loads(t)
cats = sorted(set(x.get("category") for x in d))
rec("N-91", "US-41", "built-in routines include the Halloween category", "Halloween listed", (s, len(d), "Halloween" in cats), s == 200 and "Halloween" in cats)
s, _ = get("/onboarding.html"); rec("N-92", "US-42", "the setup page is served without signing in", "200", s, s == 200)
themes = {p: get("/" + p + ".css")[0] for p in ("theme", "aurora", "ocean", "sakura", "cyberpunk", "nebula")}
rec("N-93", "US-43", "the stylesheets of all eight themes are served (theme.css holds Original, Autumn, Dark)", "all 200", themes, all(v == 200 for v in themes.values()))
a = [get("/admin-api/rewards/overview")[0], get("/admin-api/users")[0], get("/admin-api/users/999999999/ban", "PUT")[0]]
rec("N-94", "US-44/46", "admin Rewards and user APIs refuse a guest", "401/403", a, all(v in (401, 403) for v in a))
s, t = get("/site-stats"); j = json.loads(t)
rec("N-95", "US-45", "site statistics are public", "200 with rating, routines, users, creators", (s, sorted(j)), s == 200 and {"rating", "routines", "users", "creators"} <= set(j))
rec("N-96", "US-45", "43 built-in starter routines exist", "43", len(d), len(d) == 43)
json.dump(R, open(OUT, "w"))
print("TOTAL", len(R), "PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"))
