package com.copymylife.copymylife.dto;

// POST /rewards/shop/{code}/purchase. replayed is true when the same Idempotency-Key already
// bought this item: nothing was charged again, and the balance is the one stored now.
public record RewardPurchaseResponse(
        String itemCode,
        boolean replayed,
        int pointsSpent,
        long pointsBalance,
        int freezes,
        boolean owned,
        Long transactionId
) {
}
