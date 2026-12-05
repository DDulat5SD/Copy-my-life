"""Week 14 (TC-41): Rewards and Shop checks for ONE dedicated QA account that has FEWER Points than the cheapest item costs.

What it does
- Reads the balance, history, Shop (price, level and block reason per item) and inventory.
- Sends purchase and equip requests that the server MUST refuse (not enough Points, level-locked item, missing or malformed
  Idempotency-Key, unknown item, visitor, equip of an item the account does not own) and replays one refused request with the same
  key, to show that a retry is harmless.
- Proves afterwards that the balance, the ledger and the inventory are exactly as before: nothing was charged, written or granted.

What it deliberately does NOT do
- No successful purchase (the account cannot afford one and no administrator grant is authorized), no check-in, no Points, no admin call.
- It refuses to run if the account could actually afford an item, because then a request meant to be refused might succeed.

Credentials come from a file outside the repository (BASE, EMAIL, PASSWORD); they are never printed.
Usage: python production-qa-rewards.py <credentials-file> <results.json> [--production]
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
OUT = sys.argv[2]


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


R = []


def rec(i, ac, name, expect, actual, ok):
    R.append([i, ac, name, expect, str(actual)[:150], "PASS" if ok else "FAIL"])
    print(i, "PASS" if ok else "FAIL", ac, name, "=>", str(actual)[:110], flush=True)


def ledger(tok):
    j = call("GET", "/rewards/transactions?page=0&size=50", tok=tok)[1]
    it = j.get("items") if isinstance(j, dict) else j
    return [(x.get("type"), x.get("pointsDelta"), x.get("xpDelta"), x.get("itemCode")) for x in (it or [])]


s, j = call("POST", "/auth/login", {"email": cred["EMAIL"], "password": cred["PASSWORD"]})
if s != 200:
    sys.exit("sign-in failed, nothing was run")
tok = j["token"]
me0 = call("GET", "/rewards/me", tok=tok)[1]
shop = call("GET", "/rewards/shop", tok=tok)[1]
items = sorted(shop["items"], key=lambda x: (x["price"], x["requiredLevel"]))
cheapest = items[0]
if me0.get("pointsBalance", 0) >= cheapest["price"]:
    sys.exit("the account can afford an item: refusing to send purchase requests that are meant to be refused")
led0 = ledger(tok)
inv0 = call("GET", "/rewards/inventory", tok=tok)[1]
locked = next(x for x in items if x["requiredLevel"] > me0.get("level", 1))
stamp = time.strftime("%m%d%H%M%S")

rec("RW-01", "US-28-AC5/AC6", "Rewards are on and the balance, level and history are readable", "enabled true, balance, level, ledger", (me0.get("enabled"), me0.get("pointsBalance"), me0.get("level"), led0), me0.get("enabled") is True and isinstance(me0.get("pointsBalance"), int))
rec("RW-02", "US-28", "the Shop lists the whole catalogue with server-side prices and levels", "30 items", (len(items), "cheapest %s %d Points, level %d" % (cheapest["code"], cheapest["price"], cheapest["requiredLevel"])), len(items) == 30 and cheapest["price"] > 0)
rec("RW-03", "US-28-AC6", "the cheapest item is not purchasable with the current balance and the Shop says why", "canPurchase false, NOT_ENOUGH_POINTS", (cheapest["canPurchase"], cheapest["blockedReason"], me0["pointsBalance"], cheapest["price"]), cheapest["canPurchase"] is False and cheapest["blockedReason"] == "NOT_ENOUGH_POINTS")
rec("RW-04", "US-28-AC6", "a level-locked item is shown as LOCKED with the XP still needed", "LOCKED", (locked["code"], locked["requiredLevel"], locked["blockedReason"], locked.get("xpToUnlock")), locked["blockedReason"] == "LOCKED" and locked.get("xpToUnlock", 0) > 0)

key1 = "qa-w14-rw-%s-a1" % stamp
s, j = call("POST", "/rewards/shop/%s/purchase" % cheapest["code"], {}, tok=tok, hdr={"Idempotency-Key": key1})
rec("RW-05", "US-28-AC6", "buying the cheapest item with too few Points is refused with the reason", "409 'Not enough Points: ... costs N'", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 409 and "Not enough Points" in str(j) and str(cheapest["price"]) in str(j))
s2, j2 = call("POST", "/rewards/shop/%s/purchase" % cheapest["code"], {}, tok=tok, hdr={"Idempotency-Key": key1})
rec("RW-06", "US-28-AC5", "repeating the same refused request with the same Idempotency-Key gives the same refusal and charges nothing (a retry is harmless)", "409 again", (s2, (j2 or {}).get("message") if isinstance(j2, dict) else j2), s2 == 409 and str(j) == str(j2))
s, j = call("POST", "/rewards/shop/%s/purchase" % locked["code"], {}, tok=tok, hdr={"Idempotency-Key": "qa-w14-rw-%s-b2" % stamp})
rec("RW-07", "US-28-AC6", "buying a level-locked item is refused with the required level", "409 'Reach Rewards level N'", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 409 and "Reach Rewards level" in str(j))
s, j = call("POST", "/rewards/shop/%s/purchase" % cheapest["code"], {}, tok=tok)
rec("RW-08", "US-28-AC5", "a purchase without an Idempotency-Key is refused", "400", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 400 and "Idempotency-Key" in str(j))
s, j = call("POST", "/rewards/shop/%s/purchase" % cheapest["code"], {}, tok=tok, hdr={"Idempotency-Key": "short"})
rec("RW-09", "US-28-AC5", "a malformed Idempotency-Key (under 8 characters) is refused", "400", s, s == 400)
s, j = call("POST", "/rewards/shop/NO_SUCH_ITEM/purchase", {}, tok=tok, hdr={"Idempotency-Key": "qa-w14-rw-%s-c3" % stamp})
rec("RW-10", "US-28-AC6", "an unknown item code is refused", "404", s, s == 404)
s, j = call("POST", "/rewards/shop/%s/purchase" % cheapest["code"], {}, hdr={"Idempotency-Key": "qa-w14-rw-%s-d4" % stamp})
rec("RW-11", "US-28-AC6", "a visitor cannot buy", "403", s, s == 403)
s, j = call("PUT", "/rewards/inventory/%s/equip" % locked["code"], tok=tok)
rec("RW-12", "US-28-AC5", "equipping an item the account does not own is refused", "409 'You do not own ...'", (s, (j or {}).get("message") if isinstance(j, dict) else j), s == 409 and "do not own" in str(j))

me1 = call("GET", "/rewards/me", tok=tok)[1]
led1 = ledger(tok)
inv1 = call("GET", "/rewards/inventory", tok=tok)[1]
rec("RW-13", "US-28-AC5/AC6", "after every refused request nothing changed: same balance, same XP, same ledger, same inventory", "identical", (me0["pointsBalance"] == me1["pointsBalance"], me0["xpTotal"] == me1["xpTotal"], led0 == led1, inv0 == inv1), me0["pointsBalance"] == me1["pointsBalance"] and me0["xpTotal"] == me1["xpTotal"] and led0 == led1 and inv0 == inv1)
need = cheapest["price"] - me0["pointsBalance"]
per_day = 10 + 2 * 30
R.append(["RW-14", "US-28-AC5", "NOT RUN: a successful purchase, its Points deduction, the purchase record and the inventory entry", "one item bought, balance reduced by the price, ledger PURCHASE row, item in the inventory", "BLOCKED: %d Points short; the most that can be earned legitimately is %d Points a day (check-in 10 + two routines at 30), so about %d days, or an administrator grant (not authorized)" % (need, per_day, -(-need // per_day)), "BLOCKED"])
print("RW-14 BLOCKED", R[-1][4], flush=True)
call("POST", "/auth/logout", tok=tok)
json.dump(R, open(OUT, "w"))
print("PASS", sum(1 for x in R if x[5] == "PASS"), "FAIL", sum(1 for x in R if x[5] == "FAIL"), "BLOCKED", sum(1 for x in R if x[5] == "BLOCKED"), flush=True)
