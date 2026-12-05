package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.RewardInventoryResponse;
import com.copymylife.copymylife.dto.RewardShopResponse;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.model.UserRewardItem;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rewards Phase 5B: the Aurora theme is the shop's level 10 item for 1,500 Points, owned for good
 * once bought, and shown only while the server says it is equipped (activeTheme). Equipping and
 * taking it off never cost Points, and nobody but its owner changes it.
 */
class AuroraThemeServiceTest {

    private static final String AURORA = "AURORA_THEME";

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final User other = RewardFakes.user(8L, "other@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member, other);
    private final RewardShopService shop = fakes.shopService(true);
    private final LocalDate today = LocalDate.now(ZoneId.of("UTC"));

    private RewardAccount give(User user, long xp, long points) {
        RewardAccount account = fakes.account(user, today);
        ReflectionTestUtils.setField(account, "xpTotal", xp);
        ReflectionTestUtils.setField(account, "pointsBalance", points);
        return account;
    }

    private void buyAurora(User user) {
        shop.purchase(user.getEmail(), AURORA, UUID.randomUUID().toString(), "UTC");
    }

    private long balance(User user) {
        return fakes.accounts.get(user.getId()).getPointsBalance();
    }

    private static HttpStatus refusal(Runnable call) {
        ResponseStatusException refused = assertThrows(ResponseStatusException.class, call::run);
        return HttpStatus.valueOf(refused.getStatusCode().value());
    }

    @Test
    void auroraIsTheShopsPermanentThemeAtLevelTenForFifteenHundredPoints() {
        give(member, 2_500, 5_000);
        RewardShopResponse.Item aurora = shop.shop(member.getEmail()).items().stream()
                .filter(item -> item.code().equals(AURORA)).findFirst().orElseThrow();

        assertEquals(1_500, aurora.price());
        assertEquals(10, aurora.requiredLevel());
        assertTrue(aurora.permanent());
        assertEquals("THEME", aurora.slot());
        assertTrue(aurora.canPurchase());
    }

    @Test
    void itCannotBeBoughtBelowLevelTenOrWithoutEnoughPoints() {
        give(member, 2_499, 5_000);                       // level 9, one XP short of 10
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buyAurora(member)));
        assertEquals("LOCKED", shop.shop(member.getEmail()).items().get(4).blockedReason());

        give(member, 2_500, 1_499);                       // level 10, one Point short
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buyAurora(member)));
        assertEquals(1_499, balance(member), "nothing charged when refused");
        assertTrue(fakes.owned.isEmpty());
    }

    @Test
    void itCannotBeEquippedWithoutOwningIt() {
        give(member, 2_500, 5_000);
        assertEquals(HttpStatus.CONFLICT, refusal(() -> shop.equip(member.getEmail(), AURORA)));
        RewardInventoryResponse inventory = shop.inventory(member.getEmail());
        assertTrue(inventory.enabled());
        assertNull(inventory.activeTheme());
    }

    @Test
    void boughtOnceItStaysOwnedAndEquippingOrTakingItOffCostsNothing() {
        give(member, 2_500, 2_000);
        buyAurora(member);
        assertEquals(500, balance(member));
        assertNull(shop.inventory(member.getEmail()).activeTheme(), "buying does not switch it on");
        assertEquals(HttpStatus.CONFLICT, refusal(() -> buyAurora(member)), "owned already");
        int ledger = fakes.ledger.size();

        RewardInventoryResponse on = shop.equip(member.getEmail(), AURORA);
        assertEquals(AURORA, on.activeTheme());
        assertEquals(Map.of("THEME", AURORA), on.equipped());

        RewardInventoryResponse off = shop.unequip(member.getEmail(), AURORA);
        assertNull(off.activeTheme());
        assertTrue(off.items().stream().anyMatch(item -> item.code().equals(AURORA)), "taken off, still owned");

        assertEquals(AURORA, shop.equip(member.getEmail(), AURORA).activeTheme(), "back on, no second purchase");
        assertEquals(500, balance(member), "equipping never charges");
        assertEquals(ledger, fakes.ledger.size(), "no new ledger rows for equipment");
    }

    @Test
    void theThemeSitsInItsOwnSlotBesideTheOtherCosmetics() {
        give(member, 2_500, 5_000);
        buyAurora(member);
        shop.purchase(member.getEmail(), "NEON_FRAME", UUID.randomUUID().toString(), "UTC");
        shop.equip(member.getEmail(), "NEON_FRAME");

        RewardInventoryResponse both = shop.equip(member.getEmail(), AURORA);
        assertEquals(Map.of("PROFILE_FRAME", "NEON_FRAME", "THEME", AURORA), both.equipped());
        assertEquals(Map.of("PROFILE_FRAME", "NEON_FRAME"), shop.unequip(member.getEmail(), AURORA).equipped());
    }

    @Test
    void nobodyElseCanSwitchTheOwnersTheme() {
        give(member, 2_500, 5_000);
        give(other, 2_500, 5_000);
        buyAurora(member);
        shop.equip(member.getEmail(), AURORA);

        assertEquals(HttpStatus.CONFLICT, refusal(() -> shop.equip(other.getEmail(), AURORA)));
        assertEquals(HttpStatus.CONFLICT, refusal(() -> shop.unequip(other.getEmail(), AURORA)));
        assertNull(shop.inventory(other.getEmail()).activeTheme());
        assertEquals(AURORA, shop.inventory(member.getEmail()).activeTheme(), "the owner's choice is untouched");
    }

    @Test
    void whileRewardsIsOffTheThemeIsKeptButNotShownAndCannotBeChanged() {
        give(member, 2_500, 5_000);
        buyAurora(member);
        shop.equip(member.getEmail(), AURORA);

        RewardShopService off = fakes.shopService(false);
        RewardInventoryResponse inventory = off.inventory(member.getEmail());
        assertFalse(inventory.enabled());
        assertNull(inventory.activeTheme(), "not shown while Rewards is off");
        assertEquals(AURORA, inventory.equipped().get("THEME"), "the record is kept");
        assertEquals(HttpStatus.CONFLICT, refusal(() -> off.equip(member.getEmail(), AURORA)));
        assertEquals(HttpStatus.CONFLICT, refusal(() -> off.unequip(member.getEmail(), AURORA)));
        UserRewardItem kept = fakes.owned.stream().filter(item -> item.getItemCode().equals(AURORA)).findFirst().orElseThrow();
        assertTrue(kept.isEquipped());

        assertEquals(AURORA, shop.inventory(member.getEmail()).activeTheme(), "on again once Rewards is back");
    }
}
