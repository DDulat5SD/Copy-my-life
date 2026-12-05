"""Week 14: follow / unfollow, likes, comments, replies and removal between TWO dedicated QA accounts (TC-30, TC-32).

Safety design (cleanup is guaranteed by try/finally)
- Credentials come from two files outside the repository (BASE, EMAIL, PASSWORD); they are never printed or stored.
- Only the two QA accounts interact with each other, and only on ONE new synthetic routine created by account A. The routine is public
  only between "make public" and the end of the run. Whatever happens (error, failed check, Ctrl+C) the finally block removes every
  follow, like and comment the run made, makes the routine private again, deletes it, and then verifies from outside that a visitor gets 404,
  the public list equals the list before the run, and neither account follows, likes or owns anything left over.
- No other member is followed, liked or commented on (the only other id used is a non-existent one to test error handling).
- No Rewards, Shop, administrative or e-mail operation is performed.
- Set FORCE_FAIL=1 to raise an error after the follows, likes and comments exist (used to prove the cleanup on staging).
- Refuses to run against production unless --production is given.

Usage: python production-qa-social.py <credentials-A> <credentials-B> <results.json> [--production]
"""
import json, os, sys, time, uuid, urllib.request, urllib.error

if len(sys.argv) < 4:
    sys.exit(__doc__)


def load(f):
    d = {}
    for l in open(f, encoding="utf-8-sig"):
        k, s, v = l.strip().partition("=")
        if s:
            d[k.strip()] = v.strip()
    return d


CA, CB = load(sys.argv[1]), load(sys.argv[2])
BASE = CA["BASE"].rstrip("/")
if "copymylife-production" in BASE and "--production" not in sys.argv[4:]:
    sys.exit("Refusing to run against production without --production")
OUT = sys.argv[3]


def call(m, p, body=None, tok=None, mp=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    data = None
    if mp is not None:
        bd = "----s" + uuid.uuid4().hex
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
    print(i, "PASS" if ok else "FAIL", tc, name, "=>", str(actual)[:105], flush=True)


ids = lambda j: sorted(x.get("id") for x in j) if isinstance(j, list) else []
login = lambda c: call("POST", "/auth/login", {"email": c["EMAIL"], "password": c["PASSWORD"]})
sa, ja = login(CA)
sb, jb = login(CB)
if sa != 200 or sb != 200:
    sys.exit("sign-in failed, nothing was run")
ta, tb = ja["token"], jb["token"]
A = call("GET", "/users/me", tok=ta)[1]["id"]
B = call("GET", "/users/me", tok=tb)[1]["id"]
assert A != B
cat = call("GET", "/categories")[1][0]["name"]
before_public = ids(call("GET", "/routines/public")[1])
title = "QA Week14 social safe to ignore %s" % time.strftime("%m%d%H%M%S")
rid = None
made = {"follow_BA": False, "follow_AA": False, "like": False, "comments": []}
cB = cR = None


def vis(public):
    return call("PUT", "/routines/%s" % rid, tok=ta, mp={"title": title, "description": "QA social test", "category": cat, "durationMinutes": "1", "isPublic": "true" if public else "false"})


def uids(j):
    return sorted(x.get("userId") for x in j) if isinstance(j, list) else []


def followers(tok):
    return uids(call("GET", "/users/me/followers", tok=tok)[1])


def following(tok):
    return uids(call("GET", "/users/me/following", tok=tok)[1])


def profile_followers(uid):
    j = call("GET", "/users/%s/profile" % uid, tok=tb)[1]
    return j.get("followersCount") if isinstance(j, dict) else None


try:
    s, j = call("POST", "/routines", tok=ta, mp={"title": title, "description": "QA social test", "category": cat, "durationMinutes": "1", "isPublic": "false"})
    rid = j.get("id") if isinstance(j, dict) else None
    rec("SO-01", "setup", "account A creates one new synthetic private routine", "200 and an id", (s, rid), s == 200 and rid is not None)
    call("POST", "/routines/%s/habits" % rid, {"title": "QA social step", "description": "d", "durationMinutes": 1, "startTime": "05:01", "repeatDays": ["MON"], "notes": "n"}, tok=ta)
    s, j = call("GET", "/routines/%s" % rid, tok=tb); rec("SO-02", "TC-32", "the private routine is hidden from account B", "404", s, s == 404)
    base_followers_A = profile_followers(A)
    rec("SO-03", "TC-30", "baseline: A has no followers and B follows nobody", "0 / 0", (base_followers_A, following(tb)), base_followers_A == 0 and following(tb) == [])

    # ---- TC-30 follow / unfollow
    s, j = call("POST", "/users/%s/follow" % A, tok=tb); made["follow_BA"] = s in (200, 204)
    rec("SO-04", "TC-30", "B follows A", "200", (s, str(j)[:60]), s in (200, 204))
    rec("SO-05", "TC-30", "A's follower list contains B and B's following list contains A", "both", (B in followers(ta), A in following(tb)), B in followers(ta) and A in following(tb))
    rec("SO-06", "TC-30", "A's follower count on the profile increased by one", "1", profile_followers(A), profile_followers(A) == 1)
    s, j = call("POST", "/users/%s/follow" % A, tok=tb)
    rec("SO-07", "TC-30", "following the same member again does not create a second follow", "no duplicate (idempotent or refused)", (s, followers(ta)), followers(ta).count(B) == 1)
    s, j = call("POST", "/users/99999999/follow", tok=tb); rec("SO-08", "TC-30", "following a non-existent member is refused", "404", s, s == 404)
    s, j = call("POST", "/users/%s/follow" % B, tok=tb)
    made["follow_AA"] = s in (200, 204) and B in followers(tb)
    rec("SO-09", "TC-30", "a member cannot follow themselves", "4xx and no self-follow", (s, B in followers(tb)), s >= 400 and B not in followers(tb))
    s, j = call("POST", "/users/%s/follow" % A); rec("SO-10", "TC-30", "a visitor cannot follow", "403", s, s == 403)

    vis_s, _ = vis(True)
    rec("SO-11", "TC-32", "account A switches the QA routine to public (for the interaction tests only)", "200", vis_s, vis_s == 200)

    # ---- TC-32 likes
    s, j = call("POST", "/liked-routines/%s" % rid, tok=tb); made["like"] = s == 200
    rec("SO-12", "TC-32", "B likes A's public QA routine", "200", (s, str(j)[:50]), s == 200)
    s, j = call("GET", "/liked-routines", tok=tb); rec("SO-13", "TC-32", "the like is listed for B", "routine in list", (s, rid in ids(j)), s == 200 and rid in ids(j))
    s, j = call("GET", "/routines/%s" % rid); rec("SO-14", "TC-32", "the routine's like count is 1 for a visitor", "1", (s, j.get("likeCount") if isinstance(j, dict) else j), s == 200 and isinstance(j, dict) and j.get("likeCount") == 1)
    s, j = call("POST", "/liked-routines/%s" % rid, tok=ta)
    rec("SO-15", "TC-32", "observation: the owner can like their own PUBLIC routine (a private routine could not be liked, see PQ-18)", "recorded, no server error", (s, str(j)[:50]), s < 500)
    s, j = call("DELETE", "/liked-routines/%s" % rid, tok=ta); rec("SO-15b", "TC-32", "the owner removes their own like again", "200/204", s, s in (200, 204))
    s, j = call("POST", "/liked-routines/%s" % rid); rec("SO-16", "TC-32", "a visitor cannot like", "403", s, s == 403)

    # ---- TC-32 comments, replies
    s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA comment from B"}, tok=tb)
    cB = j.get("id") if isinstance(j, dict) else None
    if cB:
        made["comments"].append(cB)
    rec("SO-17", "TC-32", "B comments on A's public QA routine", "200 and an id", (s, cB), s == 200 and cB is not None)
    s, j = call("GET", "/routine-comments/routine/%s" % rid, tok=ta)
    rec("SO-18", "TC-32", "A sees B's comment with the author name", "comment listed with its author", (s, "QA comment from B" in str(j), "QA Week14 Tester 2" in str(j)), s == 200 and "QA comment from B" in str(j) and "QA Week14 Tester 2" in str(j))
    s, j = call("POST", "/routine-comments/%s" % rid, {"text": "QA reply from A", "parentId": cB}, tok=ta)
    cR = j.get("id") if isinstance(j, dict) else None
    if cR:
        made["comments"].append(cR)
    rec("SO-19", "TC-32", "A replies to B's comment", "200 and an id", (s, cR), s == 200 and cR is not None)
    s, j = call("GET", "/routine-comments/routine/%s" % rid, tok=tb)
    rec("SO-20", "TC-32", "B sees the reply under the original comment", "reply listed", (s, "QA reply from A" in str(j)), s == 200 and "QA reply from A" in str(j))
    s, j = call("POST", "/routine-comments/%s/like" % cB, tok=ta); rec("SO-21", "TC-32", "A likes B's comment", "200", (s, str(j)[:60]), s == 200)
    s, j = call("DELETE", "/routine-comments/%s/like" % cB, tok=ta); rec("SO-22", "TC-32", "A removes the comment like", "200/204", s, s in (200, 204))
    s, j = call("POST", "/routine-comments/%s" % rid, {"text": ""}, tok=tb); rec("SO-23", "TC-32", "an empty comment is refused", "400", s, s == 400)
    s, j = call("POST", "/routine-comments/%s" % rid, {"text": "x" * 1001}, tok=tb); rec("SO-24", "TC-32", "a comment over 1,000 characters is refused", "400", (s, str(j)[:60]), s == 400)
    s, j = call("POST", "/routine-comments/%s" % rid, {"text": "visitor"}); rec("SO-25", "TC-32", "a visitor cannot comment", "403", s, s == 403)
    s, j = call("DELETE", "/routine-comments/%s" % cB, tok=ta); rec("SO-26", "TC-32", "A (not the author) cannot delete B's comment", "403/404, comment stays", (s, "QA comment from B" in str(call("GET", "/routine-comments/routine/%s" % rid, tok=ta)[1])), s in (403, 404) and "QA comment from B" in str(call("GET", "/routine-comments/routine/%s" % rid, tok=ta)[1]))

    if os.environ.get("FORCE_FAIL") == "1":
        raise RuntimeError("forced failure while follows, a like, comments and a public routine exist (cleanup test)")

    # ---- removal and undo
    s, j = call("DELETE", "/liked-routines/%s" % rid, tok=tb); made["like"] = False if s in (200, 204) else made["like"]
    rec("SO-27", "TC-32", "B removes the like (unlike)", "200/204", s, s in (200, 204))
    s, j = call("GET", "/routines/%s" % rid); rec("SO-28", "TC-32", "the like count is 0 again", "0", (s, j.get("likeCount") if isinstance(j, dict) else j), s == 200 and isinstance(j, dict) and j.get("likeCount") == 0)
    s, j = call("DELETE", "/routine-comments/%s" % cR, tok=ta); rec("SO-29", "TC-32", "A deletes their own reply", "200/204", s, s in (200, 204))
    s, j = call("DELETE", "/routine-comments/%s" % cB, tok=tb); rec("SO-30", "TC-32", "B deletes their own comment", "200/204", s, s in (200, 204))
    s, j = call("GET", "/routine-comments/routine/%s" % rid, tok=ta); gone = "QA comment from B" not in str(j) and "QA reply from A" not in str(j)
    rec("SO-31", "TC-32", "neither comment text is shown any more", "texts absent", (s, gone), s == 200 and gone)
    s, j = call("DELETE", "/users/%s/follow" % B, tok=tb); made["follow_AA"] = False if (s in (200, 204)) else made["follow_AA"]
    s, j = call("DELETE", "/users/%s/follow" % A, tok=tb); made["follow_BA"] = False if s in (200, 204) else made["follow_BA"]
    rec("SO-32", "TC-30", "B unfollows A", "200/204", s, s in (200, 204))
    rec("SO-33", "TC-30", "the follower list and the count are back to zero", "0 / 0 / 0", (followers(ta), following(tb), profile_followers(A)), followers(ta) == [] and following(tb) == [] and profile_followers(A) == 0)
    s, j = call("DELETE", "/users/%s/follow" % A, tok=tb); rec("SO-34", "TC-30", "unfollowing again (already unfollowed) does not fail badly", "no server error", s, s < 500)
except Exception as e:
    rec("SO-ERR", "-", "the test stopped early; cleanup follows", "no error", repr(e)[:100], False)
finally:
    # ---- guaranteed cleanup and privacy restoration
    for uid_tok, target in ((tb, A), (tb, B)):
        call("DELETE", "/users/%s/follow" % target, tok=uid_tok)
    if rid:
        call("DELETE", "/liked-routines/%s" % rid, tok=tb)
        call("DELETE", "/liked-routines/%s" % rid, tok=ta)
        for cid in (cR, cB):
            if cid:
                call("DELETE", "/routine-comments/%s" % cid, tok=ta if cid == cR else tb)
                call("DELETE", "/routine-comments/%s" % cid, tok=tb if cid == cR else ta)
        vis(False)
        call("DELETE", "/routines/%s" % rid, tok=ta)
    s1 = call("GET", "/routines/%s" % rid)[0] if rid else 404
    rec("SOC-01", "cleanup", "a visitor gets 404 for the QA routine after cleanup", "404", s1, s1 == 404)
    after_public = ids(call("GET", "/routines/public")[1])
    rec("SOC-02", "cleanup", "the public routine list equals the list before the run", "identical", (before_public == after_public, after_public), before_public == after_public)
    rec("SOC-03", "cleanup", "no follow remains in either direction, including a self-follow", "all empty", (followers(ta), following(ta), followers(tb), following(tb)), followers(ta) == [] and following(ta) == [] and followers(tb) == [] and following(tb) == [])
    lk = (ids(call("GET", "/liked-routines", tok=ta)[1]), ids(call("GET", "/liked-routines", tok=tb)[1]))
    rec("SOC-04", "cleanup", "neither account has a like left", "empty", lk, lk == ([], []))
    rec("SOC-05", "cleanup", "neither account owns a routine any more", "0 / 0", (len(call("GET", "/routines", tok=ta)[1]), len(call("GET", "/routines", tok=tb)[1])), len(call("GET", "/routines", tok=ta)[1]) == 0 and len(call("GET", "/routines", tok=tb)[1]) == 0)
    call("POST", "/auth/logout", tok=ta)
    call("POST", "/auth/logout", tok=tb)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), flush=True)
