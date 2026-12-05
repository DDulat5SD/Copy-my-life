package com.copymylife.copymylife.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// GET /rewards/transactions: the user's own ledger, newest first. type is CHECK_IN, ROUTINE_80,
// ROUTINE_100, PURCHASE (pointsDelta negative, itemCode and requestId set) or FREEZE_USED.
public record RewardHistoryResponse(
        int page,
        int size,
        boolean hasMore,
        List<Entry> items
) {

    public record Entry(
            Long id,
            String type,
            int pointsDelta,
            int xpDelta,
            LocalDate localDate,
            Long routineId,
            String itemCode,
            String requestId,
            Instant createdAt
    ) {
    }
}
