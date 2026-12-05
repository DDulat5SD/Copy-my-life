package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.RewardInventoryResponse;
import com.copymylife.copymylife.dto.RewardPurchaseResponse;
import com.copymylife.copymylife.dto.RewardShopResponse;
import com.copymylife.copymylife.dto.RewardSummaryResponse;
import com.copymylife.copymylife.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Rewards Phase 3: the catalog, purchases checked against the server's level, balance, ownership
 * and Freeze limit, request keys that make retries harmless, and equipment slots.
 */
class RewardShopServiceTest {

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final User other = RewardFakes.user(8L, "other@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member, other);
    private final RewardShopService shop = fakes.shopService(true);
    private final LocalDate today = LocalDate.now(ZoneId.of("UTC"));

    // A member with this much XP and these Points, counting their Streak from today.
    private RewardAccount give(User user, long xp, long points) {
        RewardAccount account = fakes.account(user, today);
        ReflectionTestUtils.setField(account, "xpTotal", xp);
        ReflectionTestUtils.setField(account, "pointsBalance", points);
        return account;
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private RewardPurchaseResponse buy(User user, String code) {
        return shop.purchase(user.getEmail(), code, key(), "UTC");
    }

    private static HttpStatus refusal(Runnable call) {
        ResponseStatusException refused = assertThrows(ResponseStatusException.class, call::run);
        return HttpStatus.valueOf(refused.getStatusCode().value());
    }

    @Test
    void theShopListsEveryItemLockedOnesIncluded() {
        give(member, 0, 500);
        RewardShopResponse response = shop.shop(member.getEmail());

        // Rewards 1.0's five items come first, with their prices and levels unchanged.
        List<RewardShopResponse.Item> first = response.items().subList(0, 5);
        assertEquals(List.of("STREAK_FREEZE", "NEON_FRAME", "ELITE_BADGE", "ANIMATED_USERNAME", "AURORA_THEME"),
                first.stream().map(RewardShopResponse.Item::code).toList());
        assertEquals(List.of(400, 700, 900, 1200, 1500), first.stream().map(RewardShopResponse.Item::price).toList());
        assertEquals(List.of(1, 3, 5, 7, 10), first.stream().map(RewardShopResponse.Item::requiredLevel).toList());
        assertEquals(30, response.items().size());

        RewardShopResponse.Item freeze = response.items().get(0);
        assertTrue(freeze.unlocked() && freeze.affordable() && freeze.canPurchase());
        assertFalse(freeze.permanent());
        assertNull(freeze.slot());

        RewardShopResponse.Item aurora = response.items().get(4);
        assertFalse(aurora.unlocked(), "visible but locked");
        assertEquals("LOCKED", aurora.blockedReason());
        assertEquals("THEME", aurora.slot());
        assertEquals("theme-aurora", aurora.preview());
        assertEquals(1, response.level());
        assertEquals(2, response.catalogVersion());
    }

    // Rewards 2.0: the 25 new items, exactly as the brief prices them.
    @Test
    void theCatalogHasThirtyItemsAtTheirPricesAndLevels() {
        Map<String, Object[]> added = new LinkedHashMap<>();
        added.put("EMBER_FRAME", new Object[]{950, 6, "PROFILE_FRAME"});
        added.put("FROST_FRAME", new Object[]{1150, 9, "PROFILE_FRAME"});
        added.put("EMERALD_FRAME", new Object[]{1500, 12, "PROFILE_FRAME"});
        added.put("GALAXY_FRAME", new Object[]{2400, 20, "PROFILE_FRAME"});
        added.put("DIAMOND_FRAME", new Object[]{4300, 35, "PROFILE_FRAME"});
        added.put("EXPLORER_BADGE", new Object[]{1050, 8, "BADGE"});
        added.put("FOCUS_MASTER_BADGE", new Object[]{1600, 14, "BADGE"});
        added.put("LEGEND_BADGE", new Object[]{2500, 22, "BADGE"});
        added.put("CHAMPION_BADGE", new Object[]{3700, 32, "BADGE"});
        added.put("MYTHIC_BADGE", new Object[]{6200, 45, "BADGE"});
        added.put("GRADIENT_NAME", new Object[]{1400, 10, "USERNAME_EFFECT"});
        added.put("TYPEWRITER_NAME", new Object[]{2100, 18, "USERNAME_EFFECT"});
        added.put("HOLOGRAPHIC_NAME", new Object[]{3400, 28, "USERNAME_EFFECT"});
        added.put("COSMIC_NAME", new Object[]{5400, 42, "USERNAME_EFFECT"});
        added.put("GOLDEN_SPARKLE_NAME", new Object[]{6800, 47, "USERNAME_EFFECT"});
        added.put("SUNSET_BACKGROUND", new Object[]{800, 4, "PROFILE_BACKGROUND"});
        added.put("OCEAN_WAVES_BACKGROUND", new Object[]{1300, 11, "PROFILE_BACKGROUND"});
        added.put("SAKURA_GARDEN_BACKGROUND", new Object[]{1950, 17, "PROFILE_BACKGROUND"});
        added.put("NIGHT_CITY_BACKGROUND", new Object[]{3200, 27, "PROFILE_BACKGROUND"});
        added.put("NORTHERN_LIGHTS_BACKGROUND", new Object[]{4700, 38, "PROFILE_BACKGROUND"});
        added.put("ROYAL_PALACE_BACKGROUND", new Object[]{5700, 44, "PROFILE_BACKGROUND"});
        added.put("OCEAN_THEME", new Object[]{2000, 15, "THEME"});
        added.put("SAKURA_THEME", new Object[]{2700, 23, "THEME"});
        added.put("CYBERPUNK_THEME", new Object[]{3900, 33, "THEME"});
        added.put("NEBULA_THEME", new Object[]{7500, 50, "THEME"});

        assertEquals(30, RewardItem.values().length);
        assertEquals(30, Arrays.stream(RewardItem.values()).map(RewardItem::getDisplayName).distinct().count());
        assertEquals(List.copyOf(added.keySet()), Arrays.stream(RewardItem.values()).skip(5).map(RewardItem::code).toList());
        added.forEach((code, expected) -> {
            RewardItem item = RewardItem.fromCode(code).orElseThrow();
            assertEquals(expected[0], item.getPrice(), code);
            assertEquals(expected[1], item.getRequiredLevel(), code);
            assertEquals(expected[2], item.getCategory().name(), code);
            assertTrue(item.isPermanent(), code);
            assertTrue(item.code().length() <= 40 && item.slot().name().length() <= 20, code + " fits the stored columns");
        });
        assertEquals(RewardRarity.COMMON, RewardItem.SUNSET_BACKGROUND.rarity());
        assertEquals(RewardRarity.RARE, RewardItem.AURORA_THEME.rarity());
        assertEquals(RewardRarity.EPIC, RewardItem.DIAMOND_FRAME.rarity());
        assertEquals(RewardRarity.LEGENDARY, RewardItem.NEBULA_THEME.rarity());
    }

    @Test
    void lockedItemsSayHowMuchXpTheirLevelStillNeeds() {
        give(member, 6_200, 3_000);
        RewardShopResponse response = shop.shop(member.getEmail());
        assertEquals(19, response.level());
        assertEquals(6_200, response.xpTotal());
        Map<String, RewardShopResponse.Item> byCode = new HashMap<>();
        response.items().forEach(item -> byCode.put(item.code(), item));

        RewardShopResponse.Item galaxy = byCode.get("GALAXY_FRAME");
        assertEquals("LOCKED", galaxy.blockedReason());
        assertEquals(300, galaxy.xpToUnlock(), "level 20 starts at 6,500 XP");
        assertEquals("RARE", galaxy.rarity());
        assertEquals(21_800, byCode.get("NEBULA_THEME").xpToUnlock());
        assertEquals("LEGENDARY", byCode.get("NEBULA_THEME").rarity());
        assertTrue(byCode.get("OCEAN_THEME").canPurchase(), "level 15 reached, 2,000 of 3,000 Points");
        assertEquals(0, byCode.get("OCEAN_THEME").xpToUnlock());
        assertEquals("LOCKED", byCode.get("CYBERPUNK_THEME").blockedReason());

        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "GALAXY_FRAME")), "300 XP short of level 20");
        give(member, 28_000, 7_499);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "NEBULA_THEME")), "7,499 of 7,500 Points");
        assertTrue(fakes.ledger.isEmpty(), "nothing charged");
        give(member, 28_000, 7_500);
        assertEquals(0, buy(member, "NEBULA_THEME").pointsBalance(), "level 50 and exactly enough");
    }

    // Every cosmetic slot holds one item at a time: equipping a second takes the first off, and
    // taking it off leaves the slot empty with both still owned.
    @Test
    void everyCosmeticSlotEquipsOneItemAtATime() {
        give(member, 28_000, 100_000);
        String[][] pairs = {{"EMBER_FRAME", "DIAMOND_FRAME"}, {"EXPLORER_BADGE", "MYTHIC_BADGE"},
                {"GRADIENT_NAME", "GOLDEN_SPARKLE_NAME"}, {"SUNSET_BACKGROUND", "ROYAL_PALACE_BACKGROUND"},
                {"OCEAN_THEME", "NEBULA_THEME"}};
        for (String[] pair : pairs) {
            String slot = RewardItem.fromCode(pair[0]).orElseThrow().slot().name();
            buy(member, pair[0]);
            buy(member, pair[1]);
            assertEquals(pair[0], shop.equip(member.getEmail(), pair[0]).equipped().get(slot));
            RewardInventoryResponse switched = shop.equip(member.getEmail(), pair[1]);
            assertEquals(pair[1], switched.equipped().get(slot), slot);
            assertEquals(1, fakes.owned.stream().filter(mine -> mine.getSlot().equals(slot) && mine.isEquipped()).count(),
                    "one equipped in " + slot);
            if (slot.equals("THEME")) {
                assertEquals("NEBULA_THEME", switched.activeTheme(), "the page's theme follows the slot");
            }
            RewardInventoryResponse off = shop.unequip(member.getEmail(), pair[1]);
            assertNull(off.equipped().get(slot), slot + " left empty");
            assertEquals(2, off.items().stream().filter(item -> item.slot().equals(slot)).count(), "both still owned");
        }
        assertNull(shop.inventory(member.getEmail()).activeTheme());
    }

    @Test
    void levelAndPointsAreCheckedOnTheServerAndNothingIsChargedWhenRefused() {
        give(member, 299, 5_000);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "NEON_FRAME")), "level 2 is below the frame's 3");

        give(member, 300, 699);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "NEON_FRAME")), "699 of 700 Points");
        assertEquals(699, fakes.accounts.get(member.getId()).getPointsBalance());
        assertTrue(fakes.ledger.isEmpty());
        assertTrue(fakes.owned.isEmpty());
    }

    @Test
    void aPurchaseSpendsExactlyThePriceAndRecordsIt() {
        give(member, 300, 1_000);
        String requestKey = key();
        RewardPurchaseResponse bought = shop.purchase(member.getEmail(), "NEON_FRAME", requestKey, "UTC");

        assertFalse(bought.replayed());
        assertEquals(700, bought.pointsSpent());
        assertEquals(300, bought.pointsBalance());
        assertEquals(300, fakes.accounts.get(member.getId()).getXpTotal(), "buying never costs XP or a level");

        RewardFakes.LedgerRow row = fakes.ledger.get(0);
        assertEquals("PURCHASE", row.type());
        assertEquals(-700, row.points());
        assertEquals("NEON_FRAME", row.itemCode());
        assertEquals("PURCHASE:" + requestKey, row.key());
        assertEquals(today, row.day());
        assertEquals(1, fakes.owned.size());
        assertFalse(fakes.owned.get(0).isEquipped(), "bought, not yet equipped");
    }

    @Test
    void aPermanentItemIsBoughtOnceAndARepeatedKeyNeverChargesTwice() {
        give(member, 300, 2_000);
        String requestKey = key();
        shop.purchase(member.getEmail(), "NEON_FRAME", requestKey, "UTC");

        RewardPurchaseResponse replay = shop.purchase(member.getEmail(), "NEON_FRAME", requestKey, "UTC");
        assertTrue(replay.replayed());
        assertEquals(1_300, replay.pointsBalance());

        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "NEON_FRAME")), "already owned");
        assertEquals(HttpStatus.CONFLICT,
                refusal(() -> shop.purchase(member.getEmail(), "STREAK_FREEZE", requestKey, "UTC")),
                "a key cannot buy a second, different item");
        assertEquals(1_300, fakes.accounts.get(member.getId()).getPointsBalance());
        assertEquals(1, fakes.ledger.size());
    }

    @Test
    void freezesAddOneEachUpToTwo() {
        give(member, 0, 1_500);
        assertEquals(1, buy(member, "STREAK_FREEZE").freezes());
        assertEquals(2, buy(member, "STREAK_FREEZE").freezes());
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buy(member, "STREAK_FREEZE")), "two at most");
        assertEquals(700, fakes.accounts.get(member.getId()).getPointsBalance(), "the refused one cost nothing");
    }

    @Test
    void aFreezeBoughtNowDoesNotProtectADayAlreadyMissedButProtectsTheNext() {
        fakes.plan = RewardFakes.routine(1, null);   // planned every day
        RewardAccount account = give(member, 0, 1_000);
        account.startStreak(today.minusDays(3));
        account.settledThrough(today.minusDays(2));
        ReflectionTestUtils.setField(account, "streakCurrent", 4);
        ReflectionTestUtils.setField(account, "streakBest", 4);

        buy(member, "STREAK_FREEZE");
        assertEquals(StreakDayStatus.MISSED, fakes.streakDays.get(today.minusDays(1)).status(),
                "yesterday was settled before the Freeze arrived");
        assertEquals(new StreakRules.State(0, 4, 1), account.streakState());

        // The bought Freeze is then used automatically on the next missed day with a Streak.
        StreakService streak = fakes.streakService();
        streak.completeDay(member, account, today, today, Instant.now());
        streak.settleBefore(member, account, today.plusDays(2), Instant.now());
        assertEquals(StreakDayStatus.FROZEN, fakes.streakDays.get(today.plusDays(1)).status());
        assertEquals(new StreakRules.State(1, 4, 0), account.streakState());
        assertTrue(fakes.ledger.stream().anyMatch(row -> row.type().equals("FREEZE_USED") && row.day().equals(today.plusDays(1))));
    }

    @Test
    void equipOnlyOwnedItemsOnePerSlot() {
        give(member, 2_500, 5_000);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> shop.equip(member.getEmail(), "NEON_FRAME")), "not owned yet");
        assertEquals(HttpStatus.BAD_REQUEST, refusal(() -> shop.equip(member.getEmail(), "STREAK_FREEZE")));
        assertEquals(HttpStatus.NOT_FOUND, refusal(() -> shop.equip(member.getEmail(), "GOLD_FRAME")));

        // An older frame, since taken out of the catalog, is equipped in the same slot.
        UserRewardItem older = new UserRewardItem(member, RewardItem.NEON_FRAME, Instant.now());
        ReflectionTestUtils.setField(older, "itemCode", "RETIRED_FRAME");
        older.setEquipped(true);
        fakes.items.save(older);

        buy(member, "NEON_FRAME");
        buy(member, "ELITE_BADGE");
        RewardInventoryResponse equipped = shop.equip(member.getEmail(), "NEON_FRAME");
        shop.equip(member.getEmail(), "NEON_FRAME");
        equipped = shop.equip(member.getEmail(), "ELITE_BADGE");

        assertEquals(Map.of("PROFILE_FRAME", "NEON_FRAME", "BADGE", "ELITE_BADGE"), equipped.equipped());
        assertFalse(older.isEquipped(), "the frame equipped before came off");
        RewardInventoryResponse.Item retired = equipped.items().stream()
                .filter(item -> item.code().equals("RETIRED_FRAME")).findFirst().orElseThrow();
        assertFalse(retired.inCatalog(), "still owned and listed");

        RewardInventoryResponse off = shop.unequip(member.getEmail(), "NEON_FRAME");
        shop.unequip(member.getEmail(), "NEON_FRAME");
        assertEquals(Map.of("BADGE", "ELITE_BADGE"), off.equipped());
        assertTrue(off.items().stream().anyMatch(item -> item.code().equals("NEON_FRAME")), "taken off, still owned");
    }

    @Test
    void anotherMembersItemsAreNeitherSeenNorUsable() {
        give(member, 300, 1_000);
        buy(member, "NEON_FRAME");
        give(other, 300, 0);

        assertTrue(shop.inventory(other.getEmail()).items().isEmpty());
        assertFalse(shop.shop(other.getEmail()).items().get(1).owned());
        assertEquals(HttpStatus.CONFLICT, refusal(() -> shop.equip(other.getEmail(), "NEON_FRAME")));
    }

    @Test
    void switchedOffNothingCanBeSpentOrChanged() {
        give(member, 300, 1_000);
        RewardShopService off = fakes.shopService(false);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> off.purchase(member.getEmail(), "NEON_FRAME", key(), "UTC")));
        assertEquals(HttpStatus.CONFLICT, refusal(() -> off.equip(member.getEmail(), "NEON_FRAME")));
        assertEquals("REWARDS_OFF", off.shop(member.getEmail()).items().get(0).blockedReason());
        assertEquals(1_000, fakes.accounts.get(member.getId()).getPointsBalance());
        assertTrue(fakes.ledger.isEmpty() && fakes.owned.isEmpty());
    }

    @Test
    void onlyMembersBuyAndRequestKeysAreChecked() {
        User admin = RewardFakes.user(9L, "admin@example.com", "ADMIN");
        RewardFakes adminFakes = new RewardFakes(admin);
        assertEquals(HttpStatus.FORBIDDEN, refusal(() -> adminFakes.shopService(true).purchase(admin.getEmail(), "STREAK_FREEZE", key(), "UTC")));

        give(member, 0, 1_000);
        assertEquals(HttpStatus.BAD_REQUEST, refusal(() -> shop.purchase(member.getEmail(), "STREAK_FREEZE", null, "UTC")));
        assertEquals(HttpStatus.BAD_REQUEST, refusal(() -> shop.purchase(member.getEmail(), "STREAK_FREEZE", "short", "UTC")));
        assertEquals(HttpStatus.BAD_REQUEST, refusal(() -> shop.purchase(member.getEmail(), "STREAK_FREEZE", "bad key with spaces", "UTC")));
        assertEquals(HttpStatus.NOT_FOUND, refusal(() -> buy(member, "FREE_POINTS")));
    }

    @Test
    void earnedPointsTodayAreNotLoweredByPurchases() {
        RewardService rewards = fakes.rewardService(true);
        rewards.checkIn(member.getEmail(), "UTC");
        ReflectionTestUtils.setField(fakes.accounts.get(member.getId()), "pointsBalance", 410L);
        buy(member, "STREAK_FREEZE");

        RewardSummaryResponse summary = rewards.summary(member.getEmail(), "UTC");
        assertEquals(10, summary.todayPoints(), "earned today, as before");
        assertEquals(400, summary.todayPointsSpent());
        assertEquals(10, summary.pointsBalance());
        assertEquals(1, summary.freezes());
    }
}
