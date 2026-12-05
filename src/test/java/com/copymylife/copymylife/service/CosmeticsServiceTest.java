package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.FriendResponse;
import com.copymylife.copymylife.dto.PostCommentResponse;
import com.copymylife.copymylife.dto.PostResponse;
import com.copymylife.copymylife.dto.UserCosmetics;
import com.copymylife.copymylife.model.RewardItem;
import com.copymylife.copymylife.model.RewardItemCategory;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Rewards 1.0, Phase 5A: the equipped cosmetics other pages show, read in one query per list.
class CosmeticsServiceTest {

    private final UserRewardItemRepository items = mock(UserRewardItemRepository.class);
    private final CosmeticsService service = new CosmeticsService(items, true);

    // Every frame, badge, username effect and profile background; never a theme or a Freeze.
    private static final Set<String> SHOWN_CODES = Arrays.stream(RewardItem.values())
            .filter(item -> item.slot() != null && item.slot() != RewardItemCategory.THEME)
            .map(RewardItem::code)
            .collect(Collectors.toSet());

    private static List<Object[]> rows(Object[]... rows) {
        return new ArrayList<>(Arrays.asList(rows));
    }

    @Test
    void aMemberWithNothingEquippedHasNoCosmetics() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenReturn(rows());

        assertThat(service.forUser(1L)).isNull();
        assertThat(service.forUsers(List.of(1L, 2L))).isEmpty();
    }

    @Test
    void eachEquippedItemLandsInItsSlot() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenReturn(rows(
                new Object[]{1L, "NEON_FRAME"},
                new Object[]{2L, "ELITE_BADGE"},
                new Object[]{2L, "ANIMATED_USERNAME"}));

        Map<Long, UserCosmetics> found = service.forUsers(List.of(1L, 2L, 3L));

        assertThat(found.get(1L)).isEqualTo(new UserCosmetics("NEON_FRAME", null, null));
        assertThat(found.get(2L)).isEqualTo(new UserCosmetics(null, "ELITE_BADGE", "ANIMATED_USERNAME"));
        assertThat(found).doesNotContainKey(3L);
    }

    // Rewards 2.0: the new frames, badges, effects and the profile background land in their slots.
    @Test
    void theNewItemsLandInTheirSlotsWithTheBackground() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenReturn(rows(
                new Object[]{1L, "GALAXY_FRAME"},
                new Object[]{1L, "MYTHIC_BADGE"},
                new Object[]{1L, "COSMIC_NAME"},
                new Object[]{1L, "NORTHERN_LIGHTS_BACKGROUND"},
                new Object[]{2L, "SUNSET_BACKGROUND"}));

        Map<Long, UserCosmetics> found = service.forUsers(List.of(1L, 2L));

        assertThat(found.get(1L)).isEqualTo(
                new UserCosmetics("GALAXY_FRAME", "MYTHIC_BADGE", "COSMIC_NAME", "NORTHERN_LIGHTS_BACKGROUND"));
        assertThat(found.get(2L)).isEqualTo(new UserCosmetics(null, null, null, "SUNSET_BACKGROUND"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onlyShownItemsAreAskedForNeverThemesOrFreezes() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenAnswer(call -> {
            Collection<String> codes = call.getArgument(1);
            assertThat(codes).hasSize(24).contains("NEON_FRAME", "ELITE_BADGE", "ANIMATED_USERNAME",
                    "DIAMOND_FRAME", "CHAMPION_BADGE", "TYPEWRITER_NAME", "ROYAL_PALACE_BACKGROUND");
            assertThat(codes).doesNotContain("STREAK_FREEZE", "AURORA_THEME", "OCEAN_THEME", "SAKURA_THEME",
                    "CYBERPUNK_THEME", "NEBULA_THEME");
            return rows(new Object[]{1L, "AURORA_THEME"}, new Object[]{1L, "UNKNOWN_ITEM"});
        });

        // Even a row the query should not have returned is never shown.
        assertThat(service.forUser(1L)).isNull();
    }

    @Test
    void aWholeListCostsOneQueryAndMissingIdsAreSkipped() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenReturn(rows(new Object[]{5L, "NEON_FRAME"}));
        List<Long> authors = new ArrayList<>(List.of(5L, 6L, 5L, 7L));
        authors.add(null);

        service.forUsers(authors);

        verify(items, times(1)).findEquippedOf(Set.of(5L, 6L, 7L), SHOWN_CODES);
    }

    @Test
    void attachFillsOnlyTheMembersWithSomethingEquipped() {
        when(items.findEquippedOf(anyCollection(), anyCollection())).thenReturn(rows(new Object[]{11L, "ELITE_BADGE"}));
        FriendResponse badged = friend(11L);
        FriendResponse plain = friend(12L);
        FriendResponse removed = friend(null);

        service.attach(List.of(badged, plain, removed), FriendResponse::getUserId, FriendResponse::setCosmetics);

        assertThat(badged.getCosmetics()).isEqualTo(new UserCosmetics(null, "ELITE_BADGE", null));
        assertThat(plain.getCosmetics()).isNull();
        assertThat(removed.getCosmetics()).isNull();
        verify(items, times(1)).findEquippedOf(anyCollection(), anyCollection());
    }

    @Test
    void whileRewardsIsOffNothingIsReadOrShown() {
        CosmeticsService off = new CosmeticsService(items, false);

        assertThat(off.forUser(1L)).isNull();
        assertThat(off.forUsers(List.of(1L, 2L))).isEmpty();
        FriendResponse friend = friend(1L);
        off.attach(List.of(friend), FriendResponse::getUserId, FriendResponse::setCosmetics);

        assertThat(friend.getCosmetics()).isNull();
        verify(items, never()).findEquippedOf(any(), any());
    }

    @Test
    void anEmptyListAsksNothing() {
        assertThat(service.forUsers(List.of())).isEmpty();
        assertThat(service.forUser(null)).isNull();
        verify(items, never()).findEquippedOf(any(), any());
    }

    @Test
    void responsesWithoutCosmeticsKeepTheirOldShapeAndOnlyCodesAreAdded() {
        JsonMapper json = JsonMapper.builder().build();
        Instant now = Instant.parse("2026-11-26T10:00:00Z");

        // The old constructors still work and leave cosmetics out of the JSON.
        JsonNode plainPost = json.valueToTree(new PostResponse(1L, "Hi", null, true, false, 2L, "Ann", "ann", null,
                now, now, 0, false, 0, false, false));
        JsonNode plainComment = json.valueToTree(new PostCommentResponse(1L, 1L, "Hi", false, 2L, "Ann", "ann", null, now));
        assertThat(plainPost.has("authorCosmetics")).isFalse();
        assertThat(plainComment.has("authorCosmetics")).isFalse();
        assertThat(json.valueToTree(friend(3L)).has("cosmetics")).isFalse();

        // With cosmetics: only the equipped codes, nothing about the member's Rewards account.
        JsonNode post = json.valueToTree(new PostResponse(1L, "Hi", null, true, false, 2L, "Ann", "ann", null,
                now, now, 0, false, 0, false, false, new UserCosmetics("NEON_FRAME", null, "ANIMATED_USERNAME")));
        JsonNode cosmetics = post.get("authorCosmetics");
        assertThat(cosmetics.propertyNames()).containsExactlyInAnyOrder("frame", "nameEffect");
        assertThat(cosmetics.get("frame").asString()).isEqualTo("NEON_FRAME");
        assertThat(post.toString()).doesNotContain("points", "xp", "balance", "inventory", "freezes");
    }

    private static FriendResponse friend(Long userId) {
        FriendResponse friend = new FriendResponse();
        friend.setUserId(userId);
        friend.setName("Friend");
        return friend;
    }
}
