package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

// A creator the user follows: only what their public profile already shows.
// Two constructors leave Jackson no single creator to take the order from; it stays as before.
@JsonPropertyOrder({"userId", "name", "username", "avatarUrl", "cosmetics"})
public class FollowingUserResponse {

    private final Long userId;
    private final String name;
    private final String username;
    private final String avatarUrl;
    // Rewards 1.0: their equipped cosmetics; left out when there are none.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final UserCosmetics cosmetics;

    public FollowingUserResponse(Long userId, String name, String username, String avatarUrl) {
        this(userId, name, username, avatarUrl, null);
    }

    public FollowingUserResponse(Long userId, String name, String username, String avatarUrl, UserCosmetics cosmetics) {
        this.userId = userId;
        this.name = name;
        this.username = username;
        this.avatarUrl = avatarUrl;
        this.cosmetics = cosmetics;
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

    public UserCosmetics getCosmetics() {
        return cosmetics;
    }
}
