# Code freeze: meeting agenda and announcement template

## Verified status

- **Freeze date: 5 December 2026.** The project owner reported on 2026-12-05 that the team confirmed this date; it is recorded in the README.
- **Evidence:** no meeting minutes, chat export or signed announcement exists in the repository, and GitHub shows no review or comment on the related pull requests. The confirmation is therefore *reported*, not documented. If the instructor asks for proof, attach the team message or minutes here.
- **Release of the freeze rules in practice:** from 2026-12-05 the repository received the baseline synchronisation (PR #10), documentation (PRs #11 and #14) and one logged bug fix (Issue #12, PR #13). No other feature work was merged.

The text below is the original template and agenda, kept as prepared (the placeholders `<confirmed date>` mean 5 December 2026).

---


## Meeting agenda (15 minutes)
1. Confirm the freeze date (**5 December 2026**).
2. Read the freeze rules (below).
3. Walk through `docs/qa/week13-issue-review.md`: every open issue, Fix now or Accepted.
4. Decide where the Beta is tagged (the repositories differ, see the issue review, section 4).
5. Assign owners: reviewer for the sign-in fix, a QA account for the 13 blocked tests, release publisher.
6. Defense questions: how the freeze was kept.

## Announcement to teammates
> Subject: CopyMyLife code freeze from <confirmed date>
>
> From <confirmed date> no new features are merged. Only fixes for bugs already logged as GitHub Issues are allowed. Every fix needs a pull request that names its issue, a review by another member, and a retest on staging before production. No unrelated refactoring or cosmetic redesign. Anything else breaks the freeze and will be questioned at the defense.
> The Beta tag and release notes are prepared; the known limitations are in docs/qa/week13-issue-review.md. Please reply "confirmed" so we can record the date in the README.

## README wording (add after the team confirms)
> **Code freeze:** in effect from <confirmed date>. Only fixes for logged GitHub Issues are merged, each through a reviewed pull request and a staging retest. Beta: <tag> (<release URL>). Known limitations: docs/qa/week13-issue-review.md.
