# CopyMyLife documentation index

Start here. Every document in `docs/` is listed once, grouped by purpose. **Status** says whether it describes the current system (**current**), a point in time (**historical**, kept unchanged on purpose) or a proposal. Course-required file names and older links were **not** changed: no document was moved in the 2026-12-06 audit, so every earlier link still works.

Project overview, local installation and test commands: [../README.md](../README.md). Setup for a new developer: [DEVELOPER_SETUP.md](DEVELOPER_SETUP.md).

## Which document answers which question

| I want to know... | Read |
|---|---|
| what the product must do | [SRS.md](SRS.md), then [Traceability_Table.md](Traceability_Table.md) |
| how the system is built and talks to itself | [architecture/SYSTEM_ARCHITECTURE.md](architecture/SYSTEM_ARCHITECTURE.md) |
| which endpoints exist and who may call them | [architecture/API_REFERENCE.md](architecture/API_REFERENCE.md) |
| which environment variable does what | [architecture/CONFIGURATION.md](architecture/CONFIGURATION.md) |
| what the database looks like and which file is authoritative | [database/DATABASE_GUIDE.md](database/DATABASE_GUIDE.md) and [ERD_CURRENT.md](ERD_CURRENT.md) |
| which SQL to run by hand, in which order | [database/MANUAL_SQL_SCRIPTS.md](database/MANUAL_SQL_SCRIPTS.md) |
| how to deploy, roll back, and what to do in an incident | [DEPLOY.md](DEPLOY.md), [operations/OPERATIONS.md](operations/OPERATIONS.md) |
| what is protected and what is not | [security/SECURITY_AND_PRIVACY.md](security/SECURITY_AND_PRIVACY.md) |
| what was tested and what passed | [qa/test-cases.md](qa/test-cases.md), [CHARTER.md](CHARTER.md) |
| how to prepare the Milestone 3 defense | [defense/MVP3_SUBMISSION.md](defense/MVP3_SUBMISSION.md) |
| what is protected, how to report a vulnerability, what to do in an incident | [security/THREAT_MODEL.md](security/THREAT_MODEL.md), [../SECURITY.md](../SECURITY.md), [operations/INCIDENT_RESPONSE.md](operations/INCIDENT_RESPONSE.md) |
| what the last repository audit found | [audit/REPO_AUDIT_2026-12-06.md](audit/REPO_AUDIT_2026-12-06.md) |
| how to back up and restore the database, and what the database safety audit found | [database/BACKUP_AND_RECOVERY.md](database/BACKUP_AND_RECOVERY.md), [audit/DATABASE_SAFETY_2026-12-06.md](audit/DATABASE_SAFETY_2026-12-06.md) |

## 1. Requirements and scope
| Document | Status | Note |
|---|---|---|
| [SRS.md](SRS.md) | current | 47 stories (45 Done, 1 Partial, 1 Deferred), 140 acceptance criteria |
| [Traceability_Table.md](Traceability_Table.md) | current | story -> criterion -> test case matrix; **generated**, do not hand-edit counts |
| [CHARTER.md](CHARTER.md) | current | **project-derived** status page. The original Milestone 2 Charter and tier are not available to the team; no tier or instructor approval is claimed |
| [FEATURE_INVENTORY.md](FEATURE_INVENTORY.md) | current (Week 14) | every implemented feature, its story and where it runs |
| [UserFlowAndFigma](UserFlowAndFigma) | current | plain text, no extension (name kept for the course); user flows and the Figma link |
| [ai-routine-assistant-v1.md](ai-routine-assistant-v1.md), [us-07-progress-status.md](us-07-progress-status.md), [us-12-creator-statistics.md](us-12-creator-statistics.md), [us-16-saved-posts.md](us-16-saved-posts.md), [us-22-routine-reminders.md](us-22-routine-reminders.md), [us-24-report-content.md](us-24-report-content.md) | current, per feature | feature notes written at delivery time; the code and the API reference win on details |

## 2. Architecture and API
| Document | Status |
|---|---|
| [architecture/SYSTEM_ARCHITECTURE.md](architecture/SYSTEM_ARCHITECTURE.md) | current (2026-12-06) |
| [architecture/API_REFERENCE.md](architecture/API_REFERENCE.md) | current; tables **generated** by `scripts/generate_api_reference.py` |
| [architecture/CONFIGURATION.md](architecture/CONFIGURATION.md) | current |
| [../ai/README.md](../ai/README.md) | current; AI service model, score and API (mentions a developer-machine model path) |
| [INTEGRATION.md](INTEGRATION.md) | historical (how the application was merged into this repository, 2026-11-21) |

## 3. Database and ERD
| Document | Status |
|---|---|
| [database/DATABASE_GUIDE.md](database/DATABASE_GUIDE.md) | current; source-of-truth rules, constraints, deletion, findings |
| [ERD_CURRENT.md](ERD_CURRENT.md) | current; Mermaid ERD of 40 tables, verified against a fresh schema |
| [CopyMyLife ERD.png](CopyMyLife%20ERD.png) | **outdated** (13 of 40 tables); Milestone 1 snapshot kept for the course |
| [database/MANUAL_SQL_SCRIPTS.md](database/MANUAL_SQL_SCRIPTS.md) | current; catalogue of `../db/manual/*.sql` (30 files); ordering hazard fixed 2026-12-06 |
| [database/BACKUP_AND_RECOVERY.md](database/BACKUP_AND_RECOVERY.md) | current; verified facts, unknowns and a tested backup/restore runbook (a proposal, not a policy) |
| [database/MIGRATION_STRATEGY.md](database/MIGRATION_STRATEGY.md) | **proposal**, not adopted; baselining, manual-SQL handling and guard rails detailed 2026-12-06 |
| [database/reference/schema-generated-fresh-db.sql](database/reference/schema-generated-fresh-db.sql) | reference only, **do not run** against an existing database |

## 4. Deployment and operations
| Document | Status |
|---|---|
| [DEPLOY.md](DEPLOY.md) | current; read its status note (production deploys from a separate repository today) |
| [operations/OPERATIONS.md](operations/OPERATIONS.md) | current; health checks, monitoring gaps, incident steps, rollback |
| [operations/CI.md](operations/CI.md) | current; pull-request checks, troubleshooting, limits (workflow not yet run on GitHub) |

## 5. Security and privacy
| Document | Status |
|---|---|
| [security/SECURITY_AND_PRIVACY.md](security/SECURITY_AND_PRIVACY.md) | current; technical, **not** a compliance statement or a penetration test; update note 2026-12-06 |
| [security/THREAT_MODEL.md](security/THREAT_MODEL.md) | current (2026-12-06); assets, actors, threats, status |
| [security/ACCOUNT_DELETION.md](security/ACCOUNT_DELETION.md) | current; verified behaviour plus a tested design that is **not implemented** |
| [security/DATA_RETENTION.md](security/DATA_RETENTION.md) | current inventory; the retention schedule is a **proposal** |
| [../SECURITY.md](../SECURITY.md) | responsible-disclosure policy; contact line to be filled in by the owner |
| [operations/INCIDENT_RESPONSE.md](operations/INCIDENT_RESPONSE.md) | guidance, never rehearsed |

## 6. Quality assurance and test evidence
| Document | Status |
|---|---|
| [qa/test-cases.md](qa/test-cases.md) | current; 328 cases, production and staging kept separate |
| [qa/coverage-gap-closure.md](qa/coverage-gap-closure.md) | current; 121 of 140 criteria have a manual test; the 19 gaps and why |
| [qa/production-qa-runbook.md](qa/production-qa-runbook.md) | current status block on top; the body is the historical how-to |
| [qa/week13-production-results.md](qa/week13-production-results.md) | historical summary with dated updates |
| [qa/week13-issue-review.md](qa/week13-issue-review.md) | current; issues, labels, known limitations |
| [qa/code-freeze-announcement.md](qa/code-freeze-announcement.md) | current; freeze rules from 2026-12-05 |
| [qa/week10-original-test-cases.md](qa/week10-original-test-cases.md) | historical (the original 15 cases) |
| `qa/evidence/` | evidence: scripts and result JSON of every run; never delete |

## 7. Releases
| Document | Status |
|---|---|
| [releases/v0.9-beta.md](releases/v0.9-beta.md) | release record of `v0.9.2-beta` with a status update on top |
| [RELEASE_NOTES.md](RELEASE_NOTES.md) | historical (0.9.0, 2026-11-21) |
| [WEEK13_RELEASE.md](WEEK13_RELEASE.md) | historical snapshot (2026-11-21) |
| [BASELINE_SYNC.md](BASELINE_SYNC.md) | historical (one-time alignment with production `1fbd518`) |

## 8. Defense and submission (Milestone 3)
| Document | Status |
|---|---|
| [defense/MVP3_SUBMISSION.md](defense/MVP3_SUBMISSION.md) | current; Moodle text, the six links, PM checklist |
| [defense/MVP3_DEMO_SCRIPT.md](defense/MVP3_DEMO_SCRIPT.md) | current; the 4 + 3 + 3 + 5 minute plan |
| [defense/MVP3_QA.md](defense/MVP3_QA.md) | current; evidence and prepared answers |
| [defense/LIVE_DEMO_CHECKLIST.md](defense/LIVE_DEMO_CHECKLIST.md) | current; clean-account demo on production |

These four files were deleted by commit `f10516b` ("Delete docs/defense directory") and **restored** from `5a02b71` by the 2026-12-06 audit.

## 9. Audit
| Document | Status |
|---|---|
| [audit/REPO_AUDIT_2026-12-06.md](audit/REPO_AUDIT_2026-12-06.md) | findings with severity, evidence and action |
| [audit/VALIDATION_2026-12-06.md](audit/VALIDATION_2026-12-06.md) | what was run and what it returned |
| [audit/SECURITY_PRIVACY_2026-12-06.md](audit/SECURITY_PRIVACY_2026-12-06.md) | security and privacy audit: findings SP-01 to SP-14, verification, fixes, proposals |
| [audit/DATABASE_SAFETY_2026-12-06.md](audit/DATABASE_SAFETY_2026-12-06.md) | database safety audit: findings DB-01 to DB-11, the SQL ordering defect (reproduced and fixed), integrity probes, backup drill |

## 10. Other files in `docs/`
`images/` holds the three screenshots used by the README (taken 2026-12-05).

## Rules for editing documentation
1. A historical document gets a dated **status note on top**; its original text is not rewritten.
2. Production results and staging results are never merged into one number. "Not run" is never turned into "pass".
3. Never write a credential, token, QA e-mail or password into any file. QA credential files stay outside the repository.
4. After changing a story, criterion or test, regenerate the traceability counts and run `python scripts/check_links.py` (see [audit/VALIDATION_2026-12-06.md](audit/VALIDATION_2026-12-06.md)).
5. Do not claim an approval, a tier, a backup policy or a compliance status that is not recorded somewhere you can cite.
