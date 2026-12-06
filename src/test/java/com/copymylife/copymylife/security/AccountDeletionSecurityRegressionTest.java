package com.copymylife.copymylife.security;

import com.copymylife.copymylife.service.EmailService;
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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Security and privacy audit 2026-12-06 (docs/security/ACCOUNT_DELETION.md): what account deletion
 * does today. A leftover password-reset link used to block it (the database refused, the member was
 * told "still has routines"); expired links were never removed. Content still blocks deletion on
 * purpose: that needs the retention policy of docs/security/DATA_RETENTION.md first.
 *
 * Runs only when TEST_DB_URL points at a local database whose name ends in _test.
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
                "MAILJET_SENDER_EMAIL=test@invalid.test"
        }
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccountDeletionSecurityRegressionTest {

    private static final String PASSWORD = "Audit#12345";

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

    private record Reply(int status, String body) {
    }

    @BeforeAll
    void requireTestDatabase() {
        assertTrue(
                jdbc.queryForObject("select current_database()", String.class).endsWith("_test"),
                "Refusing to run outside a *_test database"
        );
    }

    @Test
    void anUnusedResetLinkDoesNotBlockDeletingTheAccount() throws Exception {
        Account member = newAccount();
        jdbc.update("insert into password_reset_token(token, user_id, expires_at) values (?, ?, now() + interval '1 hour')",
                "a".repeat(64), member.id());

        Reply reply = delete("/users/" + member.id(), member.token());

        assertEquals(204, reply.status(), reply.body());
        assertEquals(0, count("select count(*) from users where id = ?", member.id()));
        assertEquals(0, count("select count(*) from password_reset_token where user_id = ?", member.id()));
    }

    @Test
    void theDeletedMembersTokenStopsWorking() throws Exception {
        Account member = newAccount();

        assertEquals(204, delete("/users/" + member.id(), member.token()).status());

        assertTrue(get("/users/me", member.token()).status() == 401 || get("/users/me", member.token()).status() == 403);
    }

    @Test
    void anAccountWithContentIsStillRefusedAndNothingIsDeleted() throws Exception {
        Account member = newAccount();
        jdbc.update("insert into routines(average_rating, deleted, is_public, rating_count, title, user_id) values (0, false, false, 0, 'Mine', ?)",
                member.id());

        Reply reply = delete("/users/" + member.id(), member.token());

        assertEquals(409, reply.status());
        assertTrue(reply.body().contains("Nothing was deleted"), reply.body());
        assertEquals(1, count("select count(*) from users where id = ?", member.id()));
        assertEquals(1, count("select count(*) from routines where user_id = ?", member.id()));
    }

    @Test
    void nobodyCanDeleteAnotherMembersAccount() throws Exception {
        Account victim = newAccount();
        Account attacker = newAccount();

        assertEquals(403, delete("/users/" + victim.id(), attacker.token()).status());
        assertEquals(1, count("select count(*) from users where id = ?", victim.id()));
    }

    @Test
    void expiredResetLinksAreRemovedWhenAnotherResetIsRequested() throws Exception {
        Account stale = newAccount();
        Account requester = newAccount();
        jdbc.update("insert into password_reset_token(token, user_id, expires_at) values (?, ?, now() - interval '2 hours')",
                "b".repeat(64), stale.id());

        Reply reply = post("/auth/forgot-password", "{\"email\":\"" + requester.email() + "\"}");

        assertEquals(200, reply.status());
        assertEquals(0, count("select count(*) from password_reset_token where user_id = ?", stale.id()),
                "an expired link nobody used is purged");
        assertEquals(1, count("select count(*) from password_reset_token where user_id = ?", requester.id()),
                "the new link is kept");
    }

    // ---- helpers ----

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private Account newAccount() throws Exception {
        String email = "deletion_" + UUID.randomUUID().toString().replace("-", "") + "@audit.test";
        Reply reply = post("/auth/register",
                "{\"name\":\"Deletion Test\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
        assertEquals(200, reply.status(), reply.body());
        JsonNode node = json.readTree(reply.body());
        return new Account(node.path("user").path("id").asLong(), email, node.path("token").asString());
    }

    private Reply get(String path, String token) throws Exception {
        return send(request(path, token).GET());
    }

    private Reply delete(String path, String token) throws Exception {
        return send(request(path, token).DELETE());
    }

    private Reply post(String path, String payload) throws Exception {
        return send(request(path, null)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload)));
    }

    private HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private Reply send(HttpRequest.Builder builder) throws Exception {
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }
}
