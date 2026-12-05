package com.copymylife.copymylife.model;

import java.util.Arrays;
import java.util.Optional;

// Rewards 1.0: the shop catalog, kept in code and versioned with it. Item codes are stable: they
// are stored in user_reward_items and reward_transactions, so a code is never renamed or reused;
// an item taken out of the catalog keeps its history. Change CATALOG_VERSION with any change.
// Prices and levels here are the only ones that count: the client never sends them.
// Version 1 (Rewards 1.0) had the first five items; version 2 (Rewards 2.0) added 25 more and
// left those five, their prices and levels exactly as they were.
public enum RewardItem {

    STREAK_FREEZE("Streak Freeze",
            "Keeps your Smart Streak when you miss a planned day. Used automatically; you can hold 2.",
            400, 1, RewardItemCategory.STREAK_FREEZE, "streak-freeze"),
    NEON_FRAME("Neon Profile Frame",
            "A glowing neon frame around your profile picture.",
            700, 3, RewardItemCategory.PROFILE_FRAME, "frame-neon"),
    ELITE_BADGE("Elite Badge",
            "An Elite badge next to your name.",
            900, 5, RewardItemCategory.BADGE, "badge-elite"),
    ANIMATED_USERNAME("Animated Username",
            "Your name gently shimmers wherever it is shown.",
            1200, 7, RewardItemCategory.USERNAME_EFFECT, "username-animated"),
    AURORA_THEME("Aurora Theme",
            "A premium theme in aurora colours, next to Original, Autumn and Dark.",
            1500, 10, RewardItemCategory.THEME, "theme-aurora"),

    // ---- Rewards 2.0 (catalog version 2) ----

    EMBER_FRAME("Ember Frame",
            "A warm orange glow around your profile picture, like embers in a fire.",
            950, 6, RewardItemCategory.PROFILE_FRAME, "frame-ember"),
    FROST_FRAME("Frost Frame",
            "An icy blue, crystal-clear ring around your profile picture.",
            1150, 9, RewardItemCategory.PROFILE_FRAME, "frame-frost"),
    EMERALD_FRAME("Emerald Frame",
            "A glowing green gemstone border around your profile picture.",
            1500, 12, RewardItemCategory.PROFILE_FRAME, "frame-emerald"),
    GALAXY_FRAME("Galaxy Frame",
            "A purple cosmic ring with a circle of tiny stars.",
            2400, 20, RewardItemCategory.PROFILE_FRAME, "frame-galaxy"),
    DIAMOND_FRAME("Diamond Frame",
            "A premium silver frame with a slow diamond shimmer.",
            4300, 35, RewardItemCategory.PROFILE_FRAME, "frame-diamond"),

    EXPLORER_BADGE("Explorer Badge",
            "A teal compass-star badge for members who try new routines.",
            1050, 8, RewardItemCategory.BADGE, "badge-explorer"),
    FOCUS_MASTER_BADGE("Focus Master Badge",
            "A deep blue target badge for steady, focused days.",
            1600, 14, RewardItemCategory.BADGE, "badge-focus-master"),
    LEGEND_BADGE("Legend Badge",
            "A violet and gold star badge.",
            2500, 22, RewardItemCategory.BADGE, "badge-legend"),
    CHAMPION_BADGE("Champion Badge",
            "A crimson and gold crown badge.",
            3700, 32, RewardItemCategory.BADGE, "badge-champion"),
    MYTHIC_BADGE("Mythic Badge",
            "A rare badge in shifting cosmic colours.",
            6200, 45, RewardItemCategory.BADGE, "badge-mythic"),

    GRADIENT_NAME("Gradient Name",
            "Your name in a smooth multicolour gradient.",
            1400, 10, RewardItemCategory.USERNAME_EFFECT, "name-gradient"),
    TYPEWRITER_NAME("Typewriter Name",
            "Your name types itself out, letter by letter, when it appears.",
            2100, 18, RewardItemCategory.USERNAME_EFFECT, "name-typewriter"),
    HOLOGRAPHIC_NAME("Holographic Name",
            "Your name in a slowly moving iridescent shine.",
            3400, 28, RewardItemCategory.USERNAME_EFFECT, "name-holographic"),
    COSMIC_NAME("Cosmic Name",
            "Your name in deep space colours with a soft starry shimmer.",
            5400, 42, RewardItemCategory.USERNAME_EFFECT, "name-cosmic"),
    GOLDEN_SPARKLE_NAME("Golden Sparkle",
            "Your name in elegant gold, with a sparkle now and then.",
            6800, 47, RewardItemCategory.USERNAME_EFFECT, "name-golden"),

    SUNSET_BACKGROUND("Sunset",
            "A warm orange and purple sunset across the top of your profile.",
            800, 4, RewardItemCategory.PROFILE_BACKGROUND, "background-sunset"),
    OCEAN_WAVES_BACKGROUND("Ocean Waves",
            "Layered blue waves across the top of your profile.",
            1300, 11, RewardItemCategory.PROFILE_BACKGROUND, "background-ocean-waves"),
    SAKURA_GARDEN_BACKGROUND("Sakura Garden",
            "Soft pink cherry blossoms across the top of your profile.",
            1950, 17, RewardItemCategory.PROFILE_BACKGROUND, "background-sakura-garden"),
    NIGHT_CITY_BACKGROUND("Night City",
            "A dark neon skyline across the top of your profile.",
            3200, 27, RewardItemCategory.PROFILE_BACKGROUND, "background-night-city"),
    NORTHERN_LIGHTS_BACKGROUND("Northern Lights",
            "Green and violet northern lights across the top of your profile.",
            4700, 38, RewardItemCategory.PROFILE_BACKGROUND, "background-northern-lights"),
    ROYAL_PALACE_BACKGROUND("Royal Palace",
            "Burgundy and gold palace arches across the top of your profile.",
            5700, 44, RewardItemCategory.PROFILE_BACKGROUND, "background-royal-palace"),

    OCEAN_THEME("Ocean Theme",
            "A premium theme in deep navy with aqua highlights, on every page.",
            2000, 15, RewardItemCategory.THEME, "theme-ocean"),
    SAKURA_THEME("Sakura Theme",
            "A premium light theme in soft pink and cream, on every page.",
            2700, 23, RewardItemCategory.THEME, "theme-sakura"),
    CYBERPUNK_THEME("Cyberpunk Theme",
            "A premium theme in near-black with electric purple and cyan neon, on every page.",
            3900, 33, RewardItemCategory.THEME, "theme-cyberpunk"),
    NEBULA_THEME("Nebula Theme",
            "A premium celestial theme in deep space colours with purple, blue and gold, on every page.",
            7500, 50, RewardItemCategory.THEME, "theme-nebula");

    public static final int CATALOG_VERSION = 2;

    private final String displayName;
    private final String description;
    private final int price;
    private final int requiredLevel;
    private final RewardItemCategory category;
    // A key the shop page will use for its preview (Phase 4/5); no style is applied from it yet.
    private final String preview;

    RewardItem(String displayName, String description, int price, int requiredLevel,
               RewardItemCategory category, String preview) {
        this.displayName = displayName;
        this.description = description;
        this.price = price;
        this.requiredLevel = requiredLevel;
        this.category = category;
        this.preview = preview;
    }

    public static Optional<RewardItem> fromCode(String code) {
        return Arrays.stream(values()).filter(item -> item.name().equals(code)).findFirst();
    }

    public String code() {
        return name();
    }

    // Consumables are counted (Freezes, on the Rewards account); everything else is owned once.
    public boolean isConsumable() {
        return category == RewardItemCategory.STREAK_FREEZE;
    }

    // How rare the shop calls it, from the level it needs: below 10 Common, below 25 Rare,
    // below 40 Epic, from 40 Legendary.
    public RewardRarity rarity() {
        if (requiredLevel < 10) {
            return RewardRarity.COMMON;
        }
        if (requiredLevel < 25) {
            return RewardRarity.RARE;
        }
        return requiredLevel < 40 ? RewardRarity.EPIC : RewardRarity.LEGENDARY;
    }

    public boolean isPermanent() {
        return !isConsumable();
    }

    // The cosmetic slot it is equipped in; null for consumables.
    public RewardItemCategory slot() {
        return isPermanent() ? category : null;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public int getPrice() {
        return price;
    }

    public int getRequiredLevel() {
        return requiredLevel;
    }

    public RewardItemCategory getCategory() {
        return category;
    }

    public String getPreview() {
        return preview;
    }
}
