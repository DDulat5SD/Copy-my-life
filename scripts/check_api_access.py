"""Checks the generated API reference against a RUNNING LOCAL instance (never production, never staging).

For every endpoint of docs/architecture/API_REFERENCE.md an unauthenticated request is sent; it must be refused
(401 or 403) exactly when the reference says the endpoint is not Public. It does not check ADMIN versus USER, and
it sends empty JSON bodies, so use a throwaway local database whose name ends in _test.

Usage:  python scripts/check_api_access.py http://127.0.0.1:8080
"""
import os
import re
import sys
import urllib.error
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_api_reference as reference  # noqa: E402

if len(sys.argv) != 2 or not re.match(r"^http://(127\.0\.0\.1|localhost):\d+$", sys.argv[1]):
    sys.exit(__doc__)
base = sys.argv[1]
mismatches = []
total = 0
for cls, verb, path, name, access, inputs in reference.endpoints():
    total += 1
    body = b"{}" if verb in ("POST", "PUT", "PATCH") else None
    request = urllib.request.Request(base + re.sub(r"\{[^}]+\}", "1", path), data=body, method=verb,
                                     headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            status = response.status
    except urllib.error.HTTPError as error:
        status = error.code
    if access.startswith("Public") == (status in (401, 403)):
        mismatches.append((verb, path, access, status))
print("%d endpoints checked, %d mismatches" % (total, len(mismatches)))
for item in mismatches:
    print(item)
sys.exit(1 if mismatches else 0)
