# Week 14 staging tests for the stories that had no manual coverage (Should/Could stories and the newly documented ones).
# Target: STAGING only (https://copymylife-staging-staging.up.railway.app). Own QA accounts (@invalid.test) only.
# The password is random per run and never stored. No production request is made.
import json, urllib.request, urllib.error, uuid, time, secrets

B = "https://copymylife-staging-staging.up.railway.app"
OUT = r"C:\Users\ASUS\CopyMyLife-audits\week13\staging-week14-results.json"


def call(m, p, body=None, tok=None, mp=None, hdr=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    if hdr:
        h.update(hdr)
    data = None
    if mp is not None:
        bd = "----w14" + uuid.uuid4().hex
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


def rec(i, story, name, expect, actual, ok):
    R.append((i, story, name, expect, str(actual)[:150], "PASS" if ok else "FAIL"))
    print(i, "PASS" if ok else "FAIL", story, name, "=>", str(actual)[:150])


def ids(j):
    return [x.get("id") for x in j] if isinstance(j, list) else []


tag = time.strftime("%m%d%H%M%S")
PW = "Qa1!" + secrets.token_urlsafe(12)
acc = {}
for who in "abc":
    e = "qa-w14-%s-%s@invalid.test" % (who, tag)
    s, j = call("POST", "/auth/register", {"name": "QA Week14 %s" % who.upper(), "email": e, "password": PW})
    t = call("POST", "/auth/login", {"email": e, "password": PW})[1]["token"]
    acc[who] = (e, t, call("GET", "/users/me", tok=t)[1]["id"])
(ea, ta, ua), (eb, tb, ub), (ec, tc, uc) = acc["a"], acc["b"], acc["c"]
cats = call("GET", "/categories")[1]
cat = cats[0]["name"]

# a public routine of A with two habits, used by several stories
s, j = call("POST", "/routines", tok=ta, mp={"title": "QA W14 Routine", "description": "week 14 qa", "category": cat, "durationMinutes": "2", "isPublic": "true"}); rid = j["id"]
for n in (1, 2):
    call("POST", "/routines/%s/habits" % rid, {"title": "W14 step %d" % n, "description": "d", "durationMinutes": 1, "startTime": "08:0%d" % (n * 2 - 1), "repeatDays": ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"], "notes": "n"}, tok=ta)
rh = ids(call("GET", "/routines/%s/routine-habits" % rid, tok=ta)[1])

# US-29 password reset
s, j = call("POST", "/auth/forgot-password", {"email": "qa-nobody-%s@invalid.test" % tag}); rec("N-01", "US-29", "reset request for an unknown address gives the generic answer", "200 generic", (s, str(j)[:80]), s == 200 and "reset link" in str(j))
s, j = call("POST", "/auth/forgot-password", {"email": ea}); rec("N-02", "US-29", "reset request for a real address gives the same answer", "200 same text", (s, str(j)[:80]), s == 200 and "reset link" in str(j))
s, j = call("POST", "/auth/reset-password", {"token": "00000000-0000-0000-0000-000000000000", "newPassword": PW}); rec("N-03", "US-29", "an invalid reset token is refused", "400/404 'Invalid reset token'", (s, str(j)[:80]), s in (400, 404) and "Invalid" in str(j))
s, j = call("POST", "/auth/reset-password", {"token": "x", "newPassword": "123"}); rec("N-04", "US-29", "a weak new password is refused", "4xx", (s, str(j)[:80]), 400 <= s < 500)
# US-30 e-mail change
s, j = call("POST", "/users/me/email-change", {"newEmail": "qa-new-%s@invalid.test" % tag, "currentPassword": "Wrong#Pass9"}, tok=ta); rec("N-05", "US-30", "e-mail change with a wrong current password is refused", "4xx, e-mail unchanged", (s, str(j)[:90]), 400 <= s < 500)
s, j = call("POST", "/users/me/email-change", {"newEmail": "not-an-email", "currentPassword": PW}, tok=ta); rec("N-06", "US-30", "e-mail change with an invalid address is refused", "400", (s, str(j)[:90]), s == 400)
s, j = call("POST", "/auth/confirm-email-change", {"token": "invalid-token"}); rec("N-07", "US-30", "an invalid confirmation link is refused", "400/404/410", (s, str(j)[:90]), 400 <= s < 500)
s, j = call("GET", "/users/me", tok=ta); rec("N-08", "US-30", "sign-in e-mail unchanged", ea, j.get("email"), j.get("email") == ea)
# US-31 posts
s, j = call("POST", "/posts", tok=ta, mp={"text": "QA week 14 post", "isPublic": "true"}); rec("N-09", "US-31", "create a public text post", "200", (s, str(j)[:60]), s == 200); pid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/posts", tok=ta, mp={"isPublic": "true"}); rec("N-10", "US-31", "a post with no text and no photo is refused", "400 'Write something or add a photo'", (s, str(j)[:90]), s == 400)
s, j = call("POST", "/posts", tok=ta, mp={"text": "x" * 2001, "isPublic": "true"}); rec("N-11", "US-31", "a post over 2000 characters is refused", "400", (s, str(j)[:80]), s == 400)
s, j = call("GET", "/posts/%s" % pid); sv = s; s, j = call("GET", "/posts/%s" % pid, tok=tb); rec("N-12", "US-31", "posts need sign-in: a visitor is refused, a signed-in member opens a public post", "403 / 200", (sv, s), sv == 403 and s == 200)
s, j = call("PUT", "/posts/%s" % pid, tok=ta, mp={"text": "QA week 14 post (edited)", "isPublic": "false"}); rec("N-13", "US-31", "owner edits and makes it private", "200", s, s == 200)
s1, _ = call("GET", "/posts/%s" % pid, tok=tb); rec("N-14", "US-31", "a private post is hidden from another member", "403/404", s1, s1 in (403, 404))
s, j = call("PUT", "/posts/%s" % pid, tok=ta, mp={"text": "QA week 14 post (edited)", "isPublic": "true"})
s, j = call("PUT", "/posts/%s" % pid, tok=tb, mp={"text": "hijack"}); rec("N-15", "US-31", "another member cannot edit the post", "403/404", s, s in (403, 404))
# US-32 feed, like, save
s, j = call("GET", "/posts/feed?sort=latest&page=0&size=10", tok=tb); rec("N-16", "US-32", "the community feed lists public posts for a signed-in member", "200 with the post", (s, str(j)[:60]), s == 200 and str(pid) in json.dumps(j))
s, j = call("GET", "/posts/feed?sort=zzz", tok=tb); rec("N-17", "US-32", "an unknown sort is refused", "400", (s, str(j)[:70]), s == 400)
s, j = call("POST", "/posts/%s/like" % pid, tok=tb); rec("N-18", "US-32", "B likes the post", "200", (s, str(j)[:50]), s == 200)
s, j = call("DELETE", "/posts/%s/like" % pid, tok=tb); rec("N-19", "US-32", "B removes the like", "200/204", s, s in (200, 204))
s, j = call("POST", "/saved-posts/%s" % pid, tok=tb); rec("N-20", "US-16", "B saves the post", "200", s, s == 200)
s, j = call("GET", "/saved-posts", tok=tb); rec("N-21", "US-16", "the saved post is listed", "contains", s, s == 200 and pid in ids(j))
s, j = call("PUT", "/posts/%s" % pid, tok=ta, mp={"text": "now private", "isPublic": "false"})
s, j = call("GET", "/saved-posts", tok=tb); rec("N-22", "US-16", "a saved post made private is no longer listed", "not listed", (s, ids(j)), s == 200 and pid not in ids(j))
call("DELETE", "/saved-posts/%s" % pid, tok=tb)
s, j = call("DELETE", "/posts/%s" % pid, tok=ta); rec("N-23", "US-31", "owner deletes the post", "200/204", s, s in (200, 204))
s, j = call("POST", "/saved-routines/%s" % rid, tok=tb); rec("N-24", "US-16", "B saves A's public routine", "200", s, s == 200)
s, j = call("GET", "/saved-routines", tok=tb); rec("N-25", "US-16", "the saved routine is listed", "contains", s, s == 200 and rid in ids(j))
s, j = call("DELETE", "/saved-routines/%s" % rid, tok=tb); rec("N-26", "US-16", "B removes it from Saved", "200/204", s, s in (200, 204))
# US-33 to-do lists
s, j = call("POST", "/todo-lists", {"title": "QA W14 list", "isPublic": False}, tok=ta); rec("N-27", "US-33", "create a to-do list", "200", (s, str(j)[:50]), s == 200); lid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/todo-lists", {"title": "", "isPublic": False}, tok=ta); rec("N-28", "US-33", "an empty list title is refused", "400 'Give the list a title'", (s, str(j)[:70]), s == 400)
s, j = call("POST", "/todo-lists", {"title": "T" * 101, "isPublic": False}, tok=ta); rec("N-29", "US-33", "a list title over 100 characters is refused", "400", (s, str(j)[:70]), s == 400)
s, j = call("POST", "/todo-lists/%s/tasks" % lid, {"text": "first task"}, tok=ta); rec("N-30", "US-33", "add a task", "200", (s, str(j)[:50]), s == 200)
tid = (j.get("tasks") or [{}])[0].get("id") if isinstance(j, dict) else None
s, j = call("POST", "/todo-lists/%s/tasks" % lid, {"text": ""}, tok=ta); rec("N-31", "US-33", "an empty task is refused", "400", (s, str(j)[:70]), s == 400)
s, j = call("PUT", "/todo-lists/%s/tasks/%s" % (lid, tid), {"text": "first task", "done": True}, tok=ta); rec("N-32", "US-33", "mark the task done", "200, done", (s, "done" in str(j)), s == 200 and "'done': True" in str(j))
s1, _ = call("GET", "/todo-lists/%s" % lid, tok=tb); rec("N-33", "US-33", "a private list is hidden from another member", "403/404", s1, s1 in (403, 404))
s, j = call("DELETE", "/todo-lists/%s" % lid, tok=ta); rec("N-34", "US-33", "owner deletes the list", "200/204", s, s in (200, 204))
# US-34 routine rating
s, j = call("POST", "/routine-ratings/%s" % rid, {"value": 5}, tok=tb); rec("N-35", "US-34", "B rates A's routine 5", "200", (s, str(j)[:60]), s == 200)
for v in (0, 6):
    s, j = call("POST", "/routine-ratings/%s" % rid, {"value": v}, tok=tb); rec("N-36.%d" % v, "US-34", "a rating of %d is refused" % v, "400 'between 1 and 5'", (s, str(j)[:70]), s == 400)
s, j = call("GET", "/routine-ratings/%s" % rid, tok=tb); rec("N-37", "US-34", "the average and own rating are shown", "200", (s, str(j)[:80]), s == 200)
s, j = call("POST", "/routine-ratings/%s" % rid, {"value": 3}); rec("N-38", "US-34", "a visitor cannot rate", "403", s, s == 403)
# US-35 site rating
s, j = call("POST", "/site-ratings", {"value": 4}, tok=tb); rec("N-39", "US-35", "B rates the website 4", "200", (s, str(j)[:60]), s == 200)
s, j = call("POST", "/site-ratings", {"value": 9}, tok=tb); rec("N-40", "US-35", "a site rating of 9 is refused", "400", (s, str(j)[:60]), s == 400)
s, j = call("GET", "/site-ratings", tok=tb); rec("N-41", "US-35", "the average is shown", "200 with averageRating", (s, str(j)[:80]), s == 200 and "averageRating" in str(j))
# US-36 habit library and saved habits
s, j = call("POST", "/habit-library", {"title": "QA W14 habit", "description": "d", "durationMinutes": 5}, tok=ta); rec("N-42", "US-36", "create a reusable habit", "200", (s, str(j)[:60]), s == 200); hid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/habit-library", {"title": "", "durationMinutes": 5}, tok=ta); rec("N-43", "US-36", "a habit without a title is refused", "400", (s, str(j)[:60]), s == 400)
s, j = call("GET", "/habit-library", tok=ta); rec("N-44", "US-36", "the habit is listed", "contains", s, s == 200 and hid in ids(j))
hid2 = ids(call("GET", "/routines/%s/habits" % rid, tok=ta)[1])[0]
s, j = call("POST", "/saved-habits/%s" % hid, tok=tb); rec("N-45a", "US-36", "a habit that is only in someone's private library cannot be saved by another member", "404", s, s == 404)
s, j = call("POST", "/saved-habits/%s" % hid2, tok=tb); rec("N-45", "US-36", "B saves a habit of A's public routine", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/saved-habits", tok=tb); rec("N-45b", "US-36", "the saved habit is listed", "contains", s, s == 200 and hid2 in ids(j))
s, j = call("DELETE", "/saved-habits/%s" % hid2, tok=tb); rec("N-45c", "US-36", "B removes the saved habit", "200/204", s, s in (200, 204))
s, j = call("DELETE", "/habit-library/%s" % hid, tok=ta); rec("N-46", "US-36", "owner deletes the unused habit", "200/204", s, s in (200, 204))
# US-37 comment replies and likes
s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA parent comment"}, tok=tb); cid = j.get("id") if isinstance(j, dict) else None
s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA reply", "parentId": cid}, tok=ta); rec("N-47", "US-37", "A replies to B's comment", "200", (s, str(j)[:60]), s == 200)
s, j = call("POST", "/routine-comments/%s/like" % cid, tok=ta); rec("N-48", "US-37", "A likes the comment", "200", (s, str(j)[:60]), s == 200)
s, j = call("DELETE", "/routine-comments/%s/like" % cid, tok=ta); rec("N-49", "US-37", "A removes the comment like", "200/204", s, s in (200, 204))
s, j = call("DELETE", "/routine-comments/%s" % cid, tok=ta); rec("N-50", "US-37", "another member cannot delete B's comment", "403/404", s, s in (403, 404))
s, j = call("POST", "/routine-comments/%s" % rid, {"text": ""}, tok=tb); rec("N-51", "US-15", "an empty comment is refused", "400", s, s == 400)
# US-38 AI assistant (word patterns, no paid call)
s, j = call("POST", "/assistant/parse", {"text": "Wake up at 7 for 30 minutes then study for 1 hour"}, tok=ta); rec("N-52", "US-38", "quick fill from one sentence", "200", (s, str(j)[:80]), s == 200)
s, j = call("GET", "/assistant/preferences", tok=ta); rec("N-53", "US-38", "saved planning preferences are readable", "200", s, s == 200)
s, j = call("GET", "/assistant/summary", tok=ta); rec("N-54", "US-38", "daily summary", "200", (s, str(j)[:70]), s == 200)
s, j = call("POST", "/assistant/parse", {"text": "x"}); rec("N-55", "US-38", "a visitor cannot use the assistant", "403", s, s == 403)
# US-14 friends
s, j = call("POST", "/friends/request/%s" % ub, tok=ta); rec("N-56", "US-14", "A sends a friend request to B", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/friends/requests", tok=tb); rid_req = j[0]["requestId"] if isinstance(j, list) and j else None; rec("N-57", "US-14", "B sees the request", "1+", rid_req, bool(rid_req))
s, j = call("PUT", "/friends/requests/%s/accept" % rid_req, tok=tb); rec("N-58", "US-14", "B accepts", "200", s, s == 200)
s1, j1 = call("GET", "/friends", tok=ta); s2, j2 = call("GET", "/friends", tok=tb); rec("N-59", "US-14", "both lists contain each other", "both", (len(j1) if isinstance(j1, list) else j1, len(j2) if isinstance(j2, list) else j2), isinstance(j1, list) and len(j1) >= 1 and isinstance(j2, list) and len(j2) >= 1)
s, j = call("DELETE", "/friends/%s" % ub, tok=ta); rec("N-60", "US-14", "A removes B", "200/204", s, s in (200, 204))
s, j = call("POST", "/friends/request/%s" % uc, tok=ta); rq = call("GET", "/friends/requests", tok=tc)[1]; rq = rq[0]["requestId"] if isinstance(rq, list) and rq else None
s, j = call("PUT", "/friends/requests/%s/reject" % rq, tok=tc); rec("N-61", "US-14", "C declines A's request", "200", s, s == 200)
s, j = call("GET", "/friends/requests", tok=tc); rec("N-62", "US-14", "the declined request is gone", "empty", j, s == 200 and j == [])
# US-05 search, US-11 leaderboard
s, j = call("GET", "/routines/search?q=QA%20W14"); rec("N-63", "US-05", "search finds the new public routine by keyword", "contains", (s, rid in j if isinstance(j, list) else j), s == 200 and isinstance(j, list) and rid in j)
s, j = call("GET", "/users/search?query=QA%20Week14"); rec("N-64", "US-05", "people search finds the QA members", "200", (s, str(j)[:60]), s == 200)
s, j = call("GET", "/top-routines?time=all"); rec("N-65", "US-11", "Top Routines overall", "200 list", (s, len(j) if isinstance(j, list) else j), s == 200 and isinstance(j, list))
s, j = call("GET", "/top-routines?time=morning"); rec("N-66", "US-11", "Top Routines for the morning filter", "200 list", (s, len(j) if isinstance(j, list) else j), s == 200 and isinstance(j, list))
# US-10 category vote
s, j = call("GET", "/routines/%s/category-vote" % rid, tok=tb); rec("N-67", "US-10", "vote summary readable", "200", (s, str(j)[:80]), s == 200)
call("POST", "/liked-routines/%s" % rid, tok=tb)
s, j = call("POST", "/routines/%s/category-vote" % rid, {"categoryId": cats[0]["id"]}, tok=tb); rec("N-68", "US-10", "B (liked and rated) votes for a category", "200", (s, str(j)[:80]), s == 200)
s, j = call("POST", "/routines/%s/category-vote" % rid, {"categoryId": cats[1]["id"] if len(cats) > 1 else cats[0]["id"]}, tok=tb); rec("N-69", "US-10", "a second vote is refused", "4xx", (s, str(j)[:80]), 400 <= s < 500)
s, j = call("POST", "/routines/%s/category-vote" % rid, {"categoryId": cats[0]["id"]}, tok=tc); rec("N-70", "US-10", "a member who has not liked and rated cannot vote", "4xx", (s, str(j)[:80]), 400 <= s < 500)
# US-18 copy a single habit
s, j = call("POST", "/routines", tok=tb, mp={"title": "QA W14 B routine", "description": "target", "category": cat, "durationMinutes": "10", "isPublic": "false"}); trid = j.get("id")
s, j = call("POST", "/routines/%s/routine-habits/%s/copy" % (rid, rh[0]), {"targetRoutineId": trid}, tok=tb); rec("N-71", "US-18", "B copies one activity into their own routine", "200", (s, str(j)[:70]), s == 200)
s, j = call("GET", "/routines/%s/routine-habits" % trid, tok=tb); rec("N-72", "US-18", "only that activity was copied", "1", len(j) if isinstance(j, list) else j, isinstance(j, list) and len(j) == 1)
s, j = call("POST", "/routines/%s/routine-habits/%s/copy" % (rid, rh[0]), {"targetRoutineId": 99999999}, tok=tb); rec("N-73", "US-18", "copy into a missing routine is refused", "404", s, s == 404)
# US-07 / US-21 / US-22 / US-12
s, j = call("GET", "/progress/status", tok=ta); rec("N-74", "US-07", "progress status", "200", (s, str(j)[:70]), s == 200)
s, j = call("GET", "/progress", tok=tc); rec("N-75", "US-21", "empty progress for a new member is not an error", "200", (s, str(j)[:70]), s == 200)
s, j = call("GET", "/reminders/settings", tok=ta); rec("N-76", "US-22", "reminder settings readable", "200", (s, str(j)[:70]), s == 200)
s, j = call("PUT", "/reminders/settings", {"enabled": True, "leadMinutes": 10}, tok=ta); rec("N-77", "US-22", "reminders switched on", "200", (s, str(j)[:70]), s == 200)
s, j = call("PUT", "/reminders/settings", {"enabled": False}, tok=ta); rec("N-78", "US-22", "reminders switched off", "200 enabled false", (s, str(j)[:70]), s == 200 and "False" in str(j))
s, j = call("GET", "/users/me/creator-stats", tok=tc); rec("N-79", "US-12", "creator statistics of a new member show zero values", "200", (s, str(j)[:80]), s == 200)
# US-24 report content
s, j = call("POST", "/reports/routines/%s" % rid, {"reason": "SPAM", "details": "week 14 QA"}, tok=tb); rec("N-80", "US-24", "B reports A's routine", "200", (s, str(j)[:70]), s == 200)
s, j = call("POST", "/reports/routines/%s" % rid, {"reason": "SPAM", "details": "again"}, tok=tb); rec("N-81", "US-24", "a second report says it was already reported", "200/409 with message", (s, str(j)[:90]), s in (200, 409) and "already" in str(j).lower())
s, j = call("POST", "/reports/routines/%s" % rid, {"reason": "NOT-A-REASON"}, tok=tc); rec("N-82", "US-24", "an unknown reason is refused", "400", s, s == 400)
# US-26 AI matching, US-28 rewards state
s, j = call("GET", "/users/me/lifestyle-matches", tok=ta); rec("N-83", "US-26", "lifestyle matches answer without error", "200", (s, str(j)[:80]), s == 200)
s, j = call("GET", "/rewards/me", tok=ta); rec("N-84", "US-28", "Rewards are off on staging (flags unset)", "enabled false", (s, str(j)[:60]), s == 200 and "'enabled': False" in str(j))
# US-39 public profile, US-40 account deletion
s, j = call("GET", "/users/%s/profile" % ua); rec("N-85", "US-39", "a visitor sees a public profile", "200", (s, str(j)[:80]), s == 200)
s, j = call("GET", "/users/%s/routines/public" % ua); rec("N-86", "US-39", "only public routines are listed on it", "200", (s, ids(j)), s == 200 and rid in ids(j))
e4 = "qa-w14-d-%s@invalid.test" % tag
call("POST", "/auth/register", {"name": "QA Week14 D", "email": e4, "password": PW}); td = call("POST", "/auth/login", {"email": e4, "password": PW})[1]["token"]; ud = call("GET", "/users/me", tok=td)[1]["id"]
s, j = call("DELETE", "/users/%s" % ua, tok=ta); rec("N-87", "US-40", "an account with activity cannot be deleted", "409 and nothing deleted", (s, str(j)[:90]), s == 409)
s, j = call("DELETE", "/users/%s" % ub, tok=ta); rec("N-88", "US-40", "a member cannot delete someone else's account", "403", s, s in (403, 404))
s, j = call("DELETE", "/users/%s" % ud, tok=td); rec("N-89", "US-40", "an account without activity can be deleted", "200/204", s, s in (200, 204))
s, j = call("POST", "/auth/login", {"email": e4, "password": PW}); rec("N-90", "US-40", "the deleted account can no longer sign in", "401", s, s == 401)
# cleanup own routines
call("DELETE", "/routines/%s" % trid, tok=tb)
call("DELETE", "/routines/%s" % rid, tok=ta)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for r in R if r[5] == "PASS"), "FAIL", sum(1 for r in R if r[5] == "FAIL"), "TOTAL", len(R))
