"""Fails when a line added by a pull request looks like a committed credential (used by pull-request CI).

Run from the repository root:  python scripts/check_diff_secrets.py [<base-revision>]
Default base is HEAD^1 (the first parent of the merge commit GitHub checks out for a pull request). It reads only the
added lines of `git diff <base> HEAD`, so it is fast. It is a safety net with a few common patterns, NOT a secret scanner
and not a substitute for GitHub secret scanning: it will miss anything that does not look like these patterns.

Known test-only values are allowed through ALLOWED. Add to it only for a value that is deliberately public and useless.
"""
import re
import subprocess
import sys

PATTERNS = [
    ("password, secret, token or key assigned a long literal",
     re.compile(r"""(?i)(password|passwd|secret|token|api[_-]?key)\s*[:=]\s*['"][A-Za-z0-9+/=_-]{16,}['"]""")),
    ("connection string with a password", re.compile(r"(?i)postgres(?:ql)?://[^\s:@/]+:[^\s@]+@")),
    ("private key block", re.compile(r"-----BEGIN (?:RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----")),
    ("JSON Web Token", re.compile(r"eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}")),
    ("AWS access key id", re.compile(r"\bAKIA[0-9A-Z]{16}\b")),
    ("GitHub token", re.compile(r"\bgh[pousr]_[A-Za-z0-9]{30,}\b")),
    ("Slack token", re.compile(r"\bxox[abprs]-[A-Za-z0-9-]{10,}\b")),
    ("Railway-style token literal", re.compile(r"(?i)railway[_-]?token\s*[:=]\s*['\"]?[0-9a-f-]{30,}")),
]

# Values that are public on purpose. The Base64 test signing keys decode to "test-only-key..." (see docs/security).
ALLOWED = [
    re.compile(r"dGVzdC1vbmx5LWtleS"),
    re.compile(r"and0LWludGVncml0eS10ZXN0LWtleS0zMi1ieXRlcyE="),
]


def main():
    base = sys.argv[1] if len(sys.argv) > 1 else "HEAD^1"
    diff = subprocess.run(["git", "diff", "--no-color", "-U0", base, "HEAD"], capture_output=True, text=True,
                          encoding="utf-8", errors="replace")
    if diff.returncode != 0:
        sys.exit("git diff failed: " + diff.stderr.strip())
    problems = []
    path = "?"
    for line in diff.stdout.splitlines():
        if line.startswith("+++ b/"):
            path = line[6:]
        elif line.startswith("+") and not line.startswith("+++"):
            text = line[1:]
            if any(a.search(text) for a in ALLOWED):
                continue
            for name, pattern in PATTERNS:
                if pattern.search(text):
                    problems.append("%s: %s" % (path, name))  # never print the line itself
    for problem in sorted(set(problems)):
        print("possible secret -> " + problem)
    if problems:
        sys.exit("A line added by this change looks like a credential. Remove it, rotate it if it was real, and use an environment variable instead.")
    print("no credential-like lines added (checked against %s)" % base)


if __name__ == "__main__":
    main()
