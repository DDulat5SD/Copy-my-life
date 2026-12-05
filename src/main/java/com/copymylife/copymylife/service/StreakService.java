package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineHabit;
import com.copymylife.copymylife.model.StreakDay;
import com.copymylife.copymylife.model.StreakDayStatus;
import com.copymylife.copymylife.model.User;
import com.copymylife.copymylife.model.RewardTransactionType;
import com.copymylife.copymylife.repository.RewardTransactionRepository;
import com.copymylife.copymylife.repository.RoutineHabitRepository;
import com.copymylife.copymylife.repository.StreakActiveDayRepository;
import com.copymylife.copymylife.repository.StreakDayRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// Rewards 1.0, Smart Streak and automatic Freeze. Days are settled lazily, the first time they
// matter after they are over: each gets one streak_days row that is never changed, and the
// account remembers the last settled day. Callers hold the user's row lock (RewardService), so
// one user's days are settled one request at a time; the unique (user, day) key backs that up.
//
// Which days are planned comes from the schedule at the moment of settling, so every request
// that could change it first settles the days that are over (RewardSettlementInterceptor):
// a later edit cannot rewrite them. Today cannot be settled yet, so a day that is seen with a
// routine planned is remembered instead (streak_active_days, rememberActiveToday): before and
// after every change, and at the daily check-in. A remembered day is settled as planned
// whatever the schedule says later that day, so pausing, removing, re-scheduling or deleting
// today's routines cannot turn it into a rest day; a schedule added today can only add one.
@Service
public class StreakService {

    private final StreakDayRepository streakDayRepository;
    private final RoutineHabitRepository routineHabitRepository;
    private final RewardTransactionRepository transactionRepository;
    private final StreakActiveDayRepository activeDayRepository;

    public StreakService(StreakDayRepository streakDayRepository, RoutineHabitRepository routineHabitRepository,
                         RewardTransactionRepository transactionRepository, StreakActiveDayRepository activeDayRepository) {
        this.streakDayRepository = streakDayRepository;
        this.routineHabitRepository = routineHabitRepository;
        this.transactionRepository = transactionRepository;
        this.activeDayRepository = activeDayRepository;
    }

    // Settles every open day before `today` (the user's reward day). Today and later stay open.
    public void settleBefore(User user, RewardAccount account, LocalDate today, Instant now) {
        settleThrough(user, account, today.minusDays(1), today, now);
    }

    // A run of `day` reached 100% of its planned steps: the days before it are settled first,
    // then the day counts +1, once however many routines are completed that day.
    public void completeDay(User user, RewardAccount account, LocalDate day, LocalDate today, Instant now) {
        LocalDate started = start(account, today);
        if (day.isBefore(started)) {
            return;
        }
        if (account.getStreakSettledThrough() != null && !day.isAfter(account.getStreakSettledThrough())) {
            // Already settled for good; history is not rewritten.
            return;
        }
        settleThrough(user, account, day.minusDays(1), today, now);
        if (streakDayRepository.insertOnce(user.getId(), day, StreakDayStatus.COMPLETED.name(), true) == 1) {
            account.applyStreak(StreakRules.completeDay(account.streakState()), now);
        }
    }

    // `today` (the user's reward day, not settled yet) has a routine planned by the schedule now:
    // remember it for good. Days before the Streak started are left alone.
    public boolean rememberActiveToday(User user, RewardAccount account, LocalDate today) {
        if (today.isBefore(start(account, today)) || !StreakRules.scheduledOn(plan(user), today)) {
            return false;
        }
        activeDayRepository.insertOnce(user.getId(), today);
        return true;
    }

    // Whether `day` counts as planned: by the schedule now, or because it was seen planned.
    public boolean scheduledOn(User user, LocalDate day) {
        return StreakRules.scheduledOn(plan(user), day) || activeDays(user, day, day).contains(day);
    }

    // The days between `from` and `to` that were seen planned.
    public Set<LocalDate> activeDays(User user, LocalDate from, LocalDate to) {
        return new HashSet<>(activeDayRepository.findDatesBetween(user.getId(), from, to));
    }

    public List<StreakDay> daysBetween(User user, LocalDate from, LocalDate to) {
        return streakDayRepository.findBetween(user.getId(), from, to);
    }

    public Map<Routine, List<RoutineHabit>> plan(User user) {
        Map<Routine, List<RoutineHabit>> byRoutine = new LinkedHashMap<>();
        for (RoutineHabit link : routineHabitRepository.findStreakPlanOf(user.getId())) {
            byRoutine.computeIfAbsent(link.getRoutine(), routine -> new ArrayList<>()).add(link);
        }
        return byRoutine;
    }

    // ---- helpers ----

    // The first day the Streak counts: the account's start, or today for an account made before
    // the Smart Streak existed. Nothing before it is settled or protected.
    private static LocalDate start(RewardAccount account, LocalDate today) {
        if (account.getStreakStartedOn() == null) {
            account.startStreak(today);
        }
        return account.getStreakStartedOn();
    }

    private void settleThrough(User user, RewardAccount account, LocalDate through, LocalDate today, Instant now) {
        LocalDate started = start(account, today);
        LocalDate settled = account.getStreakSettledThrough();
        LocalDate from = settled == null || settled.isBefore(started) ? started : settled.plusDays(1);
        if (from.isAfter(through)) {
            return;
        }

        // Days already recorded (completed while they were today) keep their status and count.
        Set<LocalDate> recorded = streakDayRepository.findBetween(user.getId(), from, through).stream()
                .map(StreakDay::getLocalDate).collect(Collectors.toSet());
        Map<Routine, List<RoutineHabit>> plan = plan(user);
        Set<LocalDate> seenPlanned = activeDays(user, from, through);
        StreakRules.State state = account.streakState();

        for (LocalDate day = from; !day.isAfter(through); day = day.plusDays(1)) {
            if (recorded.contains(day)) {
                continue;
            }
            // Planned by the schedule now, or seen planned that day before an edit removed it.
            boolean scheduled = seenPlanned.contains(day) || StreakRules.scheduledOn(plan, day);
            StreakRules.Settled result = StreakRules.settleDay(state, scheduled);
            if (streakDayRepository.insertOnce(user.getId(), day, result.status().name(), scheduled) == 1) {
                state = result.after();
                if (result.status() == StreakDayStatus.FROZEN) {
                    // The history shows which day used a Freeze; no Points or XP change.
                    transactionRepository.insertOnce(user.getId(), RewardTransactionType.FREEZE_USED.name(), 0, 0,
                            day, null, null, "FREEZE_USED:" + day);
                }
            }
        }

        account.applyStreak(state, now);
        account.settledThrough(through);
    }
}
