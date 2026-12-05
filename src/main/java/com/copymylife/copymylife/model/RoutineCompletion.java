package com.copymylife.copymylife.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "routine_completions")
public class RoutineCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "routine_id", nullable = false)
    private Routine routine;

    @Column(name = "completed_date", nullable = false)
    private LocalDate completedDate;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    // Set when the user stops the run, or when it finishes with skipped habits.
    @Column(name = "ended_at")
    private Instant endedAt;

    // Midnight after completed_date in the user's time zone; null on runs started before it existed.
    @Column(name = "expires_at")
    private Instant expiresAt;

    // Rewards 1.0: the routine_habits ids the run planned when it started, comma-separated.
    // Reward progress counts only these steps, so pausing, re-scheduling or adding habits during
    // the run cannot raise it; null on runs started before Rewards (they earn nothing).
    @Column(name = "planned_step_ids", length = 4000)
    private String plannedStepIds;

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Routine getRoutine() {
        return routine;
    }

    public void setRoutine(Routine routine) {
        this.routine = routine;
    }

    public LocalDate getCompletedDate() {
        return completedDate;
    }

    public void setCompletedDate(LocalDate completedDate) {
        this.completedDate = completedDate;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getPlannedStepIds() {
        return plannedStepIds;
    }

    public void setPlannedStepIds(String plannedStepIds) {
        this.plannedStepIds = plannedStepIds;
    }
}
