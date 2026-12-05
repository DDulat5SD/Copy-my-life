package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

// Someone who follows the user: only what their public profile already shows, and whether
// the user follows them back.
// Two constructors leave Jackson no single creator to take the order from; it stays as before.
@JsonPropertyOrder({"userId", "name", "username", "avatarUrl", "followedBack", "cosmetics"})
public class FollowerUserResponse {

    private final Long userId;
    private final String name;
    private final String username;
    private final String avatarUrl;
    private final boolean followedBack;
    // Rewards 1.0: their equipped cosmetics; left out when there are none.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final UserCosmetics cosmetics;

    public FollowerUserResponse(Long userId, String name, String username, String avatarUrl, boolean followedBack) {
        this(userId, name, username, avatarUrl, followedBack, null);
    }

    public FollowerUserResponse(Long userId, String name, String username, String avatarUrl, boolean followedBack,
                                UserCosmetics cosmetics) {
        this.cosmetics = cosmetics;
        this.userId = userId;
        this.name = name;
        this.username = username;
        this.avatarUrl = avatarUrl;
        this.followedBack = followedBack;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getUsername() {
        return username;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public boolean isFollowedBack() {
        return followedBack;
    }

    public UserCosmetics getCosmetics() {
        return cosmetics;
    }
}
