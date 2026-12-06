## What and why
<!-- One or two sentences. Link the GitHub Issue if this fixes a logged bug (code freeze: only logged bugs). -->

## What changed
<!-- Files or areas. Say if a database script (db/manual), an endpoint, a page, a workflow or a document changed. -->

## How it was tested
<!-- Commands and results. Local tests must use a *_test database. Say what you did NOT test. -->

## Checklist
- [ ] `python scripts/check_links.py`, `python scripts/check_required_docs.py` and `python scripts/generate_api_reference.py --check` pass
- [ ] Tests for the area I changed pass locally (the CI subset is not a full regression test)
- [ ] New or changed endpoint: owner check, regression test, API reference regenerated
- [ ] Database change: guarded `db/manual` script, ERD updated, rollback noted
- [ ] No credentials, tokens, member data, dumps or machine-specific paths added
- [ ] A reviewer other than me was asked
- [ ] I did not change production or staging settings, and nothing here deploys by itself

## Notes for the owner
<!-- Anything needed in the production source repository or in Railway after merging. -->
