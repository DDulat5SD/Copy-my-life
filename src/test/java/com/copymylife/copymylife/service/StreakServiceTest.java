package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static com.copymylife.copymylife.model.StreakDayStatus.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Rewards Smart Streak settling: days are settled once, after they are over, from the day the
 * Streak started; Freezes protect missed planned days; schedule edits never rewrite settled days.
 */
class StreakServiceTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 2);

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member);
    private final StreakService streak = fakes.streakService();
    private final Instant now = Instant.now();

    private static void hold(RewardAccount account, int current, int best, int freezes) {
        ReflectionTestUtils.setField(account, "streakCurrent", current);
        ReflectionTestUtils.setField(account, "streakBest", best);
        ReflectionTestUtils.setField(account, "freezeCount", freezes);
    }

    @Test
    void restDaysKeepTheStreakAndAMissedPlannedDayBreaksIt() {
        fakes.plan = RewardFakes.routine(1, "MON");
        RewardAccount account = fakes.account(member, MONDAY);

        streak.completeDay(member, account, MONDAY, MONDAY, now);
        assertEquals(1, account.streakState().current());

        streak.settleBefore(member, account, MONDAY.plusDays(7), now);
        assertEquals(1, account.streakState().current(), "Tuesday to Sunday are rest days");
        assertEquals(REST, fakes.streakDays.get(MONDAY.plusDays(3)).status());

        streak.settleBefore(member, account, MONDAY.plusDays(8), now);
        assertEquals(MISSED, fakes.streakDays.get(MONDAY.plusDays(7)).status(), "the next Monday went by");
        assertEquals(new StreakRules.State(0, 1, 0), account.streakState());

        streak.completeDay(member, account, MONDAY.plusDays(14), MONDAY.plusDays(14), now);
        assertEquals(new StreakRules.State(1, 1, 0), account.streakState(), "a new Streak starts at 1");
    }

    @Test
    void aFreezeProtectsOneMissedDayOnceAndDoesNotRaiseTheStreak() {
        fakes.plan = RewardFakes.routine(1, null);
        RewardAccount account = fakes.account(member, MONDAY);
        streak.completeDay(member, account, MONDAY, MONDAY, now);
        streak.completeDay(member, account, MONDAY.plusDays(1), MONDAY.plusDays(1), now);
        hold(account, 2, 2, 1);

        streak.settleBefore(member, account, MONDAY.plusDays(3), now);
        assertEquals(FROZEN, fakes.streakDays.get(MONDAY.plusDays(2)).status());
        assertEquals(new StreakRules.State(2, 2, 0), account.streakState());

        streak.settleBefore(member, account, MONDAY.plusDays(3), now);
        assertEquals(new StreakRules.State(2, 2, 0), account.streakState(), "settling again changes nothing");
        assertEquals(3, fakes.streakDays.size());

        streak.settleBefore(member, account, MONDAY.plusDays(4), now);
        assertEquals(MISSED, fakes.streakDays.get(MONDAY.plusDays(3)).status(), "no Freeze left");
        assertEquals(new StreakRules.State(0, 2, 0), account.streakState());
    }

    @Test
    void freezesAreNotSpentOnRestDaysOrWithoutAStreak() {
        fakes.plan = RewardFakes.routine(1, "MON");
        RewardAccount account = fakes.account(member, MONDAY);
        hold(account, 3, 3, 2);
        streak.settleBefore(member, account, MONDAY.plusDays(1), now);
        // Monday itself was planned and missed: one Freeze. Then nothing on the rest days.
        streak.settleBefore(member, account, MONDAY.plusDays(7), now);
        assertEquals(new StreakRules.State(3, 3, 1), account.streakState());

        RewardAccount other = fakes.account(RewardFakes.user(8L, "x@example.com", "USER"), MONDAY);
        hold(other, 0, 4, 2);
        fakes.streakDays.clear();
        streak.settleBefore(other.getUser(), other, MONDAY.plusDays(1), now);
        assertEquals(new StreakRules.State(0, 4, 2), other.streakState(), "nothing to keep: the Freezes stay");
    }

    @Test
    void oneCompletedDayCountsOnceAndTodayIsNeverSettled() {
        fakes.plan = RewardFakes.routine(1, null);
        RewardAccount account = fakes.account(member, MONDAY);
        streak.completeDay(member, account, MONDAY, MONDAY, now);
        streak.completeDay(member, account, MONDAY, MONDAY, now);
        assertEquals(1, account.streakState().current(), "a second routine the same day adds nothing");

        streak.settleBefore(member, account, MONDAY.plusDays(1), now);
        assertFalse(fakes.streakDays.containsKey(MONDAY.plusDays(1)), "today stays open");
        assertEquals(MONDAY, account.getStreakSettledThrough());
        assertEquals(COMPLETED, fakes.streakDays.get(MONDAY).status());
    }

    @Test
    void scheduleChangesDoNotRewriteSettledDays() {
        fakes.plan = RewardFakes.routine(1, null);
        RewardAccount account = fakes.account(member, MONDAY);
        streak.settleBefore(member, account, MONDAY.plusDays(2), now);
        assertEquals(MISSED, fakes.streakDays.get(MONDAY).status());
        assertEquals(MISSED, fakes.streakDays.get(MONDAY.plusDays(1)).status());

        // The routine is deleted afterwards: settled days keep their status...
        fakes.plan = new ArrayList<>();
        streak.settleBefore(member, account, MONDAY.plusDays(2), now);
        assertEquals(MISSED, fakes.streakDays.get(MONDAY).status());
        assertTrue(fakes.streakDays.get(MONDAY).scheduled(), "recorded with the schedule of that time");
        // ...and only days that were still open follow the new schedule.
        streak.settleBefore(member, account, MONDAY.plusDays(3), now);
        assertEquals(REST, fakes.streakDays.get(MONDAY.plusDays(2)).status());

        // A late completion for a day already settled does not change it either.
        streak.completeDay(member, account, MONDAY, MONDAY.plusDays(3), now);
        assertEquals(MISSED, fakes.streakDays.get(MONDAY).status());
        assertEquals(0, account.streakState().current());
    }

    @Test
    void withoutAnyRoutineEveryDayIsARestDay() {
        RewardAccount account = fakes.account(member, MONDAY);
        hold(account, 5, 5, 1);
        streak.settleBefore(member, account, MONDAY.plusDays(10), now);
        assertEquals(10, fakes.streakDays.size());
        assertTrue(fakes.streakDays.values().stream().allMatch(row -> row.status() == REST && !row.scheduled()));
        assertEquals(new StreakRules.State(5, 5, 1), account.streakState());
    }

    @Test
    void nothingBeforeTheStreakStartedIsSettledOrCounted() {
        fakes.plan = RewardFakes.routine(1, null);
        RewardAccount account = fakes.account(member, MONDAY);

        streak.settleBefore(member, account, MONDAY, now);
        assertTrue(fakes.streakDays.isEmpty(), "the first day is still today");

        streak.completeDay(member, account, MONDAY.minusDays(1), MONDAY, now);
        assertTrue(fakes.streakDays.isEmpty(), "a day before the start earns nothing");
        assertEquals(0, account.streakState().current());

        // An account made before the Smart Streak existed starts counting today.
        RewardAccount older = new RewardAccount(RewardFakes.user(9L, "old@example.com", "USER"), "UTC", now);
        streak.settleBefore(older.getUser(), older, MONDAY.plusDays(5), now);
        assertEquals(MONDAY.plusDays(5), older.getStreakStartedOn());
        assertTrue(fakes.streakDays.isEmpty(), "no history is back-filled");
        assertEquals(List.of(), List.copyOf(fakes.streakDays.keySet()));
    }
}
