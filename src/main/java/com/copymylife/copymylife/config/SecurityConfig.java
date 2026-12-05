package com.copymylife.copymylife.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
public class SecurityConfig {

    /**
     * Report-only for now: the pages still rely on inline scripts and styles, so this policy only
     * reports what it would block (in the browser console) and blocks nothing. It already allows
     * everything the site loads today: its own files, Google Fonts, and https images (photos and
     * avatars). Enforcing it, and then dropping 'unsafe-inline' with nonces, is the follow-up.
     */
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self' 'unsafe-inline'",
            "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
            "font-src 'self' https://fonts.gstatic.com data:",
            "img-src 'self' data: blob: https:",
            "connect-src 'self'",
            "media-src 'self' blob:",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    static final String PERMISSIONS_POLICY = "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    // HTTPS reaches the application through Railway's proxy as plain HTTP with X-Forwarded-Proto;
    // the header counts only when it comes from a private (proxy) address, never from a client.
    static boolean arrivedOverHttps(jakarta.servlet.http.HttpServletRequest request) {
        return request.isSecure()
                || ("https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"))
                && ClientAddress.isInternal(request.getRemoteAddr()));
    }

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .headers(headers -> headers
                        .httpStrictTransportSecurity(hsts -> hsts
                                .requestMatcher(SecurityConfig::arrivedOverHttps)
                                .includeSubDomains(false)
                                .maxAgeInSeconds(31_536_000))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY).reportOnly())
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(permissions -> permissions.policy(PERMISSIONS_POLICY))
                )
                // Signed out: 403 as always, except the Admin Rewards API, which answers 401.
                .exceptionHandling(handling -> handling.authenticationEntryPoint((request, response, failure) -> {
                    if (request.getRequestURI().startsWith("/admin-api/rewards/")) {
                        response.sendError(HttpStatus.UNAUTHORIZED.value(), "Sign in as an administrator");
                    } else {
                        response.sendError(HttpStatus.FORBIDDEN.value(), "Access Denied");
                    }
                }))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/admin-api/**").hasRole("ADMIN")
                        .requestMatchers("/reports/**").hasRole("USER")
                        .requestMatchers(HttpMethod.GET, "/users").hasRole("ADMIN")
                        // Post photos may be private: never as files, only through GET /posts/{id}/image.
                        .requestMatchers("/uploads/posts/**").denyAll()
                        // Any page, stylesheet or script of the site itself, and its icons: a
                        // missing one is then a plain 404 instead of "access denied". None of the
                        // API's addresses ends like this.
                        .requestMatchers(HttpMethod.GET, "/*.html", "/*.css", "/*.js", "/favicon.ico",
                                "/img/brand/**", "/error/**")
                        .permitAll()
                        // Visitors may read a routine and its timeline; the service still hides private ones.
                        .requestMatchers(HttpMethod.GET, "/routines/{id:\\d+}", "/routines/{id:\\d+}/routine-habits")
                        .permitAll()
                        // US-05: visitors may search Explore; only public and built-in routines are found.
                        .requestMatchers(HttpMethod.GET, "/routines/search")
                        .permitAll()
                        // US-25: the categories Explore and the routine forms offer.
                        .requestMatchers(HttpMethod.GET, "/categories")
                        .permitAll()
                        // US-05: visitors may find people and read a public profile and its public
                        // routines; to-do lists, posts and every change still need signing in.
                        .requestMatchers(HttpMethod.GET, "/users/search", "/users/{id:\\d+}/profile",
                                "/users/{id:\\d+}/routines/public")
                        .permitAll()
                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/admin-login.html",
                                "/admin-dashboard.html",
                                "/admin-users.html",
                                "/admin-routines.html",
                                "/admin-habits.html",
                                "/admin-comments.html",
                                "/admin-reports.html",
                                "/admin-posts.html",
                                "/admin-categories.html",
                                "/admin-profile.html",
                                "/admin-habit-view.html",
                                "/admin-routine-view.html",
                                "/admin-rewards.html",
                                "/admin-rewards.js",
                                "/admin-rewards.css",
                                "/admin-detail.css",
                                "/admin-simple-detail.css",
                                "/admin.css",
                                "/admin.js",
                               "/admin-theme.js",
                               "/admin-theme.css",
                                "/auth/**",
                                "/error",
                                "/login.html",
                                "/signin.html",
                                "/onboarding.html",
                                "/onboarding.css",
                                "/profile-options.js",
                                "/login.css",
                                "/signin.css",
                                "/main.html",
                                "/main.css",
                                "/profile.html",
                                "/profile.css",
                                "/routine.html",
                                "/routine.css",
                                "/Explore.html",
                                "/Explore_Style.css",
                                "/forgot-password.html",
                                "/forgot-password.css",
                                "/reset-password.html",
                                "/uploads/**",
                                "/site-stats",
                                "/site-rating.js",
                                "/site-rating.css",
                                "/user-profile.html",
                                "/user-profile.css",
                                "/todo-lists.html",
                                "/todo-lists.js",
                                "/posts.html",
                                "/posts.js",
                                "/community.html",
                                "/community.js",
                                "/community.css",
                                "/site-header.js",
                                "/site-header.css",
                                "/password-field.js",
                                "/rewards.js",
                                "/rewards.css",
                                "/rewards-notices.js",
                                "/user-cosmetics.js",
                                "/user-cosmetics.css",
                                "/aurora.css",
                                "/ocean.css",
                                "/sakura.css",
                                "/cyberpunk.css",
                                "/nebula.css",
                                "/my-content.css",
                                "/report-dialog.js",
                                "/report-dialog.css",
                                "/creator-stats.js",
                                "/creator-stats.css",
                                "/reminders.js",
                                "/reminders.css",
                                "/top-routines.html",
                                "/top-routines.css",
                                "/lifestyle-matches.html",
                                "/lifestyle-matches.css",
                                "/lifestyle-matches.js",
                                "/assistant.html",
                                "/assistant.css",
                                "/assistant.js",
                                "/top-routines",
                                "/routines/public",
                                "/routine-run.html",
                                "/routine-run.css",
                                "/routine-run.js",
                                "/mobile.css",
                                "/mobile.js",
                                "/safe-dom.js",
                                "/session.js",
                                "/upload-check.js",
                                "/theme.css",
                                "/theme.js",
                                "/img/themes/**",
                                "/img/halloween/**",
                                "/halloween-routine.html",
                                "/halloween-data.js",
                                "/halloween-theme.css",
                                "/routines/built-in"
                        )
                        .permitAll()
                        .anyRequest()
                        .authenticated()
                );

        http.addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
        );

        return http.build();
    }
}