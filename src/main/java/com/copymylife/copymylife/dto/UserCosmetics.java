package com.copymylife.copymylife.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

// Rewards 1.0: the cosmetic items a member has equipped, by slot, as shop item codes, for pages
// to draw next to their avatar and name. Only what anyone seeing that member may see: never
// their inventory, Points, XP or purchases. A member with nothing equipped has none (null).
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({"frame", "badge", "nameEffect", "background"})
public record UserCosmetics(
        String frame,
        String badge,
        String nameEffect,
        // Rewards 2.0: the profile background, shown on the member's profile card.
        String background
) {

    public UserCosmetics(String frame, String badge, String nameEffect) {
        this(frame, badge, nameEffect, null);
    }
}
