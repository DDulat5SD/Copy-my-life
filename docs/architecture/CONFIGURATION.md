# Configuration and environment variables

Complete reference, checked on 2026-12-06 against `src/main/resources/application.properties`, every `@Value` in `src/main/java`, `ai/*.py` and [.env.example](../../.env.example). **No real value appears here and none must ever be committed.** Spring Boot maps `UPPER_SNAKE_CASE` environment variables onto properties (for example `AI_MATCHING_URL` -> `ai.matching.url`).

## Backend (Spring Boot)

| Variable | Property | Required | Default | Purpose |
|---|---|---|---|---|
| `DB_URL` | `spring.datasource.url` | yes in practice | `jdbc:postgresql://localhost:5432/copymylife` | JDBC URL of the database |
| `DB_USERNAME` | `spring.datasource.username` | **yes** | none | database role |
| `DB_PASSWORD` | `spring.datasource.password` | **yes** | none | database password |
| `JWT_SECRET` | `jwt.secret` | **yes** | none | HMAC key, Base64, at least 32 bytes once decoded. A stray `\r` in it breaks sign-in ([DEPLOY.md](../DEPLOY.md#common-problems-and-solutions)) |
| (property only) | `jwt.expiration` | no | `86400000` (24 h) | token lifetime in ms; not an environment variable in `.env.example` |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | `spring.mail.*` | **yes** (startup) | none | SMTP (Gmail) settings; present but **not used to send** (Mailjet is). Placeholders are enough locally |
| `SPRING_MAIL_HOST` | `spring.mail.host` | no | `smtp.gmail.com` | point at a non-existent host to be sure nothing is sent (staging) |
| `MAILJET_API_KEY`, `MAILJET_SECRET_KEY`, `MAILJET_SENDER_EMAIL` | `EmailService` | **yes** (startup) | none | transactional e-mail (password reset, e-mail change). Placeholders locally: only those two flows fail |
| `APP_BASE_URL` | `EmailService` | no | `http://localhost:8080` | public URL placed in e-mailed links; must be correct in production |
| `PORT` | `server.port` | no | `8080` | HTTP port (Railway injects it) |
| `APP_UPLOAD_DIR` | `app.upload-dir` | no | `uploads` | where avatars and post images are stored; a volume at `/app/uploads` on Railway |
| `APP_TRACKING_DEFAULT_TIME_ZONE` | `app.tracking.default-time-zone` | no | `Asia/Almaty` | time zone used for a member who has none |
| `AI_MATCHING_URL` | `ai.matching.url` | no | `http://127.0.0.1:8001` | base URL of the AI service |
| `AI_MATCHING_TOKEN` | `ai.matching.token` | no | empty | sent as `X-AI-Token`; must equal `CML_AI_TOKEN` |
| `AI_MATCHING_TIMEOUT_SECONDS` | `ai.matching.timeout-seconds` | no | `20` | lifestyle matching timeout |
| `AI_ASSISTANT_TIMEOUT_SECONDS` | `ai.assistant.timeout-seconds` | no | `10` | similar-routine search timeout |
| `APP_REWARDS_ENABLED` | `app.rewards.enabled` | no | **`false`** | Points, XP, Shop on or off. Off on staging, on in production |
| `APP_REWARDS_ADMIN_GRANTS_ENABLED` | `app.rewards.admin.grants.enabled` | no | **`false`** | administrator grants; works only if Rewards are on **and** `db/manual/rewards_admin.sql` was run |
| (property only) | `app.rewards.admin.max-points`, `max-xp` | no | `1000`, `2500` | per-grant limits |
| (property only) | `app.category-voting.count-every-ms` | no | `600000` | how often ended votes are counted |
| `SPRING_JPA_SHOW_SQL` | `spring.jpa.show-sql` | no | `false` | echo SQL (local debugging only) |

Fixed in `application.properties`: `spring.jpa.hibernate.ddl-auto=update`; uploads limited to 5 MB per file and 6 MB per request (`max-swallow-size` 60 MB so an oversized upload is answered cleanly); static files revalidated (`Cache-Control: no-cache` with `Last-Modified`).

Railway-specific values for each environment are in [DEPLOY.md](../DEPLOY.md#environment-variables). That table currently omits `APP_REWARDS_ENABLED` and `APP_REWARDS_ADMIN_GRANTS_ENABLED`; this page is the complete list.

## Tests

| Variable | Purpose |
|---|---|
| `TEST_DB_URL`, `TEST_DB_USERNAME`, `TEST_DB_PASSWORD` | enable the integration tests; the URL must be a **local** database whose name ends in `_test`, otherwise they switch themselves off |
| `CHROME_BIN` | path of Chrome for the browser scripts if it is not in the usual location |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `MAIL_*`, `MAILJET_*` | also needed by `CopyMyLifeApplicationTests`, which starts the real application context |

## AI service (Python)

| Variable | Default | Purpose |
|---|---|---|
| `CML_AI_TOKEN` | empty | shared secret checked in the `X-AI-Token` header (all routes except `GET /health`). Required, at least 32 characters, when `CML_AI_ALLOW_REMOTE=1` |
| `CML_AI_ALLOW_REMOTE` | `0` (Docker image sets `1`) | `1` accepts non-loopback clients |
| `CML_AI_HOST`, `CML_AI_PORT` / `PORT` | `127.0.0.1`, `8001` (Docker: `::`, `PORT`) | listen address |
| `CML_AI_MODEL_DIR` | `ai/models/multilingual-minilm` (Docker: `/models/multilingual-minilm`) | folder with the ONNX model and `tokenizer.json` |
| `CML_AI_THREADS` | `1` (Docker image sets `2`) | ONNX Runtime threads |
| `CML_AI_MAX_BODY_BYTES` | `1000000` | request body limit |

## Secrets rules
- `.env` is git-ignored; only `.env.example` (placeholders) is committed. Staging and production **must have different** `JWT_SECRET`, database credentials and AI tokens; staging mail is disabled on purpose.
- Rotate a secret by changing it in Railway and redeploying; rotating `JWT_SECRET` signs every member out. Rotating `CML_AI_TOKEN` needs the same value on both services.
- If a secret is ever printed in a log, chat or commit, treat it as leaked: rotate it, then remove it from history only if the project owner decides to rewrite history.
