package com.copymylife.copymylife.feature;

import com.copymylife.copymylife.service.EmailService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sign-up onboarding (goals, then interests, profession and bio), the preset options in Edit
 * profile, and the home page Create routine card. The setup saves through the existing
 * PUT /users/me without clearing name, username or photo; Skip and older accounts are left alone.
 * Needs TEST_DB_URL (a local *_test database); the browser part also needs node and Chrome.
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
                "app.upload-dir=target/test-uploads"
        }
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OnboardingProfileHomeRegressionTest {

    private static final String PASSWORD = "Audit#12345";
    private static final String AVATAR = "https://example.com/keeper.png";

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private EmailService emailService;

    private record Account(long id, String email, String token) {
    }

    private JsonNode browser;
    private final Map<String, Object> fixtures = new LinkedHashMap<>();
    private String keeperUsername;

    // ---- the new pages are served to everyone; the page itself asks for a token ----

    @Test
    void newPagesAreServedWithoutSigningIn() throws Exception {
        for (String path : List.of("/onboarding.html", "/onboarding.css", "/profile-options.js")) {
            HttpResponse<String> response = get(path, null);
            assertEquals(200, response.statusCode(), path);
        }
        assertTrue(get("/onboarding.html", null).body().contains("Welcome to CopyMyLife"));
    }

    // ---- Sign Up -> two steps -> profile ----

    @Test
    void signUpOpensTheSetupAndStepOneOffersTheGoals() {
        JsonNode arrived = page("arrived");
        assertEquals("/onboarding.html", arrived.path("path").asString(), arrived.toString());
        assertTrue(arrived.path("hasToken").asBoolean(), arrived.toString());
        assertTrue(arrived.path("step1").asBoolean() && !arrived.path("step2").asBoolean(), arrived.toString());
        assertEquals("Welcome to CopyMyLife", arrived.path("heading").asString());
        assertEquals("Step 1 of 2", arrived.path("progress").asString());
        assertEquals("[\"Be more productive\",\"Get healthier\",\"Study better\",\"Sleep earlier\",\"Feel less stressed\","
                + "\"Build discipline\",\"Improve focus\",\"Exercise regularly\",\"Read more books\",\"Manage time better\"]",
                arrived.path("presets").toString());

        assertTrue(page("keyboardOn").toString().contains("Get healthier"), "Space selects a focused card");
        JsonNode step1 = page("step1");
        assertEquals("[\"Be more productive\",\"Sleep earlier\"]", step1.path("goals").toString(),
                "a second Space releases it, and a typed preset only selects the preset: " + step1);
        assertEquals("[\"Run a 5K\"]", step1.path("customGoals").toString(), "own goals are trimmed and kept once: " + step1);
    }

    @Test
    void stepTwoKeepsEverySelectionGoingBackAndForth() {
        JsonNode step2 = page("step2");
        assertTrue(step2.path("step2").asBoolean() && !step2.path("step1").asBoolean(), step2.toString());
        assertEquals("Step 2 of 2", step2.path("progress").asString());
        assertEquals("Personalize", step2.path("current").asString());
        assertEquals("personalizeHeading", step2.path("focused").asString(), "focus moves to the new step");
        assertEquals("#personalize", step2.path("hash").asString());

        JsonNode filled = page("step2Filled");
        assertEquals("[\"Fitness\",\"Reading\"]", filled.path("interests").toString(), filled.toString());
        assertEquals("[\"Photography\"]", filled.path("customInterests").toString(), "Enter adds an own interest: " + filled);
        assertEquals("[\"Student\",\"Developer\"]", filled.path("professions").toString());
        assertEquals("[\"Nurse\"]", filled.path("customProfessions").toString());

        for (String name : List.of("back", "browserBack")) {
            JsonNode back = page(name);
            assertTrue(back.path("step1").asBoolean(), name + " " + back);
            assertEquals("[\"Be more productive\",\"Sleep earlier\"]", back.path("goals").toString(), name + " " + back);
            assertEquals("[\"Run a 5K\"]", back.path("customGoals").toString(), name + " " + back);
        }
        JsonNode forward = page("browserForward");
        assertTrue(forward.path("step2").asBoolean(), forward.toString());
        assertEquals("[\"Fitness\",\"Reading\"]", forward.path("interests").toString(), forward.toString());
        assertEquals("[\"Nurse\"]", forward.path("customProfessions").toString(), forward.toString());
    }

    @Test
    void finishingSavesAllFourFieldsOnceAndShowsThemOnTheProfile() throws Exception {
        JsonNode finished = page("finished");
        assertEquals("/profile.html", finished.path("path").asString(), finished.toString());
        assertEquals(1, finished.path("puts").asInt(), "two quick presses save once: " + finished);

        for (String name : List.of("finished", "reloaded")) {
            JsonNode view = page(name);
            assertEquals("Onboarding Ada", view.path("name").asString(), name + " " + view);
            assertEquals("Student, Developer, Nurse", view.path("profession").asString(), name + " " + view);
            assertEquals("I like early mornings.", view.path("bio").asString(), name + " " + view);
            assertEquals("Fitness, Reading, Photography", view.path("interests").asString(), name + " " + view);
            assertEquals("Be more productive, Sleep earlier, Run a 5K", view.path("goals").asString(), name + " " + view);
        }
    }

    @Test
    void editProfileOffersTheSamePresetsAndKeepsEverythingElse() throws Exception {
        JsonNode opened = page("editOpened");
        assertEquals("[\"Student\",\"Developer\"]", opened.path("professionChips").toString(), opened.toString());
        assertEquals("[\"Fitness\",\"Reading\"]", opened.path("interestChips").toString(), opened.toString());
        assertEquals("[\"Be more productive\",\"Sleep earlier\"]", opened.path("goalChips").toString(), opened.toString());
        assertEquals(32, opened.path("chipCount").asInt(), "10 professions, 12 interests, 10 goals: " + opened);
        assertEquals("I like early mornings.", opened.path("bio").asString(), "the real saved values are loaded: " + opened);

        JsonNode changed = page("editChanged");
        assertEquals("Fitness, Reading, Photography, Learning", changed.path("interests").asString(), changed.toString());
        assertEquals("Be more productive, Run a 5K", changed.path("goals").asString(), changed.toString());
        assertEquals("Student, Developer, Night nurse, Teacher", changed.path("profession").asString(), changed.toString());
        assertEquals("[\"Student\",\"Developer\",\"Teacher\"]", changed.path("professionChips").toString(), changed.toString());

        for (String name : List.of("editSaved", "editReloaded")) {
            JsonNode view = page(name);
            assertFalse(view.path("modalOpen").asBoolean(), name + " " + view);
            assertEquals("Onboarding Ada", view.path("name").asString(), name + " " + view);
            assertEquals("Student, Developer, Night nurse, Teacher", view.path("profession").asString(), name + " " + view);
            assertEquals("I like early mornings.", view.path("bio").asString(), name + " " + view);
            assertEquals("Fitness, Reading, Photography, Learning", view.path("interests").asString(), name + " " + view);
            assertEquals("Be more productive, Run a 5K", view.path("goals").asString(), name + " " + view);
        }

        // Signing in again reads the same profile from the database.
        JsonNode me = me(login((String) fixtures.get("newEmail")));
        assertEquals("Onboarding Ada", me.path("name").asString());
        assertEquals("Student, Developer, Night nurse, Teacher", me.path("profession").asString());
        assertEquals("Be more productive, Run a 5K", me.path("goals").asString());
    }

    @Test
    void theSetupStartsFromAnExistingProfileAndClearsNothing() throws Exception {
        JsonNode loaded = page("keeperLoaded");
        assertEquals("[\"Get healthier\"]", loaded.path("goals").toString(), loaded.toString());
        assertEquals("[\"Swim twice a week\"]", loaded.path("customGoals").toString(), loaded.toString());
        assertEquals("Existing bio", loaded.path("bio").asString(), loaded.toString());
        assertEquals("[\"Chess\"]", page("keeperStep2").path("customInterests").toString());
        assertEquals("/profile.html", page("keeperFinished").path("path").asString());

        JsonNode me = me((String) fixtures.get("keeperToken"));
        assertEquals("Keeper Kim", me.path("name").asString());
        assertEquals(keeperUsername, me.path("username").asString());
        assertEquals(AVATAR, me.path("avatarUrl").asString());
        assertEquals("Get healthier, Swim twice a week, Study better", me.path("goals").asString());
        assertEquals("Chess", me.path("interests").asString());
        assertEquals("Existing bio", me.path("bio").asString());
        assertTrue(me.path("profession").isNull(), me.toString());
    }

    @Test
    void skipKeepsTheNewAccountAndSavesNothing() throws Exception {
        JsonNode skipped = page("skipped");
        assertEquals("/main.html", skipped.path("path").asString(), skipped.toString());
        assertTrue(skipped.path("hasToken").asBoolean(), skipped.toString());
        assertEquals(0, skipped.path("puts").asInt(), skipped.toString());

        JsonNode me = me((String) fixtures.get("skipToken"));
        assertEquals("Skipper", me.path("name").asString());
        assertTrue(me.path("goals").isNull() && me.path("interests").isNull(), me.toString());
    }

    @Test
    void ownEntriesStopAtTheServerLimit() {
        JsonNode limit = page("limit");
        assertTrue(limit.path("joined").asInt() <= 500, limit.toString());
        assertEquals(8, limit.path("chips").asInt(), limit.toString());
        assertTrue(limit.path("error").asString().contains("500"), limit.toString());
        assertTrue(limit.path("kept").asBoolean(), "the refused text stays in the box: " + limit);
    }

    // ---- home page ----

    @Test
    void homeShowsCreateCardThenThreeBuiltInRoutines() {
        JsonNode home = page("home");
        assertEquals(4, home.path("count").asInt(), home.toString());
        assertTrue(home.path("firstIsCreate").asBoolean(), home.toString());
        assertEquals("Create your own routine", home.path("createTitle").asString());
        assertEquals("Create routine", home.path("createText").asString());
        assertEquals("profile.html#create-routine", home.path("createHref").asString());

        assertEquals(3, home.path("views").size(), home.toString());
        for (JsonNode view : home.path("views")) {
            assertTrue(view.path("href").asString().matches("routine\\.html\\?id=\\d+"), view.toString());
            assertTrue(view.path("tagsShown").asBoolean(), view.toString());
            assertEquals(2, view.path("tags").size(), view.toString());
            assertTrue(view.path("image").asBoolean(), view.toString());
        }
        for (JsonNode view : home.path("views")) {
            long id = Long.parseLong(view.path("href").asString().replaceAll("\\D", ""));
            assertEquals(Boolean.TRUE, jdbc.queryForObject("select built_in from routines where id = ?", Boolean.class, id),
                    "the cards link real built-in routines: " + view);
        }

        JsonNode view = page("viewRoutine");
        assertEquals("/routine.html", view.path("path").asString(), view.toString());
        assertTrue(view.path("mentionsName").asBoolean(), view.toString());
    }

    @Test
    void createRoutineOpensTheExistingFormFromTheHomePageAndFooter() {
        JsonNode create = page("homeCreate");
        assertEquals("/profile.html", create.path("path").asString(), create.toString());
        assertEquals("#create-routine", create.path("hash").asString(), create.toString());
        assertTrue(create.path("modal").asBoolean(), create.toString());
        assertTrue(create.path("myRoutines").asBoolean(), create.toString());
        assertTrue(page("footerCreate").path("modal").asBoolean(), page("footerCreate").toString());
    }

    @Test
    void aVisitorSignsInFirstAndThenLandsOnTheForm() {
        JsonNode guest = page("guest");
        assertEquals("/login.html", guest.path("path").asString(), guest.toString());
        assertEquals("?next=profile.html%23create-routine", guest.path("search").asString(), guest.toString());

        JsonNode signedIn = page("guestSignedIn");
        assertEquals("/profile.html", signedIn.path("path").asString(), signedIn.toString());
        assertEquals("#create-routine", signedIn.path("hash").asString(), signedIn.toString());
        assertTrue(signedIn.path("modal").asBoolean(), signedIn.toString());

        JsonNode next = page("nextChecks");
        assertEquals("profile.html#create-routine", next.path("profile.html#create-routine").asString(), next.toString());
        for (String unsafe : List.of("https://evil.test/x.html", "//evil.test/a.html", "javascript:alert(1)",
                "../admin.html", "profile.html?x=1")) {
            assertEquals("main.html", next.path(unsafe).asString(), unsafe + " " + next);
        }
        assertEquals("/main.html", page("plainSignIn").path("path").asString(), "existing accounts are not sent to the setup");
    }

    @Test
    void pagesFitPhonesTabletsAndDesktops() {
        JsonNode layouts = page("layouts");
        assertEquals(11, layouts.size(), layouts.toString());
        layouts.properties().forEach(entry -> {
            assertTrue(entry.getValue().path("overflow").asInt() <= 0, entry.getKey() + " " + entry.getValue());
            assertTrue(entry.getValue().path("inside").asBoolean(), entry.getKey() + " " + entry.getValue());
            if (entry.getKey().startsWith("home_")) {
                assertTrue(entry.getValue().path("sameRow").asBoolean(),
                        "Create routine sits next to the first routine: " + entry);
            }
        });
        assertEquals(0, page("errors").size(), browser.toString());
        assertEquals(0, page("dialogs").size(), browser.toString());
    }

    @BeforeAll
    void createContent() throws Exception {
        assertTrue(jdbc.queryForObject("select current_database()", String.class).endsWith("_test"),
                "Refusing to run outside a *_test database");

        String chrome = findChrome();
        if (chrome == null || !nodeAvailable()) {
            return;
        }

        Account keeper = register("Keeper Kim");
        keeperUsername = "keeper_" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("name", "Keeper Kim");
        existing.put("username", keeperUsername);
        existing.put("profession", null);
        existing.put("bio", "Existing bio");
        existing.put("interests", "Chess");
        existing.put("goals", "Get healthier, Swim twice a week");
        existing.put("avatarUrl", AVATAR);
        HttpResponse<String> saved = http.send(HttpRequest.newBuilder(uri("/users/me"))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + keeper.token())
                .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(existing)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, saved.statusCode(), saved.body());

        fixtures.put("base", "http://127.0.0.1:" + port);
        fixtures.put("password", PASSWORD);
        fixtures.put("newEmail", "onboard_" + UUID.randomUUID().toString().substring(0, 10) + "@audit.test");
        fixtures.put("keeperEmail", keeper.email());
        fixtures.put("keeperToken", keeper.token());
        fixtures.put("skipToken", register("Skipper").token());
        fixtures.put("layoutToken", register("Layout").token());

        Path dir = Files.createTempDirectory("onboarding-browser");
        Files.writeString(dir.resolve("fixtures.json"), json.writeValueAsString(fixtures));
        Process process = new ProcessBuilder(
                "node", "src/test/e2e/onboarding-profile-home-check.mjs", chrome,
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

    private JsonNode page(String name) {
        Assumptions.assumeTrue(browser != null, "Chrome or node not found");
        return browser.path(name);
    }

    // ---- helpers ----

    private JsonNode me(String token) throws Exception {
        HttpResponse<String> response = get("/users/me", token);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }

    private String login(String email) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("token").asString();
    }

    private Account register(String name) throws Exception {
        String email = "onboard_" + UUID.randomUUID().toString().substring(0, 12) + "@audit.test";
        Map<String, String> body = Map.of("name", name, "email", email, "password", PASSWORD);
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        JsonNode node = json.readTree(response.body());
        return new Account(node.path("user").path("id").asLong(), email, node.path("token").asString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
