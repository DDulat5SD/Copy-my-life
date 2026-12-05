package com.copymylife.copymylife.model;

// How one settled day counted for the Rewards Smart Streak (StreakRules). Stored by name.
public enum StreakDayStatus {
    // A routine planned that day was fully completed: the Streak went up by one.
    COMPLETED,
    // Nothing was planned: the Streak stayed as it was.
    REST,
    // A planned day went by without a completed routine: the Streak went back to zero.
    MISSED,
    // A planned day was missed, and a Freeze kept the Streak as it was.
    FROZEN
}
