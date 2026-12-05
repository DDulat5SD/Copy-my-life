package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;

public class CommentResponse {

    // Rewards 1.0: the member's equipped cosmetics; left out when there are none.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UserCosmetics cosmetics;

    private Long id;
    private Long parentId;
    private Long userId;
    private String text;
    private String userName;
    private String avatarUrl;
    private LocalDateTime createdAt;
    private String username;

    // Its likes as stored, and whether the viewer is one of them.
    private long likeCount;

    private boolean likedByMe;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(
            LocalDateTime createdAt
    ) {
        this.createdAt = createdAt;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(
            String username
    ) {
        this.username = username;
    }

    public long getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(long likeCount) {
        this.likeCount = likeCount;
    }

    public boolean isLikedByMe() {
        return likedByMe;
    }

    public void setLikedByMe(boolean likedByMe) {
        this.likedByMe = likedByMe;
    }

    public UserCosmetics getCosmetics() {
        return cosmetics;
    }

    public void setCosmetics(UserCosmetics cosmetics) {
        this.cosmetics = cosmetics;
    }
}
