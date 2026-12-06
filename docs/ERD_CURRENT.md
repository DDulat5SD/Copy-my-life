# Current database model (Week 14)

Generated on 2026-12-05 from the **actual PostgreSQL schema** of the production backup taken before the QA2 release (`copymylife-before-qa2-20261205.dump`, restored into an isolated database), and cross-checked against the 40 JPA entities in `src/main/java/com/copymylife/copymylife/model` (40 entities, 40 tables). It replaces nothing: the original [CopyMyLife ERD.png](CopyMyLife%20ERD.png) is left untouched as the Milestone 1 diagram and is **outdated** (see the comparison below). Foreign keys come from the database constraints; columns and types are the live ones.

> **Source-of-truth note (2026-12-06).** The tables and columns below were compared with a schema created from scratch by the current code on an isolated local PostgreSQL: **40 tables, 284 columns, identical**. What the diagram does not show: check constraints, triggers and partial or expression indexes, some of which exist only if a script from `db/manual` was run (see [database/DATABASE_GUIDE.md](database/DATABASE_GUIDE.md) and [database/MANUAL_SQL_SCRIPTS.md](database/MANUAL_SQL_SCRIPTS.md)). When the entities change, update this file; when this file and the entity classes disagree, the entity classes are right.

> **Database-safety audit (2026-12-06).** Re-checked against the reference schema: no table or column changed. The diagram still omits triggers, partial and expression indexes and `CHECK` constraints; [database/DATABASE_GUIDE.md](database/DATABASE_GUIDE.md) section 4.1 lists the verified rules and `db/manual/schema_protections_verify.sql` checks the ones a Hibernate-only database lacks.

## Entity-relationship diagram

```mermaid
erDiagram
    admin_reward_actions {
        bigint id PK
        varchar action_type
        bigint admin_user_id
        bigint corrects_action_id
        timestamptz created_at
        varchar item_code
        int points_delta
        varchar reason
        varchar request_key
        bigint target_user_id
        bigint transaction_id
        int xp_delta
    }
    assistant_decisions {
        bigint id PK
        timestamptz decided_at
        varchar decision
        varchar kind
        int planned_minutes
        int suggested_minutes
        bigint routine_habit_id FK
        bigint user_id FK
    }
    assistant_preferences {
        bigint id PK
        time available_from
        time available_to
        int break_every_minutes
        int break_minutes
        time breakfast_time
        varchar commitments
        time dinner_time
        time exercise_time
        int focus_block_minutes
        varchar intensity
        time lunch_time
        int meal_minutes
        varchar rest_frequency
        time sleep_time
        timestamptz updated_at
        time wake_time
        bigint user_id FK
    }
    calendar_event_exceptions {
        bigint id PK
        timestamptz created_at
        date occurrence_date
        bigint event_id FK
    }
    calendar_events {
        bigint id PK
        varchar repeat_type
        date start_date
        time start_time
        bigint routine_id FK
        bigint user_id FK
        date original_date
        bigint series_id FK
    }
    categories {
        bigint id PK
        varchar name
        varchar name_key
        int position
    }
    email_change_requests {
        bigint id PK
        timestamptz created_at
        timestamptz expires_at
        varchar new_email
        varchar token_hash
        bigint user_id FK
    }
    friendships {
        bigint id PK
        timestamp created_at
        varchar status
        timestamp updated_at
        bigint receiver_id FK
        bigint sender_id FK
    }
    habit_completions {
        bigint id PK
        date completed_date
        bigint habit_id FK
        bigint user_id FK
        timestamptz started_at
        timestamptz completed_at
        bigint routine_completion_id FK
        bigint routine_habit_id FK
        varchar status
        int planned_minutes
        int reported_minutes
    }
    habits {
        bigint id PK
        varchar description
        int duration_minutes
        varchar title
        bigint routine_id FK
        bigint user_id FK
    }
    liked_routines {
        bigint id PK
        bigint routine_id FK
        bigint user_id FK
        timestamp created_at
    }
    password_reset_token {
        bigint id PK
        timestamp expires_at
        varchar token
        bigint user_id FK
    }
    post_comments {
        bigint id PK
        timestamptz created_at
        varchar text
        bigint post_id FK
        bigint user_id FK
    }
    post_likes {
        bigint id PK
        timestamptz created_at
        bigint post_id FK
        bigint user_id FK
    }
    posts {
        bigint id PK
        timestamptz created_at
        varchar image_url
        boolean is_public
        varchar text
        timestamptz updated_at
        bigint user_id FK
        timestamptz hidden_at
    }
    reminder_deliveries {
        bigint id PK
        timestamptz delivered_at
        date occurrence_date
        varchar reminder_key
        bigint user_id FK
    }
    reminder_settings {
        bigint id PK
        boolean enabled
        int lead_minutes
        timestamptz updated_at
        bigint user_id FK
    }
    reports {
        bigint id PK
        bigint reporter_id FK
        bigint reported_user_id FK
        bigint reported_comment_id FK
        varchar type
        varchar reason
        varchar details
        varchar status
        timestamp created_at
        bigint reviewed_by_id FK
        timestamp reviewed_at
        varchar review_note
        varchar action_taken
        bigint reported_routine_id FK
        bigint reported_post_id FK
        bigint reported_post_comment_id FK
    }
    revoked_tokens {
        bigint id PK
        timestamptz expires_at
        timestamptz revoked_at
        varchar token_hash
        bigint user_id FK
    }
    reward_accounts {
        bigint user_id FK
        timestamptz created_at
        int freeze_count
        bigint points_balance
        int streak_best
        int streak_current
        date streak_settled_through
        date streak_started_on
        varchar time_zone
        timestamptz updated_at
        bigint xp_total
        timestamptz zone_changed_at
    }
    reward_transactions {
        bigint id PK
        timestamptz created_at
        varchar idempotency_key
        varchar item_code
        date local_date
        int points_delta
        bigint routine_completion_id
        bigint routine_id
        varchar type
        int xp_delta
        bigint user_id FK
    }
    routine_category_votes {
        bigint id PK
        timestamptz created_at
        bigint category_id FK
        bigint routine_id FK
        bigint user_id FK
    }
    routine_category_votings {
        bigint id PK
        timestamptz closed_at
        timestamptz closes_at
        timestamptz opened_at
        varchar winner_name
        bigint routine_id FK
        bigint winner_category_id FK
    }
    routine_comment_likes {
        bigint id PK
        timestamptz created_at
        bigint comment_id FK
        bigint user_id FK
    }
    routine_comments {
        bigint id PK
        timestamp created_at
        varchar text
        bigint routine_id FK
        bigint user_id FK
        bigint parent_comment_id FK
        timestamp deleted_at
        boolean deleted
    }
    routine_completions {
        bigint id PK
        date completed_date
        bigint routine_id FK
        bigint user_id FK
        timestamptz started_at
        timestamptz completed_at
        timestamptz ended_at
        timestamptz expires_at
        varchar planned_step_ids
    }
    routine_habits {
        bigint id PK
        bigint routine_id FK
        bigint habit_id FK
        int position
        timestamptz paused_at
        varchar notes
        varchar repeat_days
        time start_time
        timestamptz removed_at
    }
    routine_ratings {
        bigint id PK
        int value
        bigint routine_id FK
        bigint user_id FK
        timestamp updated_at
    }
    routines {
        bigint id PK
        double_precision average_rating
        boolean built_in
        varchar category
        boolean completed
        varchar description
        int duration_minutes
        varchar image_url
        boolean is_public
        bigint rating_count
        varchar title
        bigint user_id FK
        boolean deleted
        timestamptz hidden_at
        bigint copied_from_id FK
    }
    saved_habits {
        bigint id PK
        bigint habit_id FK
        bigint user_id FK
    }
    saved_posts {
        bigint id PK
        timestamptz created_at
        bigint post_id FK
        bigint user_id FK
    }
    saved_routines {
        bigint id PK
        bigint routine_id FK
        bigint user_id FK
        timestamp created_at
    }
    site_ratings {
        bigint id PK
        int value
        bigint user_id FK
    }
    streak_active_days {
        bigint id PK
        timestamptz created_at
        date local_date
        bigint user_id FK
    }
    streak_days {
        bigint id PK
        timestamptz created_at
        date local_date
        boolean scheduled
        varchar status
        bigint user_id FK
    }
    todo_lists {
        bigint id PK
        timestamptz created_at
        boolean is_public
        varchar title
        timestamptz updated_at
        bigint user_id FK
    }
    todo_tasks {
        bigint id PK
        timestamptz created_at
        boolean done
        int position
        varchar text
        bigint todo_list_id FK
    }
    user_follows {
        bigint id PK
        timestamp created_at
        bigint follower_id FK
        bigint following_id FK
    }
    user_reward_items {
        bigint id PK
        timestamptz acquired_at
        boolean equipped
        varchar item_code
        varchar slot
        bigint user_id FK
    }
    users {
        bigint id PK
        varchar avatar_url
        varchar bio
        varchar email
        varchar name
        varchar password
        varchar username
        varchar role
        boolean banned
        varchar profession
        varchar goals
        varchar interests
        int token_version
        timestamptz profile_hidden_at
    }
    routine_habits ||--o{ assistant_decisions : "routine_habit_id"
    users ||--o{ assistant_decisions : "user_id"
    users ||--o{ assistant_preferences : "user_id"
    calendar_events ||--o{ calendar_event_exceptions : "event_id"
    routines ||--o{ calendar_events : "routine_id"
    calendar_events ||--o{ calendar_events : "series_id"
    users ||--o{ calendar_events : "user_id"
    users ||--o{ email_change_requests : "user_id"
    users ||--o{ friendships : "receiver_id"
    users ||--o{ friendships : "sender_id"
    habits ||--o{ habit_completions : "habit_id"
    routine_completions ||--o{ habit_completions : "routine_completion_id"
    routine_habits ||--o{ habit_completions : "routine_habit_id"
    users ||--o{ habit_completions : "user_id"
    routines ||--o{ habits : "routine_id"
    users ||--o{ habits : "user_id"
    routines ||--o{ liked_routines : "routine_id"
    users ||--o{ liked_routines : "user_id"
    users ||--o{ password_reset_token : "user_id"
    posts ||--o{ post_comments : "post_id"
    users ||--o{ post_comments : "user_id"
    posts ||--o{ post_likes : "post_id"
    users ||--o{ post_likes : "user_id"
    users ||--o{ posts : "user_id"
    users ||--o{ reminder_deliveries : "user_id"
    users ||--o{ reminder_settings : "user_id"
    routine_comments ||--o{ reports : "reported_comment_id"
    post_comments ||--o{ reports : "reported_post_comment_id"
    posts ||--o{ reports : "reported_post_id"
    routines ||--o{ reports : "reported_routine_id"
    users ||--o{ reports : "reported_user_id"
    users ||--o{ reports : "reporter_id"
    users ||--o{ reports : "reviewed_by_id"
    users ||--o{ revoked_tokens : "user_id"
    users ||--o{ reward_accounts : "user_id"
    users ||--o{ reward_transactions : "user_id"
    categories ||--o{ routine_category_votes : "category_id"
    routines ||--o{ routine_category_votes : "routine_id"
    users ||--o{ routine_category_votes : "user_id"
    routines ||--o{ routine_category_votings : "routine_id"
    categories ||--o{ routine_category_votings : "winner_category_id"
    routine_comments ||--o{ routine_comment_likes : "comment_id"
    users ||--o{ routine_comment_likes : "user_id"
    routine_comments ||--o{ routine_comments : "parent_comment_id"
    routines ||--o{ routine_comments : "routine_id"
    users ||--o{ routine_comments : "user_id"
    routines ||--o{ routine_completions : "routine_id"
    users ||--o{ routine_completions : "user_id"
    habits ||--o{ routine_habits : "habit_id"
    routines ||--o{ routine_habits : "routine_id"
    routines ||--o{ routine_ratings : "routine_id"
    users ||--o{ routine_ratings : "user_id"
    routines ||--o{ routines : "copied_from_id"
    users ||--o{ routines : "user_id"
    habits ||--o{ saved_habits : "habit_id"
    users ||--o{ saved_habits : "user_id"
    posts ||--o{ saved_posts : "post_id"
    users ||--o{ saved_posts : "user_id"
    routines ||--o{ saved_routines : "routine_id"
    users ||--o{ saved_routines : "user_id"
    users ||--o{ site_ratings : "user_id"
    users ||--o{ streak_active_days : "user_id"
    users ||--o{ streak_days : "user_id"
    users ||--o{ todo_lists : "user_id"
    todo_lists ||--o{ todo_tasks : "todo_list_id"
    users ||--o{ user_follows : "follower_id"
    users ||--o{ user_follows : "following_id"
    users ||--o{ user_reward_items : "user_id"
```

## Tables by area

| Area | Tables |
|---|---|
| Accounts, sessions and profile | `users`, `password_reset_token`, `email_change_requests`, `revoked_tokens`, `user_follows`, `friendships` |
| Routines, habits and calendar | `routines`, `habits`, `routine_habits`, `calendar_events`, `calendar_event_exceptions`, `categories`, `routine_category_votes`, `routine_category_votings`, `saved_habits`, `saved_routines`, `liked_routines`, `routine_ratings`, `site_ratings` |
| Tracking and reminders | `habit_completions`, `routine_completions`, `streak_days`, `streak_active_days`, `reminder_settings`, `reminder_deliveries` |
| Comments, posts and to-do lists | `routine_comments`, `routine_comment_likes`, `posts`, `post_likes`, `post_comments`, `saved_posts`, `todo_lists`, `todo_tasks` |
| Rewards and Shop | `reward_accounts`, `reward_transactions`, `user_reward_items`, `admin_reward_actions` |
| Moderation and assistant | `reports`, `assistant_preferences`, `assistant_decisions` |

Unique constraints that matter for the rules in the SRS (from the live schema): one site rating per user, one comment like per user and comment, one reward ledger key per user (`uk_reward_transactions_user_key`), one owned item per user (`uk_user_reward_items_user_item`), one friendship per pair, one category vote per user and routine, and a case-insensitive unique e-mail (`users_email_lower_uq`).

## Comparison with the original `CopyMyLife ERD.png`

The PNG shows **13 tables**; the database has **40**. Differences below are facts about the live schema; the PNG was not edited because it is an image exported from dbdiagram.io (the source diagram was not found in the repository).

### Tables missing from the PNG (27)

`admin_reward_actions`, `assistant_decisions`, `assistant_preferences`, `calendar_event_exceptions`, `categories`, `email_change_requests`, `friendships`, `post_comments`, `post_likes`, `posts`, `reminder_deliveries`, `reminder_settings`, `reports`, `revoked_tokens`, `reward_accounts`, `reward_transactions`, `routine_category_votes`, `routine_category_votings`, `routine_comment_likes`, `routine_habits`, `saved_posts`, `streak_active_days`, `streak_days`, `todo_lists`, `todo_tasks`, `user_follows`, `user_reward_items`

### Columns missing from the PNG in tables it does show

| Table | Columns in the database but not in the PNG |
|---|---|
| `users` | `role`, `banned`, `profession`, `goals`, `interests`, `token_version`, `profile_hidden_at` |
| `routines` | `average_rating`, `completed`, `rating_count`, `deleted`, `hidden_at`, `copied_from_id` |
| `calendar_events` | `original_date`, `series_id` |
| `habit_completions` | `started_at`, `completed_at`, `routine_completion_id`, `routine_habit_id`, `status`, `planned_minutes`, `reported_minutes` |
| `saved_habits` | none |
| `routine_completions` | `started_at`, `completed_at`, `ended_at`, `expires_at`, `planned_step_ids` |
| `habits` | `user_id` |
| `liked_routines` | `created_at` |
| `saved_routines` | `created_at` |
| `routine_comments` | `parent_comment_id`, `deleted_at`, `deleted` |
| `routine_ratings` | `updated_at` |
| `site_ratings` | none |
| `password_reset_token` | none |

### Required correction

Re-export the diagram from the dbdiagram.io source (or paste the Mermaid block above) so that the 27 missing tables and the added columns appear. Until then, use this file as the current model and the PNG as the Milestone 1 snapshot.
