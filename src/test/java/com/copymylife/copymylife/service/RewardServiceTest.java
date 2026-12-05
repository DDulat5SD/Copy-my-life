package com.copymylife.copymylife.service;

import com.copymylife.copymylife.dto.CheckInResponse;
import com.copymylife.copymylife.dto.RewardSummaryResponse;
import com.copymylife.copymylife.dto.StreakCalendarResponse;
import com.copymylife.copymylife.model.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.copymylife.copymylife.model.HabitCompletionStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Rewards 1.0 grants: the daily check-in, the 80% and 100% routine milestones per routine and
 * day, two rewarded routines a day, the Smart Streak a fully completed run earns, and time-zone
 * switching. The repositories are in-memory stand-ins with the tables' unique keys.
 */
class RewardServiceTest {

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member);
    private final LocalDate today = LocalDate.now(ZoneId.of("UTC"));

    // A run of `routineId` on `day` that planned steps 1..planned at its start.
    private RoutineCompletion run(long runId, long routineId, int planned, LocalDate day) {
        Routine routine = new Routine();
        routine.setId(routineId);
        RoutineCompletion run = mock(RoutineCompletion.class);
        when(run.getId()).thenReturn(runId);
        when(run.getRoutine()).thenReturn(routine);
        when(run.getCompletedDate()).thenReturn(day);
        List<Long> steps = new ArrayList<>();
        for (long step = 1; step <= planned; step++) {
            steps.add(step);
        }
        when(run.getPlannedStepIds()).thenReturn(RewardRules.plannedSteps(steps));
        return run;
    }

    private RoutineCompletion run(long runId, long routineId, int planned) {
        return run(runId, routineId, planned, today);
    }

    private static Map<Long, HabitCompletion> records(HabitCompletionStatus... statuses) {
        Map<Long, HabitCompletion> records = new HashMap<>();
        for (int i = 0; i < statuses.length; i++) {
            HabitCompletion completion = mock(HabitCompletion.class);
            when(completion.currentStatus()).thenReturn(statuses[i]);
            records.put((long) i + 1, completion);
        }
        return records;
    }

    private static Map<Long, HabitCompletion> all(int count) {
        HabitCompletionStatus[] statuses = new HabitCompletionStatus[count];
        Arrays.fill(statuses, COMPLETED);
        return records(statuses);
    }

    private RewardAccount account() {
        return fakes.accounts.get(member.getId());
    }

    private long points() {
        return account().getPointsBalance();
    }

    private long xp() {
        return account().getXpTotal();
    }

    // ---- check-in ----

    @Test
    void firstCheckInOfTheDayGivesTenPointsAndRepeatsGiveNothing() {
        RewardService rewards = fakes.rewardService(true);

        CheckInResponse first = rewards.checkIn(member.getEmail(), "UTC");
        assertTrue(first.granted());
        assertEquals(10, first.pointsAwarded());
        assertEquals(10, first.pointsBalance());
        assertEquals(today, first.localDate());

        CheckInResponse again = rewards.checkIn(member.getEmail(), "UTC");
        assertFalse(again.granted());
        assertEquals(0, again.pointsAwarded());
        assertEquals(10, points());
        assertEquals(0, xp(), "a check-in gives Points, not XP");
        assertEquals(1, fakes.ledger.size());
    }

    @Test
    void switchingTimeZonesDoesNotCreateASecondCheckInDay() {
        RewardService rewards = fakes.rewardService(true);
        assertTrue(rewards.checkIn(member.getEmail(), "Pacific/Kiritimati").granted());

        // Within a day of the last change the stored zone stays, whatever the browser says.
        assertFalse(rewards.checkIn(member.getEmail(), "Etc/GMT+12").granted());
        assertEquals("Pacific/Kiritimati", account().getTimeZone());

        // A day later the zone may follow the browser, but a day that is not after the last
        // check-in day (UTC-12 is a day behind UTC+14) gives nothing.
        ReflectionTestUtils.setField(account(), "zoneChangedAt", Instant.now().minus(25, ChronoUnit.HOURS));
        assertFalse(rewards.checkIn(member.getEmail(), "Etc/GMT+12").granted());
        assertEquals("Etc/GMT+12", account().getTimeZone());
        assertEquals(10, points());
    }

    // ---- milestones ----

    @Test
    void eightyThenOneHundredPercentGivesFifteenThenFifteen() {
        RewardService rewards = fakes.rewardService(true);
        RoutineCompletion run = run(100, 1, 5);

        rewards.onStepCompleted(member, run, records(COMPLETED, COMPLETED, COMPLETED), "UTC");
        assertTrue(fakes.ledger.isEmpty(), "60% earns nothing");

        rewards.onStepCompleted(member, run, records(COMPLETED, COMPLETED, COMPLETED, COMPLETED), "UTC");
        assertEquals(15, points());
        assertEquals(15, xp());
        assertEquals(0, account().streakState().current(), "80% earns no Streak");

        rewards.onStepCompleted(member, run, all(5), "UTC");
        assertEquals(30, points(), "only the remaining 15");
        assertEquals(30, xp());
        assertEquals(1, account().streakState().current(), "100% earns the Streak");

        rewards.onStepCompleted(member, run, all(5), "UTC");
        assertEquals(30, points(), "the same run again changes nothing");
        assertEquals(1, account().streakState().current());
        assertEquals(List.of("ROUTINE_80", "ROUTINE_100"), fakes.ledger.stream().map(RewardFakes.LedgerRow::type).toList());
    }

    @Test
    void straightToOneHundredPercentGivesThirtyInAll() {
        fakes.rewardService(true).onStepCompleted(member, run(100, 1, 1), records(COMPLETED), "UTC");
        assertEquals(30, points());
        assertEquals(30, xp());
        assertEquals(2, fakes.ledger.size());
    }

    @Test
    void skippedAndPostponedStepsDoNotCount() {
        fakes.rewardService(true).onStepCompleted(member, run(100, 1, 5),
                records(COMPLETED, COMPLETED, COMPLETED, SKIPPED, POSTPONED), "UTC");
        assertTrue(fakes.ledger.isEmpty(), "3 completed of 5 planned is 60%");
    }

    @Test
    void aLaterRunOfTheSameRoutineMayFinishTheDaysThirtyButNoMore() {
        RewardService rewards = fakes.rewardService(true);
        rewards.onStepCompleted(member, run(100, 1, 5), records(COMPLETED, COMPLETED, COMPLETED, COMPLETED), "UTC");
        assertEquals(15, points(), "the first run reached 80%");

        rewards.onStepCompleted(member, run(101, 1, 5), all(5), "UTC");
        assertEquals(30, points(), "a later run reaching 100% adds only the remaining 15");
        assertEquals(30, xp());

        rewards.onStepCompleted(member, run(102, 1, 5), all(5), "UTC");
        assertEquals(30, points(), "30 a routine a day at most");
        assertEquals(2, fakes.ledger.size());
    }

    @Test
    void onlyTwoDistinctRoutinesEarnPointsButAThirdStillKeepsTheStreak() {
        RewardService rewards = fakes.rewardService(true);
        rewards.onStepCompleted(member, run(100, 1, 1), records(COMPLETED), "UTC");
        rewards.onStepCompleted(member, run(200, 2, 1), records(COMPLETED), "UTC");
        assertEquals(60, points());
        assertEquals(1, account().streakState().current(), "two routines on one day: +1 Streak");

        rewards.onStepCompleted(member, run(300, 3, 1), records(COMPLETED), "UTC");
        assertEquals(60, points(), "a third routine completes normally but earns no Points");
        assertEquals(60, xp());

        RewardSummaryResponse summary = rewards.summary(member.getEmail(), "UTC");
        assertEquals(2, summary.routineSlotsUsed());
        assertEquals(60, summary.todayPoints());
        assertTrue(summary.todayStreakEarned());
    }

    @Test
    void aFullRunEarnsTheStreakEvenAfterTheDaysPointsAreUsed() {
        // Yesterday was completed (yesterday); today two routines already used the Points slots at 80%.
        fakes.account(member, today.minusDays(1));
        fakes.clock = Clock.fixed(today.minusDays(1).atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        fakes.rewardService(true).onStepCompleted(member, run(10, 9, 1, today.minusDays(1)), records(COMPLETED), "UTC");
        fakes.clock = null;
        RewardService rewards = fakes.rewardService(true);
        rewards.onStepCompleted(member, run(100, 1, 5), records(COMPLETED, COMPLETED, COMPLETED, COMPLETED), "UTC");
        rewards.onStepCompleted(member, run(200, 2, 5), records(COMPLETED, COMPLETED, COMPLETED, COMPLETED), "UTC");
        long before = points();

        rewards.onStepCompleted(member, run(300, 3, 1), records(COMPLETED), "UTC");
        assertEquals(before, points(), "no Points slot left");
        assertEquals(2, account().streakState().current(), "the full run still continues the Streak");
    }

    // Phase 6A policy: Points and XP on the run's own date; the Streak on the account's own day.
    // (A run dated yesterday that completes today only exists when the browser's zone is behind
    // the account's; RewardTimeZoneTest covers the travelling cases at exact moments.)
    @Test
    void pointsAndXpUseTheRunsDateAndTheStreakTheAccountsDay() {
        RewardService rewards = fakes.rewardService(true);
        LocalDate runDay = today.minusDays(1);
        fakes.account(member, runDay.minusDays(1));

        rewards.onStepCompleted(member, run(100, 1, 1, runDay), records(COMPLETED), "UTC");

        assertTrue(fakes.ledger.stream().filter(row -> row.type().startsWith("ROUTINE"))
                .allMatch(row -> row.day().equals(runDay)), fakes.ledger.toString());
        assertEquals(StreakDayStatus.COMPLETED, fakes.streakDays.get(today).status());
        assertEquals(1, account().streakState().current());
        assertFalse(fakes.streakDays.containsKey(runDay) && fakes.streakDays.get(runDay).status() == StreakDayStatus.COMPLETED,
                "the run's date is not counted as well");
    }

    @Test
    void runsFromBeforeRewardsAdministratorsAndTheOffSwitchEarnNothing() {
        RoutineCompletion oldRun = run(100, 1, 1);
        when(oldRun.getPlannedStepIds()).thenReturn(null);
        fakes.rewardService(true).onStepCompleted(member, oldRun, records(COMPLETED), "UTC");

        fakes.rewardService(false).onStepCompleted(member, run(101, 1, 1), records(COMPLETED), "UTC");
        CheckInResponse off = fakes.rewardService(false).checkIn(member.getEmail(), "UTC");
        assertFalse(off.enabled());
        assertFalse(off.granted());
        fakes.rewardService(false).settleBeforeChange(member.getEmail());

        User admin = RewardFakes.user(9L, "admin@example.com", "ADMIN");
        fakes.rewardService(true).onStepCompleted(admin, run(102, 1, 1), records(COMPLETED), "UTC");

        assertTrue(fakes.ledger.isEmpty());
        assertTrue(fakes.streakDays.isEmpty());
        assertTrue(fakes.accounts.isEmpty(), "nothing is written while switched off");
        verify(fakes.transactions, never()).insertOnce(anyLong(), anyString(), anyInt(), anyInt(), any(), any(), any(), anyString());
    }

    // Phase 6A: a banned member earns nothing and can neither buy nor equip, and what they
    // already have is left as it is (an unban brings it back).
    @Test
    void aBannedMemberEarnsBuysAndChangesNothing() {
        RewardService rewards = fakes.rewardService(true);
        rewards.checkIn(member.getEmail(), "UTC");
        RewardAccount account = account();
        long points = account.getPointsBalance();
        int ledger = fakes.ledger.size();
        member.setBanned(true);

        assertFalse(rewards.checkIn(member.getEmail(), "UTC").granted());
        rewards.onStepCompleted(member, run(100, 1, 1), records(COMPLETED), "UTC");
        RewardShopService shop = fakes.shopService(true);
        ResponseStatusException buy = assertThrows(ResponseStatusException.class,
                () -> shop.purchase(member.getEmail(), "STREAK_FREEZE", "banned-key-123", "UTC"));
        assertEquals(403, buy.getStatusCode().value());
        ResponseStatusException equip = assertThrows(ResponseStatusException.class,
                () -> shop.equip(member.getEmail(), "NEON_FRAME"));
        assertEquals(403, equip.getStatusCode().value());

        assertEquals(points, account.getPointsBalance());
        assertEquals(ledger, fakes.ledger.size());
        assertTrue(fakes.streakDays.isEmpty());
    }

    // ---- summary and calendar ----

    @Test
    void summaryShowsLevelAndStreak() {
        RewardService rewards = fakes.rewardService(true);
        fakes.plan = RewardFakes.routine(1, null);
        rewards.onStepCompleted(member, run(100, 1, 1), records(COMPLETED), "UTC");
        rewards.checkIn(member.getEmail(), "UTC");

        RewardSummaryResponse summary = rewards.summary(member.getEmail(), "UTC");
        assertTrue(summary.enabled());
        assertEquals(40, summary.pointsBalance());
        assertEquals(30, summary.xpTotal());
        assertEquals(1, summary.level());
        assertEquals(100, summary.nextLevelXp());
        assertEquals(30, summary.levelProgressPercent());
        assertTrue(summary.checkedInToday());
        assertEquals(1, summary.routineSlotsUsed());
        assertEquals(1, summary.streakCurrent());
        assertEquals(1, summary.streakBest());
        assertEquals(0, summary.freezes());
        assertEquals(2, summary.maxFreezes());
        assertTrue(summary.todayScheduled());
        assertTrue(summary.todayStreakEarned());
        assertEquals(today, summary.streakStartedOn());
    }

    @Test
    void calendarShowsEveryDayAndRefusesBadRanges() {
        RewardService rewards = fakes.rewardService(true);
        fakes.plan = RewardFakes.routine(1, null);
        fakes.account(member, today.minusDays(2));

        StreakCalendarResponse calendar = rewards.calendar(member.getEmail(), today.minusDays(3), today.plusDays(1), "UTC");
        assertEquals(List.of("NOT_TRACKED", "MISSED", "MISSED", "TODAY", "UPCOMING"),
                calendar.days().stream().map(StreakCalendarResponse.Day::status).toList());
        assertEquals(true, calendar.days().get(3).scheduled());

        assertThrows(ResponseStatusException.class, () -> rewards.calendar(member.getEmail(), today, today.minusDays(1), "UTC"));
        assertThrows(ResponseStatusException.class, () -> rewards.calendar(member.getEmail(), today, today.plusDays(366), "UTC"));
    }
}
