package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Admin Rewards Management needs both switches: with app.rewards.admin.grants.enabled on but
 * Rewards itself off, every grant, gift and correction is still refused and nothing is written.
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
                "app.rewards.enabled=false",
                "app.rewards.admin.grants.enabled=true"
        }
)
class AdminRewardsSwitchedOffRegressionTest extends AdminRewardsTestSupport {

    private Account admin;
    private Account member;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        applyAdminMigration();
        admin = admin("Rewards-off Admin");
        member = register("Rewards-off Member");
    }

    @Test
    void withRewardsOffNothingCanBeGranted() throws Exception {
        JsonNode config = get("/admin-api/rewards/config", admin).json();
        assertFalse(config.path("rewardsEnabled").asBoolean());
        assertFalse(config.path("grantsEnabled").asBoolean(), "grants count as on only while Rewards is on too");

        long audit = auditRows();
        Reply grant = post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("POINTS", 10, "Contest reward"), key());
        assertEquals(409, grant.status());
        assertTrue(grant.message().contains("Rewards are switched off"), grant.body());
        assertEquals(409, post("/admin-api/rewards/users/" + member.id() + "/gifts", admin, gift("NEON_FRAME", "Contest reward", true), key()).status());
        assertEquals(409, post("/admin-api/rewards/actions/1/corrections", admin, Map.of("reason", "Mistaken grant"), key()).status());
        assertEquals(0, count("select count(*) from reward_transactions where user_id = ?", member.id()));
        assertEquals(audit, auditRows());
        assertEquals(200, get("/admin-api/rewards/overview", admin).status(), "analytics stay readable");
    }
}
