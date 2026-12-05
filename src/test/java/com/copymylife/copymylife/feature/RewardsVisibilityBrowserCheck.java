package com.copymylife.copymylife.feature;

import com.copymylife.copymylife.service.EmailService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared by RewardsHiddenWhenOffRegressionTest and RewardsShownWhenOnRegressionTest: three new
 * members, then rewards-visibility-check.mjs in headless Chrome against this application, whose
 * app.rewards.enabled the subclass sets. With Rewards on, the owner holds Aurora (bought with
 * Points given for the test); the other member owns nothing.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class RewardsVisibilityBrowserCheck {

    static final List<String> FREE_THEMES = List.of("original", "autumn", "dark");
    // Profile's menu as it was before Rewards, in its order.
    static final List<String> MENU_WITHOUT_REWARDS = List.of("calendarNav", "myRoutinesNav", "myHabitsNav", "progressNav",
            "aiAssistantNav", "friendsNav", "creatorStatsNav", "todoListsNav", "postsNav", "settingsNav");

    private static final String PASSWORD = "Audit#12345";

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    private EmailService emailService;

    private record Account(long id, String token) {
    }

    private JsonNode browser;

    abstract boolean rewardsOn();

    @BeforeAll
    void openProfileInABrowser() throws Exception {
        assertTrue(jdbc.queryForObject("select current_database()", String.class).endsWith("_test"),
                "Refusing to run outside a *_test database");

        Account owner = register("Visibility Owner");
        Account other = register("Visibility Other");
        Account leaving = register("Visibility Leaving");
        if (rewardsOn()) {
            assertEquals(200, send("POST", "/rewards/check-in", owner, null));
            jdbc.update("update reward_accounts set xp_total = 2500, points_balance = 1500 where user_id = ?", owner.id());
            assertEquals(200, send("POST", "/rewards/shop/AURORA_THEME/purchase", owner, UUID.randomUUID().toString()));
        }

        String chrome = findChrome();
        if (chrome == null || !nodeAvailable()) {
            return;
        }
        Map<String, Object> fixtures = new LinkedHashMap<>();
        fixtures.put("base", "http://127.0.0.1:" + port);
        fixtures.put("mode", rewardsOn() ? "on" : "off");
        fixtures.put("ownerToken", owner.token());
        fixtures.put("otherToken", other.token());
        fixtures.put("leavingToken", leaving.token());

        Path dir = Files.createTempDirectory("rewards-visibility-browser");
        Files.writeString(dir.resolve("fixtures.json"), json.writeValueAsString(fixtures));
        Process process = new ProcessBuilder(
                "node", "src/test/e2e/rewards-visibility-check.mjs", chrome,
                dir.resolve("fixtures.json").toString(), dir.resolve("results.json").toString()
        ).redirectErrorStream(true).redirectOutput(dir.resolve("node.log").toFile()).start();
        if (!process.waitFor(6, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new AssertionError("Browser check timed out: " + readQuietly(dir.resolve("node.log")));
        }
        assertEquals(0, process.exitValue(), () -> readQuietly(dir.resolve("node.log")));
        browser = json.readTree(Files.readString(dir.resolve("results.json")));
    }

    JsonNode page(String name) {
        Assumptions.assumeTrue(browser != null, "Chrome or node not found");
        return browser.path(name);
    }

    static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asString()));
        return values;
    }

    // Each Profile load asks for the inventory at most once and is never refused.
    static void requestsAreQuiet(JsonNode view) {
        assertTrue(view.path("inventoryGets").asInt() <= 1, view.path("rewardsCalls").toString());
        assertEquals(List.of(), strings(view.path("refused")), view.toString());
    }

    // ---- helpers ----

    private Account register(String name) throws Exception {
        String email = "visibility_" + UUID.randomUUID().toString().substring(0, 12) + "@audit.test";
        HttpResponse<String> reply = http.send(HttpRequest.newBuilder(uri("/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(
                        Map.of("name", name, "email", email, "password", PASSWORD))))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, reply.statusCode(), reply.body());
        JsonNode node = json.readTree(reply.body());
        return new Account(node.path("user").path("id").asLong(), node.path("token").asString());
    }

    private int send(String method, String path, Account account, String idempotencyKey) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Authorization", "Bearer " + account.token())
                .header("X-Time-Zone", "UTC")
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private static String readQuietly(Path path) {
        try {
            return Files.readString(path);
        } catch (Exception exception) {
            return "(no output)";
        }
    }

    private static boolean nodeAvailable() {
        try {
            return new ProcessBuilder("node", "--version").redirectErrorStream(true).start().waitFor() == 0;
        } catch (Exception exception) {
            return false;
        }
    }

    private static String findChrome() {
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
}
