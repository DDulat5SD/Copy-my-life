package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.UserCosmetics;
import com.copymylife.copymylife.model.RewardItem;
import com.copymylife.copymylife.model.RewardItemCategory;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

// Rewards 1.0: the equipped cosmetics other pages show beside a member's avatar and name (a
// profile frame, a badge, a username effect) and, since Rewards 2.0, on their profile card (a
// profile background), read from user_reward_items, never from the client. A list of authors
// costs one query in all, not one per author. Themes only ever colour their owner's own pages,
// so they are not among them.
// While app.rewards.enabled is false nobody shows any: nothing is read and nothing changes, and
// what members own and equip stays stored for when Rewards comes back.
@Service
public class CosmeticsService {

    private static final Set<RewardItemCategory> SHOWN = Set.of(
            RewardItemCategory.PROFILE_FRAME, RewardItemCategory.BADGE, RewardItemCategory.USERNAME_EFFECT,
            RewardItemCategory.PROFILE_BACKGROUND);
    private static final Set<String> CODES = Arrays.stream(RewardItem.values())
            .filter(CosmeticsService::shown)
            .map(RewardItem::code)
            .collect(Collectors.toUnmodifiableSet());

    private final UserRewardItemRepository userRewardItemRepository;
    private final boolean enabled;

    public CosmeticsService(
            UserRewardItemRepository userRewardItemRepository,
            @Value("${app.rewards.enabled:false}") boolean enabled
    ) {
        this.userRewardItemRepository = userRewardItemRepository;
        this.enabled = enabled;
    }

    // Null for a member with nothing equipped, an unknown member or a missing id.
    @Transactional(readOnly = true)
    public UserCosmetics forUser(Long userId) {
        return userId == null ? null : forUsers(Set.of(userId)).get(userId);
    }

    // Only members with something equipped are in the map.
    @Transactional(readOnly = true)
    public Map<Long, UserCosmetics> forUsers(Collection<Long> userIds) {
        Set<Long> ids = userIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (!enabled || ids.isEmpty()) {
            return Map.of();
        }

        Map<Long, String[]> slots = new HashMap<>();
        for (Object[] row : userRewardItemRepository.findEquippedOf(ids, CODES)) {
            RewardItem item = RewardItem.fromCode((String) row[1]).orElse(null);
            if (item == null || !shown(item)) {
                continue;
            }
            String[] worn = slots.computeIfAbsent((Long) row[0], id -> new String[4]);
            switch (item.slot()) {
                case PROFILE_FRAME -> worn[0] = item.code();
                case BADGE -> worn[1] = item.code();
                case USERNAME_EFFECT -> worn[2] = item.code();
                case PROFILE_BACKGROUND -> worn[3] = item.code();
                default -> {
                }
            }
        }

        Map<Long, UserCosmetics> found = new HashMap<>();
        slots.forEach((id, worn) -> found.put(id, new UserCosmetics(worn[0], worn[1], worn[2], worn[3])));
        return found;
    }

    // A Streak Freeze has no slot at all.
    private static boolean shown(RewardItem item) {
        return item.slot() != null && SHOWN.contains(item.slot());
    }

    // Fills in each row's member's cosmetics with one lookup for all of them.
    @Transactional(readOnly = true)
    public <T> void attach(Collection<T> rows, Function<T, Long> userId, BiConsumer<T, UserCosmetics> setter) {
        Map<Long, UserCosmetics> found = forUsers(rows.stream().map(userId).toList());
        if (found.isEmpty()) {
            return;
        }
        rows.forEach(row -> {
            Long id = userId.apply(row);
            if (id != null && found.containsKey(id)) {
                setter.accept(row, found.get(id));
            }
        });
    }
}
