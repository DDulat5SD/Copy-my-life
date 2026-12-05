package com.copymylife.copymylife.controller;

import com.copymylife.copymylife.dto.AdminRewardChange;
import com.copymylife.copymylife.dto.AdminRewardViews;
import com.copymylife.copymylife.service.AdminRewardQueries;
import com.copymylife.copymylife.service.AdminRewardService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

// Admin Rewards Management (admin-rewards.html). Under /admin-api/, so only administrators reach
// it (SecurityConfig); signed-out requests get 401 here. Reading changes nothing. Grants, gifts and
// corrections need app.rewards.admin.grants.enabled (default off) and an Idempotency-Key header;
// the member is always the one internal id in the path, never found by name or email. The bodies
// carry only what an administrator may choose: the amount, item and reason, never a balance, level
// or price.
@RestController
@RequestMapping("/admin-api/rewards")
public class AdminRewardController {

    private final AdminRewardQueries queries;
    private final AdminRewardService service;

    public AdminRewardController(AdminRewardQueries queries, AdminRewardService service) {
        this.queries = queries;
        this.service = service;
    }

    public record GrantRequest(String kind, Integer amount, String reason) {
    }

    public record GiftRequest(String itemCode, String reason, Boolean overrideLevel) {
    }

    public record CorrectionRequest(String reason) {
    }

    @GetMapping("/config")
    public AdminRewardViews.Config config() {
        return queries.config();
    }

    @GetMapping("/overview")
    public AdminRewardViews.Overview overview() {
        return queries.overview();
    }

    @GetMapping("/users")
    public AdminRewardViews.Page<AdminRewardViews.Member> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return queries.searchMembers(q, page, size);
    }

    @GetMapping("/users/{userId}")
    public AdminRewardViews.MemberDetail member(@PathVariable Long userId) {
        return queries.member(userId);
    }

    @GetMapping("/transactions")
    public AdminRewardViews.Page<AdminRewardViews.Transaction> transactions(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long transactionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return queries.transactions(userId, type, from, to, transactionId, page, size);
    }

    @GetMapping("/actions")
    public AdminRewardViews.Page<AdminRewardViews.Action> actions(
            @RequestParam(required = false) Long adminId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long transactionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return queries.actions(adminId, userId, type, from, to, transactionId, page, size);
    }

    @PostMapping("/users/{userId}/grants")
    public AdminRewardChange grant(
            @PathVariable Long userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestBody(required = false) GrantRequest body,
            Authentication authentication
    ) {
        GrantRequest request = body == null ? new GrantRequest(null, null, null) : body;
        return service.grant(authentication.getName(), userId, request.kind(), request.amount(), request.reason(),
                requestKey);
    }

    @PostMapping("/users/{userId}/gifts")
    public AdminRewardChange gift(
            @PathVariable Long userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestBody(required = false) GiftRequest body,
            Authentication authentication
    ) {
        GiftRequest request = body == null ? new GiftRequest(null, null, null) : body;
        return service.gift(authentication.getName(), userId, request.itemCode(), request.reason(),
                Boolean.TRUE.equals(request.overrideLevel()), requestKey);
    }

    @PostMapping("/actions/{actionId}/corrections")
    public AdminRewardChange correct(
            @PathVariable Long actionId,
            @RequestHeader(value = "Idempotency-Key", required = false) String requestKey,
            @RequestBody(required = false) CorrectionRequest body,
            Authentication authentication
    ) {
        return service.correct(authentication.getName(), actionId, body == null ? null : body.reason(), requestKey);
    }
}
