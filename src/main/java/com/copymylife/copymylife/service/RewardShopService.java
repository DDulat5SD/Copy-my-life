package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.RewardInventoryResponse;
import com.copymylife.copymylife.dto.RewardPurchaseResponse;
import com.copymylife.copymylife.dto.RewardShopResponse;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.RewardItem;
import com.copymylife.copymylife.model.RewardItemCategory;
import com.copymylife.copymylife.model.RewardTransaction;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.model.UserRewardItem;
import com.copymylife.copymylife.repository.RewardAccountRepository;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

// Rewards 1.0, Phase 3: the shop (RewardItem catalog), purchases, owned items and what is
// equipped. Everything is decided on the server from the catalog, the stored balance and the
// Rewards level: the client never sends a price, balance, level or user.
//
// A purchase is one transaction under the user's row lock (the same lock every Rewards change
// takes): days that are over are settled first (so a new Freeze never protects a day already
// missed), then the level, ownership, Freeze limit and balance are checked, the Points spent,
// the ledger row written with the request's Idempotency-Key, and the item or Freeze added.
// The same key again returns the first result without charging; it cannot buy another item.
@Service
public class RewardShopService {

    static final String PURCHASE_KEY_PREFIX = "PURCHASE:";
    // Letters, digits, '-' and '_'; long enough for a UUID, short enough for the ledger column.
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final RewardService rewardService;
    private final StreakService streakService;
    private final RewardAccountRepository accountRepository;
    private final RewardTransactionRepository transactionRepository;
    private final UserRewardItemRepository itemRepository;

    public RewardShopService(
            RewardService rewardService,
            StreakService streakService,
            RewardAccountRepository accountRepository,
            RewardTransactionRepository transactionRepository,
            UserRewardItemRepository itemRepository
    ) {
        this.rewardService = rewardService;
        this.streakService = streakService;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.itemRepository = itemRepository;
    }

    // ---- shop ----

    @Transactional(readOnly = true)
    public RewardShopResponse shop(String email) {
        User user = rewardService.requireUser(email);
        Optional<RewardAccount> account = accountRepository.findById(user.getId());
        long balance = account.map(RewardAccount::getPointsBalance).orElse(0L);
        long xp = account.map(RewardAccount::getXpTotal).orElse(0L);
        int level = RewardRules.level(xp).level();
        int freezes = account.map(found -> found.streakState().freezes()).orElse(0);
        Map<String, UserRewardItem> owned = owned(user);

        List<RewardShopResponse.Item> items = new ArrayList<>();
        for (RewardItem item : RewardItem.values()) {
            UserRewardItem mine = owned.get(item.code());
            String blocked = blockedReason(user, item, level, balance, freezes, mine != null);
            items.add(new RewardShopResponse.Item(
                    item.code(),
                    item.getDisplayName(),
                    item.getDescription(),
                    item.getCategory().name(),
                    item.slot() == null ? null : item.slot().name(),
                    item.isPermanent(),
                    item.getPrice(),
                    item.getRequiredLevel(),
                    item.getPreview(),
                    level >= item.getRequiredLevel(),
                    mine != null,
                    mine != null && mine.isEquipped(),
                    balance >= item.getPrice(),
                    blocked == null,
                    blocked,
                    item.rarity().name(),
                    RewardRules.xpToReach(item.getRequiredLevel(), xp)));
        }
        return new RewardShopResponse(rewardService.isEnabled(), RewardItem.CATALOG_VERSION, balance, level,
                freezes, StreakRules.MAX_FREEZES, items, xp);
    }

    // ---- purchase ----

    @Transactional
    public RewardPurchaseResponse purchase(String email, String code, String requestKey, String zoneHeader) {
        if (!rewardService.isEnabled()) {
            throw refused(HttpStatus.CONFLICT, "Rewards are not available right now");
        }
        if (requestKey == null || !REQUEST_KEY.matcher(requestKey).matches()) {
            throw refused(HttpStatus.BAD_REQUEST, "Send an Idempotency-Key header of 8 to 64 letters, digits, - or _");
        }
        RewardItem item = RewardItem.fromCode(code)
                .orElseThrow(() -> refused(HttpStatus.NOT_FOUND, "This item is not in the shop"));

        User user = rewardService.lockUser(email);
        if (!RewardService.earns(user)) {
            throw refused(HttpStatus.FORBIDDEN, "Only members can buy rewards");
        }

        // The same request again: the first answer, nothing charged twice.
        String key = PURCHASE_KEY_PREFIX + requestKey;
        Optional<RewardTransaction> earlier = transactionRepository.findByUserIdAndIdempotencyKey(user.getId(), key);
        if (earlier.isPresent()) {
            if (!item.code().equals(earlier.get().getItemCode())) {
                throw refused(HttpStatus.CONFLICT, "This purchase request was already used for another item");
            }
            RewardAccount account = accountRepository.findById(user.getId()).orElseThrow();
            return new RewardPurchaseResponse(item.code(), true, -earlier.get().getPointsDelta(),
                    account.getPointsBalance(), account.streakState().freezes(), true, earlier.get().getId());
        }

        Instant now = rewardService.now();
        RewardAccount account = rewardService.account(user, zoneHeader, now);
        LocalDate today = RewardService.today(account, now);
        // Days that are over are settled before anything changes, so a Freeze bought now
        // cannot protect a day that was already missed.
        streakService.settleBefore(user, account, today, now);

        int level = RewardRules.level(account.getXpTotal()).level();
        boolean ownedAlready = item.isPermanent()
                && itemRepository.findByUserIdAndItemCode(user.getId(), item.code()).isPresent();
        String blocked = blockedReason(user, item, level, account.getPointsBalance(),
                account.streakState().freezes(), ownedAlready);
        if (blocked != null) {
            throw refused(HttpStatus.CONFLICT, switch (blocked) {
                case "LOCKED" -> "Reach Rewards level " + item.getRequiredLevel() + " to buy " + item.getDisplayName();
                case "OWNED" -> "You already own " + item.getDisplayName();
                case "FREEZE_LIMIT" -> "You already hold the most Streak Freezes (" + StreakRules.MAX_FREEZES + ")";
                case "NOT_ENOUGH_POINTS" -> "Not enough Points: " + item.getDisplayName() + " costs " + item.getPrice();
                default -> "This item cannot be bought right now";
            });
        }

        if (transactionRepository.insertPurchase(user.getId(), -item.getPrice(), today, item.code(), key) != 1) {
            throw refused(HttpStatus.CONFLICT, "This purchase request is already being processed");
        }
        account.spend(item.getPrice(), now);
        if (item.isConsumable()) {
            account.addFreeze(now);
        } else {
            itemRepository.save(new UserRewardItem(user, item, now));
        }
        accountRepository.save(account);

        Long transactionId = transactionRepository.findByUserIdAndIdempotencyKey(user.getId(), key)
                .map(RewardTransaction::getId).orElse(null);
        return new RewardPurchaseResponse(item.code(), false, item.getPrice(), account.getPointsBalance(),
                account.streakState().freezes(), true, transactionId);
    }

    // ---- inventory and equipment ----

    @Transactional(readOnly = true)
    public RewardInventoryResponse inventory(String email) {
        User user = rewardService.requireUser(email);
        return inventory(user);
    }

    // Equips an owned permanent item; whatever was equipped in its slot comes off. Repeating it
    // changes nothing.
    @Transactional
    public RewardInventoryResponse equip(String email, String code) {
        User user = writableUser(email);
        RewardItem item = permanentItem(code);
        UserRewardItem mine = itemRepository.findByUserIdAndItemCode(user.getId(), item.code())
                .orElseThrow(() -> refused(HttpStatus.CONFLICT, "You do not own " + item.getDisplayName()));

        for (UserRewardItem other : itemRepository.findByUserIdAndSlotAndEquippedTrue(user.getId(), mine.getSlot())) {
            if (!other.getId().equals(mine.getId())) {
                other.setEquipped(false);
                itemRepository.saveAndFlush(other);
            }
        }
        mine.setEquipped(true);
        itemRepository.save(mine);
        return inventory(user);
    }

    // Takes an owned item off; it stays owned. Repeating it changes nothing.
    @Transactional
    public RewardInventoryResponse unequip(String email, String code) {
        User user = writableUser(email);
        RewardItem item = permanentItem(code);
        UserRewardItem mine = itemRepository.findByUserIdAndItemCode(user.getId(), item.code())
                .orElseThrow(() -> refused(HttpStatus.CONFLICT, "You do not own " + item.getDisplayName()));
        mine.setEquipped(false);
        itemRepository.save(mine);
        return inventory(user);
    }

    // ---- helpers ----

    // Why the item cannot be bought now, or null when it can. Checked again on purchase.
    private String blockedReason(User user, RewardItem item, int level, long balance, int freezes, boolean owned) {
        if (!rewardService.isEnabled()) {
            return "REWARDS_OFF";
        }
        if (!RewardService.earns(user)) {
            return "NOT_A_MEMBER";
        }
        if (level < item.getRequiredLevel()) {
            return "LOCKED";
        }
        if (item.isPermanent() && owned) {
            return "OWNED";
        }
        if (item.isConsumable() && freezes >= StreakRules.MAX_FREEZES) {
            return "FREEZE_LIMIT";
        }
        if (balance < item.getPrice()) {
            return "NOT_ENOUGH_POINTS";
        }
        return null;
    }

    private User writableUser(String email) {
        if (!rewardService.isEnabled()) {
            throw refused(HttpStatus.CONFLICT, "Rewards are not available right now");
        }
        User user = rewardService.lockUser(email);
        if (!RewardService.earns(user)) {
            throw refused(HttpStatus.FORBIDDEN, "Only members can use rewards");
        }
        return user;
    }

    private static RewardItem permanentItem(String code) {
        RewardItem item = RewardItem.fromCode(code)
                .orElseThrow(() -> refused(HttpStatus.NOT_FOUND, "This item is not in the shop"));
        if (item.isConsumable()) {
            throw refused(HttpStatus.BAD_REQUEST, "Streak Freezes are used automatically and are not equipped");
        }
        return item;
    }

    private Map<String, UserRewardItem> owned(User user) {
        return itemRepository.findByUserIdOrderByAcquiredAtAscIdAsc(user.getId()).stream()
                .collect(Collectors.toMap(UserRewardItem::getItemCode, mine -> mine, (a, b) -> a, LinkedHashMap::new));
    }

    private RewardInventoryResponse inventory(User user) {
        int freezes = accountRepository.findById(user.getId()).map(found -> found.streakState().freezes()).orElse(0);
        Map<String, String> equipped = new LinkedHashMap<>();
        List<RewardInventoryResponse.Item> items = new ArrayList<>();

        for (UserRewardItem mine : owned(user).values()) {
            Optional<RewardItem> item = RewardItem.fromCode(mine.getItemCode());
            if (mine.isEquipped()) {
                equipped.put(mine.getSlot(), mine.getItemCode());
            }
            items.add(new RewardInventoryResponse.Item(
                    mine.getItemCode(),
                    item.map(RewardItem::getDisplayName).orElse(mine.getItemCode()),
                    item.map(found -> found.getCategory().name()).orElse(mine.getSlot()),
                    mine.getSlot(),
                    mine.isEquipped(),
                    mine.getAcquiredAt(),
                    item.isPresent()));
        }
        boolean enabled = rewardService.isEnabled();
        String activeTheme = enabled ? equipped.get(RewardItemCategory.THEME.name()) : null;
        return new RewardInventoryResponse(freezes, StreakRules.MAX_FREEZES, equipped, items, enabled, activeTheme);
    }

    private static ResponseStatusException refused(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
