package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.HabitCompletion;
import com.copymylife.copymylife.model.HabitCompletionStatus;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineCompletion;
import com.copymylife.copymylife.model.RoutineHabit;
import com.copymylife.copymylife.model.StreakDayStatus;
import com.copymylife.copymylife.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Rewards Phase 6A.1: a day seen with a routine planned stays planned, so editing the schedule
 * later that day (pausing, removing, re-scheduling, deleting) cannot turn it into a rest day.
 * Each test stands at exact moments in Almaty (UTC+5); 2026-03-10 is a Tuesday.
 */
class StreakActiveDayTest {

    private static final class Moment extends Clock {
        private Instant instant = Instant.EPOCH;

        void set(String at) {
            instant = Instant.parse(at);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private static final String ZONE = "Asia/Almaty";
    private static final LocalDate TUESDAY = LocalDate.parse("2026-03-10");
    private static final LocalDate WEDNESDAY = TUESDAY.plusDays(1);

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member);
    private final Moment clock = new Moment();
    private RewardService rewards;

    @BeforeEach
    void setUp() {
        fakes.clock = clock;
        fakes.plan = RewardFakes.routine(1, null);             // planned every day
        rewards = fakes.rewardService(true);
    }

    // The member opens the site at 09:00 on Tuesday: the account starts, and Tuesday is seen.
    private RewardAccount open() {
        clock.set("2026-03-10T04:00:00Z");
        rewards.checkIn(member.getEmail(), ZONE);
        return fakes.accounts.get(member.getId());
    }

    // A request that changes the schedule, as RewardSettlementInterceptor wraps it.
    private void change(String at, Runnable edit) {
        clock.set(at);
        rewards.settleBeforeChange(member.getEmail());
        edit.run();
        rewards.rememberAfterChange(member.getEmail());
    }

    // Wednesday morning: Tuesday is over and settled.
    private void nextMorning() {
        clock.set("2026-03-11T04:00:00Z");
        rewards.checkIn(member.getEmail(), ZONE);
    }

    private RoutineHabit link(int index) {
        return fakes.plan.get(index);
    }

    private StreakDayStatus tuesday() {
        return fakes.streakDays.get(TUESDAY).status();
    }

    private static void hold(RewardAccount account, int current, int freezes) {
        ReflectionTestUtils.setField(account, "streakCurrent", current);
        ReflectionTestUtils.setField(account, "streakBest", current);
        ReflectionTestUtils.setField(account, "freezeCount", freezes);
    }

    private void completeRun(long routineId, String at) {
        clock.set(at);
        Routine routine = new Routine();
        routine.setId(routineId);
        RoutineCompletion run = mock(RoutineCompletion.class);
        when(run.getId()).thenReturn(100 + routineId);
        when(run.getRoutine()).thenReturn(routine);
        when(run.getCompletedDate()).thenReturn(TUESDAY);
        when(run.getPlannedStepIds()).thenReturn("1");
        HabitCompletion step = mock(HabitCompletion.class);
        when(step.currentStatus()).thenReturn(HabitCompletionStatus.COMPLETED);
        Map<Long, HabitCompletion> records = new HashMap<>();
        records.put(1L, step);
        rewards.onStepCompleted(member, run, records, ZONE);
    }

    // ---- the day stays planned ----

    @Test
    void pausingEveryHabitLaterTheSameDayLeavesItPlanned() {
        open();
        change("2026-03-10T15:00:00Z", () -> link(0).setPausedAt(Instant.parse("2026-03-10T15:00:00Z")));
        nextMorning();

        assertEquals(StreakDayStatus.MISSED, tuesday());
        assertTrue(fakes.streakDays.get(TUESDAY).scheduled());
        assertFalse(fakes.activeDays.contains(WEDNESDAY), "paused from Tuesday on, Wednesday is not planned");
        assertEquals(StreakDayStatus.MISSED, tuesday());
    }

    @Test
    void deletingTheRoutineLaterTheSameDayLeavesItPlanned() {
        open();
        change("2026-03-10T15:00:00Z", () -> link(0).getRoutine().setDeleted(true));
        nextMorning();
        assertEquals(StreakDayStatus.MISSED, tuesday());
    }

    @Test
    void movingTheRepeatDaysAwayFromTodayLeavesItPlanned() {
        open();
        change("2026-03-10T15:00:00Z", () -> link(0).setRepeatDays("MON"));
        nextMorning();
        assertEquals(StreakDayStatus.MISSED, tuesday());
    }

    @Test
    void removingTheHabitFromItsRoutineLeavesItPlanned() {
        open();
        change("2026-03-10T15:00:00Z", () -> link(0).setRemovedAt(Instant.parse("2026-03-10T15:00:00Z")));
        nextMorning();
        assertEquals(StreakDayStatus.MISSED, tuesday());
    }

    @Test
    void aDayWithNothingPlannedStaysARestDay() {
        fakes.plan = RewardFakes.routine(1, "MON");            // Mondays only
        open();
        change("2026-03-10T15:00:00Z", () -> link(0).setRepeatDays("SUN"));
        nextMorning();

        assertEquals(StreakDayStatus.REST, tuesday());
        assertTrue(fakes.activeDays.isEmpty());
    }

    @Test
    void aRoutinePlannedForTodayDuringTheDayIsRememberedAtOnce() {
        fakes.plan = new java.util.ArrayList<>();
        open();
        assertFalse(fakes.activeDays.contains(TUESDAY), "nothing planned yet");

        change("2026-03-10T10:00:00Z", () -> fakes.plan.addAll(RewardFakes.routine(1, null)));
        assertTrue(fakes.activeDays.contains(TUESDAY), "remembered as soon as it is planned");

        change("2026-03-10T15:00:00Z", () -> fakes.plan.clear());
        nextMorning();
        assertEquals(StreakDayStatus.MISSED, tuesday(), "and it does not go back to a rest day");
    }

    // ---- how the planned day ends ----

    @Test
    void aPlannedDayEmptiedAndNotCompletedBreaksTheStreak() {
        RewardAccount account = open();
        hold(account, 3, 0);
        change("2026-03-10T15:00:00Z", () -> link(0).setPausedAt(Instant.now()));
        nextMorning();

        assertEquals(StreakDayStatus.MISSED, tuesday());
        assertEquals(0, account.streakState().current());
        assertEquals(3, account.streakState().best());
    }

    @Test
    void withAFreezeItIsFrozenAndTheStreakKeptButNotRaised() {
        RewardAccount account = open();
        hold(account, 3, 1);
        change("2026-03-10T15:00:00Z", () -> link(0).setPausedAt(Instant.now()));
        nextMorning();

        assertEquals(StreakDayStatus.FROZEN, tuesday());
        assertEquals(3, account.streakState().current());
        assertEquals(0, account.streakState().freezes());
    }

    @Test
    void aDayCompletedBeforeTheEditStaysCompleted() {
        RewardAccount account = open();
        completeRun(1, "2026-03-10T07:00:00Z");
        change("2026-03-10T15:00:00Z", () -> link(0).getRoutine().setDeleted(true));
        nextMorning();

        assertEquals(StreakDayStatus.COMPLETED, tuesday());
        assertEquals(1, account.streakState().current());
    }

    @Test
    void anotherPlannedRoutineCanStillCompleteTheDayOnceOnly() {
        fakes.plan.addAll(RewardFakes.routine(2, null));
        RewardAccount account = open();
        change("2026-03-10T08:00:00Z", () -> link(0).setPausedAt(Instant.now()));

        completeRun(2, "2026-03-10T10:00:00Z");
        completeRun(2, "2026-03-10T11:00:00Z");
        completeRun(1, "2026-03-10T12:00:00Z");
        nextMorning();

        assertEquals(StreakDayStatus.COMPLETED, tuesday());
        assertEquals(1, account.streakState().current(), "one day, one Streak point");
    }

    // ---- history, zones, the start, the switch ----

    @Test
    void settledDaysDoNotChangeWhenTheScheduleChangesLater() {
        open();
        nextMorning();                                          // Tuesday settled: MISSED
        change("2026-03-11T06:00:00Z", () -> link(0).getRoutine().setDeleted(true));
        change("2026-03-11T07:00:00Z", () -> fakes.plan.addAll(RewardFakes.routine(2, null)));

        assertEquals(StreakDayStatus.MISSED, tuesday());
        assertTrue(fakes.streakDays.get(TUESDAY).scheduled());
    }

    @Test
    void aZoneChangeDoesNotEraseADaySeenPlanned() {
        RewardAccount account = open();
        change("2026-03-10T15:00:00Z", () -> link(0).setPausedAt(Instant.now()));

        // A day later the browser is in London, where Wednesday has begun: the zone follows,
        // and Tuesday is settled as the planned day it was.
        clock.set("2026-03-11T05:00:00Z");
        rewards.checkIn(member.getEmail(), "Europe/London");
        assertEquals("Europe/London", account.getTimeZone());
        assertEquals(StreakDayStatus.MISSED, tuesday());
    }

    @Test
    void nothingBeforeRewardsStartedIsRememberedOrSettled() {
        open();
        nextMorning();
        assertTrue(fakes.activeDays.stream().noneMatch(day -> day.isBefore(TUESDAY)));
        assertTrue(fakes.streakDays.keySet().stream().noneMatch(day -> day.isBefore(TUESDAY)));
    }

    @Test
    void whileRewardsIsOffNothingIsRemembered() {
        open();
        int remembered = fakes.activeDays.size();
        RewardService off = fakes.rewardService(false);
        clock.set("2026-03-11T04:00:00Z");
        off.settleBeforeChange(member.getEmail());
        off.rememberAfterChange(member.getEmail());
        off.checkIn(member.getEmail(), ZONE);

        assertEquals(remembered, fakes.activeDays.size());
        assertFalse(fakes.streakDays.containsKey(TUESDAY), "nothing settled either");
    }

    // ---- local midnight ----

    @Test
    void anEditOneSecondBeforeMidnightFreesTheNextDayButOneSecondAfterDoesNot() {
        open();
        // 23:59:59 on Tuesday: Tuesday stays planned; the pause frees Wednesday.
        change("2026-03-10T18:59:59Z", () -> link(0).setPausedAt(Instant.now()));
        clock.set("2026-03-10T19:00:01Z");
        rewards.rememberAfterChange(member.getEmail());
        assertFalse(fakes.activeDays.contains(WEDNESDAY));

        // Resumed, then paused again at 00:00:01 on Wednesday: Wednesday was already planned.
        ReflectionTestUtils.setField(link(0), "pausedAt", null);
        change("2026-03-10T19:00:01Z", () -> link(0).setPausedAt(Instant.now()));
        assertTrue(fakes.activeDays.contains(WEDNESDAY));

        clock.set("2026-03-12T04:00:00Z");
        rewards.checkIn(member.getEmail(), ZONE);
        assertEquals(StreakDayStatus.MISSED, tuesday());
        assertEquals(StreakDayStatus.MISSED, fakes.streakDays.get(WEDNESDAY).status());
    }
}
