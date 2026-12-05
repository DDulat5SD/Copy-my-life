# Code freeze: meeting agenda and announcement (draft, nothing has been sent)

No team meeting has been held as far as Claude can verify, and nothing may be written in the README as "agreed" until the team confirms. The date below is a proposal.

## Meeting agenda (15 minutes)
1. Confirm the freeze date (proposed: **5 December 2026**).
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
