package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The fixes of the 2026-11-29 website audit (Remediation-2026-11-29.md), against a real database
 * in the Rewards 2.0 application context: rate limits on sign-in, sign-up and password reset
 * (SEC-01, by client address behind a proxy and by email), the security headers and static
 * caching (SEC-02, PERF-01), the verified email change (SEC-03), password reset that never fails
 * or tells who has an account (BUG-009), and the API fixes BUG-003, 005, 006, 007, 008, 010, 011,
 * 013, 017, 018, 019, 020 and I-03. Every account is a synthetic test account; the mail provider is
 * a mock. Needs TEST_DB_URL (a local *_test database).
 */
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(127\\.0\\.0\\.1|localhost):\\d+/\\w+_test"
)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.datasource.url=${TEST_DB_URL}",
                "spring.datasource.username=${TEST_DB_USERNAME:test}",
                "spring.datasource.password=${TEST_DB_PASSWORD:test}",
                "jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Qtb25seS1rZXktdGVzdC1vbmx5",
                "spring.mail.username=test",
                "spring.mail.password=test",
                "MAILJET_API_KEY=test",
                "MAILJET_SECRET_KEY=test",
                "MAILJET_SENDER_EMAIL=test@invalid.test",
                "spring.datasource.hikari.maximum-pool-size=6",
                "app.rewards.enabled=true",
                "app.rewards.admin.grants.enabled=true",
                // The same context as RewardsShopV2RegressionTest, so the two share one start.
                "app.rewards.admin.max-points=50000",
                "app.rewards.admin.max-xp=30000"
        }
)
class WebsiteRemediationRegressionTest extends AdminRewardsTestSupport {

    private Account admin;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_user_reward_items_equipped_slot "
                + "ON user_reward_items (user_id, slot) WHERE equipped");
        applyAdminMigration();
        admin = admin("Remediation Admin");
    }

    // ---- raw requests, with headers the shared helpers do not set ----

    private HttpResponse<String> raw(String method, String path, String token, Object body, Map<String, String> headers) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path));
        if (body != null) {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        headers.forEach(builder::header);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> login(String email, String password, String forwardedFor) throws Exception {
        Map<String, String> headers = forwardedFor == null ? Map.of() : Map.of("X-Forwarded-For", forwardedFor);
        return raw("POST", "/auth/login", null, Map.of("email", email, "password", password), headers);
    }

    private static String address() {
        // A documentation address (TEST-NET-3) per test, so the per-address limits never meet.
        return "203.0.113." + (10 + (int) (Math.random() * 240));
    }

    private Reply createRoutine(Account who, String title, String category, String requestKey) throws Exception {
        String boundary = "----remediation" + UUID.randomUUID();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", title);
        fields.put("description", "Remediation check");
        fields.put("category", category);
        fields.put("durationMinutes", "30");
        fields.put("isPublic", "true");
        StringBuilder body = new StringBuilder();
        fields.forEach((name, value) -> body.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n")
                .append(value).append("\r\n"));
        body.append("--").append(boundary).append("--\r\n");
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri("/routines"))
                .header("Authorization", "Bearer " + who.token())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        if (requestKey != null) {
            builder.header("Idempotency-Key", requestKey);
        }
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    // ---- SEC-01: rate limits ----

    @Test
    void signInIsLimitedPerClientAddressBehindTheProxy() throws Exception {
        String client = address();
        int refusedAt = -1;
        for (int i = 1; i <= 31; i++) {
            HttpResponse<String> reply = login("nobody_" + UUID.randomUUID() + "@audit.test", "Wrong#12345", "198.51.100.1, " + client);
            if (reply.statusCode() == 429) {
                refusedAt = i;
                String retryAfter = reply.headers().firstValue("Retry-After").orElse("");
                assertFalse(retryAfter.isEmpty(), "Retry-After");
                assertTrue(Long.parseLong(retryAfter) > 0 && Long.parseLong(retryAfter) <= 300, retryAfter);
                assertTrue(json.readTree(reply.body()).path("message").asString().startsWith("Too many attempts"), reply.body());
                break;
            }
            assertEquals(401, reply.statusCode(), reply.body());
        }
        assertEquals(31, refusedAt, "30 tries per 5 minutes, then 429");

        // Only the address the proxy appended counts: another client is unaffected, and a client
        // cannot dodge the limit by writing a different address in front of its own.
        assertEquals(401, login("nobody_" + UUID.randomUUID() + "@audit.test", "Wrong#12345", "192.0.2.5, 192.0.2.6").statusCode());
        assertEquals(429, login("nobody_" + UUID.randomUUID() + "@audit.test", "Wrong#12345", "192.0.2.77, " + client).statusCode());
    }

    @Test
    void repeatedWrongPasswordsPauseThatAccountOnlyAndSayTheSameForUnknownEmails() throws Exception {
        Account member = register("Locked Member");
        Account other = register("Other Member");
        for (int i = 0; i < 10; i++) {
            assertEquals(401, login(member.email(), "Wrong#" + i + "abc", null).statusCode());
        }
        HttpResponse<String> paused = login(member.email(), PASSWORD, null);
        assertEquals(429, paused.statusCode(), "even the right password waits: " + paused.body());
        long wait = Long.parseLong(paused.headers().firstValue("Retry-After").orElse("0"));
        assertTrue(wait > 0 && wait <= 900, "at most 15 minutes, never for good: " + wait);
        assertEquals(200, login(other.email(), PASSWORD, null).statusCode(), "other accounts sign in");

        String unknown = "nobody_" + UUID.randomUUID() + "@audit.test";
        for (int i = 0; i < 10; i++) {
            assertEquals(401, login(unknown, "Wrong#" + i + "abc", null).statusCode());
        }
        assertEquals(429, login(unknown, PASSWORD, null).statusCode(), "an unknown email is answered the same");

        // Signing in successfully clears the count.
        Account fresh = register("Clearing Member");
        for (int i = 0; i < 9; i++) {
            login(fresh.email(), "Wrong#" + i + "abc", null);
        }
        assertEquals(200, login(fresh.email(), PASSWORD, null).statusCode());
        assertEquals(401, login(fresh.email(), "Wrong#xyz123", null).statusCode());
        assertEquals(200, login(fresh.email(), PASSWORD, null).statusCode());
    }

    @Test
    void signUpAndResetRequestsAreLimitedPerAddress() throws Exception {
        String client = address();
        for (int i = 0; i < 10; i++) {
            HttpResponse<String> reply = raw("POST", "/auth/register", null, Map.of("name", "Limit " + i,
                    "email", "limit_" + UUID.randomUUID() + "@audit.test", "password", PASSWORD), Map.of("X-Forwarded-For", client));
            assertEquals(200, reply.statusCode(), reply.body());
        }
        assertEquals(429, raw("POST", "/auth/register", null, Map.of("name", "Limit over",
                "email", "limit_" + UUID.randomUUID() + "@audit.test", "password", PASSWORD), Map.of("X-Forwarded-For", client)).statusCode());

        String asker = address();
        for (int i = 0; i < 10; i++) {
            assertEquals(200, raw("POST", "/auth/forgot-password", null, Map.of("email", "x" + i + "@audit.test"),
                    Map.of("X-Forwarded-For", asker)).statusCode());
        }
        assertEquals(429, raw("POST", "/auth/forgot-password", null, Map.of("email", "y@audit.test"),
                Map.of("X-Forwarded-For", asker)).statusCode());
    }

    @Test
    void resetEmailsToOneAddressAreCappedWithoutTellingAnyone() throws Exception {
        Account member = register("Reset Cap");
        clearInvocations(emailService);
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Reply reply = post("/auth/forgot-password", null, Map.of("email", member.email()), null);
            assertEquals(200, reply.status());
            bodies.add(reply.body());
        }
        assertEquals(1, bodies.stream().distinct().count(), "always the same answer");
        verify(emailService, timeout(5000).times(3)).sendPasswordResetEmail(eq(member.email()), anyString());
        verify(emailService, after(1000).times(3)).sendPasswordResetEmail(eq(member.email()), anyString());
    }

    // ---- BUG-009: password reset when the mail provider fails ----

    @Test
    void aFailingMailProviderNeverBreaksTheResetAnswer() throws Exception {
        Account member = register("Reset Failure");
        doThrow(new IllegalStateException("Mailjet answered 503"))
                .when(emailService).sendPasswordResetEmail(eq(member.email()), anyString());

        Reply known = post("/auth/forgot-password", null, Map.of("email", member.email()), null);
        Reply unknown = post("/auth/forgot-password", null, Map.of("email", "nobody_" + UUID.randomUUID() + "@audit.test"), null);

        assertEquals(200, known.status(), known.body());
        assertEquals(known.body(), unknown.body(), "the same answer, whether or not the email has an account");
        assertFalse(known.body().contains("sent successfully"), "never claims an email was delivered");
        verify(emailService, timeout(5000)).sendPasswordResetEmail(eq(member.email()), anyString());

        // The unusable link is removed again, so a later request starts clean.
        long rows = -1;
        for (int i = 0; i < 50 && rows != 0; i++) {
            rows = count("select count(*) from password_reset_token where user_id = ?", member.id());
            if (rows != 0) Thread.sleep(100);
        }
        assertEquals(0, rows);
    }

    @Test
    void resetLinksAreStoredOnlyAsHashesAndStillWork() throws Exception {
        Account member = register("Hashed Reset");
        clearInvocations(emailService);
        assertEquals(200, post("/auth/forgot-password", null, Map.of("email", member.email()), null).status());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(5000)).sendPasswordResetEmail(eq(member.email()), token.capture());

        String stored = jdbc.queryForObject("select token from password_reset_token where user_id = ?", String.class, member.id());
        assertNotEquals(token.getValue(), stored, "only a hash is stored");
        assertEquals(64, stored.length());
        assertEquals(400, post("/auth/reset-password", null, Map.of("token", stored, "newPassword", "Another#2026x"), null).status(),
                "the stored hash itself is not a token");

        assertEquals(200, post("/auth/reset-password", null, Map.of("token", token.getValue(), "newPassword", "Another#2026x"), null).status());
        assertEquals(200, login(member.email(), "Another#2026x", null).statusCode());
    }

    // ---- SEC-02 and PERF-01: headers and caching ----

    @Test
    void pagesCarryTheSecurityHeadersAndHstsOnlyBehindHttps() throws Exception {
        HttpResponse<String> page = raw("GET", "/main.html", null, null, Map.of());
        assertEquals(200, page.statusCode());
        String policy = page.headers().firstValue("Content-Security-Policy-Report-Only").orElse("");
        assertTrue(policy.contains("default-src 'self'") && policy.contains("frame-ancestors 'none'"), policy);
        assertTrue(page.headers().firstValue("Content-Security-Policy").isEmpty(), "report-only for now");
        assertEquals("strict-origin-when-cross-origin", page.headers().firstValue("Referrer-Policy").orElse(""));
        assertTrue(page.headers().firstValue("Permissions-Policy").orElse("").contains("camera=()"));
        assertTrue(page.headers().firstValue("Strict-Transport-Security").isEmpty(), "plain http: no HSTS");

        HttpResponse<String> proxied = raw("GET", "/main.html", null, null, Map.of("X-Forwarded-Proto", "https"));
        assertTrue(proxied.headers().firstValue("Strict-Transport-Security").orElse("").startsWith("max-age=31536000"),
                proxied.headers().map().toString());
    }

    @Test
    void staticFilesAreRevalidatedAndApiAnswersAreNeverStored() throws Exception {
        HttpResponse<String> css = raw("GET", "/theme.css", null, null, Map.of());
        String cache = css.headers().firstValue("Cache-Control").orElse("");
        assertTrue(cache.contains("no-cache") && !cache.contains("no-store"), cache);
        String modified = css.headers().firstValue("Last-Modified").orElse("");
        assertFalse(modified.isEmpty(), "Last-Modified");
        assertEquals(304, raw("GET", "/theme.css", null, null, Map.of("If-Modified-Since", modified)).statusCode());

        Account member = register("Cache Check");
        String api = raw("GET", "/users/me", member.token(), null, Map.of()).headers().firstValue("Cache-Control").orElse("");
        assertTrue(api.contains("no-store"), api);
    }

    // ---- BUG-013: missing files and the favicon ----

    @Test
    void aMissingPageIsNotFoundAndTheIconLoads() throws Exception {
        assertEquals(404, raw("GET", "/does-not-exist.html", null, null, Map.of()).statusCode());
        assertEquals(404, raw("GET", "/missing-style.css", null, null, Map.of()).statusCode());
        HttpResponse<String> icon = raw("GET", "/favicon.ico", null, null, Map.of());
        assertEquals(200, icon.statusCode());
        assertEquals(200, raw("GET", "/img/brand/logo-128.png", null, null, Map.of()).statusCode());
        // Protected things stay protected.
        assertEquals(403, raw("GET", "/users/me", null, null, Map.of()).statusCode());
        assertNotEquals(200, raw("GET", "/uploads/posts/x.png", null, null, Map.of()).statusCode());
    }

    // ---- SEC-03: email change ----

    @Test
    void anEmailChangeNeedsThePasswordAndTheNewAddressBeforeItHappens() throws Exception {
        Account member = register("Email Changer");
        String newEmail = "changed_" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";

        assertEquals(400, post("/users/me/email-change", member, Map.of("newEmail", newEmail), null).status());
        assertEquals(403, post("/users/me/email-change", member, Map.of("newEmail", newEmail, "currentPassword", "Wrong#12345"), null).status());
        assertEquals(400, post("/users/me/email-change", member, Map.of("newEmail", "not-an-email", "currentPassword", PASSWORD), null).status());

        clearInvocations(emailService);
        Reply asked = post("/users/me/email-change", member, Map.of("newEmail", newEmail, "currentPassword", PASSWORD), null);
        assertEquals(202, asked.status(), asked.body());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(5000)).sendEmailChangeConfirmation(eq(newEmail), token.capture());

        // Nothing has changed yet: the old email still signs in.
        assertEquals(member.email(), jdbc.queryForObject("select email from users where id = ?", String.class, member.id()));
        assertEquals(200, login(member.email(), PASSWORD, null).statusCode());
        assertNotEquals(token.getValue(), jdbc.queryForObject(
                "select token_hash from email_change_requests where user_id = ?", String.class, member.id()), "only a hash is stored");

        Reply confirmed = post("/auth/confirm-email-change", null, Map.of("token", token.getValue()), null);
        assertEquals(200, confirmed.status(), confirmed.body());
        assertEquals(newEmail, jdbc.queryForObject("select email from users where id = ?", String.class, member.id()));
        verify(emailService, timeout(5000)).sendEmailChangedNotice(member.email());
        assertEquals(403, get("/users/me", member).status(), "every session ends with the change");
        assertEquals(200, login(newEmail, PASSWORD, null).statusCode());
        assertEquals(401, login(member.email(), PASSWORD, null).statusCode());

        assertEquals(400, post("/auth/confirm-email-change", null, Map.of("token", token.getValue()), null).status(), "a link works once");
    }

    @Test
    void aTakenAddressGetsTheSameAnswerButNoEmail() throws Exception {
        Account member = register("Would Take");
        Account owner = register("Owns Address");
        clearInvocations(emailService);

        Reply taken = post("/users/me/email-change", member, Map.of("newEmail", owner.email().toUpperCase(), "currentPassword", PASSWORD), null);
        Reply free = post("/users/me/email-change", member, Map.of("newEmail", "free_" + UUID.randomUUID() + "@audit.test", "currentPassword", PASSWORD), null);

        assertEquals(202, taken.status());
        assertEquals(taken.body(), free.body(), "the same answer either way");
        verify(emailService, after(1000).never()).sendEmailChangeConfirmation(eq(owner.email().toUpperCase()), anyString());
        verify(emailService, never()).sendEmailChangeConfirmation(eq(owner.email()), anyString());
        assertEquals(member.email(), jdbc.queryForObject("select email from users where id = ?", String.class, member.id()));
    }

    @Test
    void expiredFailedOrGuessedLinksChangeNothing() throws Exception {
        Account member = register("Expired Link");
        clearInvocations(emailService);
        String newEmail = "expiring_" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";
        assertEquals(202, post("/users/me/email-change", member, Map.of("newEmail", newEmail, "currentPassword", PASSWORD), null).status());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(emailService, timeout(5000)).sendEmailChangeConfirmation(eq(newEmail), token.capture());

        jdbc.update("update email_change_requests set expires_at = now() - interval '1 minute' where user_id = ?", member.id());
        assertEquals(400, post("/auth/confirm-email-change", null, Map.of("token", token.getValue()), null).status());
        assertEquals(400, post("/auth/confirm-email-change", null, Map.of("token", "guessed-token"), null).status());
        assertEquals(400, post("/auth/confirm-email-change", null, Map.of(), null).status());
        assertEquals(member.email(), jdbc.queryForObject("select email from users where id = ?", String.class, member.id()));

        // A mail outage: the answer is the same, the account is untouched and the request is dropped.
        Account other = register("Mail Outage");
        String outage = "outage_" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";
        doThrow(new IllegalStateException("Mailjet answered 503")).when(emailService).sendEmailChangeConfirmation(eq(outage), anyString());
        assertEquals(202, post("/users/me/email-change", other, Map.of("newEmail", outage, "currentPassword", PASSWORD), null).status());
        long rows = -1;
        for (int i = 0; i < 50 && rows != 0; i++) {
            rows = count("select count(*) from email_change_requests where user_id = ?", other.id());
            if (rows != 0) Thread.sleep(100);
        }
        assertEquals(0, rows);
        assertEquals(other.email(), jdbc.queryForObject("select email from users where id = ?", String.class, other.id()));
    }

    @Test
    void theOldUpdateEndpointNoLongerSwitchesTheEmail() throws Exception {
        Account member = register("Legacy Update");
        String newEmail = "legacy_" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";

        Reply noPassword = send("PUT", "/users/" + member.id(), member, Map.of("name", "Legacy Update", "email", newEmail), null);
        assertEquals(400, noPassword.status(), noPassword.body());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Legacy Renamed");
        body.put("email", newEmail);
        body.put("currentPassword", PASSWORD);
        Reply withPassword = send("PUT", "/users/" + member.id(), member, body, null);
        assertEquals(202, withPassword.status(), withPassword.body());
        assertEquals(member.email(), jdbc.queryForObject("select email from users where id = ?", String.class, member.id()));
        assertEquals("Legacy Renamed", jdbc.queryForObject("select name from users where id = ?", String.class, member.id()));

        // A name-only change works as before, and nobody else's account answers differently from a missing one.
        assertEquals(200, send("PUT", "/users/" + member.id(), member, Map.of("name", "Legacy Again", "email", member.email()), null).status());
        assertEquals(403, get("/users/999999999", member).status());
    }

    // ---- functional fixes ----

    @Test
    void routineFixes() throws Exception {
        Account owner = register("Routine Owner");
        Account other = register("Routine Other");

        // I-03: a category from the list; BUG-006: one routine per Idempotency-Key, even at the same moment.
        assertEquals(400, createRoutine(owner, "Bad category", "NotACategory", null).status());
        String requestKey = UUID.randomUUID().toString();
        String title = "Idempotent " + UUID.randomUUID().toString().substring(0, 6);
        List<CompletableFuture<Reply>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            calls.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return createRoutine(owner, title, "Morning", requestKey);
                } catch (Exception exception) {
                    throw new RuntimeException(exception);
                }
            }));
        }
        List<Long> ids = new ArrayList<>();
        for (CompletableFuture<Reply> call : calls) {
            Reply reply = call.get();
            assertEquals(200, reply.status(), reply.body());
            ids.add(reply.json().path("id").asLong());
        }
        assertEquals(1, ids.stream().distinct().count(), ids.toString());
        assertEquals(1, count("select count(*) from routines where user_id = ? and title = ?", owner.id(), title));
        // Without a key, two identical routines are two routines, as before.
        createRoutine(owner, "Twice", "Morning", null);
        createRoutine(owner, "Twice", "Morning", null);
        assertEquals(2, count("select count(*) from routines where user_id = ? and title = 'Twice'", owner.id()));

        long routine = ids.get(0);
        // A routine keeps a category no longer on the list when only other fields change.
        jdbc.update("update routines set category = 'Legacy' where id = ?", routine);
        String boundary = "----update" + UUID.randomUUID();
        String form = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"title\"\r\n\r\nRenamed\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"description\"\r\n\r\nx\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"category\"\r\n\r\nLegacy\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"durationMinutes\"\r\n\r\n30\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"isPublic\"\r\n\r\ntrue\r\n"
                + "--" + boundary + "--\r\n";
        HttpResponse<String> updated = http.send(HttpRequest.newBuilder(uri("/routines/" + routine))
                .header("Authorization", "Bearer " + owner.token())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .PUT(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, updated.statusCode(), updated.body());

        // BUG-007: a rating outside 1-5 is a 400 with a reason, not a 500.
        Reply rating = post("/routine-ratings/" + routine, other, Map.of("value", 9), null);
        assertEquals(400, rating.status(), rating.body());
        assertEquals("Rating must be between 1 and 5", rating.message());
        assertEquals(200, post("/routine-ratings/" + routine, other, Map.of("value", 4), null).status());

        // BUG-017: someone else's routine cannot be started, and is "not found" like everywhere else.
        Reply start = post("/routine-runs/" + routine + "/start", other, null, null);
        assertEquals(404, start.status(), start.body());
        assertEquals("Routine not found", start.message());

        // BUG-003: lists say how many activities each routine has.
        JsonNode mine = get("/routines", owner).json();
        mine.forEach(item -> assertTrue(item.has("habitCount"), item.toString()));
        JsonNode builtIn = get("/routines/built-in", null).json();
        assertTrue(builtIn.size() > 0);
        JsonNode first = builtIn.get(0);
        int listed = get("/routines/" + first.path("id").asLong() + "/routine-habits", null).json().size();
        assertEquals(listed, first.path("habitCount").asInt(), first.toString());
    }

    @Test
    void topRoutinesNameTheAuthorAndSayWhenARoutineIsTheSites() throws Exception {
        Account fan = register("Top Fan");
        JsonNode builtIn = get("/routines/built-in", null).json();
        JsonNode chosen = builtIn.get(0);
        assertEquals(200, post("/liked-routines/" + chosen.path("id").asLong(), fan, null, null).status());

        JsonNode top = get("/top-routines?period=week&sort=overall&category=all&time=all", null).json();
        JsonNode listed = null;
        for (JsonNode item : top) {
            if (item.path("id").asLong() == chosen.path("id").asLong()) {
                listed = item;
            }
        }
        if (listed != null) {
            assertTrue(listed.path("builtIn").asBoolean(), listed.toString());
            // BUG-005: the same author name as Explore and the routine page, not the site's account.
            assertEquals(chosen.path("authorName").asString(), listed.path("authorName").asString());
            String owner = jdbc.queryForObject("select u.name from routines r join users u on u.id = r.user_id where r.id = ?",
                    String.class, chosen.path("id").asLong());
            if (!owner.equals(chosen.path("authorName").asString())) {
                assertNotEquals(owner, listed.path("authorName").asString());
            }
        }
        for (JsonNode item : top) {
            assertTrue(item.has("builtIn"), item.toString());
        }
    }

    @Test
    void accountFixes() throws Exception {
        // BUG-011: the sign-up name has the profile's 60-character limit.
        Reply tooLong = post("/auth/register", null, Map.of("name", "N".repeat(61),
                "email", "long_" + UUID.randomUUID() + "@audit.test", "password", PASSWORD), null);
        assertEquals(400, tooLong.status());
        assertEquals("name", tooLong.json().path("field").asString());
        assertEquals(200, post("/auth/register", null, Map.of("name", "N".repeat(60),
                "email", "sixty_" + UUID.randomUUID() + "@audit.test", "password", PASSWORD), null).status());

        // BUG-020: spaces and capitals around the email still sign in.
        Account member = register("Spaced Email");
        assertEquals(200, login("  " + member.email().toUpperCase() + "  ", PASSWORD, null).statusCode());

        // BUG-008: an account with content is not deleted and says why; one without content is.
        Account keeper = register("Has Content");
        assertEquals(200, createRoutine(keeper, "Keeps me", "Morning", null).status());
        Reply refused = send("DELETE", "/users/" + keeper.id(), keeper, null, null);
        assertEquals(409, refused.status(), refused.body());
        assertTrue(refused.message().contains("cannot be deleted"), refused.body());
        assertEquals(1, count("select count(*) from users where id = ?", keeper.id()));
        Account empty = register("No Content");
        assertEquals(204, send("DELETE", "/users/" + empty.id(), empty, null, null).status());

        // BUG-018: a refusal says why (here an administrator banning themselves).
        Reply ban = send("PUT", "/admin-api/users/" + admin.id() + "/ban", admin, null, null);
        assertEquals(409, ban.status());
        assertEquals("You cannot ban yourself", ban.message());

        // BUG-019: a malformed date is explained without the parser's words.
        Reply badDate = get("/calendar-events?from=bad&to=2026-12-01", member);
        assertEquals(400, badDate.status());
        assertTrue(badDate.message().startsWith("Use a date like"), badDate.body());

        // SEC-05: a new photo address must be https; one already on the account may stay.
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("name", "Spaced Email");
        profile.put("avatarUrl", "http://example.com/a.png");
        assertEquals(400, send("PUT", "/users/me", member, profile, null).status());
        jdbc.update("update users set avatar_url = 'http://example.com/old.png' where id = ?", member.id());
        profile.put("avatarUrl", "http://example.com/old.png");
        assertEquals(200, send("PUT", "/users/me", member, profile, null).status());
        profile.put("avatarUrl", "https://example.com/new.png");
        assertEquals(200, send("PUT", "/users/me", member, profile, null).status());
    }

    // ---- BUG-010: today's earnings and administrators' Points apart ----

    @Test
    void todaysEarningsLeaveOutAdministratorsPoints() throws Exception {
        Account member = member("Today Points");
        assertEquals(200, post("/admin-api/rewards/users/" + member.id() + "/grants", admin,
                grant("POINTS", 900, "Remediation check of today's points"), key()).status());

        JsonNode me = get("/rewards/me", member).json();
        assertEquals(10, me.path("todayPoints").asInt(), "the check-in only: " + me);
        assertEquals(900, me.path("todayAdminPoints").asInt(), me.toString());
        assertEquals(0, me.path("todayPointsSpent").asInt());
        assertEquals(910, me.path("pointsBalance").asInt(), "balances are unchanged");
    }

    // ---- SEC-08: AI-backed requests per member ----

    @Test
    void theAssistantIsLimitedPerMember() throws Exception {
        Account member = register("Assistant Limit");
        int refusedAt = -1;
        for (int i = 1; i <= 31; i++) {
            Reply reply = post("/assistant/parse", member, Map.of("text", "I wake up at 7 and run for 20 minutes"), null);
            if (reply.status() == 429) {
                refusedAt = i;
                break;
            }
            assertEquals(200, reply.status(), reply.body());
        }
        assertEquals(31, refusedAt, "30 per minute");
        assertEquals(200, post("/assistant/parse", register("Assistant Other"), Map.of("text", "I read at 9"), null).status());
    }

}
