package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

public class UserSearchResponse {

    // Rewards 1.0: the member's equipped cosmetics; left out when there are none.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private UserCosmetics cosmetics;

    private Long id;
    private String name;
    private String username;
    private String avatarUrl;
    private String profession;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getProfession() {
        return profession;
    }

    public void setProfession(String profession) {
        this.profession = profession;
    }

    public UserCosmetics getCosmetics() {
        return cosmetics;
    }

    public void setCosmetics(UserCosmetics cosmetics) {
        this.cosmetics = cosmetics;
    }
}
