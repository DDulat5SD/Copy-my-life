package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.copymylife.copymylife.model.FriendStatus;

import java.time.LocalDateTime;

public class FriendRequestResponse {

    // Rewards 1.0: the member's equipped cosmetics; left out when there are none.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UserCosmetics cosmetics;

    private Long requestId;
    private Long userId;
    private String name;
    private String username;
    private String avatarUrl;
    private FriendStatus status;
    private LocalDateTime createdAt;

    public Long getRequestId() {
        return requestId;
    }

    public void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public FriendStatus getStatus() {
        return status;
    }

    public void setStatus(FriendStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public UserCosmetics getCosmetics() {
        return cosmetics;
    }

    public void setCosmetics(UserCosmetics cosmetics) {
        this.cosmetics = cosmetics;
    }
}
