package com.copymylife.copymylife.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

// GET /rewards/inventory and the equip calls: the permanent items owned, which one is equipped in
// each cosmetic slot (slot name -> item code), and the Streak Freezes held (used automatically,
// never equipped). activeTheme is the premium theme pages may show for the member now: the one
// equipped in the THEME slot, or null while Rewards is off or none is equipped. It is the only
// thing pages go by; what a browser remembers never turns a premium theme on by itself.
public record RewardInventoryResponse(
        int freezes,
        int maxFreezes,
        Map<String, String> equipped,
        List<Item> items,
        boolean enabled,
        String activeTheme
) {

    public RewardInventoryResponse(int freezes, int maxFreezes, Map<String, String> equipped, List<Item> items) {
        this(freezes, maxFreezes, equipped, items, false, null);
    }

    public record Item(
            String code,
            String name,
            String category,
            String slot,
            boolean equipped,
            Instant acquiredAt,
            // False when the item has since left the catalog: still owned, shown by its code.
            boolean inCatalog
    ) {
    }
}
