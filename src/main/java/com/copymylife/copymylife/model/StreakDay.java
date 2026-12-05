package com.copymylife.copymylife.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

// Rewards 1.0, Smart Streak: one settled day of one user. Written once and never changed, so
// later schedule edits do not rewrite history; (user_id, local_date) is unique.
@Entity
@Table(
        name = "streak_days",
        uniqueConstraints = @UniqueConstraint(name = "uk_streak_days_user_date", columnNames = {"user_id", "local_date"})
)
public class StreakDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_streak_days_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "local_date", nullable = false)
    private LocalDate localDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private StreakDayStatus status;

    // Whether a routine was planned that day, by the schedule in force before the day was settled.
    @Column(name = "scheduled", nullable = false)
    private boolean scheduled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StreakDay() {
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public LocalDate getLocalDate() {
        return localDate;
    }

    public StreakDayStatus getStatus() {
        return status;
    }

    public boolean isScheduled() {
        return scheduled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
