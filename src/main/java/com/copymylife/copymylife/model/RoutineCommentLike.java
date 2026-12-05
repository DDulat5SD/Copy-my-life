package com.copymylife.copymylife.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

// One like of one routine comment by one user; the unique key makes a second like impossible.
@Entity
@Table(
        name = "routine_comment_likes",
        uniqueConstraints = @UniqueConstraint(name = "uk_routine_comment_likes_comment_user", columnNames = {"comment_id", "user_id"}),
        indexes = @Index(name = "idx_routine_comment_likes_user", columnList = "user_id")
)
public class RoutineCommentLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comment_id", nullable = false, foreignKey = @ForeignKey(name = "fk_routine_comment_likes_comment"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private RoutineComment comment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_routine_comment_likes_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public RoutineComment getComment() {
        return comment;
    }

    public User getUser() {
        return user;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
