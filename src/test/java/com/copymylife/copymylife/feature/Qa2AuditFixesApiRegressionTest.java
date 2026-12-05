package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * QA2-011 against the real application: a request that leaves out a required parameter is answered
 * with a message that names it, as the other 400 answers do. The same Rewards 2.0 application
 * context as WebsiteRemediationRegressionTest, so the two share one start. Needs TEST_DB_URL
 * (a local *_test database); every account is a synthetic test account.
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
                "app.rewards.admin.max-points=50000",
                "app.rewards.admin.max-xp=30000"
        }
)
class Qa2AuditFixesApiRegressionTest extends AdminRewardsTestSupport {

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
    }

    @Test
    void aMissingRequiredParameterIsNamedInTheAnswer() throws Exception {
        Account member = member("Qa2 Search");

        for (Account who : new Account[]{member, null}) {
            Reply reply = who == null ? get("/users/search", null) : get("/users/search", who);
            assertEquals(400, reply.status(), reply.body());
            JsonNode body = json.readTree(reply.body());
            assertEquals("Missing required parameter: query", body.path("message").asText(), reply.body());
        }
    }

    @Test
    void aSearchWithTheParameterStillWorksForShortAndEmptyQueries() throws Exception {
        Account member = member("Qa2 Search Two");

        // Not changed by the fix: a short or empty query is an empty list, not an error.
        for (String query : new String[]{"", "a", "%20"}) {
            Reply reply = get("/users/search?query=" + query, member);
            assertEquals(200, reply.status(), reply.body());
            assertTrue(json.readTree(reply.body()).isArray(), reply.body());
        }
        Reply guest = get("/users/search?query=ab", null);
        assertEquals(200, guest.status(), guest.body());
    }
}
