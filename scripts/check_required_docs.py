"""Fails when a document the project promises is missing or empty (used by pull-request CI).

Run from the repository root:  python scripts/check_required_docs.py
The list is the set of documents other documents and the Milestone 3 submission link to. Add a path here when a new
document becomes load-bearing; do not remove one without updating every link (python scripts/check_links.py finds them).
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

REQUIRED = [
    "README.md", "SECURITY.md",
    "docs/README.md", "docs/DEPLOY.md", "docs/DEVELOPER_SETUP.md", "docs/ERD_CURRENT.md", "docs/SRS.md",
    "docs/architecture/SYSTEM_ARCHITECTURE.md", "docs/architecture/API_REFERENCE.md", "docs/architecture/CONFIGURATION.md",
    "docs/database/DATABASE_GUIDE.md", "docs/database/MANUAL_SQL_SCRIPTS.md", "docs/database/BACKUP_AND_RECOVERY.md",
    "docs/database/MIGRATION_STRATEGY.md", "docs/database/reference/schema-generated-fresh-db.sql",
    "docs/security/SECURITY_AND_PRIVACY.md", "docs/security/THREAT_MODEL.md", "docs/security/ACCOUNT_DELETION.md",
    "docs/security/DATA_RETENTION.md",
    "docs/operations/OPERATIONS.md", "docs/operations/INCIDENT_RESPONSE.md", "docs/operations/CI.md",
    "docs/defense/MVP3_SUBMISSION.md", "docs/defense/MVP3_DEMO_SCRIPT.md", "docs/defense/MVP3_QA.md", "docs/defense/LIVE_DEMO_CHECKLIST.md",
    "docs/qa/test-cases.md",
    "docs/audit/REPO_AUDIT_2026-12-06.md", "docs/audit/DATABASE_SAFETY_2026-12-06.md", "docs/audit/SECURITY_PRIVACY_2026-12-06.md",
    ".github/workflows/release.yml", ".github/workflows/pr-checks.yml", ".github/scripts/check_test_reports.py",
    "db/manual/schema_protections_verify.sql",
    "archive/README.md", "CONTRIBUTING.md", ".github/pull_request_template.md",
]


def main():
    problems = []
    for path in REQUIRED:
        full = os.path.join(ROOT, path)
        if not os.path.isfile(full):
            problems.append("missing: " + path)
        elif os.path.getsize(full) == 0:
            problems.append("empty: " + path)
    for problem in problems:
        print(problem)
    if problems:
        sys.exit(1)
    print("%d required documents and workflow files present" % len(REQUIRED))


if __name__ == "__main__":
    main()
