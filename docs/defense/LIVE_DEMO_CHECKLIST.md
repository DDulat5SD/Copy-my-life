# Live demo checklist: clean account on production

For the 4-minute Product segment of the Milestone 3 defense (see [MVP3_DEMO_SCRIPT.md](MVP3_DEMO_SCRIPT.md)). The rule: **a clean account on the production URL; no pre-filled accounts, no hand-edited database rows.** Everything below was checked against the code, the test table or a production run; items that are only advice say so.

## The day before (rehearse once, on production)
- [ ] Open https://copymylife-production.up.railway.app as a visitor: the home page loads with site statistics.
- [ ] Run the whole journey once with a throw-away account that you will **not** use on the day, and write down anything that fails. An undeclared defect found live lowers Beta Stability more than an honest report.
- [ ] **No account-deletion feature was found in the application**, so every rehearsal account stays on production. Use obviously named test accounts (for example `Demo Rehearsal`), never a real member's data.
- [ ] Prepare the demo identity: a new name and an e-mail address controlled by a team member. Sign-up needs a name, an e-mail and a password; **no e-mail confirmation** is sent. The password must meet the on-screen rules (at least 8 characters; the page shows the other rules).
- [ ] Do not mistype passwords repeatedly: 10 failed sign-ins for one e-mail lock it for 15 minutes (HTTP 429); the sign-up limit is 10 per address per hour.
- [ ] Browser: Chrome (the only browser tested), zoom 100%, notifications off, one window with these tabs: production, the GitHub repository, the release page, `docs/qa/test-cases.md`, Issue #12, Pull Requests.
- [ ] Open Railway only if you want to show the deployment; production should be deployment `042aefdc` (commit `a69a8e2`) or newer and SUCCESS.

## During the 4 minutes
| # | Step | Expected result | Evidence it works | If it fails |
|---|---|---|---|---|
| 1 | Home page as a visitor | Statistics and starter routines | TC-149 to TC-169 (read-only, production) | Say what you expected and continue with Explore |
| 2 | Explore: category chip, search, open a public routine | Filtered list, routine timeline | read-only production checks | Open a routine directly |
| 3 | Sign up with the clean identity | Account created, signed in, two-step profile setup | TC-02 (owner-executed) | Show the validation message; do not retry more than twice |
| 4 | Create a **private** routine with two 1-minute activities | Saved; overlaps are refused | TC-198 to TC-233 (production, QA account) | Use fewer activities |
| 5 | Start the routine, start the first activity, **talk for about a minute**, complete it, skip the second | Statuses Completed / Skipped | production QA run | An activity can only be completed after its duration: that is not a bug |
| 6 | Rewards: daily check-in, glance at the Shop | +10 Points after the check-in (first check-in creates the Rewards account); Shop lists 30 items | TC-251 to TC-256 read-only; purchases TC-311 to TC-316 on a QA account | **The check-in itself was run by the owner in a browser and never by a tester script on a fresh account: rehearse it the day before.** Skip it if it misbehaves |
| 7 | Switch the theme (Original, Autumn, Dark) | Page recolours | theme checks on staging and production | Skip |

Do **not** demonstrate on the day: password reset or e-mail change (mail flows not tested end to end), administrator pages, buying a Shop item (400 Points are needed and a fresh account earns 10 a day), following or commenting on real members' content.

## After the demo
- [ ] Leave the demo routine private. Do not touch other members' content.
- [ ] Note the clean account's e-mail in a private place (not in Git) so it can be reported if asked.

## Honest limits to say if asked
- The signed-in journey was verified on production with dedicated QA accounts (125 steps) and on staging (47 + 100 + 28 checks); mail flows and administrator functions were not run end to end.
- Staging has Rewards switched off; production has them on.
- Chrome only; Firefox and Safari were not tested.
