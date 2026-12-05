package com.copymylife.copymylife.dto;

// Admin Rewards Management: what one grant, gift or correction did, as the server recorded it.
// A repeated request (same Idempotency-Key) answers replayed = true with the first action and
// the account as it is now; nothing is recorded twice, and the "before" values are then null.
public record AdminRewardChange(
        long actionId,
        String actionType,
        long userId,
        Long transactionId,
        boolean replayed,
        int pointsDelta,
        int xpDelta,
        String itemCode,
        Long pointsBefore,
        long pointsAfter,
        Long xpBefore,
        long xpAfter,
        Integer levelBefore,
        int levelAfter,
        Integer freezesBefore,
        int freezesAfter,
        Long correctsActionId,
        String note
) {
}
