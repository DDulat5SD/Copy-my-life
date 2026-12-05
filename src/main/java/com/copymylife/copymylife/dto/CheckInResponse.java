package com.copymylife.copymylife.dto;

import java.time.LocalDate;

// POST /rewards/check-in. granted is false when today's check-in was already given, or while
// Rewards is switched off (enabled false); the balance is the stored one either way.
public record CheckInResponse(
        boolean enabled,
        boolean granted,
        int pointsAwarded,
        long pointsBalance,
        long xpTotal,
        LocalDate localDate
) {
}
