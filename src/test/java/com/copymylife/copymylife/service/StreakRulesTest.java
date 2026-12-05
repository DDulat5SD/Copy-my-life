package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineHabit;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.copymylife.copymylife.model.StreakDayStatus.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Rewards Smart Streak rules: completed, rest, missed and frozen days, and which days are planned
 * (the same checks RoutineRunService.startRoutine makes before a run can start).
 */
class StreakRulesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 2);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);

    private static Map<Routine, List<RoutineHabit>> plan(List<RoutineHabit>... routines) {
        Map<Routine, List<RoutineHabit>> plan = new LinkedHashMap<>();
        for (List<RoutineHabit> links : routines) {
            plan.put(links.get(0).getRoutine(), links);
        }
        return plan;
    }

    @Test
    void aCompletedDayAddsOneAndKeepsTheBest() {
        StreakRules.State state = StreakRules.completeDay(new StreakRules.State(2, 5, 1));
        assertEquals(new StreakRules.State(3, 5, 1), state);
        assertEquals(new StreakRules.State(6, 6, 1), StreakRules.completeDay(new StreakRules.State(5, 5, 1)));
    }

    @Test
    void restMissedAndFrozenDays() {
        StreakRules.State state = new StreakRules.State(4, 6, 1);

        StreakRules.Settled rest = StreakRules.settleDay(state, false);
        assertEquals(REST, rest.status());
        assertEquals(state, rest.after(), "a rest day keeps the Streak and the Freezes");

        StreakRules.Settled frozen = StreakRules.settleDay(state, true);
        assertEquals(FROZEN, frozen.status());
        assertEquals(new StreakRules.State(4, 6, 0), frozen.after(), "one Freeze used, the Streak kept, not raised");

        StreakRules.Settled missed = StreakRules.settleDay(frozen.after(), true);
        assertEquals(MISSED, missed.status());
        assertEquals(new StreakRules.State(0, 6, 0), missed.after(), "no Freeze left: back to zero, the best stays");

        StreakRules.Settled nothingToKeep = StreakRules.settleDay(new StreakRules.State(0, 6, 2), true);
        assertEquals(MISSED, nothingToKeep.status());
        assertEquals(2, nothingToKeep.after().freezes(), "no Freeze is spent when there is no Streak to keep");
    }

    @Test
    void plannedDaysFollowRepeatDaysAndDailyHabits() {
        assertTrue(StreakRules.scheduledOn(plan(FakesRoutine.of(1, "MON,WED")), MONDAY));
        assertFalse(StreakRules.scheduledOn(plan(FakesRoutine.of(1, "MON,WED")), TUESDAY));
        assertTrue(StreakRules.scheduledOn(plan(FakesRoutine.of(1, null)), TUESDAY), "no repeat days: planned every day");
        assertFalse(StreakRules.scheduledOn(Map.of(), MONDAY), "no routines: a rest day");
        assertTrue(StreakRules.scheduledOn(plan(FakesRoutine.of(1, "WED"), FakesRoutine.of(2, "MON")), MONDAY),
                "any one routine is enough");
    }

    @Test
    void onlyRoutinesThatCouldBeStartedCount() {
        List<RoutineHabit> paused = FakesRoutine.of(1, null);
        paused.get(0).setPausedAt(Instant.now());
        assertFalse(StreakRules.scheduledOn(plan(paused), MONDAY), "a paused habit is not planned");

        List<RoutineHabit> removed = FakesRoutine.of(2, null);
        removed.get(0).setRemovedAt(Instant.now());
        assertFalse(StreakRules.scheduledOn(plan(removed), MONDAY), "a deleted habit is not planned");

        List<RoutineHabit> deleted = FakesRoutine.of(3, null);
        deleted.get(0).getRoutine().setDeleted(true);
        assertFalse(StreakRules.scheduledOn(plan(deleted), MONDAY), "a deleted routine is not planned");

        List<RoutineHabit> unbalanced = FakesRoutine.of(4, null);
        unbalanced.get(0).getRoutine().setDurationMinutes(30);
        assertFalse(StreakRules.scheduledOn(plan(unbalanced), MONDAY),
                "habit minutes that do not add up to the routine's: it cannot be started");

        List<RoutineHabit> partlyPaused = FakesRoutine.of(5, null);
        partlyPaused.add(FakesRoutine.of(5, "MON").get(0));
        partlyPaused.get(1).setRoutine(partlyPaused.get(0).getRoutine());
        partlyPaused.get(0).getRoutine().setDurationMinutes(20);
        partlyPaused.get(0).setPausedAt(Instant.now());
        assertTrue(StreakRules.scheduledOn(plan(partlyPaused), MONDAY), "another active habit is planned");
        assertFalse(StreakRules.scheduledOn(plan(partlyPaused), TUESDAY));
    }

    // A short name for RewardFakes.routine.
    private static final class FakesRoutine {
        static List<RoutineHabit> of(long id, String repeatDays) {
            return RewardFakes.routine(id, repeatDays);
        }
    }
}
