package com.copymylife.copymylife.controller;

import com.copymylife.copymylife.dto.LifestyleMatchResponse;
import com.copymylife.copymylife.service.AuthAttemptLimits;
import com.copymylife.copymylife.service.LifestyleMatchingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// US-26: Find Similar People, for the signed-in user only; worked out afresh on every request.
@RestController
@RequestMapping("/users/me/lifestyle-matches")
public class LifestyleMatchingController {

    private final LifestyleMatchingService lifestyleMatchingService;
    private final AuthAttemptLimits attemptLimits;

    public LifestyleMatchingController(LifestyleMatchingService lifestyleMatchingService, AuthAttemptLimits attemptLimits) {
        this.lifestyleMatchingService = lifestyleMatchingService;
        this.attemptLimits = attemptLimits;
    }

    @GetMapping
    public ResponseEntity<LifestyleMatchResponse> findMatches(Authentication authentication) {
        // SEC-08: each search asks the AI service, so it is limited per member.
        attemptLimits.beforeAiRequest(authentication.getName());
        return ResponseEntity.ok(lifestyleMatchingService.findMatches(authentication.getName()));
    }
}
