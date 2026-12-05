package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.AdminRewardChange;
import com.copymylife.copymylife.model.AdminRewardAction;
import com.copymylife.copymylife.model.AdminRewardActionType;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.RewardItem;
import com.copymylife.copymylife.model.RewardTransactionType;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.model.UserRewardItem;
import com.copymylife.copymylife.repository.AdminRewardActionRepository;
import com.copymylife.copymylife.repository.RewardAccountRepository;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.UserRepository;
import com.copymylife.copymylife.repository.UserRewardItemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

// Admin Rewards Management: an administrator grants Points or XP to one member, gives one member
// a shop item, or takes one such action back. Only while Rewards is on and the separate
// app.rewards.admin.grants.enabled switch is on (default off).
//
// Every change uses the machinery members' own Rewards use: the member's row lock
// (UserRepository.findByIdForUpdate, the lock every Rewards change takes), one reward_transactions
// row inserted once by its key (ADMIN_* types only, never CHECK_IN, ROUTINE_* or PURCHASE), the
// account totals changed only together with that row, and RewardRules.level for the level.
// Each action is also recorded in admin_reward_actions with the administrator, the reason and
// the request's Idempotency-Key; that key is unique there, so a repeated or simultaneous
// submission changes the member's Rewards once. If anything fails, the whole transaction is
// rolled back: no ledger row, no audit row, no change.
//
// Targets: one member by internal id, never several. Administrator and banned accounts, and
// members who have not started Rewards yet (no Rewards account: it is created at their first
// check-in, in their own time zone), are refused.
//
// Gifts: no Points are charged and no PURCHASE row is written. A permanent item must not be
// owned already; a Streak Freeze must leave the member at most StreakRules.MAX_FREEZES. The shop's
// level requirement is not waived silently: a member below it gets the item only when the
// administrator confirms overrideLevel. The shop itself keeps all its restrictions.
//
// Corrections never delete or edit a ledger row: they add the opposite row. Points or XP are
// taken back only while the member still has them (spent Points are never clawed back into a
// negative balance); a gifted item only while it is still owned (it comes off if equipped); a
// gifted Freeze only while one is still held, after the days that are over are settled. Each
// action can be corrected once (uk_admin_reward_actions_corrects); a correction itself cannot be
// corrected; to undo one, grant again.
@Service
public class AdminRewardService {

    static final String LEDGER_KEY_PREFIX = "ADMIN:";
    // Letters, digits, '-' and '_'; long enough for a UUID, short enough for the ledger column.
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Za-z0-9_-]{8,64}");
    public static final int REASON_MIN = 5;
    public static final int REASON_MAX = 300;

    private final boolean grantsEnabled;
    private final int maxPoints;
    private final int maxXp;
    private final RewardService rewardService;
    private final StreakService streakService;
    private final UserRepository userRepository;
    private final RewardAccountRepository accountRepository;
    private final RewardTransactionRepository transactionRepository;
    private final UserRewardItemRepository itemRepository;
    private final AdminRewardActionRepository actionRepository;

    public AdminRewardService(
            @Value("${app.rewards.admin.grants.enabled:false}") boolean grantsEnabled,
            @Value("${app.rewards.admin.max-points:1000}") int maxPoints,
            @Value("${app.rewards.admin.max-xp:2500}") int maxXp,
            RewardService rewardService,
            StreakService streakService,
            UserRepository userRepository,
            RewardAccountRepository accountRepository,
            RewardTransactionRepository transactionRepository,
            UserRewardItemRepository itemRepository,
            AdminRewardActionRepository actionRepository
    ) {
        this.grantsEnabled = grantsEnabled;
        this.maxPoints = maxPoints;
        this.maxXp = maxXp;
        this.rewardService = rewardService;
        this.streakService = streakService;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.itemRepository = itemRepository;
        this.actionRepository = actionRepository;
    }

    // Grants and corrections need both switches; analytics and lookups work either way.
    public boolean grantsEnabled() {
        return grantsEnabled && rewardService.isEnabled();
    }

    public int maxPoints() {
        return maxPoints;
    }

    public int maxXp() {
        return maxXp;
    }

    // ---- Points and XP ----

    @Transactional
    public AdminRewardChange grant(String adminEmail, Long targetId, String kind, Integer amount, String reason,
                                   String requestKey) {
        requireGrantsOn();
        String key = requireKey(requestKey);
        String why = requireReason(reason);
        AdminRewardActionType type = switch (kind == null ? "" : kind.trim().toUpperCase()) {
            case "POINTS" -> AdminRewardActionType.GRANT_POINTS;
            case "XP" -> AdminRewardActionType.GRANT_XP;
            default -> throw refused(HttpStatus.BAD_REQUEST, "Choose POINTS or XP");
        };
        int limit = type == AdminRewardActionType.GRANT_POINTS ? maxPoints : maxXp;
        if (amount == null || amount < 1 || amount > limit) {
            throw refused(HttpStatus.BAD_REQUEST, "Grant between 1 and " + limit
                    + (type == AdminRewardActionType.GRANT_POINTS ? " Points" : " XP") + " at a time");
        }
        int points = type == AdminRewardActionType.GRANT_POINTS ? amount : 0;
        int xp = type == AdminRewardActionType.GRANT_XP ? amount : 0;

        User admin = requireAdmin(adminEmail);
        User target = lockMember(targetId);
        Optional<AdminRewardChange> replay = replay(key, admin, target.getId(), type, points, xp, null, null);
        if (replay.isPresent()) {
            return replay.get();
        }

        RewardAccount account = requireAccount(target);
        Before before = Before.of(account);
        Instant now = rewardService.now();
        Long transactionId = ledger(target, account, RewardTransactionType.ADMIN_GRANT, points, xp, null, key, now);
        account.add(points, xp, now);
        accountRepository.save(account);
        long actionId = audit(admin, target.getId(), type, points, xp, null, why, key, transactionId, null);
        return change(actionId, type, target.getId(), transactionId, before, account, points, xp, null, null, null);
    }

    // ---- gifts ----

    @Transactional
    public AdminRewardChange gift(String adminEmail, Long targetId, String itemCode, String reason,
                                  boolean overrideLevel, String requestKey) {
        requireGrantsOn();
        String key = requireKey(requestKey);
        String why = requireReason(reason);
        RewardItem item = RewardItem.fromCode(itemCode)
                .orElseThrow(() -> refused(HttpStatus.BAD_REQUEST, "This item is not in the Rewards catalog"));

        User admin = requireAdmin(adminEmail);
        User target = lockMember(targetId);
        Optional<AdminRewardChange> replay = replay(key, admin, target.getId(), AdminRewardActionType.GIFT_ITEM,
                0, 0, item.code(), null);
        if (replay.isPresent()) {
            return replay.get();
        }

        RewardAccount account = requireAccount(target);
        Instant now = rewardService.now();
        int level = RewardRules.level(account.getXpTotal()).level();
        if (level < item.getRequiredLevel() && !overrideLevel) {
            throw refused(HttpStatus.CONFLICT, "This member is at level " + level + "; the shop sells "
                    + item.getDisplayName() + " from level " + item.getRequiredLevel()
                    + ". Confirm the level override to give it anyway");
        }

        String note;
        if (item.isConsumable()) {
            // Days that are over are settled first, as before a purchase, so a gifted Freeze never
            // protects a day already missed.
            streakService.settleBefore(target, account, RewardService.today(account, now), now);
            if (account.streakState().freezes() >= StreakRules.MAX_FREEZES) {
                throw refused(HttpStatus.CONFLICT, "This member already holds the most Streak Freezes ("
                        + StreakRules.MAX_FREEZES + ")");
            }
            note = "Streak Freeze added";
        } else {
            if (itemRepository.findByUserIdAndItemCode(target.getId(), item.code()).isPresent()) {
                throw refused(HttpStatus.CONFLICT, "This member already owns " + item.getDisplayName());
            }
            note = item.getDisplayName() + " added to the member's inventory (not equipped)";
        }

        Before before = Before.of(account);
        Long transactionId = ledger(target, account, RewardTransactionType.ADMIN_GIFT, 0, 0, item.code(), key, now);
        if (item.isConsumable()) {
            account.addFreeze(now);
        } else {
            itemRepository.save(new UserRewardItem(target, item, now));
        }
        accountRepository.save(account);
        long actionId = audit(admin, target.getId(), AdminRewardActionType.GIFT_ITEM, 0, 0, item.code(), why, key,
                transactionId, null);
        return change(actionId, AdminRewardActionType.GIFT_ITEM, target.getId(), transactionId, before, account,
                0, 0, item.code(), null, note);
    }

    // ---- corrections ----

    @Transactional
    public AdminRewardChange correct(String adminEmail, Long actionId, String reason, String requestKey) {
        requireGrantsOn();
        String key = requireKey(requestKey);
        String why = requireReason(reason);
        if (actionId == null) {
            throw refused(HttpStatus.NOT_FOUND, "Action not found");
        }
        AdminRewardAction original = actionRepository.findById(actionId)
                .orElseThrow(() -> refused(HttpStatus.NOT_FOUND, "Action not found"));
        if (original.getActionType() == AdminRewardActionType.CORRECTION) {
            throw refused(HttpStatus.CONFLICT, "A correction cannot be corrected; grant again instead");
        }

        User admin = requireAdmin(adminEmail);
        User target = userRepository.findByIdForUpdate(original.getTargetUserId())
                .orElseThrow(() -> refused(HttpStatus.CONFLICT, "This member's account no longer exists"));
        int points = -original.getPointsDelta();
        int xp = -original.getXpDelta();
        Optional<AdminRewardChange> replay = replay(key, admin, target.getId(), AdminRewardActionType.CORRECTION,
                points, xp, original.getItemCode(), original.getId());
        if (replay.isPresent()) {
            return replay.get();
        }
        if (actionRepository.findByCorrectsActionId(original.getId()).isPresent()) {
            throw refused(HttpStatus.CONFLICT, "This action was already corrected");
        }

        RewardAccount account = accountRepository.findById(target.getId())
                .orElseThrow(() -> refused(HttpStatus.CONFLICT, "This member has no Rewards account"));
        Instant now = rewardService.now();
        Before before;
        Long transactionId;
        String note;

        if (original.getActionType() == AdminRewardActionType.GIFT_ITEM) {
            RewardItem item = RewardItem.fromCode(original.getItemCode())
                    .orElseThrow(() -> refused(HttpStatus.CONFLICT, "This item is no longer in the catalog"));
            if (item.isConsumable()) {
                streakService.settleBefore(target, account, RewardService.today(account, now), now);
                if (account.streakState().freezes() < 1) {
                    throw refused(HttpStatus.CONFLICT, "The member holds no Streak Freeze any more: it was used");
                }
                before = Before.of(account);
                transactionId = ledger(target, account, RewardTransactionType.ADMIN_GIFT_REVOKE, 0, 0, item.code(), key, now);
                account.removeFreeze(now);
                note = "One Streak Freeze taken back";
            } else {
                UserRewardItem owned = itemRepository.findByUserIdAndItemCode(target.getId(), item.code())
                        .orElseThrow(() -> refused(HttpStatus.CONFLICT, "The member no longer owns " + item.getDisplayName()));
                if (transactionRepository.existsByUserIdAndTypeAndItemCode(target.getId(),
                        RewardTransactionType.PURCHASE, item.code())) {
                    throw refused(HttpStatus.CONFLICT, "The member also bought " + item.getDisplayName()
                            + "; it cannot be taken back safely");
                }
                before = Before.of(account);
                transactionId = ledger(target, account, RewardTransactionType.ADMIN_GIFT_REVOKE, 0, 0, item.code(), key, now);
                note = item.getDisplayName() + " removed" + (owned.isEquipped() ? " (it was equipped and came off)" : "");
                itemRepository.delete(owned);
            }
        } else {
            if (points < 0 && -points > account.getPointsBalance()) {
                throw refused(HttpStatus.CONFLICT, "The member has only " + account.getPointsBalance()
                        + " Points left; " + (-points) + " cannot be taken back without a negative balance");
            }
            if (xp < 0 && -xp > account.getXpTotal()) {
                throw refused(HttpStatus.CONFLICT, "The member has only " + account.getXpTotal() + " XP");
            }
            before = Before.of(account);
            transactionId = ledger(target, account, RewardTransactionType.ADMIN_CORRECTION, points, xp, null, key, now);
            account.takeBack(-points, -xp, now);
            note = "Grant taken back";
        }

        accountRepository.save(account);
        long correctionId = audit(admin, target.getId(), AdminRewardActionType.CORRECTION, points, xp,
                original.getItemCode(), why, key, transactionId, original.getId());
        return change(correctionId, AdminRewardActionType.CORRECTION, target.getId(), transactionId, before, account,
                points, xp, original.getItemCode(), original.getId(), note);
    }

    // ---- helpers ----

    private void requireGrantsOn() {
        if (!rewardService.isEnabled()) {
            throw refused(HttpStatus.CONFLICT, "Rewards are switched off");
        }
        if (!grantsEnabled) {
            throw refused(HttpStatus.CONFLICT, "Manual Rewards grants are switched off (app.rewards.admin.grants.enabled)");
        }
    }

    private static String requireKey(String requestKey) {
        if (requestKey == null || !REQUEST_KEY.matcher(requestKey).matches()) {
            throw refused(HttpStatus.BAD_REQUEST, "Send an Idempotency-Key header of 8 to 64 letters, digits, - or _");
        }
        return requestKey;
    }

    static String requireReason(String reason) {
        String why = reason == null ? "" : reason.strip();
        if (why.length() < REASON_MIN || why.length() > REASON_MAX) {
            throw refused(HttpStatus.BAD_REQUEST, "Give a reason of " + REASON_MIN + " to " + REASON_MAX + " characters");
        }
        if (why.chars().anyMatch(c -> Character.isISOControl(c))) {
            throw refused(HttpStatus.BAD_REQUEST, "The reason must be a single line of text");
        }
        return why;
    }

    private User requireAdmin(String email) {
        User admin = userRepository.findByEmail(email)
                .orElseThrow(() -> refused(HttpStatus.UNAUTHORIZED, "Sign in again"));
        if (!"ADMIN".equals(admin.getRole()) || admin.isBanned()) {
            throw refused(HttpStatus.FORBIDDEN, "Administrator access required");
        }
        return admin;
    }

    // The one member the action is for, locked. Never chosen by name or email.
    private User lockMember(Long targetId) {
        if (targetId == null || targetId < 1) {
            throw refused(HttpStatus.NOT_FOUND, "Member not found");
        }
        User target = userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> refused(HttpStatus.NOT_FOUND, "Member not found"));
        if (!RewardService.earns(target)) {
            throw refused(HttpStatus.CONFLICT, "Only active members' accounts can receive Rewards");
        }
        return target;
    }

    private RewardAccount requireAccount(User target) {
        return accountRepository.findById(target.getId())
                .orElseThrow(() -> refused(HttpStatus.CONFLICT,
                        "This member has not started Rewards yet; their Rewards account is created at their first check-in"));
    }

    // The same request key again: the first action's answer when it was the same action, a
    // refusal otherwise. Nothing is recorded twice.
    private Optional<AdminRewardChange> replay(String key, User admin, Long targetId, AdminRewardActionType type,
                                               int points, int xp, String itemCode, Long correctsId) {
        Optional<AdminRewardAction> earlier = actionRepository.findByRequestKey(key);
        if (earlier.isEmpty()) {
            return Optional.empty();
        }
        AdminRewardAction found = earlier.get();
        boolean same = found.getAdminUserId().equals(admin.getId())
                && found.getTargetUserId().equals(targetId)
                && found.getActionType() == type
                && found.getPointsDelta() == points
                && found.getXpDelta() == xp
                && Objects.equals(found.getItemCode(), itemCode)
                && Objects.equals(found.getCorrectsActionId(), correctsId);
        if (!same) {
            throw refused(HttpStatus.CONFLICT, "This request was already used for a different action");
        }
        RewardAccount account = accountRepository.findById(targetId).orElseThrow();
        return Optional.of(new AdminRewardChange(found.getId(), type.name(), targetId, found.getTransactionId(), true,
                points, xp, itemCode, null, account.getPointsBalance(), null, account.getXpTotal(),
                null, RewardRules.level(account.getXpTotal()).level(), null, account.streakState().freezes(),
                correctsId, "Already recorded; nothing was changed again"));
    }

    // Writes the ledger row and returns its id; a key already in the member's ledger refuses the action.
    private Long ledger(User target, RewardAccount account, RewardTransactionType type, int points, int xp,
                        String itemCode, String key, Instant now) {
        LocalDate day = RewardService.today(account, now);
        String ledgerKey = LEDGER_KEY_PREFIX + key;
        if (transactionRepository.insertAdmin(target.getId(), type.name(), points, xp, day, itemCode, ledgerKey) != 1) {
            throw refused(HttpStatus.CONFLICT, "This request is already being processed");
        }
        return transactionRepository.findByUserIdAndIdempotencyKey(target.getId(), ledgerKey).orElseThrow().getId();
    }

    // Records the action; a key or correction already recorded (even at this moment, by another
    // request) inserts nothing, and the refusal rolls the whole action back.
    private long audit(User admin, Long targetId, AdminRewardActionType type, int points, int xp, String itemCode,
                       String reason, String key, Long transactionId, Long correctsId) {
        if (actionRepository.insertOnce(admin.getId(), targetId, type.name(), points, xp, itemCode, reason, key,
                transactionId, correctsId) != 1) {
            throw refused(HttpStatus.CONFLICT, correctsId != null
                    ? "This action was already corrected"
                    : "This request was already used");
        }
        return actionRepository.findByRequestKey(key).orElseThrow().getId();
    }

    private static AdminRewardChange change(long actionId, AdminRewardActionType type, Long targetId, Long transactionId,
                                            Before before, RewardAccount after, int points, int xp, String itemCode,
                                            Long correctsId, String note) {
        return new AdminRewardChange(actionId, type.name(), targetId, transactionId, false, points, xp, itemCode,
                before.points(), after.getPointsBalance(), before.xp(), after.getXpTotal(),
                before.level(), RewardRules.level(after.getXpTotal()).level(),
                before.freezes(), after.streakState().freezes(), correctsId, note);
    }

    private record Before(long points, long xp, int level, int freezes) {
        static Before of(RewardAccount account) {
            return new Before(account.getPointsBalance(), account.getXpTotal(),
                    RewardRules.level(account.getXpTotal()).level(), account.streakState().freezes());
        }
    }

    private static ResponseStatusException refused(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
