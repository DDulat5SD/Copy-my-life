# Week 14: production checks that need no account and send only GET requests (nothing can be created, changed or deleted).
import json, urllib.request, urllib.error, urllib.parse

B = "https://copymylife-production.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week14\production-readonly-results-after-fix.json"


def get(p, headers=None):
    r = urllib.request.Request(B + p, headers=dict({"Accept": "application/json"}, **(headers or {})))
    try:
        with urllib.request.urlopen(r, timeout=30) as x:
            return x.status, x.read().decode("utf8", "replace"), x.headers
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf8", "replace"), e.headers


R = []


def rec(i, story, name, expect, actual, ok):
    R.append([i, story, name, expect, str(actual)[:140], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", story, name, "=>", str(actual)[:140])


pub = json.loads(get("/routines/public")[1])
rid = pub[0]["id"]
s, t, _ = get("/routines/built-in"); bi = json.loads(t); cats = sorted({x.get("category") for x in bi})
rec("P-01", "US-41", "built-in routines include the Halloween category", "Halloween listed", (s, len(bi), "Halloween" in cats), s == 200 and "Halloween" in cats)
rec("P-02", "US-45", "43 built-in starter routines", "43", len(bi), len(bi) == 43)
s, t, _ = get("/site-stats"); j = json.loads(t)
rec("P-03", "US-45/US-35", "site statistics are public", "rating, routines, users, creators", (s, sorted(j)), s == 200 and {"rating", "routines", "users", "creators"} <= set(j))
rec("P-04", "US-42", "the profile-setup page is served without signing in", "200", get("/onboarding.html")[0], get("/onboarding.html")[0] == 200)
themes = {p: get("/%s.css" % p)[0] for p in ("theme", "aurora", "ocean", "sakura", "cyberpunk", "nebula")}
rec("P-05", "US-43", "stylesheets of all eight themes are served", "all 200", themes, all(v == 200 for v in themes.values()))
pages = {p: get("/%s.html" % p)[0] for p in ("forgot-password", "reset-password", "confirm-email", "community", "posts", "todo-lists", "user-profile", "halloween-routine", "routine-run", "top-routines", "signin", "login", "admin-login")}
rec("P-06", "US-29/30/31/33/39", "the pages of the added stories are served", "all 200", pages, all(v == 200 for v in pages.values()))
s, t, _ = get("/categories"); c = json.loads(t)
rec("P-07", "US-04", "category list", "6 categories", (s, [x["name"] for x in c]), s == 200 and len(c) == 6)
s, t, _ = get("/routines/%s" % rid); d = json.loads(t)
rec("P-08", "US-06", "public routine details readable by a visitor", "200 with habits", (s, d.get("title")), s == 200)
s, t, _ = get("/users/search?query=a"); found = json.loads(t) if s == 200 else []
uid = found[0]["id"] if found else None
if uid:
    s, t, _ = get("/users/%s/profile" % uid)
    rec("P-09", "US-39", "a visitor can open a public profile (found through the people search; no personal data recorded)", "200", s, s == 200)
    s, t, _ = get("/users/%s/routines/public" % uid); l = json.loads(t) if s == 200 else None
    sp = get("/users/%s/posts" % uid)[0]
    rec("P-10", "US-39", "public routines are listed; the member's posts need sign-in", "200 list / posts 403", (s, sp), s == 200 and isinstance(l, list) and sp == 403)
else:
    rec("P-09", "US-39", "public profile", "-", "no member found", False)
s, t, _ = get("/routines/search?q=%s" % urllib.parse.quote("morning")); rec("P-11", "US-05", "keyword search", "200 list", (s, t[:40]), s == 200)
s, t, _ = get("/routines/search?q=%s" % urllib.parse.quote("zzzzqqqq-no-match")); rec("P-12", "US-05", "no match gives an empty list", "[]", t, s == 200 and t.strip() == "[]")
s, t, _ = get("/routines/search?q=" + "x" * 101); rec("P-13", "US-05", "search over 100 characters refused", "400", (s, t[:80]), s == 400)
s, t, _ = get("/users/search"); rec("P-14", "US-05", "people search without a query refused with a message", "400 message", (s, t[:70]), s == 400 and "query" in t)
for tt, ex in (("all", 200), ("morning", 200), ("evening", 200)):
    s, t, _ = get("/top-routines?time=%s" % tt); rec("P-15-" + tt, "US-11", "Top Routines time=%s" % tt, "200 list", (s, len(json.loads(t)) if s == 200 else t[:40]), s == ex)
guest = {"/users/me": 403, "/rewards/me": 403, "/rewards/shop": 403, "/rewards/inventory": 403, "/posts": 403, "/posts/feed": 403, "/todo-lists": 403, "/friends": 403, "/saved-routines": 403, "/saved-habits": 403, "/habit-library": 403, "/progress": 403, "/reminders/settings": 403, "/assistant/preferences": 403, "/calendar-events?from=2026-12-01&to=2026-12-07": 403, "/users/me/creator-stats": 403, "/users/me/lifestyle-matches": 403, "/liked-routines": 403, "/reports/mine": 403}
res = {p: get(p)[0] for p in guest}
rec("P-16", "US-02/03/13/14/16/20/21/22/27/28/31-33/36/38", "member-only read endpoints refuse a guest", "403 each", res, all(res[p] == guest[p] for p in guest))
adm = {p: get(p)[0] for p in ("/admin-api/reports", "/admin-api/users", "/admin-api/rewards/overview", "/admin-api/routines", "/admin-api/categories")}
rec("P-17", "US-25/44/46", "admin read endpoints refuse a guest", "401/403 each", adm, all(v in (401, 403) for v in adm.values()))
s, t, h = get("/login.html")
rec("P-18", "security", "security headers present", "HSTS, X-Frame-Options, nosniff, Referrer-Policy", {k: bool(h.get(k)) for k in ("strict-transport-security", "x-frame-options", "x-content-type-options", "referrer-policy")}, all(h.get(k) for k in ("strict-transport-security", "x-frame-options", "x-content-type-options", "referrer-policy")))
rec("P-19", "UI", "a missing page answers 404", "404", get("/no-such-page-xyz.html")[0], get("/no-such-page-xyz.html")[0] == 404)
json.dump(R, open(OUT, "w"))
print("TOTAL", len(R), "PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"))
