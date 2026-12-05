"""Week 14 (TC-41): ONE authorized Streak Freeze purchase on production with the dedicated QA account, then an idempotent replay.

Safety: exactly one purchase key is ever used; the same key is replayed once; no second key, no equip, no grant.
It refuses to run unless the balance covers the price, the price is the expected one and nothing was bought yet.
Credentials come from a file outside the repository (BASE, EMAIL, PASSWORD); they are never printed.
Usage: python production-qa-purchase.py <credentials-file> <results.json> --production
"""
import json, sys, time, urllib.request, urllib.error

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
CODE, PRICE = "STREAK_FREEZE", 400


def call(m, p, body=None, tok=None, hdr=None):
    h = {"Accept": "application/json"}
    if tok:
        h["Authorization"] = "Bearer " + tok
    if hdr:
        h.update(hdr)
    data = json.dumps(body).encode() if body is not None else None
    if data:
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


def state(tok):
    me = call("GET", "/rewards/me", tok=tok)[1]
    j = call("GET", "/rewards/transactions?page=0&size=50", tok=tok)[1]
    led = [(x.get("type"), x.get("pointsDelta"), x.get("itemCode")) for x in ((j.get("items") if isinstance(j, dict) else j) or [])]
    inv = call("GET", "/rewards/inventory", tok=tok)[1]
    return me["pointsBalance"], led, inv.get("freezes"), len(inv.get("items", []) or []), inv


R = []


def rec(i, name, expect, actual, ok):
    R.append([i, "US-28-AC5", name, expect, str(actual)[:200], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", name, "=>", str(actual)[:140], flush=True)


s, j = call("POST", "/auth/login", {"email": cred["EMAIL"], "password": cred["PASSWORD"]})
if s != 200:
    sys.exit("sign-in failed, nothing was run")
tok = j["token"]
try:
    bal0, led0, fr0, n0, inv0 = state(tok)
    item = next(x for x in call("GET", "/rewards/shop", tok=tok)[1]["items"] if x["code"] == CODE)
    if item["price"] != PRICE or not item["canPurchase"] or bal0 < PRICE or fr0 != 0 or any(x[0] == "PURCHASE" for x in led0):
        sys.exit("unexpected starting state, nothing was bought: price %s, can %s, balance %s, freezes %s" % (item["price"], item["canPurchase"], bal0, fr0))
    key = "qa-w14-tc41-" + time.strftime("%m%d%H%M%S")
    s1, j1 = call("POST", "/rewards/shop/%s/purchase" % CODE, {}, tok=tok, hdr={"Idempotency-Key": key})
    rec("PU-01", "one Streak Freeze is bought with a unique Idempotency-Key", "200 with the purchase result", (s1, {k: v for k, v in (j1 or {}).items() if k != "token"} if isinstance(j1, dict) else j1), s1 == 200)
    bal1, led1, fr1, n1, inv1 = state(tok)
    rec("PU-02", "exactly 400 Points were deducted", "balance %d -> %d" % (bal0, bal0 - PRICE), (bal0, bal1), bal1 == bal0 - PRICE)
    new = [x for x in led1 if x not in led0] if len(led1) == len(led0) + 1 else led1
    rec("PU-03", "the ledger holds exactly one new PURCHASE transaction of -400", "1 new row", (len(led1) - len(led0), new), len(led1) == len(led0) + 1 and new[0][0] == "PURCHASE" and new[0][1] == -PRICE and sum(1 for x in led1 if x[0] == "PURCHASE") == 1)
    rec("PU-04", "the Streak Freeze appears in the inventory (count 0 -> 1) and nothing else was added", "freezes 1", (fr0, fr1, n0, n1), fr1 == 1 and n1 == n0)
    s2, j2 = call("POST", "/rewards/shop/%s/purchase" % CODE, {}, tok=tok, hdr={"Idempotency-Key": key})
    bal2, led2, fr2, n2, _ = state(tok)
    rec("PU-05", "repeating the request with the same Idempotency-Key returns the first result and charges nothing", "balance, ledger and freezes unchanged", (s2, bal2 == bal1, led2 == led1, fr2 == fr1), s2 == 200 and bal2 == bal1 and led2 == led1 and fr2 == fr1)
    rec("PU-06", "no second purchase and no extra deduction: final state", "balance %d, one PURCHASE, one Freeze" % (bal0 - PRICE), (bal2, sum(1 for x in led2 if x[0] == "PURCHASE"), fr2), bal2 == bal0 - PRICE and sum(1 for x in led2 if x[0] == "PURCHASE") == 1 and fr2 == 1)
    R.append(["PU-00", "-", "starting state", "-", "balance %d, ledger %s, freezes %s" % (bal0, led0, fr0), "INFO"])
finally:
    call("POST", "/auth/logout", tok=tok)
    json.dump(R, open(sys.argv[2], "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), flush=True)
