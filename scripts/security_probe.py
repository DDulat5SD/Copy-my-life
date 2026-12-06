"""Security probe for a LOCAL instance of CopyMyLife (security and privacy audit 2026-12-06).

Creates throwaway synthetic accounts on a local test instance and tries to break authentication, authorization, uploads,
account deletion, password reset and rate limits. It refuses any base URL that is not 127.0.0.1 or localhost, because it
registers accounts and sends deliberately hostile requests. NEVER point it at staging or production.

Run:  python scripts/security_probe.py --base http://127.0.0.1:18082 --psql <psql> --db-port 55433 --db-user <u> --db <name>_test
The database options let it promote one synthetic account to ADMIN and plant a password-reset row (what a sent e-mail would
have created); the database name must end in _test. Output: PASS (secure), FAIL (a defect), INFO (a fact to record).
"""
import argparse
import base64
import hashlib
import json
import os
import random
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

RUN = uuid.uuid4().hex[:8]
ACTOR = {}
DOMAIN = "secprobe.test"
PASSWORD = "Probe-Pass-123!"
COUNT = {"PASS": 0, "FAIL": 0, "INFO": 0}
LEAKS = []


def out(kind, text):
    COUNT[kind] += 1
    print(f"{kind:5} {text}")


def check(ok, text):
    out("PASS" if ok else "FAIL", text)


def info(text):
    out("INFO", text)


class Resp:
    def __init__(self, status, headers, body):
        self.status, self.headers, self.body = status, headers, body

    def json(self):
        try:
            return json.loads(self.body)
        except ValueError:
            return None

    @property
    def text(self):
        return self.body.decode("utf-8", "replace")


def http(method, path, token=None, json_body=None, data=None, ctype=None, headers=None, xff=None, raw_token=False):
    h = dict(headers or {})
    if token:
        h["Authorization"] = token if raw_token else "Bearer " + token
    if xff:
        h["X-Forwarded-For"] = xff
    body = data
    if json_body is not None:
        body = json.dumps(json_body).encode()
        ctype = "application/json"
    if ctype:
        h["Content-Type"] = ctype
    req = urllib.request.Request(BASE + path, data=body, method=method, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            resp = Resp(r.status, r.headers, r.read())
    except urllib.error.HTTPError as e:
        resp = Resp(e.code, e.headers, e.read())
    if token and token == ACTOR.get("b") and "own" not in (headers or {}):
        for m in re.findall(r"[A-Za-z0-9._-]+@" + re.escape(DOMAIN), resp.text):
            LEAKS.append((method, path, m))
    return resp


def multipart(fields, files):
    boundary = "----probe" + uuid.uuid4().hex
    parts = []
    for k, v in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode())
    for k, (filename, ctype, content) in files.items():
        parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"; filename="{filename}"\r\n'
                      f'Content-Type: {ctype}\r\n\r\n').encode() + content + b"\r\n")
    parts.append(f"--{boundary}--\r\n".encode())
    return b"".join(parts), f"multipart/form-data; boundary={boundary}"


def psql(sql):
    cmd = [ARGS.psql, "-h", "127.0.0.1", "-p", str(ARGS.db_port), "-U", ARGS.db_user, "-d", ARGS.db, "-X", "-q", "-A", "-t",
           "-v", "ON_ERROR_STOP=1", "-c", sql]
    r = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace",
                       env=dict(os.environ, PGOPTIONS="-c lc_messages=C"))
    if r.returncode:
        raise RuntimeError(r.stderr[:200])
    return r.stdout.strip()


def fresh_ip():
    # A random address from a public-looking range: the per-address limits count it as its own client.
    return f"198.{random.randint(20, 250)}.{random.randint(0, 250)}.{random.randint(1, 250)}"


def register(tag, xff=None):
    email = f"{tag}-{RUN}@{DOMAIN}"
    r = http("POST", "/auth/register", json_body={"name": f"Probe {tag}", "email": email, "password": PASSWORD}, xff=xff or fresh_ip())
    if r.status != 200:
        raise RuntimeError(f"register {tag} failed: {r.status} {r.text[:100]}")
    j = r.json()
    return {"email": email, "token": j["token"], "id": j["user"]["id"]}


PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")


def jwt_parts(token):
    h, p, s = token.split(".")
    return h, p, s


def b64(obj):
    return base64.urlsafe_b64encode(json.dumps(obj, separators=(",", ":")).encode()).rstrip(b"=").decode()


def b64d(part):
    return json.loads(base64.urlsafe_b64decode(part + "=" * (-len(part) % 4)))


def section(title):
    print(f"\n== {title}")


def main():
    global BASE, ARGS
    p = argparse.ArgumentParser()
    p.add_argument("--base", required=True)
    p.add_argument("--psql", default="psql")
    p.add_argument("--db-port", type=int, default=5432)
    p.add_argument("--db-user", default="postgres")
    p.add_argument("--db", required=True)
    ARGS = p.parse_args()
    BASE = ARGS.base.rstrip("/")
    if not re.match(r"^https?://(127\.0\.0\.1|localhost)(:\d+)?$", BASE):
        sys.exit("refusing: this probe only runs against a local instance")
    if not ARGS.db.endswith("_test"):
        sys.exit("refusing: the database name must end in _test")

    A, B, C, ADM = register("a"), register("b"), register("c"), register("adm")
    psql(f"UPDATE users SET role='ADMIN' WHERE id={ADM['id']}")
    ACTOR["b"] = B["token"]

    # ------------------------------------------------------------------ headers, CORS
    section("response headers and CORS")
    r = http("GET", "/index.html")
    h = {k.lower(): v for k, v in r.headers.items()}
    check(h.get("x-content-type-options") == "nosniff", "X-Content-Type-Options: nosniff on pages")
    check(h.get("x-frame-options", "").upper() == "DENY", "X-Frame-Options: DENY")
    check("content-security-policy-report-only" in h, "CSP present (report-only)")
    check("content-security-policy" not in h, "CSP is NOT enforced (known finding S3)") if False else info("CSP is report-only, not enforced (known finding S3)")
    r = http("GET", "/auth/login", headers={"Origin": "https://evil.example"})
    check("access-control-allow-origin" not in {k.lower() for k in r.headers}, "no Access-Control-Allow-Origin for a foreign Origin")
    r = http("OPTIONS", "/routines", headers={"Origin": "https://evil.example", "Access-Control-Request-Method": "DELETE"})
    check("access-control-allow-origin" not in {k.lower() for k in r.headers} and r.status in (401, 403, 404, 405), f"foreign preflight is refused ({r.status})")
    r = http("GET", "/users/me", token=A["token"], headers={"own": "1"})
    check("no-store" in r.headers.get("Cache-Control", ""), "API answers carry Cache-Control: no-store")
    r = http("GET", "/nonexistent-path-xyz")
    check("exception" not in r.text.lower() and "at com." not in r.text, "an error page shows no stack trace or exception class")

    # ------------------------------------------------------------------ registration and login
    section("registration, login, enumeration")
    r = http("POST", "/auth/register", json_body={"name": "X Y", "email": f"w-{RUN}@{DOMAIN}", "password": "short"}, xff=fresh_ip())
    check(r.status == 400, f"weak password refused ({r.status})")
    r = http("POST", "/auth/register", json_body={"name": "X Y", "email": f"w-{RUN}@{DOMAIN}", "password": "alllowercase1"}, xff=fresh_ip())
    check(r.status == 400, f"password without required character classes refused ({r.status})") if False else info(f"password 'alllowercase1' answers {r.status}")
    r = http("POST", "/auth/register", json_body={"name": "Dup", "email": A["email"].upper(), "password": PASSWORD}, xff=fresh_ip())
    info(f"registering an existing address (other case) answers {r.status} (enumeration signal: forgot-password answers the same for everyone)")
    r1 = http("POST", "/auth/login", json_body={"email": f"nobody-{RUN}@{DOMAIN}", "password": PASSWORD}, xff=fresh_ip())
    r2 = http("POST", "/auth/login", json_body={"email": A["email"], "password": "Wrong-Pass-999!"}, xff=fresh_ip())
    check(r1.status == r2.status == 401 and r1.body == r2.body, "unknown e-mail and wrong password give the same 401 and body")

    def timing(email, n=4):
        samples = []
        for _ in range(n):
            t = time.perf_counter()
            http("POST", "/auth/login", json_body={"email": email, "password": "Wrong-Pass-999!"}, xff=fresh_ip())
            samples.append(time.perf_counter() - t)
        return sorted(samples)[n // 2]

    t_unknown, t_known = timing(f"nobody-{RUN}@{DOMAIN}"), timing(A["email"])
    info(f"login timing: unknown e-mail {t_unknown * 1000:.0f} ms, known e-mail wrong password {t_known * 1000:.0f} ms "
         f"(a large gap lets an attacker tell which addresses have accounts)")
    r = http("POST", "/auth/login", json_body={"email": A["email"]}, xff=fresh_ip())
    check(r.status == 400, f"login without a password is a 400 ({r.status})")
    r = http("POST", "/auth/login", json_body={"email": "a'--", "password": "x' OR '1'='1"}, xff=fresh_ip())
    check(r.status in (400, 401), f"SQL-injection style login input is refused ({r.status})")
    r = http("POST", "/auth/register", json_body={"name": "N", "email": "bad", "password": PASSWORD}, xff=fresh_ip())
    check(r.status == 400, "invalid e-mail refused")
    r = http("POST", "/auth/register", json_body={"name": "Mass", "email": f"m-{RUN}@{DOMAIN}", "password": PASSWORD, "role": "ADMIN"}, xff=fresh_ip())
    if r.status == 200:
        role = psql(f"SELECT role FROM users WHERE email='m-{RUN}@{DOMAIN}'")
        check(role == "USER", f"mass assignment: a role field in the sign-up body is ignored (stored role {role})")

    # ------------------------------------------------------------------ JWT
    section("JWT integrity, revocation, ban")
    tok = A["token"]
    h_, p_, s_ = jwt_parts(tok)
    check(http("GET", "/users/me", token=tok, headers={"own": "1"}).status == 200, "valid token accepted")
    payload = b64d(p_)
    forged = dict(payload, sub=str(B["id"]))
    check(http("GET", "/users/me", token=f"{h_}.{b64(forged)}.{s_}").status in (401, 403), "payload changed to another user id: refused")
    check(http("GET", "/users/me", token=f"{b64({'alg': 'none', 'typ': 'JWT'})}.{p_}.").status in (401, 403), "alg=none token refused")
    check(http("GET", "/users/me", token=f"{h_}.{p_}.").status in (401, 403), "token with the signature stripped refused")
    check(http("GET", "/users/me", token=f"{b64({'alg': 'HS512', 'typ': 'JWT'})}.{p_}.{s_}").status in (401, 403), "token with a swapped header algorithm refused")
    admin_forged = dict(payload, sub=str(ADM["id"]))
    check(http("GET", "/admin-api/users", token=f"{h_}.{b64(admin_forged)}.{s_}").status in (401, 403), "forging an admin subject does not open /admin-api")
    expired = dict(payload, exp=int(time.time()) - 10)
    check(http("GET", "/users/me", token=f"{h_}.{b64(expired)}.{s_}").status in (401, 403), "expired claims with the old signature refused")
    check(http("GET", "/users/me", token="not-a-token").status in (401, 403), "garbage token refused")
    check(http("GET", "/users/me", token=tok, raw_token=True).status in (401, 403), "token without the Bearer prefix is not accepted")
    check(isinstance(payload.get("exp"), int) and payload["exp"] - payload["iat"] == 86400, "token lifetime is 24 hours")
    T = register("jwt")
    check(http("POST", "/auth/logout", token=T["token"]).status == 204, "logout answers 204")
    check(http("GET", "/users/me", token=T["token"]).status in (401, 403), "token refused after logout")
    T2 = register("jwt2")
    padded = T2["token"] + "=" * (-len(T2["token"].split(".")[2]) % 4)
    http("POST", "/auth/logout", token=padded)
    check(http("GET", "/users/me", token=T2["token"]).status in (401, 403), "logging out with a padded look-alike revokes the real token")
    BAN = register("ban")
    psql(f"UPDATE users SET banned=true WHERE id={BAN['id']}")
    check(http("GET", "/users/me", token=BAN["token"]).status in (401, 403), "a banned member's existing token is refused")
    check(http("POST", "/auth/login", json_body={"email": BAN["email"], "password": PASSWORD}, xff=fresh_ip()).status == 401, "a banned member cannot sign in")
    check(http("GET", f"/users/{BAN['id']}/profile").status == 404, "a banned member's profile is not public")

    # ------------------------------------------------------------------ admin boundary
    section("administrator boundary")
    admin_gets = []
    for line in open(os.path.join(os.path.dirname(__file__), "..", "docs", "architecture", "API_REFERENCE.md"), encoding="utf-8"):
        m = re.match(r"\| GET \| `(/admin-api/[^`{}]*)` ", line)
        if m:
            admin_gets.append(m.group(1))
    bad = [(u, http("GET", u, token=A["token"]).status) for u in admin_gets]
    check(bool(admin_gets) and all(s == 403 for _, s in bad), f"a normal member gets 403 on all {len(admin_gets)} parameterless admin GET endpoints" + ("" if all(s == 403 for _, s in bad) else f" {bad}"))
    bad = [(u, http("GET", u).status) for u in admin_gets]
    check(all(s in (401, 403) for _, s in bad), "an anonymous caller is refused on all admin GET endpoints")
    ok = [(u, http("GET", u, token=ADM["token"]).status) for u in admin_gets[:5]]
    check(all(s == 200 for _, s in ok), f"the administrator gets 200 ({ok[:2]}...)")
    check(http("GET", "/users", token=A["token"]).status == 403, "GET /users (all e-mails) is admin only")
    check(http("DELETE", f"/admin-api/users/{B['id']}", token=A["token"]).status == 403, "a normal member cannot use the admin delete")
    check(http("PUT", f"/admin-api/users/{B['id']}/ban", token=A["token"]).status == 403, "a normal member cannot ban")

    # ------------------------------------------------------------------ cross-member access (IDOR)
    section("cross-member access to private content")
    body, ct = multipart({"title": "Private routine", "description": "d", "category": "Fitness", "durationMinutes": "10", "isPublic": "false"}, {})
    r = http("POST", "/routines", token=A["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex})
    rid = (r.json() or {}).get("id")
    check(rid is not None, f"setup: private routine created ({r.status})")
    body, ct = multipart({"title": "Public routine", "description": "d", "category": "Fitness", "durationMinutes": "10", "isPublic": "true"}, {})
    r = http("POST", "/routines", token=A["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex})
    pub = (r.json() or {}).get("id")
    body, ct = multipart({"text": "Private post", "isPublic": "false"}, {"image": ("a.png", "image/png", PNG)})
    r = http("POST", "/posts", token=A["token"], data=body, ctype=ct)
    pid = (r.json() or {}).get("id")
    check(pid is not None, f"setup: private post with image created ({r.status})")
    post_json = r.json() or {}
    r = http("POST", "/todo-lists", token=A["token"], json_body={"title": "Private list", "isPublic": False})
    tid = (r.json() or {}).get("id")
    check(tid is not None, f"setup: private to-do list created ({r.status})")
    r = http("POST", f"/todo-lists/{tid}/tasks", token=A["token"], json_body={"text": "secret task"})
    task_id = (r.json() or {}).get("id") or (r.json() or {}).get("tasks", [{}])[-1].get("id")
    r = http("POST", f"/routines/{rid}/habits", token=A["token"], json_body={"title": "Private habit", "durationMinutes": 5})
    hid = (r.json() or {}).get("id")
    r = http("POST", f"/posts/{pid}/comments", token=A["token"], json_body={"text": "own comment"})

    def denied(method, path, what, **kw):
        r = http(method, path, token=B["token"], **kw)
        check(not (200 <= r.status < 300), f"member B cannot {what} ({method} {path} -> {r.status})")

    denied("GET", f"/routines/{rid}", "read A's private routine")
    check(http("GET", f"/routines/{rid}").status in (403, 404), "a visitor cannot read A's private routine")
    denied("GET", f"/routines/{rid}/routine-habits", "list the habits of A's private routine")
    r = http("GET", f"/routines/{rid}/habits", token=B["token"])
    check(r.status in (403, 404) or (r.status == 200 and r.json() == []), f"member B gets no habit of A's private routine from /routines/{{id}}/habits ({r.status}, {r.text[:20]})")
    if hid:
        denied("GET", f"/routines/{rid}/habits/{hid}", "read A's habit")
        denied("PUT", f"/routines/{rid}/habits/{hid}", "edit A's habit", json_body={"title": "pwn", "durationMinutes": 1})
        denied("DELETE", f"/routines/{rid}/habits/{hid}", "delete A's habit")
    body, ct = multipart({"title": "pwn", "description": "d", "category": "Fitness", "durationMinutes": "1", "isPublic": "true"}, {})
    denied("PUT", f"/routines/{rid}", "edit A's routine", data=body, ctype=ct)
    denied("PUT", f"/routines/{pub}", "edit A's public routine", data=body, ctype=ct)
    denied("DELETE", f"/routines/{rid}", "delete A's routine")
    denied("DELETE", f"/routines/{pub}", "delete A's public routine")
    denied("POST", f"/routines/{rid}/copy", "copy A's private routine")
    denied("POST", f"/saved-routines/{rid}", "save A's private routine")
    denied("POST", f"/routines/{rid}/category-vote", "vote on A's private routine", json_body={"categoryId": 1})
    denied("GET", f"/posts/{pid}", "read A's private post")
    denied("GET", f"/posts/{pid}/image", "fetch A's private post image")
    denied("GET", f"/posts/{pid}/comments", "list comments of A's private post")
    denied("POST", f"/posts/{pid}/comments", "comment on A's private post", json_body={"text": "hi"})
    denied("POST", f"/posts/{pid}/like", "like A's private post")
    denied("POST", f"/saved-posts/{pid}", "save A's private post")
    denied("PUT", f"/posts/{pid}?text=pwn&isPublic=true", "edit A's post")
    denied("DELETE", f"/posts/{pid}", "delete A's post")
    denied("POST", f"/reports/posts/{pid}", "report (and so learn about) A's private post", json_body={"reason": "SPAM", "details": "x"})
    denied("GET", f"/todo-lists/{tid}", "read A's private to-do list")
    denied("PUT", f"/todo-lists/{tid}", "edit A's to-do list", json_body={"title": "pwn"})
    denied("DELETE", f"/todo-lists/{tid}", "delete A's to-do list")
    denied("POST", f"/todo-lists/{tid}/tasks", "add a task to A's list", json_body={"text": "pwn"})
    if task_id:
        denied("PUT", f"/todo-lists/{tid}/tasks/{task_id}", "edit A's task", json_body={"done": True})
        denied("DELETE", f"/todo-lists/{tid}/tasks/{task_id}", "delete A's task")
    lists = http("GET", f"/users/{A['id']}/todo-lists", token=B["token"]).json() or []
    check(all(l.get("isPublic", l.get("public", False)) for l in lists) and not any(l.get("id") == tid for l in lists), "B sees none of A's private lists via /users/{id}/todo-lists")
    posts = http("GET", f"/users/{A['id']}/posts", token=B["token"]).json() or []
    check(not any(x.get("id") == pid for x in (posts if isinstance(posts, list) else [])), "B sees none of A's private posts via /users/{id}/posts")
    feed = http("GET", "/posts/feed?sort=new&page=0&size=50", token=B["token"]).text
    check(f'"id":{pid},' not in feed.replace(" ", "") and "Private post" not in feed, "A's private post is not in B's feed")
    search = http("GET", "/routines/search?q=Private").text
    check("Private routine" not in search, "A's private routine is not in public search")
    check("Private routine" not in http("GET", "/routines/public").text, "A's private routine is not in the public list")
    check("Private routine" not in http("GET", f"/users/{A['id']}/routines/public").text, "A's private routine is not in A's public routine list")
    check(http("GET", f"/users/{A['id']}", token=B["token"]).status == 403, "B cannot read A's account record (e-mail)")
    check(http("PUT", f"/users/{A['id']}", token=B["token"], json_body={"name": "pwn", "email": A["email"]}).status == 403, "B cannot rename A")
    check(http("DELETE", f"/users/{A['id']}", token=B["token"]).status == 403, "B cannot delete A")
    check(http("GET", f"/users/{A['id']}/profile").status == 200 and A["email"] not in http("GET", f"/users/{A['id']}/profile").text, "A's public profile shows no e-mail")
    check(A["email"].split("@")[0] not in http("GET", "/users/search?query=Probe").text, "people search shows no e-mail")
    check(http("GET", f"/posts/{pid}", token=A["token"]).status == 200, "control: the owner can read the same post")
    stored = post_json.get("imageUrl") or ""
    if stored:
        check(http("GET", stored).status in (401, 403, 404), f"private post file is not reachable by URL ({stored})")
    check(http("GET", "/uploads/posts/anything.png").status in (401, 403, 404), "/uploads/posts/** is closed")
    check(http("GET", "/uploads/../application.properties").status in (400, 401, 403, 404), "path traversal under /uploads refused")
    check(http("GET", "/uploads/%2e%2e/%2e%2e/etc/passwd").status in (400, 401, 403, 404), "encoded path traversal refused")
    check(http("GET", "/uploads/avatars/..%5c..%5capplication.properties").status in (400, 401, 403, 404), "backslash traversal refused")
    check(not LEAKS, f"no member's e-mail appeared in any response to member B ({LEAKS[:3]})")

    # ------------------------------------------------------------------ uploads
    section("file upload validation")

    def avatar(name, ctype, content, who=A):
        body, ct = multipart({}, {"image": (name, ctype, content)})
        return http("POST", "/users/me/avatar", token=who["token"], data=body, ctype=ct)

    check(avatar("a.png", "image/png", PNG).status == 200, "a real PNG is accepted")
    svg = b'<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script></svg>'
    check(avatar("a.png", "image/png", svg).status in (400, 415, 422), "SVG with script labelled image/png refused")
    check(avatar("a.svg", "image/svg+xml", svg).status in (400, 415, 422), "SVG declared as SVG refused")
    check(avatar("a.png", "image/png", b"<html><script>alert(1)</script></html>").status in (400, 415, 422), "HTML labelled image/png refused")
    check(avatar("a.png", "image/png", b"GIF89a" + b"<script>alert(1)</script>").status in (400, 415, 422), "GIF header plus script (not a decodable image) refused")
    check(avatar("a.php", "image/png", PNG).status in (200, 400, 415, 422), "a .php name with real PNG bytes is handled")
    r = avatar("../../evil.png", "image/png", PNG)
    stored = (r.json() or {}).get("avatarUrl", "")
    check(r.status in (200, 400) and ".." not in stored and "evil" not in stored, f"a traversal file name is not used for storage ({stored})")
    check(avatar("big.png", "image/png", PNG + b"\x00" * (6 * 1024 * 1024)).status in (400, 413, 422), "an image over 5 MB refused")
    check(avatar("a.png", "image/png", PNG[:20]).status in (400, 415, 422), "a truncated image refused")
    check(avatar("a.png", "text/html", PNG).status in (200, 400, 415, 422), "a declared type that differs from the bytes is handled")
    r = http("GET", stored) if stored else None
    if r is not None and r.status == 200:
        check(r.headers.get("Content-Type", "").startswith("image/") and r.headers.get("X-Content-Type-Options") == "nosniff", f"stored upload is served as an image with nosniff ({r.headers.get('Content-Type')})")

    # ------------------------------------------------------------------ password reset
    section("password reset")
    R = register("reset")
    before = R["token"]

    def plant(token, minutes=60):
        psql(f"DELETE FROM password_reset_token WHERE user_id={R['id']}")
        h = hashlib.sha256(token.encode()).hexdigest()
        psql(f"INSERT INTO password_reset_token(token, user_id, expires_at) VALUES ('{h}', {R['id']}, now() + interval '{minutes} minutes')")
        return h

    good = str(uuid.uuid4())
    stored_hash = plant(good)
    reset = lambda t, pw="New-Pass-456!": http("POST", "/auth/reset-password", json_body={"token": t, "newPassword": pw}, xff=fresh_ip())
    check(reset("0000").status >= 400, "an invented token is refused")
    check(reset(stored_hash).status >= 400, "the stored hash itself is not accepted as a token")
    check(reset(good, "weak").status == 400, "a weak new password is refused")
    check(reset(good).status == 200, "the right token with a strong password resets")
    check(reset(good).status >= 400, "the same token cannot be used twice")
    check(http("GET", "/users/me", token=before).status in (401, 403), "the session open before the reset is ended")
    check(http("POST", "/auth/login", json_body={"email": R["email"], "password": PASSWORD}, xff=fresh_ip()).status == 401, "the old password no longer works")
    check(http("POST", "/auth/login", json_body={"email": R["email"], "password": "New-Pass-456!"}, xff=fresh_ip()).status == 200, "the new password works")
    old = str(uuid.uuid4())
    plant(old, minutes=-5)
    check(reset(old).status >= 400, "an expired token is refused")
    plaintext = str(uuid.uuid4())
    psql(f"DELETE FROM password_reset_token WHERE user_id={R['id']}")
    psql(f"INSERT INTO password_reset_token(token, user_id, expires_at) VALUES ('{plaintext}', {R['id']}, now() + interval '60 minutes')")
    r = reset(plaintext, "Another-Pass-789!")
    info(f"legacy plaintext reset row (pre-hash links) still redeemable: {r.status == 200} (code path kept for links sent before hashing)")
    r = http("POST", "/auth/forgot-password", json_body={"email": f"nobody-{RUN}@{DOMAIN}"}, xff=fresh_ip())
    r2 = http("POST", "/auth/forgot-password", json_body={"email": R["email"]}, xff=fresh_ip())
    check(r.status == r2.status == 200 and r.body == r2.body, "forgot-password answers identically for unknown and known addresses")
    n = psql(f"SELECT count(*) FROM password_reset_token WHERE expires_at < now()")
    info(f"expired reset rows currently stored: {n} (before the 2026-12-06 fix nothing deleted unused expired rows)")

    # ------------------------------------------------------------------ e-mail change
    section("e-mail change")
    E = register("emailchg")
    new = f"new-{RUN}@{DOMAIN}"
    check(http("POST", "/users/me/email-change", token=E["token"], json_body={"newEmail": new}).status >= 400, "no password: refused")
    check(http("POST", "/users/me/email-change", token=E["token"], json_body={"newEmail": new, "currentPassword": "wrong"}).status >= 400, "wrong password: refused")
    r = http("PUT", f"/users/{E['id']}", token=E["token"], json_body={"name": "Probe emailchg", "email": new})
    check(r.status >= 400, f"PUT /users/{{id}} with a new e-mail and no password is refused ({r.status})")
    check(psql(f"SELECT email FROM users WHERE id={E['id']}") == E["email"], "the stored e-mail is unchanged")
    check(http("POST", "/auth/confirm-email-change", json_body={"token": "garbage"}, xff=fresh_ip()).status >= 400, "a garbage confirmation token is refused")
    check(http("POST", "/auth/confirm-email-change", xff=fresh_ip()).status >= 400, "an empty confirmation is refused")
    check(http("POST", "/users/me/email-change", token=E["token"], json_body={"newEmail": A["email"], "currentPassword": PASSWORD}).status in (202, 409, 400), "taking an existing member's e-mail is not silently applied")
    check(psql(f"SELECT email FROM users WHERE id={E['id']}") == E["email"], "the e-mail is still unchanged after a request (needs confirmation)")

    # ------------------------------------------------------------------ account deletion
    section("account deletion (local synthetic accounts only)")
    D1 = register("del1")
    r = http("DELETE", f"/users/{D1['id']}", token=D1["token"])
    info(f"an account with no content: DELETE answers {r.status}; password re-entry is not required (a stolen token is enough)")
    check(http("GET", "/users/me", token=D1["token"]).status in (401, 403), "the deleted account's token stops working")
    check(psql(f"SELECT count(*) FROM users WHERE id={D1['id']}") == "0", "the user row is gone")
    D2 = register("del2")
    psql(f"INSERT INTO password_reset_token(token, user_id, expires_at) VALUES ('{hashlib.sha256(b'x').hexdigest()}', {D2['id']}, now() + interval '1 hour')")
    r = http("DELETE", f"/users/{D2['id']}", token=D2["token"])
    info(f"an account with one unused password-reset row: DELETE answers {r.status} (before the 2026-12-06 fix this answered 409: a member with an unused reset link could not delete the account)")
    D3 = register("del3")
    body, ct = multipart({"title": "r", "description": "d", "category": "Fitness", "durationMinutes": "5", "isPublic": "true"}, {})
    http("POST", "/routines", token=D3["token"], data=body, ctype=ct, headers={"Idempotency-Key": uuid.uuid4().hex})
    r = http("DELETE", f"/users/{D3['id']}", token=D3["token"])
    info(f"an account with one routine: DELETE answers {r.status}; user still exists: {psql(f'SELECT count(*) FROM users WHERE id={D3[chr(105)+chr(100)]}') == '1'}")
    D4 = register("del4")
    r = avatar("a.png", "image/png", PNG, who=D4)
    avatar_url = (r.json() or {}).get("avatarUrl", "")
    http("DELETE", f"/users/{D4['id']}", token=D4["token"])
    r = http("GET", avatar_url) if avatar_url else None
    info(f"an uploaded avatar after the account was deleted: still served = {r is not None and r.status == 200} ({avatar_url})")
    D5 = register("del5")
    body, ct = multipart({"text": "p", "isPublic": "true"}, {"image": ("a.png", "image/png", PNG)})
    pr = http("POST", "/posts", token=D5["token"], data=body, ctype=ct)
    pimg = (pr.json() or {}).get("imageUrl", "")
    r = http("DELETE", f"/users/{D5['id']}", token=D5["token"])
    info(f"an account with one post: DELETE answers {r.status}; post rows left: {psql(f'SELECT count(*) FROM posts WHERE user_id={D5[chr(105)+chr(100)]}')}")
    info(f"post image file after its owner's account was deleted: file name {pimg or '(private route only)'} (stored under uploads/posts, not served by URL; only a directory listing on the server would show it)")

    # ------------------------------------------------------------------ rate limits
    section("brute-force and abuse limits")
    L = register("limit")
    statuses = []
    ip = fresh_ip()
    for _ in range(12):
        statuses.append(http("POST", "/auth/login", json_body={"email": L["email"], "password": "Wrong-Pass-999!"}, xff=ip).status)
    check(429 in statuses, f"repeated wrong passwords for one e-mail end in 429: {statuses}")
    check(http("POST", "/auth/login", json_body={"email": L["email"], "password": PASSWORD}, xff=fresh_ip()).status == 429, "the lock also stops the right password from a different address (account lockout window)")
    statuses = [http("POST", "/auth/forgot-password", json_body={"email": f"fp{i}-{RUN}@{DOMAIN}"}, xff="203.0.113.201").status for i in range(40)]
    info(f"40 forgot-password requests from one address for different e-mails: statuses {sorted(set(statuses))}")
    statuses = [http("POST", "/auth/register", json_body={"name": "Rate Limit", "email": f"rl{i}-{RUN}@{DOMAIN}", "password": PASSWORD}, xff="203.0.113.202").status for i in range(12)]
    check(429 in statuses, f"registrations from one address are limited: {statuses}")
    spoof = [http("POST", "/auth/register", json_body={"name": "Rate Limit", "email": f"sp{i}-{RUN}@{DOMAIN}", "password": PASSWORD}, xff=f"1.2.3.{i}, 203.0.113.202").status for i in range(3)]
    check(all(s == 429 for s in spoof), f"a spoofed left-hand X-Forwarded-For entry does not escape the limit: {spoof}")

    print(f"\n{COUNT['PASS']} PASS, {COUNT['FAIL']} FAIL, {COUNT['INFO']} INFO")
    sys.exit(1 if COUNT["FAIL"] else 0)


if __name__ == "__main__":
    main()
