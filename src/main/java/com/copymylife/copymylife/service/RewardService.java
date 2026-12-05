package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.CheckInResponse;
import com.copymylife.copymylife.dto.RewardHistoryResponse;
import com.copymylife.copymylife.dto.RewardSummaryResponse;
import com.copymylife.copymylife.dto.StreakCalendarResponse;
import com.copymylife.copymylife.model.HabitCompletion;
import com.copymylife.copymylife.model.HabitCompletionStatus;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.RewardTransaction;
import com.copymylife.copymylife.model.RewardTransactionType;
import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineCompletion;
import com.copymylife.copymylife.model.RoutineHabit;
import com.copymylife.copymylife.model.StreakDay;
import com.copymylife.copymylife.model.StreakDayStatus;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.repository.RewardAccountRepository;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

// Rewards 1.0: Points, XP and the Rewards level (Phase 1), and the Smart Streak with automatic
// Freezes (Phase 2, StreakService). Grants are recorded in reward_transactions and totalled in
// reward_accounts. Every change is written while the user's row is locked
// (UserRepository.findByEmailForUpdate, the lock routine runs already take), and each grant is
// inserted with its idempotency key, so retries and simultaneous requests give it once.
//
// Which day counts (one policy for all of Rewards):
// - Points and XP of a routine milestone count on the run's own date (RoutineCompletion
//   .completedDate, fixed when the run starts, in the zone the browser sent then), so a run's
//   80% and 100% share one date and that date's caps apply. A run cannot be completed after
//   its day is over (RoutineRunService.getRun refuses it). A browser in another zone can only
//   move a run's date, never repeat one: each date's milestones and two routines count once.
// - Everything else uses the account's own days, in the time zone stored on it: the daily
//   check-in, which days are over and settled, and the Smart Streak, which a fully completed
//   run raises for the account's day at the moment of completion. So a run dated by a browser
//   in another zone can neither settle a day that is not over yet (breaking it or spending a
//   Freeze early) nor land on a day already settled and be lost.
// - The stored zone follows the browser's at most once per ZONE_CHANGE_GAP, and only to a zone
//   whose day is after the last settled one, so the account's day never goes back onto
//   settled history; a check-in day must come after the last one, so switching adds no days.
//
// While app.rewards.enabled is false nothing is granted, settled or written; the read endpoints
// still answer with what is stored.
@Service
public class RewardService {

    // A changed browser zone is taken over at most this often.
    static final Duration ZONE_CHANGE_GAP = Duration.ofHours(24);
    // Longest range GET /rewards/streak answers.
    static final int MAX_CALENDAR_DAYS = 366;
    // Most rows one page of GET /rewards/transactions holds.
    static final int MAX_HISTORY_PAGE = 50;

    private final boolean enabled;
    private final RewardAccountRepository accountRepository;
    private final RewardTransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final UserTimeZone userTimeZone;
    private final StreakService streakService;
    // Every "now" of Rewards comes from here, so tests can stand at an exact moment.
    private Clock clock = Clock.systemUTC();

    public RewardService(
            @Value("${app.rewards.enabled:false}") boolean enabled,
            RewardAccountRepository accountRepository,
            RewardTransactionRepository transactionRepository,
            UserRepository userRepository,
            UserTimeZone userTimeZone,
            StreakService streakService
    ) {
        this.enabled = enabled;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.userTimeZone = userTimeZone;
        this.streakService = streakService;
    }

    public boolean isEnabled() {
        return enabled;
    }

    Instant now() {
        return clock.instant();
    }

    // Tests only.
    void useClock(Clock clock) {
        this.clock = clock;
    }

    // ---- daily check-in ----

    @Transactional
    public CheckInResponse checkIn(String email, String zoneHeader) {
        if (!enabled) {
            User user = requireUser(email);
            Optional<RewardAccount> account = accountRepository.findById(user.getId());
            return new CheckInResponse(false, false, 0,
                    account.map(RewardAccount::getPointsBalance).orElse(0L),
                    account.map(RewardAccount::getXpTotal).orElse(0L), null);
        }

        User user = lockUser(email);

        if (!earns(user)) {
            return new CheckInResponse(true, false, 0, 0, 0, null);
        }

        Instant now = now();
        RewardAccount account = account(user, zoneHeader, now);
        LocalDate today = today(account, now);
        streakService.settleBefore(user, account, today, now);
        streakService.rememberActiveToday(user, account, today);
        LocalDate last = transactionRepository.lastDateOf(user.getId(), RewardTransactionType.CHECK_IN);

        boolean granted = (last == null || today.isAfter(last))
                && grant(user, account, RewardTransactionType.CHECK_IN, RewardRules.CHECK_IN_POINTS, 0,
                today, null, null, RewardRules.checkInKey(today), now);
        accountRepository.save(account);

        return new CheckInResponse(true, granted, granted ? RewardRules.CHECK_IN_POINTS : 0,
                account.getPointsBalance(), account.getXpTotal(), today);
    }

    // ---- routine milestones and the Streak ----

    // Called by RoutineRunService.completeHabit after a step is marked COMPLETED, in its
    // transaction, with the user's row already locked. It only ever adds Points, XP and Streak:
    // the step and the run are saved the same way whether anything is earned or not.
    public void onStepCompleted(User user, RoutineCompletion run, Map<Long, HabitCompletion> records, String zoneHeader) {
        if (!enabled || !earns(user)) {
            return;
        }

        // Runs started before Rewards have no snapshot and earn nothing.
        Set<Long> planned = RewardRules.plannedSteps(run.getPlannedStepIds());
        if (planned == null || planned.isEmpty()) {
            return;
        }

        Map<Long, HabitCompletionStatus> statuses = new HashMap<>();
        records.forEach((routineHabitId, completion) -> statuses.put(routineHabitId, completion.currentStatus()));
        List<RewardTransactionType> reached = RewardRules.milestonesReached(RewardRules.progress(planned, statuses));
        if (reached.isEmpty()) {
            return;
        }

        Instant now = now();
        RewardAccount account = account(user, zoneHeader, now);
        LocalDate day = run.getCompletedDate();
        Long routineId = run.getRoutine().getId();

        // The Streak: a fully completed run gives the account's day +1, whether or not Points
        // are left today. That day is never settled yet, whatever date the browser gave the run.
        if (reached.contains(RewardTransactionType.ROUTINE_100)) {
            LocalDate today = today(account, now);
            streakService.completeDay(user, account, today, today, now);
        }

        // Points and XP: per routine and day, whichever run of it reaches the milestone (at most
        // 30 a routine), and only for two routines a day.
        List<Long> rewarded = transactionRepository.rewardedRoutinesOn(user.getId(), day);
        if (rewarded.contains(routineId) || rewarded.size() < RewardRules.ROUTINES_PER_DAY) {
            for (RewardTransactionType milestone : reached) {
                grant(user, account, milestone, RewardRules.MILESTONE_POINTS, RewardRules.MILESTONE_XP,
                        day, routineId, run.getId(), RewardRules.milestoneKey(milestone, day, routineId), now);
            }
        }
        accountRepository.save(account);
    }

    // ---- settling before a change (RewardSettlementInterceptor) ----

    // Settles the days that are over with the schedule as it is now, before a request that may
    // change it. Only for users who already have a Rewards account; nothing else is touched.
    @Transactional
    public void settleBeforeChange(String email) {
        if (!enabled) {
            return;
        }
        User user = userRepository.findByEmailForUpdate(email).orElse(null);
        if (user == null || !earns(user)) {
            return;
        }
        accountRepository.findById(user.getId()).ifPresent(account -> {
            Instant now = now();
            LocalDate today = today(account, now);
            streakService.settleBefore(user, account, today, now);
            // Today keeps the plan it has now, whatever the request changes.
            streakService.rememberActiveToday(user, account, today);
            accountRepository.save(account);
        });
    }

    // After a request that may have changed the schedule (RewardSettlementInterceptor): a routine
    // planned today from now on is remembered at once, so removing it later cannot undo it.
    @Transactional
    public void rememberAfterChange(String email) {
        if (!enabled) {
            return;
        }
        User user = userRepository.findByEmailForUpdate(email).orElse(null);
        if (user == null || !earns(user)) {
            return;
        }
        accountRepository.findById(user.getId()).ifPresent(account ->
                streakService.rememberActiveToday(user, account, today(account, now())));
    }

    // ---- summary and calendar ----

    @Transactional
    public RewardSummaryResponse summary(String email, String zoneHeader) {
        User user = enabled ? lockUser(email) : requireUser(email);
        Optional<RewardAccount> account = accountRepository.findById(user.getId());
        Instant now = now();
        ZoneId zone = account.map(found -> ZoneId.of(found.getTimeZone())).orElseGet(() -> userTimeZone.resolve(zoneHeader));
        LocalDate today = LocalDate.ofInstant(now, zone);

        if (enabled && account.isPresent() && earns(user)) {
            streakService.settleBefore(user, account.get(), today, now);
            accountRepository.save(account.get());
        }

        long points = account.map(RewardAccount::getPointsBalance).orElse(0L);
        long xp = account.map(RewardAccount::getXpTotal).orElse(0L);
        RewardRules.Level level = RewardRules.level(xp);
        StreakRules.State streak = account.map(RewardAccount::streakState).orElse(new StreakRules.State(0, 0, 0));
        boolean earnedToday = streakService.daysBetween(user, today, today).stream()
                .anyMatch(day -> day.getStatus() == StreakDayStatus.COMPLETED);

        return new RewardSummaryResponse(
                enabled,
                points,
                xp,
                level.level(),
                RewardRules.MAX_LEVEL,
                level.levelXp(),
                level.nextLevelXp(),
                level.xpIntoLevel(),
                level.xpForNextLevel(),
                level.progressPercent(),
                today,
                zone.getId(),
                transactionRepository.existsByUserIdAndTypeAndLocalDate(user.getId(), RewardTransactionType.CHECK_IN, today),
                transactionRepository.pointsOn(user.getId(), today),
                transactionRepository.pointsSpentOn(user.getId(), today),
                transactionRepository.xpOn(user.getId(), today),
                transactionRepository.rewardedRoutinesOn(user.getId(), today).size(),
                RewardRules.ROUTINES_PER_DAY,
                streak.current(),
                streak.best(),
                streak.freezes(),
                StreakRules.MAX_FREEZES,
                streakService.scheduledOn(user, today),
                earnedToday,
                account.map(RewardAccount::getStreakStartedOn).orElse(null),
                transactionRepository.adminPointsOn(user.getId(), today)
        );
    }

    // Every day from `from` to `to`: its settled status, or what it is while not settled.
    @Transactional
    public StreakCalendarResponse calendar(String email, LocalDate from, LocalDate to, String zoneHeader) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a range with from on or before to");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_CALENDAR_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at most " + MAX_CALENDAR_DAYS + " days");
        }

        User user = enabled ? lockUser(email) : requireUser(email);
        Optional<RewardAccount> account = accountRepository.findById(user.getId());
        Instant now = now();
        ZoneId zone = account.map(found -> ZoneId.of(found.getTimeZone())).orElseGet(() -> userTimeZone.resolve(zoneHeader));
        LocalDate today = LocalDate.ofInstant(now, zone);

        if (enabled && account.isPresent() && earns(user)) {
            streakService.settleBefore(user, account.get(), today, now);
            accountRepository.save(account.get());
        }

        Map<LocalDate, StreakDay> settled = streakService.daysBetween(user, from, to).stream()
                .collect(Collectors.toMap(StreakDay::getLocalDate, Function.identity()));
        LocalDate started = account.map(RewardAccount::getStreakStartedOn).orElse(null);
        Map<Routine, List<RoutineHabit>> plan = streakService.plan(user);
        boolean todaySeenPlanned = !today.isBefore(from) && !today.isAfter(to)
                && streakService.activeDays(user, today, today).contains(today);

        List<StreakCalendarResponse.Day> days = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            StreakDay row = settled.get(day);
            if (row != null) {
                days.add(new StreakCalendarResponse.Day(day, row.getStatus().name(), row.isScheduled()));
            } else if (started == null || day.isBefore(started)) {
                days.add(new StreakCalendarResponse.Day(day, "NOT_TRACKED", null));
            } else if (day.isAfter(today)) {
                // By the schedule as it is now; it may still change.
                days.add(new StreakCalendarResponse.Day(day, "UPCOMING", StreakRules.scheduledOn(plan, day)));
            } else if (day.equals(today)) {
                days.add(new StreakCalendarResponse.Day(day, "TODAY", todaySeenPlanned || StreakRules.scheduledOn(plan, day)));
            } else {
                // Over but not settled: only while Rewards is switched off.
                days.add(new StreakCalendarResponse.Day(day, "UNSETTLED", null));
            }
        }

        StreakRules.State streak = account.map(RewardAccount::streakState).orElse(new StreakRules.State(0, 0, 0));
        return new StreakCalendarResponse(today, streak.current(), streak.best(), streak.freezes(), days);
    }

    // ---- history ----

    // Rewards 2.0: what "only=items" keeps, the rows that bought, gave or took back an item.
    static final Set<RewardTransactionType> ITEM_TYPES = EnumSet.of(RewardTransactionType.PURCHASE,
            RewardTransactionType.ADMIN_GIFT, RewardTransactionType.ADMIN_GIFT_REVOKE);

    public RewardHistoryResponse history(String email, int page, int size) {
        return history(email, page, size, false);
    }

    // The user's own ledger, newest first, a page at a time (at most MAX_HISTORY_PAGE rows);
    // with itemsOnly, just their purchases and gifts.
    @Transactional(readOnly = true)
    public RewardHistoryResponse history(String email, int page, int size, boolean itemsOnly) {
        User user = requireUser(email);
        int number = Math.max(0, page);
        int length = Math.min(Math.max(1, size), MAX_HISTORY_PAGE);
        PageRequest request = PageRequest.of(number, length);
        Slice<RewardTransaction> found = itemsOnly
                ? transactionRepository.findHistoryOf(user.getId(), ITEM_TYPES, request)
                : transactionRepository.findHistory(user.getId(), request);
        return new RewardHistoryResponse(number, length, found.hasNext(), found.getContent().stream()
                .map(row -> new RewardHistoryResponse.Entry(
                        row.getId(),
                        row.getType().name(),
                        row.getPointsDelta(),
                        row.getXpDelta(),
                        row.getLocalDate(),
                        row.getRoutineId(),
                        row.getItemCode(),
                        row.getType() == RewardTransactionType.PURCHASE
                                ? row.getIdempotencyKey().substring(RewardShopService.PURCHASE_KEY_PREFIX.length())
                                : null,
                        row.getCreatedAt()))
                .toList());
    }

    // ---- helpers ----

    // Members earn; administrator accounts and banned members do not.
    static boolean earns(User user) {
        return "USER".equals(user.getRole()) && !user.isBanned();
    }

    static LocalDate today(RewardAccount account, Instant now) {
        return LocalDate.ofInstant(now, ZoneId.of(account.getTimeZone()));
    }

    // The user's account, created on the first grant in the browser's zone (or the default one);
    // its Streak counts from that day. A different, valid browser zone replaces the stored one
    // at most once per ZONE_CHANGE_GAP (creating the account counts as a change), and only when
    // it is a later day there than the last one settled.
    RewardAccount account(User user, String zoneHeader, Instant now) {
        Optional<ZoneId> asked = userTimeZone.parse(zoneHeader);
        RewardAccount account = accountRepository.findById(user.getId()).orElse(null);

        if (account == null) {
            ZoneId zone = asked.orElse(userTimeZone.fallback());
            RewardAccount created = new RewardAccount(user, zone.getId(), now);
            created.startStreak(LocalDate.ofInstant(now, zone));
            return accountRepository.save(created);
        }

        if (asked.isPresent() && !asked.get().getId().equals(account.getTimeZone())
                && (account.getZoneChangedAt() == null
                || !now.isBefore(account.getZoneChangedAt().plus(ZONE_CHANGE_GAP)))
                && !settled(account, LocalDate.ofInstant(now, asked.get()))) {
            account.changeTimeZone(asked.get().getId(), now);
        }

        return account;
    }

    // Whether `day` is already settled for good on the account.
    private static boolean settled(RewardAccount account, LocalDate day) {
        return account.getStreakSettledThrough() != null && !day.isAfter(account.getStreakSettledThrough());
    }

    // Records one grant and adds it to the account, only if its key is new for this user.
    private boolean grant(User user, RewardAccount account, RewardTransactionType type, int points, int xp,
                          LocalDate day, Long routineId, Long runId, String key, Instant now) {
        int inserted = transactionRepository.insertOnce(user.getId(), type.name(), points, xp, day, routineId, runId, key);
        if (inserted == 1) {
            account.add(points, xp, now);
            return true;
        }
        return false;
    }

    User lockUser(String email) {
        return userRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    User requireUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }
}
