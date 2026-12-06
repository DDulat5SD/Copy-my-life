"""Checks the safety rules of the pull-request workflow (used by pull-request CI and locally).

Run from the repository root:  python scripts/check_workflow_policy.py        (needs PyYAML: pip install pyyaml)
Verifies .github/workflows/pr-checks.yml: valid YAML; triggers only on `pull_request` (never `pull_request_target`);
workflow-level `permissions` is exactly `contents: read` and no job widens it; every job has a timeout; concurrency
cancels superseded runs; no secret is referenced; no Railway or deployment command appears; every service container and
connection string points at localhost; no job uses the `production` environment. It also confirms release.yml still
triggers only on version tags. It does not replace actionlint (syntax, expressions); run that where it is available.
"""
import os
import re
import sys

import yaml

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
problems = []


def check(ok, message):
    if not ok:
        problems.append(message)


def load(name):
    path = os.path.join(ROOT, ".github", "workflows", name)
    text = open(path, encoding="utf-8").read()
    return text, yaml.safe_load(text)


def main():
    raw, wf = load("pr-checks.yml")
    text = re.sub(r"(?m)^\s*#.*$", "", raw)  # rules apply to what runs, not to the comments that explain the rules
    on = wf.get(True, wf.get("on"))  # PyYAML reads the key `on` as boolean True
    check(isinstance(on, dict) and list(on) == ["pull_request"], "pr-checks.yml must trigger only on pull_request")
    check("pull_request_target" not in text, "pull_request_target must not appear (it runs with secrets on forked code)")
    types = (on or {}).get("pull_request", {}).get("types", [])
    check(set(types) == {"opened", "synchronize", "reopened", "ready_for_review"}, "pull_request types must be opened, synchronize, reopened, ready_for_review")
    check(wf.get("permissions") == {"contents": "read"}, "workflow permissions must be exactly {contents: read}")
    check("cancel-in-progress" in str(wf.get("concurrency")) and wf["concurrency"].get("cancel-in-progress") is True,
          "concurrency must cancel superseded runs")
    check(not re.search(r"\bsecrets\.", text), "pr-checks.yml must not reference secrets")
    check(not re.search(r"(?i)railway|\bdeploy\b|environment:\s*production|RAILWAY_", text),
          "pr-checks.yml must not mention Railway, deploy or the production environment outside comments")
    for url in re.findall(r"jdbc:postgresql://([^/:\s]+)", text):
        check(url in ("localhost", "127.0.0.1"), "database host must be localhost, found " + url)
    check("--host" not in text or re.search(r"--host\s+(127\.0\.0\.1|localhost)", text), "scripts must be given a local --host")
    jobs = wf.get("jobs", {})
    check(len(jobs) >= 5, "expected the change filter, four check jobs and the gate")
    for name, job in jobs.items():
        check("timeout-minutes" in job, "job %s needs timeout-minutes" % name)
        check("permissions" not in job or job["permissions"] == {"contents": "read"}, "job %s must not widen permissions" % name)
        check("environment" not in job, "job %s must not use a GitHub environment" % name)
        for step in job.get("steps", []):
            uses = step.get("uses", "")
            check(not uses or re.match(r"actions/[a-z-]+@v\d+$", uses), "job %s: only first-party actions at a major version are allowed, found %s" % (name, uses))

    release_text, release = load("release.yml")
    release_on = release.get(True, release.get("on"))
    check(list(release_on) == ["push"] and list(release_on["push"]) == ["tags"], "release.yml must still trigger only on version tags")

    for problem in problems:
        print("POLICY: " + problem)
    if problems:
        sys.exit(1)
    print("workflow policy ok: %d jobs, triggers %s" % (len(jobs), list(on)))


if __name__ == "__main__":
    main()
