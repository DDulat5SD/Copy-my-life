package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.HabitCompletion;
import com.copymylife.copymylife.model.HabitCompletionStatus;
import com.copymylife.copymylife.model.RewardAccount;
import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineCompletion;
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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Rewards Phase 6A: reward days and Streak days at midnight, across UTC offsets, over daylight
 * saving changes and for travellers, each at an exact moment (no wall clock).
 *
 * The policy (RewardService): routine Points and XP count on the run's own date; the check-in,
 * settling and the Smart Streak count on the account's own days, in its stored zone, which
 * follows the browser at most once a day and never back onto a settled day.
 */
class RewardTimeZoneTest {

    // A clock the test moves by hand.
    private static final class Moment extends Clock {
        private Instant instant;

        Moment(String at) {
            set(at);
        }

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

    private final User member = RewardFakes.user(7L, "member@example.com", "USER");
    private final RewardFakes fakes = new RewardFakes(member);
    private final Moment clock = new Moment("2026-03-01T00:00:00Z");
    private RewardService rewards;

    @BeforeEach
    void setUp() {
        fakes.clock = clock;
        fakes.plan = RewardFakes.routine(1, null);    // a routine planned every day
        rewards = fakes.rewardService(true);
    }

    private RewardAccount account() {
        return fakes.accounts.get(member.getId());
    }

    // The account made at `at` in `zone`, its zone fixed until a day later.
    private RewardAccount openAccount(String at, String zone) {
        clock.set(at);
        rewards.checkIn(member.getEmail(), zone);
        return account();
    }

    private static void hold(RewardAccount account, int current, int best, int freezes, LocalDate settledThrough) {
        ReflectionTestUtils.setField(account, "streakCurrent", current);
        ReflectionTestUtils.setField(account, "streakBest", best);
        ReflectionTestUtils.setField(account, "freezeCount", freezes);
        account.settledThrough(settledThrough);
    }

    // A fully completed one-step run of `routineId`, dated `day` (the run's own date).
    private void completeRun(long routineId, LocalDate day, String zoneHeader) {
        Routine routine = new Routine();
        routine.setId(routineId);
        RoutineCompletion run = mock(RoutineCompletion.class);
        when(run.getId()).thenReturn(100 + routineId);
        when(run.getRoutine()).thenReturn(routine);
        when(run.getCompletedDate()).thenReturn(day);
        when(run.getPlannedStepIds()).thenReturn("1");
        HabitCompletion step = mock(HabitCompletion.class);
        when(step.currentStatus()).thenReturn(HabitCompletionStatus.COMPLETED);
        Map<Long, HabitCompletion> records = new HashMap<>();
        records.put(1L, step);
        rewards.onStepCompleted(member, run, records, zoneHeader);
    }

    private List<LocalDate> checkInDays() {
        return fakes.ledger.stream().filter(row -> row.type().equals("CHECK_IN")).map(RewardFakes.LedgerRow::day).toList();
    }

    private static LocalDate day(String text) {
        return LocalDate.parse(text);
    }

    // ---- midnight and daylight saving ----

    @Test
    void theCheckInCountsOncePerLocalDayRightAcrossMidnight() {
        openAccount("2026-03-10T18:59:59Z", "Asia/Almaty");      // 23:59:59 on the 10th, UTC+5
        rewards.checkIn(member.getEmail(), "Asia/Almaty");
        clock.set("2026-03-10T19:00:01Z");                         // 00:00:01 on the 11th
        rewards.checkIn(member.getEmail(), "Asia/Almaty");
        rewards.checkIn(member.getEmail(), "Asia/Almaty");

        assertEquals(List.of(day("2026-03-10"), day("2026-03-11")), checkInDays());
        assertEquals(20, account().getPointsBalance());
    }

    @Test
    void daylightSavingDaysAreCountedOnceEachWithNoGapOrRepeat() {
        openAccount("2026-03-27T12:00:00Z", "Europe/Berlin");     // the 27th; clocks go forward on the 29th
        for (String at : List.of("2026-03-28T22:30:00Z",          // 23:30 CET on the 28th
                "2026-03-28T23:30:00Z",                             // 00:30 CET on the 29th
                "2026-03-29T21:30:00Z",                             // 23:30 CEST on the 29th, same day
                "2026-03-29T22:30:00Z",                             // 00:30 CEST on the 30th
                "2026-10-24T21:30:00Z",                             // 23:30 CEST on Oct 24th; back on the 25th
                "2026-10-24T22:30:00Z",                             // 00:30 CEST on the 25th
                "2026-10-25T22:30:00Z",                             // 23:30 CET on the 25th (a 25-hour day)
                "2026-10-25T23:30:00Z")) {                          // 00:30 CET on the 26th
            clock.set(at);
            rewards.checkIn(member.getEmail(), "Europe/Berlin");
        }

        assertEquals(List.of(day("2026-03-27"), day("2026-03-28"), day("2026-03-29"), day("2026-03-30"),
                day("2026-10-24"), day("2026-10-25"), day("2026-10-26")), checkInDays());
        // Every day from the start to the last one over is settled exactly once.
        LocalDate expected = day("2026-03-27");
        for (LocalDate settled : fakes.streakDays.keySet()) {
            assertEquals(expected, settled);
            expected = expected.plusDays(1);
        }
        assertEquals(day("2026-10-26"), expected, "settled through the 25th, no gap");
    }

    // ---- travelling ----

    @Test
    void aRunDatedAheadByTheBrowserDoesNotSettleTheAccountsDayEarly() {
        RewardAccount account = openAccount("2026-03-07T03:00:00Z", "Asia/Almaty");
        hold(account, 3, 3, 1, day("2026-03-09"));
        account.changeTimeZone("Asia/Almaty", Instant.parse("2026-03-10T10:00:00Z"));   // zone fixed for a day

        // 21:00 on the 10th in Almaty, already 06:00 on the 11th in Kiritimati (UTC+14), where
        // the browser started and finished its run, dated the 11th.
        clock.set("2026-03-10T16:00:00Z");
        completeRun(1, day("2026-03-11"), "Pacific/Kiritimati");

        assertEquals(4, account.streakState().current(), "the completion counts");
        assertEquals(1, account.streakState().freezes(), "no Freeze used for a day that is not over");
        assertEquals(StreakDayStatus.COMPLETED, fakes.streakDays.get(day("2026-03-10")).status(),
                "counted on the account's own day");
        assertFalse(fakes.streakDays.containsKey(day("2026-03-11")));
        assertEquals(day("2026-03-09"), account.getStreakSettledThrough(), "today is not settled");
        assertTrue(fakes.ledger.stream().filter(row -> row.type().startsWith("ROUTINE"))
                .allMatch(row -> row.day().equals(day("2026-03-11"))), "Points and XP on the run's own date");

        // Back home the same evening another run, dated the 10th, adds no second day.
        clock.set("2026-03-10T18:00:00Z");
        completeRun(2, day("2026-03-10"), "Asia/Almaty");
        assertEquals(4, account.streakState().current());

        // The next day the 10th is settled as the completed day it was.
        clock.set("2026-03-11T05:00:00Z");
        rewards.checkIn(member.getEmail(), "Asia/Almaty");
        assertEquals(StreakDayStatus.COMPLETED, fakes.streakDays.get(day("2026-03-10")).status());
        assertEquals(4, account.streakState().current());
    }

    @Test
    void aRunDatedBehindByTheBrowserStillCountsInsteadOfLandingOnASettledDay() {
        RewardAccount account = openAccount("2026-03-08T00:00:00Z", "Asia/Tokyo");
        hold(account, 0, 2, 0, day("2026-03-09"));
        fakes.streakDays.put(day("2026-03-09"), new RewardFakes.StreakRow(StreakDayStatus.MISSED, true));
        account.changeTimeZone("Asia/Tokyo", Instant.parse("2026-03-09T12:00:00Z"));

        // 10:00 on the 10th in Tokyo; the browser in Los Angeles is still on the 9th.
        clock.set("2026-03-10T01:00:00Z");
        completeRun(1, day("2026-03-09"), "America/Los_Angeles");

        assertEquals(1, account.streakState().current(), "not lost on the settled 9th");
        assertEquals(StreakDayStatus.MISSED, fakes.streakDays.get(day("2026-03-09")).status(), "history kept");
        assertEquals(StreakDayStatus.COMPLETED, fakes.streakDays.get(day("2026-03-10")).status());
    }

    @Test
    void theAccountZoneNeverMovesBackOntoASettledDay() {
        RewardAccount account = openAccount("2026-03-08T00:00:00Z", "Asia/Tokyo");
        clock.set("2026-03-12T01:00:00Z");                         // 10:00 on the 12th in Tokyo
        rewards.checkIn(member.getEmail(), "Asia/Tokyo");           // settles through the 11th
        assertEquals(day("2026-03-11"), account.getStreakSettledThrough());

        // An hour later the browser says Los Angeles, where it is still the 11th: a settled day,
        // so the account keeps its zone (before, the reward day went back onto the 11th and the
        // run below was lost on it).
        clock.set("2026-03-12T02:00:00Z");                         // 19:00 on the 11th in LA
        completeRun(1, day("2026-03-11"), "America/Los_Angeles");
        assertEquals("Asia/Tokyo", account.getTimeZone());
        assertEquals(1, account.streakState().current(), "counted on the account's 12th");
        assertEquals(StreakDayStatus.COMPLETED, fakes.streakDays.get(day("2026-03-12")).status());

        // Once it is a later day in Los Angeles than the last one settled, the zone may follow.
        clock.set("2026-03-13T08:00:00Z");                         // 01:00 on the 13th in LA
        rewards.checkIn(member.getEmail(), "America/Los_Angeles");
        assertEquals("America/Los_Angeles", account.getTimeZone());
    }

    @Test
    void switchingZonesMovesTheRewardDayForwardButNeverOntoASettledDay() {
        RewardAccount account = openAccount("2026-03-08T00:00:00Z", "Asia/Tokyo");
        clock.set("2026-03-11T03:00:00Z");                         // the 11th in Tokyo
        rewards.checkIn(member.getEmail(), "Asia/Tokyo");           // settles through the 10th

        // Two days later, 01:00 UTC on the 12th: still the 11th in Honolulu (UTC-10), which is
        // after the settled 10th, so the zone may follow; then the 10th there would be refused.
        clock.set("2026-03-12T01:00:00Z");
        rewards.checkIn(member.getEmail(), "Pacific/Honolulu");
        assertEquals("Pacific/Honolulu", account.getTimeZone());
        assertEquals(List.of(day("2026-03-08"), day("2026-03-11")), checkInDays(), "no second check-in for the 11th");

        // A day later a browser claiming Baker Island (UTC-12), where it is still the 11th:
        // the 11th is not settled, so the move is allowed, and nothing is granted twice.
        clock.set("2026-03-13T02:00:00Z");
        rewards.checkIn(member.getEmail(), "Etc/GMT+12");
        assertTrue(checkInDays().size() <= 4);
        LocalDate previous = null;
        for (LocalDate checkIn : checkInDays()) {
            assertTrue(previous == null || checkIn.isAfter(previous), "check-in days only go forward");
            previous = checkIn;
        }
        assertTrue(fakes.streakDays.keySet().stream().allMatch(settled ->
                !settled.isAfter(account.getStreakSettledThrough())));
    }

    @Test
    void changingHeadersCannotRepeatACheckInOrARoutineRewardForOneDate() {
        openAccount("2026-03-10T05:00:00Z", "Asia/Almaty");
        clock.set("2026-03-10T06:00:00Z");
        for (String zone : List.of("Pacific/Kiritimati", "Pacific/Pago_Pago", "Europe/London", "Asia/Almaty")) {
            rewards.checkIn(member.getEmail(), zone);
            completeRun(1, day("2026-03-10"), zone);
            completeRun(1, day("2026-03-10"), zone);
        }

        assertEquals(List.of(day("2026-03-10")), checkInDays(), "the zone is fixed for a day after opening");
        assertEquals(2, fakes.ledger.stream().filter(row -> row.type().startsWith("ROUTINE")).count(),
                "80% and 100% once for the routine and date");
        assertEquals(10 + 30, account().getPointsBalance());
        assertEquals(30, account().getXpTotal());
        assertEquals(1, account().streakState().current());
    }

    @Test
    void aShiftedRunDateNeverExceedsTheTwoRoutinesOfThatDate() {
        openAccount("2026-03-10T05:00:00Z", "Asia/Almaty");
        clock.set("2026-03-10T16:00:00Z");
        // Runs started in a zone already on the 11th are dated the 11th: that date's two
        // rewarded routines are used up, and none is left for the 11th later.
        completeRun(1, day("2026-03-11"), "Pacific/Kiritimati");
        completeRun(2, day("2026-03-11"), "Pacific/Kiritimati");
        completeRun(3, day("2026-03-11"), "Pacific/Kiritimati");
        clock.set("2026-03-11T06:00:00Z");
        completeRun(4, day("2026-03-11"), "Asia/Almaty");

        assertEquals(4, fakes.ledger.stream().filter(row -> row.type().startsWith("ROUTINE")).count(),
                "two routines, both milestones each, for the 11th");
        assertEquals(10 + 60, account().getPointsBalance());
    }
}
