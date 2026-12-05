package com.copymylife.copymylife.service;

import com.copymylife.copymylife.model.HabitCompletionStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.copymylife.copymylife.model.HabitCompletionStatus.*;
import static com.copymylife.copymylife.model.RewardTransactionType.ROUTINE_100;
import static com.copymylife.copymylife.model.RewardTransactionType.ROUTINE_80;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Rewards 1.0: the level thresholds (50 levels since Rewards 2.0, the first ten unchanged), run
 * progress over the steps planned at its start, and the 80% / 100% milestones.
 */
class RewardRulesTest {

    @Test
    void levelsOneToTenKeepTheirRewards1Thresholds() {
        long[][] cases = {{0, 1}, {99, 1}, {100, 2}, {299, 2}, {300, 3}, {500, 4}, {749, 4}, {750, 5},
                {1050, 6}, {1400, 7}, {1750, 8}, {2100, 9}, {2499, 9}, {2500, 10}, {2899, 10}};
        for (long[] c : cases) {
            assertEquals(c[1], RewardRules.level(c[0]).level(), c[0] + " XP");
        }
        assertEquals(List.of(0, 100, 300, 500, 750, 1050, 1400, 1750, 2100, 2500), RewardRules.LEVEL_XP.subList(0, 10),
                "Rewards 1.0 thresholds are never changed");

        RewardRules.Level two = RewardRules.level(200);
        assertEquals(100, two.levelXp());
        assertEquals(300, two.nextLevelXp());
        assertEquals(100, two.xpIntoLevel());
        assertEquals(200, two.xpForNextLevel());
        assertEquals(50, two.progressPercent());

        RewardRules.Level ten = RewardRules.level(2_500);
        assertEquals(10, ten.level());
        assertEquals(2_900, ten.nextLevelXp(), "level 10 now leads on to level 11");
    }

    @Test
    void levelsElevenToFiftyRiseSmoothlyThroughTheMilestones() {
        List<Integer> xp = RewardRules.LEVEL_XP;
        assertEquals(50, RewardRules.MAX_LEVEL);
        assertEquals(50, xp.size());
        assertEquals(6_500, RewardRules.xpForLevel(20));
        assertEquals(12_000, RewardRules.xpForLevel(30));
        assertEquals(19_000, RewardRules.xpForLevel(40));
        assertEquals(28_000, RewardRules.xpForLevel(50));
        for (int level = 10; level < 50; level++) {
            int step = xp.get(level) - xp.get(level - 1);
            int before = xp.get(level - 1) - xp.get(level - 2);
            assertTrue(step >= before, "level " + (level + 1) + " costs at least as much as the one before");
        }
        for (int level = 1; level <= 50; level++) {
            assertEquals(level, RewardRules.level(RewardRules.xpForLevel(level)).level(), "starts at its threshold");
            if (level > 1) {
                assertEquals(level - 1, RewardRules.level(RewardRules.xpForLevel(level) - 1L).level(), "one XP short");
            }
        }
        RewardRules.Level mid = RewardRules.level(6_725);
        assertEquals(20, mid.level());
        assertEquals(6_950, mid.nextLevelXp());
        assertEquals(50, mid.progressPercent());
    }

    @Test
    void levelFiftyIsTheTopAndXpPastItIsKept() {
        RewardRules.Level top = RewardRules.level(28_000);
        assertEquals(50, top.level());
        assertNull(top.nextLevelXp(), "level 50 is the highest");
        assertNull(top.xpForNextLevel());
        assertEquals(100, top.progressPercent());

        RewardRules.Level beyond = RewardRules.level(1_000_000);
        assertEquals(50, beyond.level());
        assertEquals(972_000, beyond.xpIntoLevel(), "XP past level 50 is kept");
        assertEquals(1, RewardRules.level(-5).level(), "never below level 1");

        assertEquals(6_500, RewardRules.xpToReach(20, 0));
        assertEquals(500, RewardRules.xpToReach(20, 6_000));
        assertEquals(0, RewardRules.xpToReach(20, 7_000), "reached already");
        assertEquals(28_000, RewardRules.xpForLevel(99), "clamped to the top");
    }

    @Test
    void onlyCompletedPlannedStepsCount() {
        Set<Long> planned = Set.of(1L, 2L, 3L, 4L, 5L);
        Map<Long, HabitCompletionStatus> statuses = Map.of(1L, COMPLETED, 2L, COMPLETED, 3L, SKIPPED,
                4L, POSTPONED, 5L, IN_PROGRESS);
        RewardRules.Progress progress = RewardRules.progress(planned, statuses);
        assertEquals(2, progress.completed(), "skipped, postponed and running steps are not completed");
        assertEquals(40, progress.percent());
        assertTrue(RewardRules.milestonesReached(progress).isEmpty());
    }

    @Test
    void stepsOutsideTheStartSnapshotCannotRaiseProgress() {
        // Started with steps 1-5; 9 was added or re-scheduled into the run later.
        Set<Long> planned = Set.of(1L, 2L, 3L, 4L, 5L);
        Map<Long, HabitCompletionStatus> statuses = Map.of(1L, COMPLETED, 2L, COMPLETED, 3L, COMPLETED,
                4L, SKIPPED, 9L, COMPLETED);
        RewardRules.Progress progress = RewardRules.progress(planned, statuses);
        assertEquals(3, progress.completed());
        assertEquals(60, progress.percent());
        assertTrue(RewardRules.milestonesReached(progress).isEmpty());

        // Pausing step 5 mid-run does not drop it from the snapshot: 4 of 5 is still 80%, not 100%.
        RewardRules.Progress paused = RewardRules.progress(planned, Map.of(1L, COMPLETED, 2L, COMPLETED,
                3L, COMPLETED, 4L, COMPLETED));
        assertEquals(List.of(ROUTINE_80), RewardRules.milestonesReached(paused));
    }

    @Test
    void eightyAndOneHundredPercentMilestones() {
        assertEquals(List.of(), RewardRules.milestonesReached(new RewardRules.Progress(3, 4)), "75%");
        assertEquals(List.of(ROUTINE_80), RewardRules.milestonesReached(new RewardRules.Progress(4, 5)), "exactly 80%");
        assertEquals(List.of(ROUTINE_80), RewardRules.milestonesReached(new RewardRules.Progress(9, 10)), "90%");
        assertEquals(List.of(ROUTINE_80, ROUTINE_100), RewardRules.milestonesReached(new RewardRules.Progress(1, 1)),
                "straight to 100%: both, 30 in all");
        assertEquals(List.of(), RewardRules.milestonesReached(new RewardRules.Progress(0, 0)), "nothing planned");
    }

    @Test
    void snapshotAndKeysRoundTrip() {
        assertEquals("12,15,7", RewardRules.plannedSteps(List.of(12L, 15L, 7L)));
        assertEquals(Set.of(12L, 15L, 7L), RewardRules.plannedSteps("12,15,7"));
        assertNull(RewardRules.plannedSteps((String) null), "runs from before Rewards have no snapshot");

        LocalDate day = LocalDate.of(2026, 11, 25);
        assertEquals("CHECK_IN:2026-11-25", RewardRules.checkInKey(day));
        assertEquals("ROUTINE_80:2026-11-25:42", RewardRules.milestoneKey(ROUTINE_80, day, 42L));
        assertNotEquals(RewardRules.milestoneKey(ROUTINE_80, day, 42L), RewardRules.milestoneKey(ROUTINE_100, day, 42L));
    }
}
