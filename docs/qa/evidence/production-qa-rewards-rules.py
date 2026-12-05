"""Week 14 gap closing on production with ONE dedicated QA account: US-28-AC1, US-28-AC2, US-43-AC2.

What it does (own data of the QA account only)
- US-28-AC2: asks for the daily check-in again after today's check-in was already given and shows that nothing is added.
- US-43-AC2: shows that a premium theme the account does not own is locked, cannot be equipped and cannot be bought (the purchase request is refused because the
  level and the Points are too low, so it cannot succeed).
- US-28-AC1: creates ONE private synthetic routine with one 1-minute activity scheduled for today, runs and completes it, and reads the Points, XP and history.
  This legitimately earns Points and XP for the QA account (they cannot be taken back; the script says so).
- Cleanup in a finally block: the calendar entry and the routine are deleted (soft delete).

What it does NOT do: no purchase, no grant, no administrator or e-mail operation, nothing for any other member.
Credentials come from a file outside the repository (BASE, EMAIL, PASSWORD); they are never printed.
Usage: python production-qa-rewards-rules.py <credentials-file> <results.json> --production
"""
import json, sys, time, uuid, urllib.request, urllib.error

if len(sys.argv) < 3:
    sys.exit(__doc__)
cred = {}
for l in open(sys.argv[1], encoding="utf-8-sig"):
    k, s, v = l.strip().partition("=")
    if s:
        cred[k.strip()] = v.strip()
BASE = cred["BASE"].rstrip("/")
if "copymylife-production" in BASE and "--production" not in sys.argv[3:]:
    sys.exit("Refusing to run against production without --production")
OUT = sys.argv[2]
D7 = ["MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"]


def call(m, p, body=None, tok=None, mp=None, hdr=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    if hdr:
        h.update(hdr)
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


def rec(i, ac, name, expect, actual, ok):
    R.append([i, ac, name, expect, str(actual)[:230], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", ac, name, "=>", str(actual)[:130], flush=True)


def snap(tok):
    me = call("GET", "/rewards/me", tok=tok)[1]
    j = call("GET", "/rewards/transactions?page=0&size=50", tok=tok)[1]
    led = [(x.get("type"), x.get("pointsDelta"), x.get("xpDelta")) for x in ((j.get("items") if isinstance(j, dict) else j) or [])]
    return me, led


s, j = call("POST", "/auth/login", {"email": cred["EMAIL"], "password": cred["PASSWORD"]})
if s != 200:
    sys.exit("sign-in failed, nothing was run")
tok = j["token"]
rid = ev = None
try:
    me0, led0 = snap(tok)
    if not me0.get("enabled") or not me0.get("checkedInToday"):
        sys.exit("unexpected start: Rewards off or no check-in yet today; refusing so that no check-in is made by accident")
    inv0 = call("GET", "/rewards/inventory", tok=tok)[1]
    shop = call("GET", "/rewards/shop", tok=tok)[1]["items"]
    theme = next(x for x in shop if x["category"] == "THEME")
    if theme["canPurchase"] or theme["owned"]:
        sys.exit("unexpected: the premium theme is owned or purchasable; refusing")
    cat = call("GET", "/categories")[1][0]["name"]
    stamp = time.strftime("%m%d%H%M%S")
    print("start: balance %s, xp %s, level %s, checked in today %s, ledger rows %d" % (me0["pointsBalance"], me0["xpTotal"], me0["level"], me0["checkedInToday"], len(led0)), flush=True)

    # ---- US-28-AC2
    s, j = call("POST", "/rewards/check-in", {}, tok=tok)
    me1, led1 = snap(tok)
    rec("RR-01", "US-28-AC2", "a second daily check-in on the same day adds nothing", "no Points, no new ledger row", (s, {k: j.get(k) for k in ("granted", "pointsAwarded", "pointsBalance")} if isinstance(j, dict) else j, "rows %d -> %d" % (len(led0), len(led1))),
        s == 200 and isinstance(j, dict) and j.get("granted") is False and j.get("pointsAwarded") == 0 and me1["pointsBalance"] == me0["pointsBalance"] and led1 == led0)
    rec("RR-02", "US-28-AC2", "the first check-in of the day exists exactly once in the history", "one CHECK_IN of 10 Points today", sum(1 for x in led0 if x[0] == "CHECK_IN"), sum(1 for x in led1 if x[0] == "CHECK_IN") == 1 and me0.get("todayPoints") == 10)

    # ---- US-43-AC2
    rec("RR-03", "US-43-AC2", "a premium theme that is not owned is locked and not purchasable in the Shop", "owned false, canPurchase false", (theme["code"], theme["owned"], theme["canPurchase"], theme["blockedReason"]), theme["owned"] is False and theme["canPurchase"] is False)
    s, j = call("PUT", "/rewards/inventory/%s/equip" % theme["code"], tok=tok)
    rec("RR-04", "US-43-AC2", "equipping the premium theme that is not owned is refused", "409 'You do not own ...'", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 409 and "do not own" in str(j))
    s, j = call("POST", "/rewards/shop/%s/purchase" % theme["code"], {}, tok=tok, hdr={"Idempotency-Key": "qa-w14-th-%s" % stamp})
    rec("RR-05", "US-43-AC2", "buying it is refused too (level and Points too low), so the theme cannot be reached without owning it", "409", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 409)
    inv1 = call("GET", "/rewards/inventory", tok=tok)[1]
    me2, led2 = snap(tok)
    rec("RR-06", "US-43-AC2", "no active premium theme is offered to the account and nothing changed", "activeTheme null, balance and ledger unchanged", (inv1.get("activeTheme"), me2["pointsBalance"] == me0["pointsBalance"], led2 == led0, inv1 == inv0), inv1.get("activeTheme") is None and me2["pointsBalance"] == me0["pointsBalance"] and led2 == led0 and inv1 == inv0)

    # ---- US-28-AC1
    s, j = call("POST", "/routines", tok=tok, mp={"title": "QA Week14 rewards rule %s" % stamp, "description": "QA, safe to ignore", "category": cat, "durationMinutes": "1", "isPublic": "false"})
    rid = j.get("id") if isinstance(j, dict) else None
    rec("RR-07", "US-28-AC1", "create one private synthetic routine with one 1-minute activity", "200", s, s == 200 and rid)
    s, j = call("POST", "/routines/%s/habits" % rid, {"title": "QA step", "description": "d", "durationMinutes": 1, "startTime": "08:01", "repeatDays": D7, "notes": "n"}, tok=tok)
    rh = [x.get("id") for x in (call("GET", "/routines/%s/routine-habits" % rid, tok=tok)[1] or [])]
    d0 = me0["today"]
    s, j = call("POST", "/calendar-events", {"routineId": rid, "day": d0, "time": "09:00:00", "repeat": "NONE"}, tok=tok)
    ev = j.get("id") if isinstance(j, dict) else None
    rec("RR-08", "US-28-AC1", "the routine is planned for today (calendar entry) and has one activity", "200, one activity", (s, len(rh)), s == 200 and len(rh) == 1 and ev)
    s, j = call("POST", "/routine-runs/%s/start" % rid, tok=tok)
    call("POST", "/routine-runs/%s/routine-habits/%s/start" % (rid, rh[0]), tok=tok)
    time.sleep(63)
    s, j = call("POST", "/routine-runs/%s/routine-habits/%s/complete" % (rid, rh[0]), tok=tok)
    rec("RR-09", "US-28-AC1", "the planned routine is fully completed (1 of 1 activities)", "200", s, s == 200)
    me3, led3 = snap(tok)
    new = led3[:len(led3) - len(led0)] if len(led3) > len(led0) else []
    dp, dx = me3["pointsBalance"] - me0["pointsBalance"], me3["xpTotal"] - me0["xpTotal"]
    rec("RR-10", "US-28-AC1", "Points and XP are added when the day's progress is saved", "+30 Points and +30 XP (80% milestone 15/15 + 100% milestone 15/15)", (dp, dx), dp == 30 and dx == 30)
    rec("RR-11", "US-28-AC1", "the entries appear in the Rewards history", "new earning rows", new, len(new) >= 1 and sum(x[1] or 0 for x in new) == dp)
    rec("RR-12", "US-28-AC1", "the level is computed from the XP (level 2 starts at 100 XP)", "level %s for %s XP" % (1 if me3["xpTotal"] < 100 else 2, me3["xpTotal"]), (me3["level"], me3["xpTotal"]), me3["level"] == (1 if me3["xpTotal"] < 100 else 2))
    print("observation: streak now %s (best %s), today scheduled %s, streak earned today %s, routine slots used %s" % (me3.get("streakCurrent"), me3.get("streakBest"), me3.get("todayScheduled"), me3.get("todayStreakEarned"), me3.get("routineSlotsUsed")), flush=True)
finally:
    if ev:
        call("DELETE", "/calendar-events/%s" % ev, tok=tok)
    if rid:
        call("DELETE", "/routines/%s" % rid, tok=tok)
    call("POST", "/auth/logout", tok=tok)
    json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), flush=True)
