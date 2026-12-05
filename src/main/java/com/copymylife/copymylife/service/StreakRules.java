package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.Routine;
import com.copymylife.copymylife.model.RoutineHabit;
import com.copymylife.copymylife.model.StreakDayStatus;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

// Rewards 1.0, Smart Streak: the rules alone, without a database or a clock. Separate from the
// Progress streak (US-21, ProgressHistory), which counts days with any completed habit.
public final class StreakRules {

    // Freezes a member can hold at once.
    public static final int MAX_FREEZES = 2;

    private StreakRules() {
    }

    // The Streak now, the best one ever, and the Freezes held.
    public record State(int current, int best, int freezes) {
    }

    public record Settled(StreakDayStatus status, State after) {
    }

    // A day on which a planned routine was fully completed: +1, once per day.
    public static State completeDay(State state) {
        int current = state.current() + 1;
        return new State(current, Math.max(state.best(), current), state.freezes());
    }

    // A past day without a fully completed routine. A rest day keeps the Streak. A planned day
    // breaks it, unless a Freeze is held and there is a Streak to keep: then one Freeze is used
    // and the Streak stays as it was (it does not grow).
    public static Settled settleDay(State state, boolean scheduled) {
        if (!scheduled) {
            return new Settled(StreakDayStatus.REST, state);
        }
        if (state.freezes() > 0 && state.current() > 0) {
            return new Settled(StreakDayStatus.FROZEN, new State(state.current(), state.best(), state.freezes() - 1));
        }
        return new Settled(StreakDayStatus.MISSED, new State(0, state.best(), state.freezes()));
    }

    // ---- which days are planned ----

    // A day is planned when at least one of the user's routines could be run that day and has
    // something planned for it: exactly what RoutineRunService.startRoutine allows.
    public static boolean scheduledOn(Map<Routine, List<RoutineHabit>> linksByRoutine, LocalDate day) {
        return linksByRoutine.entrySet().stream().anyMatch(entry -> runnableOn(entry.getKey(), entry.getValue(), day));
    }

    // The same checks as RoutineRunService.startRoutine: not deleted, has current (not deleted)
    // habits whose minutes add up to the routine's, not all paused, and at least one active
    // habit planned that day (HabitSchedule.plannedOn: one without repeat days is planned daily).
    static boolean runnableOn(Routine routine, Collection<RoutineHabit> links, LocalDate day) {
        if (routine.isDeleted()) {
            return false;
        }
        List<RoutineHabit> current = links.stream().filter(link -> !link.isRemoved()).toList();
        if (current.isEmpty()) {
            return false;
        }
        int minutes = current.stream().mapToInt(link -> value(link.getHabit().getDurationMinutes())).sum();
        if (minutes != value(routine.getDurationMinutes())) {
            return false;
        }
        return current.stream().anyMatch(link -> !link.isPaused() && HabitSchedule.plannedOn(link, day));
    }

    private static int value(Integer number) {
        return number == null ? 0 : number;
    }
}
