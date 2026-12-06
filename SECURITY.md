# Security policy

CopyMyLife is a university team project. This page says how to report a vulnerability responsibly and what to expect. It makes **no** promise of a response time, a bug bounty, a certification or legal compliance, and no outside security review of the project has taken place.

## Reporting a vulnerability
**Do not open a public issue, pull request or discussion with exploit details.**

Report privately to the Project Manager of the team:

- **Contact: `[OWNER TO FILL IN: private e-mail address or other private channel of the Project Manager]`**. This file deliberately names no address because none has been agreed in the repository; the owner must add one before the project is shared widely.
- If the repository owner has enabled GitHub's *Private vulnerability reporting* (Security tab, "Report a vulnerability"), you may use that instead. Whether it is enabled has not been verified.

Please include: what you found, where (page or endpoint), the steps to reproduce on **your own test account**, and what you think the impact is.

## What not to do
- Do not access, change, delete or download other members' data. Use accounts you created yourself.
- Do not run automated scanners, load tests, brute-force or denial-of-service attacks against the production site (https://copymylife-production.up.railway.app) or any shared environment. A local copy of the application is easy to run: see [docs/DEVELOPER_SETUP.md](docs/DEVELOPER_SETUP.md); `scripts/security_probe.py` is a local-only probe that refuses non-local addresses.
- Do not send spam, e-mail other people or test the password-reset and e-mail flows with addresses you do not own.
- Never include real credentials, tokens or member data in a report.

## What happens next (intent, not a guarantee)
The team will read the report, reproduce it on a local copy, decide the severity, fix it on a branch with a regression test, and tell the reporter when it is fixed. Fixes reach production only when the project owner deploys them (production is deployed from a separate repository, see [docs/operations/OPERATIONS.md](docs/operations/OPERATIONS.md)). Handling inside the team follows [docs/operations/INCIDENT_RESPONSE.md](docs/operations/INCIDENT_RESPONSE.md).

## Scope
In scope: the application in this repository (Spring Boot backend, static pages, Python AI service) as run locally. Out of scope: Railway, GitHub, Mailjet, Google and other providers (report those to them), social engineering of team members, physical access.

## Where to read more
- [docs/security/SECURITY_AND_PRIVACY.md](docs/security/SECURITY_AND_PRIVACY.md): controls, known weaknesses and open findings.
- [docs/security/THREAT_MODEL.md](docs/security/THREAT_MODEL.md): assets, actors, threats.
- [docs/security/ACCOUNT_DELETION.md](docs/security/ACCOUNT_DELETION.md) and [docs/security/DATA_RETENTION.md](docs/security/DATA_RETENTION.md): personal data and deletion.
- [docs/audit/SECURITY_PRIVACY_2026-12-06.md](docs/audit/SECURITY_PRIVACY_2026-12-06.md): the latest audit.
