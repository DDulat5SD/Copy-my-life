package com.copymylife.copymylife.config;

import com.copymylife.copymylife.service.RewardService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

// Rewards Smart Streak: before any signed-in request that may change data, the user's days
// that are over are settled with the schedule as it is now (RewardService.settleBeforeChange),
// in a transaction of their own that ends before the request's own work starts. Every way of
// changing which days are planned is such a request (adding, copying, pausing, re-scheduling or
// deleting habits and routines, editing durations, saving an assistant plan), so a later edit
// can never rewrite a day that is over. Read-only requests are let through untouched.
// Today is not over, so it is remembered instead when a routine is planned on it: before the
// request (its plan as it was) and after a successful one (a plan it added), so that an edit
// later the same day cannot turn a planned day into a rest day (StreakService).
// A failure here is logged and never stops the request itself.
@Component
public class RewardSettlementInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RewardSettlementInterceptor.class);
    private static final Set<String> READ_ONLY = Set.of("GET", "HEAD", "OPTIONS");
    // The member a request was settled for, so the same one is looked at after it.
    private static final String MEMBER = RewardSettlementInterceptor.class.getName() + ".member";

    private final RewardService rewardService;

    public RewardSettlementInterceptor(RewardService rewardService) {
        this.rewardService = rewardService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!rewardService.isEnabled() || READ_ONLY.contains(request.getMethod())) {
            return true;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return true;
        }

        request.setAttribute(MEMBER, authentication.getName());
        try {
            rewardService.settleBeforeChange(authentication.getName());
        } catch (RuntimeException exception) {
            log.warn("Rewards: could not settle streak days before {} {}", request.getMethod(), request.getRequestURI(), exception);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception failure) {
        Object member = request.getAttribute(MEMBER);
        if (!(member instanceof String email) || failure != null || response.getStatus() >= 400) {
            return;
        }
        try {
            rewardService.rememberAfterChange(email);
        } catch (RuntimeException exception) {
            log.warn("Rewards: could not remember today's plan after {} {}", request.getMethod(), request.getRequestURI(), exception);
        }
    }
}
