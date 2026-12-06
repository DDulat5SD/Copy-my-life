# Production QA runbook: finishing the signed-in tests safely

> **Current status (verified 2026-12-06 against [test-cases.md](test-cases.md) and [coverage-gap-closure.md](coverage-gap-closure.md)).** Every case of the 48-case production table now has a production result: **43 PASS, 5 PASS on staging only (guest write requests, deliberately not sent to production), 0 BLOCKED, 0 failing now** (TC-10 failed at the first run, a Minor Issue #12, and was fixed and retested). The signed-in runs with the two dedicated QA accounts (`QA Week14 Tester`, `QA Week14 Tester 2`) passed **125 production steps** in total (31 + 23 + 40 + 13 + 6 + 12 PASS). **TC-41 (Rewards and Shop) is closed:** the owner granted 1000 Points and authorized one Streak Freeze purchase; it was bought once (balance 1010 -> 610), with one ledger row and a harmless same-key replay. Nothing here is still waiting for a QA account or for the purchase.
>
> **Still not run on production (19 acceptance criteria, reasons in [coverage-gap-closure.md](coverage-gap-closure.md)):** mail flows (password reset, e-mail change: need a mailbox the owner controls), administrator cases (need an administrator account and explicit authorization), multi-day streak and Freeze use (need several calendar days), browser-only UI checks, and cases that cannot be created safely. They are listed as gaps, not as passed.
>
> The rest of this runbook was written while those cases were still BLOCKED. It is kept as the record of how they were closed; sentences in the past tense below describe the state at the time.

**Historical status text (kept, superseded by the block above):** Status on 2026-12-05 (updated at the time): the dedicated account `QA Week14 Tester` now exists and the runner was executed on production **without** the optional flags (36 steps: 31 PASS, 0 FAIL, 5 BLOCKED, see [test-cases.md](test-cases.md)). A second script (`production-qa-visibility.py`) then ran the public/private visibility test and the copy of a QA-owned routine with a guaranteed cleanup (23 steps, 23 PASS, plus read-only Rewards checks). Still BLOCKED: Rewards writes and Shop purchases (the check-in, Points and purchases were not authorized), mail flows (a mailbox) and administrator cases. A third script (`production-qa-social.py`) used the two QA accounts for follow/unfollow, likes, comments, replies and removal with the same guaranteed cleanup (40 steps, 40 PASS). Remaining BLOCKED: Rewards writes and Shop purchases, mail flows and administrator cases. This runbook is the path to close them. Nothing in it needs a code change or a deployment.

## What a human must do (about 15 minutes)
1. **Choose a QA identity that is not a real member:** name `QA Week14 Tester`, an e-mail address **controlled by the project owner** (a plus-alias or a spare mailbox). Never use a teammate's or a real user's details.
2. **Register once on the production sign-up page** (https://copymylife-production.up.railway.app/signin.html) with a strong password. Registration needs no e-mail confirmation.
3. **Save the credentials outside the repository**, for example `C:\\Users\\ASUS\\CopyMyLife-audits\\week14\\production-qa.env`:
   ```
   BASE=https://copymylife-production.up.railway.app
   EMAIL=<the QA e-mail>
   PASSWORD=<the QA password>
   ```
   Do not paste it in chat, do not commit it. Tell the assistant only the file path.
4. **Decide which optional steps are allowed** (see the table): `--allow-public` (a QA routine is public for a few seconds) and `--allow-rewards` (the QA account's daily check-in, +10 Points on that account).

## The run
```
python docs/qa/evidence/production-qa-signed-in.py <credentials-file> <results.json> --production [--allow-public] [--allow-rewards]
```
- Without `--production` the script **refuses** to run against the production URL.
- It touches only the QA account's own data and deletes what it created (routines, posts, to-do lists, library habits) at the end.
- It never follows, copies, rates or comments on another member's content, never rates the site (a public statistic), never buys anything, never deletes the account, never calls an admin endpoint.
- The same script was validated on staging with a throwaway account before production use (results in `evidence/`).

## What each production case needs
| Production case | Covered by | Needs |
|---|---|---|
| TC-02 register, TC-07 sign in, TC-13 sign out | the registration in step 2 and runner PQ-01, PQ-37, PQ-38 | the QA account |
| TC-14 profile, TC-26 create routine, TC-28 activities, TC-16 calendar, TC-36 tracking, TC-32 like and comment (own content) | PQ-02 to PQ-20 | the QA account only |
| TC-38 privacy, TC-34 copy | PQ-29 to PQ-31 | `--allow-public` |
| TC-41 check-in | PQ-32, PQ-33 | `--allow-rewards` |
| TC-41 Shop purchase | not automated | Points beyond a new account's (an administrator grant) and explicit authorization: **BLOCKED until 2026-12-05, then PASS** with an owner grant and one authorized purchase (`production-qa-purchase.py`) |
| TC-30 follow, TC-34 copy of another member's routine, TC-32 comment on another member's content | `production-qa-social.py`: **done 2026-12-05, 40 steps, 40 PASS** | a **second QA account** (otherwise real members would be affected); it acts only on a synthetic routine owned by a QA account |
| US-29 password reset, US-30 e-mail change | manual | a mailbox the project owner controls |
| US-25, US-44, US-46 administrator cases | not automated | an administrator account **and** explicit authorization for grants, bans or removals |
| TC-17, 29, 33, 37, 39 guest write protection | passed on staging only | not sent to production (no unauthenticated write requests to production) |

## After the run
- Record every result in [test-cases.md](test-cases.md) as **production** results with the run date and deployment id (`railway deployment list --service CopyMyLife`), separate from staging.
- **Cleanup:** an account with activity cannot be deleted by its owner. Ask an administrator to ban or remove the QA account after the defense, or leave it clearly named `QA Week14 Tester`.
- Any FAIL: open a GitHub Issue with a severity label (see the issue review), fix through a reviewed PR, retest on staging, then on production.

## TC-41: finishing the Shop purchase
**Done on 2026-12-05 (`production-qa-purchase.py`, 6 steps, 6 PASS):** after the project owner granted 1000 Points, one Streak Freeze was bought (1010 -> 610), with one PURCHASE row and one Freeze, and a same-key replay changed nothing. What follows is the original plan, kept as history.

The Rewards and Shop run (`production-qa-rewards.py`, 14 steps: 13 PASS, 1 BLOCKED) found the cheapest item to be **Streak Freeze at 400 Points** and the QA account **390 Points short**. The purchase itself needs one of: (1) an administrator grant of at least 390 Points to the QA account (`POST /admin-api/rewards/users/{id}/grants`, maximum 1,000 per grant; needs an administrator account and explicit authorization), or (2) about six days of normal use (daily check-in 10 Points plus up to two routines a day at 30). Then buy exactly one Streak Freeze, check the Points deduction, the `PURCHASE` ledger row and the inventory, and repeat the same request with the same `Idempotency-Key` to prove it is not charged twice.
