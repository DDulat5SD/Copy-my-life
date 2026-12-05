package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.HabitCompletionStatus;
import com.copymylife.copymylife.model.RewardTransactionType;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// Rewards 1.0, the rules alone: what a check-in and a routine milestone are worth, how far a
// run is, and which Rewards level an amount of XP reaches. No database, no clock, so every rule
// can be tested on its own. The Rewards level is separate from the Progress level (US-07,
// ProgressStatusService), which counts completed activities.
public final class RewardRules {

    public static final int CHECK_IN_POINTS = 10;
    public static final int MILESTONE_POINTS = 15;
    public static final int MILESTONE_XP = 15;
    public static final int MILESTONE_PERCENT = 80;
    public static final int ROUTINES_PER_DAY = 2;

    // Total XP at which each level starts: level 1 at 0 XP, level 10 at 2500 XP (both as in
    // Rewards 1.0, never changed), level 20 at 6500, 30 at 12000, 40 at 19000 and 50 at 28000.
    // Each level costs at least as much as the one before (400 a level up to 20, then 450-650,
    // 650-750 and 800-1000). XP keeps growing past level 50, the highest.
    static final List<Integer> LEVEL_XP = List.of(
            0, 100, 300, 500, 750, 1050, 1400, 1750, 2100, 2500,
            2900, 3300, 3700, 4100, 4500, 4900, 5300, 5700, 6100, 6500,
            6950, 7425, 7925, 8450, 9000, 9550, 10125, 10725, 11350, 12000,
            12650, 13300, 13975, 14650, 15350, 16050, 16775, 17500, 18250, 19000,
            19800, 20625, 21475, 22350, 23250, 24150, 25075, 26025, 27000, 28000);
    public static final int MAX_LEVEL = LEVEL_XP.size();

    private RewardRules() {
    }

    // ---- routine progress ----

    // How far a run is over the steps planned when it started: only COMPLETED steps of that
    // snapshot count. Skipped and postponed steps, and steps added to the run later, do not.
    public record Progress(int completed, int planned) {

        public int percent() {
            return planned == 0 ? 0 : completed * 100 / planned;
        }
    }

    public static Progress progress(Collection<Long> plannedSteps, Map<Long, HabitCompletionStatus> statuses) {
        int completed = 0;
        for (Long step : plannedSteps) {
            if (statuses.get(step) == HabitCompletionStatus.COMPLETED) {
                completed++;
            }
        }
        return new Progress(completed, plannedSteps.size());
    }

    // The milestones a run has reached: 80% of its planned steps, and all of them. A run that
    // goes straight to 100% has reached both, worth 30 Points and 30 XP together.
    public static List<RewardTransactionType> milestonesReached(Progress progress) {
        List<RewardTransactionType> reached = new ArrayList<>();
        if (progress.planned() == 0) {
            return reached;
        }
        if (progress.completed() * 100 >= MILESTONE_PERCENT * progress.planned()) {
            reached.add(RewardTransactionType.ROUTINE_80);
        }
        if (progress.completed() == progress.planned()) {
            reached.add(RewardTransactionType.ROUTINE_100);
        }
        return reached;
    }

    // ---- the planned-steps snapshot kept on a run (routine_completions.planned_step_ids) ----

    public static String plannedSteps(Collection<Long> routineHabitIds) {
        return routineHabitIds.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    // Null when the run has no snapshot (started before Rewards existed): such a run earns nothing.
    public static Set<Long> plannedSteps(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        return Arrays.stream(snapshot.split(","))
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .map(Long::valueOf)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    // ---- idempotency keys: one ledger row per key and user (uk_reward_transactions_user_key) ----

    public static String checkInKey(LocalDate day) {
        return "CHECK_IN:" + day;
    }

    // One of each milestone per routine and local day, however often the routine is run.
    public static String milestoneKey(RewardTransactionType milestone, LocalDate day, Long routineId) {
        return milestone.name() + ":" + day + ":" + routineId;
    }

    // ---- levels ----

    // levelXp is where the current level starts; nextLevelXp is null at the highest level.
    public record Level(int level, int levelXp, Integer nextLevelXp, long xpIntoLevel, Integer xpForNextLevel,
                        int progressPercent) {
    }

    public static Level level(long xpTotal) {
        long xp = Math.max(0, xpTotal);
        int index = 0;
        for (int i = 0; i < LEVEL_XP.size(); i++) {
            if (xp >= LEVEL_XP.get(i)) {
                index = i;
            }
        }
        int levelXp = LEVEL_XP.get(index);
        if (index == LEVEL_XP.size() - 1) {
            return new Level(index + 1, levelXp, null, xp - levelXp, null, 100);
        }
        int next = LEVEL_XP.get(index + 1);
        int span = next - levelXp;
        long into = xp - levelXp;
        return new Level(index + 1, levelXp, next, into, span, (int) (into * 100 / span));
    }

    // Total XP at which a level starts (1 to MAX_LEVEL).
    public static int xpForLevel(int level) {
        return LEVEL_XP.get(Math.max(1, Math.min(MAX_LEVEL, level)) - 1);
    }

    // XP still needed to reach a level; 0 once it is reached.
    public static long xpToReach(int level, long xpTotal) {
        return Math.max(0, xpForLevel(level) - Math.max(0, xpTotal));
    }
}
