# Archive

Files kept for the project's history and for grading. **Nothing here is built, served, tested or deployed**, and nothing in the application, the scripts, the workflows or the tests refers to it. Do not copy code from here into the application without checking it against the current version.

## `legacy-frontend-prototypes/`
The team's earlier static pages (the oldest commit that touches them is from 2026-09-16). Moved here on 2026-12-06 with `git mv`, so `git log --follow <file>` still shows each file's full history. Before that they sat in the repository root and in a root-level `static/` folder, where they were easy to mistake for the real frontend.

| Archived path | Current version used by the application |
|---|---|
| `root/main.html`, `root/main.css`, `root/profile.html`, `root/profile.css`, `root/forgot-password.html`, `root/forgot-password.css` | `src/main/resources/static/` (same names, newer content) |
| `static/Explore.html`, `static/Explore_Style.css`, `static/login.*`, `static/signin.*`, `static/main.*`, `static/profile.*`, `static/forgot-password.*`, `static/routine.html` | `src/main/resources/static/` (same names, newer content) |
| `root/View-routine-page.html`, `.js`, `.css` | early prototype of `src/main/resources/static/routine.html` |

Facts checked before the move (2026-12-06):
- Spring Boot serves only `src/main/resources/static/` and `/uploads/**`; Maven packages only `src/main/resources`; no Dockerfile, workflow, script or test reads the old paths (the tests read `src/main/resources/static`); the only mentions were in [../docs/INTEGRATION.md](../docs/INTEGRATION.md) and the README.
- `root/forgot-password.html` and `.css` are byte-identical to `static/forgot-password.html` and `.css`; both copies were kept so the history of each stays intact.

Whether to delete them for good is a team decision; they are small (about 290 KB in total, 22 files).
