package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Admin Rewards Management with Rewards on but manual grants switched off (the default): the
 * analytics, search and audit log still answer; every grant, gift and correction is refused and
 * writes nothing; the Admin Panel shows the controls disabled with the reason.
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
                // A small pool: this context stays cached for the rest of the suite.
                "spring.datasource.hikari.maximum-pool-size=3",
                "app.rewards.enabled=true"
        }
)
class AdminRewardsGrantsOffRegressionTest extends AdminRewardsTestSupport {

    private Account admin;
    private Account member;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        applyAdminMigration();
        admin = admin("Read-only Admin");
        member = member("Untouched Member");
    }

    @Test
    void grantsAreOffByDefaultAndEveryChangeIsRefused() throws Exception {
        JsonNode config = get("/admin-api/rewards/config", admin).json();
        assertTrue(config.path("rewardsEnabled").asBoolean());
        assertFalse(config.path("grantsEnabled").asBoolean(), "app.rewards.admin.grants.enabled defaults to false");

        long audit = auditRows();
        Reply grant = post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("POINTS", 100, "Contest reward"), key());
        assertEquals(409, grant.status());
        assertTrue(grant.message().contains("switched off"), grant.body());
        assertEquals(409, post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("XP", 100, "Contest reward"), key()).status());
        assertEquals(409, post("/admin-api/rewards/users/" + member.id() + "/gifts", admin, gift("STREAK_FREEZE", "Contest reward", false), key()).status());
        assertEquals(409, post("/admin-api/rewards/actions/1/corrections", admin, Map.of("reason", "Mistaken grant"), key()).status());

        assertEquals(10, points(member));
        assertEquals(0, freezes(member));
        assertEquals(0, adminRows(member));
        assertEquals(audit, auditRows());
    }

    @Test
    void readingStillWorks() throws Exception {
        assertEquals(200, get("/admin-api/rewards/overview", admin).status());
        assertEquals(200, get("/admin-api/rewards/users?q=" + member.email(), admin).status());
        JsonNode detail = get("/admin-api/rewards/users/" + member.id(), admin).json();
        assertEquals(10, detail.path("account").path("points").asLong());
        assertEquals(200, get("/admin-api/rewards/transactions?userId=" + member.id(), admin).status());
        assertEquals(200, get("/admin-api/rewards/actions", admin).status());
        assertEquals(403, get("/admin-api/rewards/overview", member).status());
    }

    @Test
    void theAdminPanelShowsTheControlsDisabled() throws Exception {
        String chrome = findChrome();
        Assumptions.assumeTrue(chrome != null && nodeAvailable(), "Chrome or node not found");
        Map<String, Object> fixtures = new LinkedHashMap<>();
        fixtures.put("base", "http://127.0.0.1:" + port);
        fixtures.put("mode", "off");
        fixtures.put("adminToken", admin.token());
        fixtures.put("memberId", member.id());
        fixtures.put("memberEmail", member.email());
        Path dir = Files.createTempDirectory("admin-rewards-off-browser");
        Files.writeString(dir.resolve("fixtures.json"), json.writeValueAsString(fixtures));
        Process process = new ProcessBuilder(
                "node", "src/test/e2e/admin-rewards-check.mjs", chrome,
                dir.resolve("fixtures.json").toString(), dir.resolve("results.json").toString()
        ).redirectErrorStream(true).redirectOutput(dir.resolve("node.log").toFile()).start();
        if (!process.waitFor(3, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new AssertionError("Browser check timed out: " + readQuietly(dir.resolve("node.log")));
        }
        assertEquals(0, process.exitValue(), () -> readQuietly(dir.resolve("node.log")));
        JsonNode results = json.readTree(Files.readString(dir.resolve("results.json")));

        JsonNode off = results.path("off");
        assertTrue(off.path("banner").asBoolean(), off.toString());
        assertTrue(off.path("grantDisabled").asBoolean() && off.path("xpDisabled").asBoolean() && off.path("giftDisabled").asBoolean(),
                off.toString());
        assertTrue(off.path("why").asString().contains("switched off"), off.toString());
        assertEquals(0, off.path("correctButtons").asInt(), off.toString());
        assertTrue(off.path("overflow").asInt() <= 1, off.toString());
        assertEquals(0, results.path("errors").size(), results.path("errors").toString());
    }
}
