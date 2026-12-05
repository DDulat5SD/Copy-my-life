package com.copymylife.copymylife.model;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A requested change of a member's sign-in email, waiting for the new address to be confirmed.
 * At most one per member; the account keeps its old email until the link is opened. Only a hash
 * of the link's token is stored. db/manual/email_change_requests.sql makes the same table.
 */
@Entity
@Table(name = "email_change_requests",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_email_change_requests_user", columnNames = "user_id"),
                @UniqueConstraint(name = "uk_email_change_requests_token", columnNames = "token_hash")
        })
public class EmailChangeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_email_change_requests_user"))
    private User user;

    @Column(name = "new_email", nullable = false, length = 255)
    private String newEmail;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getNewEmail() {
        return newEmail;
    }

    public void setNewEmail(String newEmail) {
        this.newEmail = newEmail;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
