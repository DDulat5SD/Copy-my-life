package com.copymylife.copymylife.feature;

import com.copymylife.copymylife.service.EmailService;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared by the Admin Rewards Management tests: disposable members and administrators registered
 * through the API, signed requests, db/manual/rewards_admin.sql applied to the test database, and
 * the read-only checks of rewards_verify.sql and rewards_admin_verify.sql run against it. The test
 * database is shared with other test classes (some of which set balances directly), so the
 * per-member checks look only at this class's members.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AdminRewardsTestSupport {

    static final String PASSWORD = "Audit#12345";
    static final Path MANUAL = Path.of("db", "manual");

    final HttpClient http = HttpClient.newHttpClient();
    final ObjectMapper json = new ObjectMapper();
    final List<Long> mine = new ArrayList<>();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    // Subclasses may stub or verify it (WebsiteRemediationRegressionTest).
    @MockitoBean
    EmailService emailService;

    record Account(long id, String token, String email) {
    }

    record Reply(int status, String body) {
        JsonNode json() {
            return new ObjectMapper().readTree(body);
        }

        String message() {
            return json().path("message").asString();
        }
    }

    void refuseNonTestDatabase() {
        assertTrue(jdbc.queryForObject("select current_database()", String.class).endsWith("_test"),
                "Refusing to run outside a *_test database");
    }

    // The migration as it would run on production: after Hibernate created the schema, twice.
    void applyAdminMigration() throws Exception {
        String script = Files.readString(MANUAL.resolve("rewards_admin.sql"));
        jdbc.execute(script);
        jdbc.execute(script);
    }

    Account register(String name) throws Exception {
        String email = "adminrw_" + UUID.randomUUID().toString().substring(0, 12) + "@audit.test";
        HttpResponse<String> reply = http.send(HttpRequest.newBuilder(uri("/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                        Map.of("name", name, "email", email, "password", PASSWORD))))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, reply.statusCode(), reply.body());
        JsonNode node = json.readTree(reply.body());
        Account account = new Account(node.path("user").path("id").asLong(), node.path("token").asString(), email);
        mine.add(account.id());
        return account;
    }

    Account admin(String name) throws Exception {
        Account account = register(name);
        jdbc.update("update users set role = 'ADMIN' where id = ?", account.id());
        return account;
    }

    // A member with a Rewards account (made by their first check-in: +10 Points).
    Account member(String name) throws Exception {
        Account account = register(name);
        assertEquals(200, send("POST", "/rewards/check-in", account, null, null).status());
        return account;
    }

    Reply get(String path, Account who) throws Exception {
        return send("GET", path, who, null, null);
    }

    Reply post(String path, Account who, Object body, String key) throws Exception {
        return send("POST", path, who, body, key);
    }

    Reply send(String method, String path, Account who, Object body, String key) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).header("X-Time-Zone", "UTC");
        if (body instanceof String raw) {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(raw, StandardCharsets.UTF_8));
        } else if (body != null) {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        if (who != null) {
            builder.header("Authorization", "Bearer " + who.token());
        }
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    static String key() {
        return UUID.randomUUID().toString();
    }

    static Map<String, Object> grant(String kind, Object amount, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", kind);
        body.put("amount", amount);
        body.put("reason", reason);
        return body;
    }

    static Map<String, Object> gift(String code, String reason, boolean override) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("itemCode", code);
        body.put("reason", reason);
        body.put("overrideLevel", override);
        return body;
    }

    long points(Account who) {
        return jdbc.queryForObject("select points_balance from reward_accounts where user_id = ?", Long.class, who.id());
    }

    long xp(Account who) {
        return jdbc.queryForObject("select xp_total from reward_accounts where user_id = ?", Long.class, who.id());
    }

    int freezes(Account who) {
        return jdbc.queryForObject("select freeze_count from reward_accounts where user_id = ?", Integer.class, who.id());
    }

    long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    long adminRows(Account who) {
        return count("select count(*) from reward_transactions where user_id = ? and type like 'ADMIN_%'", who.id());
    }

    long auditRows() {
        return count("select count(*) from admin_reward_actions");
    }

    // Each check of a verify script (-- B1. ... SELECT ...;) that returns rows for this class's
    // members (or, for the D checks, any rows at all), with what it returned.
    Map<String, List<Map<String, Object>>> violations(String file, String prefix) throws Exception {
        String sql = Files.readString(MANUAL.resolve(file));
        Matcher check = Pattern.compile("(?ms)^-- (" + prefix + "\\d)\\..*?^(SELECT .*?);").matcher(sql);
        Map<String, List<Map<String, Object>>> problems = new LinkedHashMap<>();
        Set<Long> members = Set.copyOf(mine);
        while (check.find()) {
            String name = check.group(1);
            if (name.equals("B7") || name.equals("D4")) {
                continue;   // activity listings, not checks
            }
            List<Map<String, Object>> rows = jdbc.queryForList(check.group(2)).stream()
                    .filter(row -> !row.containsKey("user_id") || members.contains(((Number) row.get("user_id")).longValue()))
                    .toList();
            if (!rows.isEmpty()) {
                problems.put(name, rows);
            }
        }
        return problems;
    }

    // ---- browser ----

    static boolean nodeAvailable() {
        try {
            return new ProcessBuilder("node", "--version").redirectErrorStream(true).start().waitFor() == 0;
        } catch (Exception exception) {
            return false;
        }
    }

    static String findChrome() {
        List<String> candidates = new ArrayList<>();
        if (System.getenv("CHROME_BIN") != null) {
            candidates.add(System.getenv("CHROME_BIN"));
        }
        candidates.add("C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe");
        candidates.add("C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe");
        candidates.add("/usr/bin/google-chrome");
        candidates.add("/usr/bin/chromium");
        candidates.add("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome");
        return candidates.stream().filter(path -> new File(path).isFile()).findFirst().orElse(null);
    }

    static String readQuietly(Path path) {
        try {
            return Files.readString(path);
        } catch (Exception exception) {
            return "(no output)";
        }
    }
}
