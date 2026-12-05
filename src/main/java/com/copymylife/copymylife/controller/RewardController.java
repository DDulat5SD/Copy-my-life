package com.copymylife.copymylife.controller;

import com.copymylife.copymylife.dto.CheckInResponse;
import com.copymylife.copymylife.dto.RewardHistoryResponse;
import com.copymylife.copymylife.dto.RewardInventoryResponse;
import com.copymylife.copymylife.dto.RewardPurchaseResponse;
import com.copymylife.copymylife.dto.RewardShopResponse;
import com.copymylife.copymylife.dto.RewardSummaryResponse;
import com.copymylife.copymylife.dto.StreakCalendarResponse;
import com.copymylife.copymylife.service.RewardService;
import com.copymylife.copymylife.service.RewardShopService;
import com.copymylife.copymylife.service.UserTimeZone;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

// Rewards 1.0 (signed-in users only, SecurityConfig). Routine Points and XP have no endpoint of
// their own: completing a step of a run (RoutineRunController) grants them on the server.
@RestController
@RequestMapping("/rewards")
public class RewardController {

    private final RewardService rewardService;
    private final RewardShopService shopService;

    public RewardController(RewardService rewardService, RewardShopService shopService) {
        this.rewardService = rewardService;
        this.shopService = shopService;
    }

    @GetMapping("/me")
    public ResponseEntity<RewardSummaryResponse> me(
            @RequestHeader(value = UserTimeZone.HEADER, required = false) String timeZone,
            Authentication authentication
    ) {
        return ResponseEntity.ok(rewardService.summary(authentication.getName(), timeZone));
    }

    // The Smart Streak day by day, at most 366 days at once.
    @GetMapping("/streak")
    public ResponseEntity<StreakCalendarResponse> streak(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestHeader(value = UserTimeZone.HEADER, required = false) String timeZone,
            Authentication authentication
    ) {
        return ResponseEntity.ok(rewardService.calendar(authentication.getName(), from, to, timeZone));
    }

    // Safe to call on every visit: today's +10 Points are given once.
    @PostMapping("/check-in")
    public ResponseEntity<CheckInResponse> checkIn(
            @RequestHeader(value = UserTimeZone.HEADER, required = false) String timeZone,
            Authentication authentication
    ) {
        return ResponseEntity.ok(rewardService.checkIn(authentication.getName(), timeZone));
    }

    // ---- shop and inventory (Phase 3): always the signed-in member's own ----

    @GetMapping("/shop")
    public ResponseEntity<RewardShopResponse> shop(Authentication authentication) {
        return ResponseEntity.ok(shopService.shop(authentication.getName()));
    }

    // The price, level and balance are the server's; Idempotency-Key makes a retry harmless.
    @PostMapping("/shop/{code}/purchase")
    public ResponseEntity<RewardPurchaseResponse> purchase(
            @PathVariable String code,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestHeader(value = UserTimeZone.HEADER, required = false) String timeZone,
            Authentication authentication
    ) {
        return ResponseEntity.ok(shopService.purchase(authentication.getName(), code, requestKey, timeZone));
    }

    @GetMapping("/inventory")
    public ResponseEntity<RewardInventoryResponse> inventory(Authentication authentication) {
        return ResponseEntity.ok(shopService.inventory(authentication.getName()));
    }

    @PutMapping("/inventory/{code}/equip")
    public ResponseEntity<RewardInventoryResponse> equip(@PathVariable String code, Authentication authentication) {
        return ResponseEntity.ok(shopService.equip(authentication.getName(), code));
    }

    @DeleteMapping("/inventory/{code}/equip")
    public ResponseEntity<RewardInventoryResponse> unequip(@PathVariable String code, Authentication authentication) {
        return ResponseEntity.ok(shopService.unequip(authentication.getName(), code));
    }

    @GetMapping("/transactions")
    public ResponseEntity<RewardHistoryResponse> transactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            // Rewards 2.0: "items" keeps only purchases and gifts.
            @RequestParam(required = false) String only,
            Authentication authentication
    ) {
        return ResponseEntity.ok(rewardService.history(authentication.getName(), page, size, "items".equals(only)));
    }
}
