-- Routine comment likes: the heart on each comment of a routine page, and "Most liked" sorting.
--
-- NOT run automatically. With spring.jpa.hibernate.ddl-auto=update the application creates this
-- same table on start; this script is only needed if that setting is ever turned off.
-- It only adds one new table. No existing table, column or row is changed.
-- A like belongs to its user and to its comment and goes with either (ON DELETE CASCADE), so
-- deleting a routine, a comment or an account works as before.
--
-- Rollback: the previous release ignores the table, so going back needs no database step.
-- To remove it for good (only after going back; this loses comment likes):
--   DROP TABLE routine_comment_likes;
-- Safe to run more than once.

CREATE TABLE IF NOT EXISTS routine_comment_likes (
    id BIGSERIAL PRIMARY KEY,
    comment_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_routine_comment_likes_comment_user UNIQUE (comment_id, user_id),
    CONSTRAINT fk_routine_comment_likes_comment FOREIGN KEY (comment_id) REFERENCES routine_comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_routine_comment_likes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_routine_comment_likes_user ON routine_comment_likes (user_id);
