package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Admin Rewards Management with Rewards and manual grants switched on: only administrators reach
 * it; analytics and lookups change nothing; Points and XP go to the one member chosen by id,
 * through the ledger, once per request even when repeated or sent at the same moment; gifts follow
 * the catalog, ownership and Freeze limits without charging Points; corrections add the opposite
 * entry and never make a balance negative; every action is in the append-only audit log; and
 * members' own check-ins and purchases work as before. Ends with the Admin Panel in headless
 * Chrome (admin-rewards-check.mjs). Needs TEST_DB_URL (a local *_test database); the browser part
 * also needs node and Chrome.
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
                "app.rewards.enabled=true",
                "app.rewards.admin.grants.enabled=true"
        }
)
class AdminRewardsRegressionTest extends AdminRewardsTestSupport {

    private static final String REASON = "Contest reward, November";

    private Account admin;
    private Account secondAdmin;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        applyAdminMigration();
        admin = admin("Rewards Admin");
        secondAdmin = admin("Second Rewards Admin");
    }

    private String grantsPath(Account member) {
        return "/admin-api/rewards/users/" + member.id() + "/grants";
    }

    private String giftsPath(Account member) {
        return "/admin-api/rewards/users/" + member.id() + "/gifts";
    }

    private JsonNode ok(Reply reply) {
        assertEquals(200, reply.status(), reply.body());
        return reply.json();
    }

    // ---- 1. who may use it ----

    @Test
    void onlyAdministratorsReachTheRewardsAdminApi() throws Exception {
        Account member = member("Curious Member");
        long before = auditRows();
        List<String[]> calls = List.of(
                new String[]{"GET", "/admin-api/rewards/config"},
                new String[]{"GET", "/admin-api/rewards/overview"},
                new String[]{"GET", "/admin-api/rewards/users?q=adminrw"},
                new String[]{"GET", "/admin-api/rewards/users/" + member.id()},
                new String[]{"GET", "/admin-api/rewards/transactions"},
                new String[]{"GET", "/admin-api/rewards/actions"},
                new String[]{"POST", grantsPath(member)},
                new String[]{"POST", giftsPath(member)},
                new String[]{"POST", "/admin-api/rewards/actions/1/corrections"});
        for (String[] call : calls) {
            Object body = call[0].equals("POST") ? grant("POINTS", 50, REASON) : null;
            assertEquals(403, send(call[0], call[1], member, body, key()).status(), "member: " + call[1]);
            assertEquals(401, send(call[0], call[1], null, body, key()).status(), "signed out: " + call[1]);
        }
        assertEquals(10, points(member), "the member's own grant attempt changed nothing");
        assertEquals(before, auditRows());
        // Elsewhere signed-out requests still answer 403 as before.
        assertEquals(403, get("/rewards/me", null).status());
        assertEquals(403, get("/admin-api/users", null).status());
    }

    // ---- 2-4. analytics, search, one member, all read-only ----

    @Test
    void analyticsAndLookupsComeFromTheDatabaseAndChangeNothing() throws Exception {
        Account member = member("Lookup Member");
        ok(post(grantsPath(member), admin, grant("XP", 300, REASON), key()));
        String fingerprint = fingerprint(member);

        JsonNode overview = ok(get("/admin-api/rewards/overview", admin));
        JsonNode totals = overview.path("totals");
        assertEquals(count("select coalesce(sum(points_delta), 0) from reward_transactions where points_delta > 0"),
                totals.path("pointsGranted").asLong());
        assertEquals(count("select coalesce(sum(xp_delta), 0) from reward_transactions where xp_delta > 0"),
                totals.path("xpGranted").asLong());
        assertEquals(count("select count(*) from reward_transactions where type = 'PURCHASE'"), totals.path("purchases").asLong());
        assertEquals(count("select count(*) from reward_accounts"), totals.path("accounts").asLong());
        assertEquals(count("select count(*) from reward_accounts where streak_current > 0"), totals.path("activeStreaks").asLong());
        assertEquals(count("select count(*) from reward_transactions where type = 'FREEZE_USED'"), totals.path("freezesUsed").asLong());
        assertEquals(30, overview.path("daily").size());
        assertTrue(overview.path("recentTransactions").size() <= 10);
        assertTrue(overview.path("recentActions").size() >= 1);

        // Search by email, by id and by part of the name; never more than one page.
        JsonNode byEmail = ok(get("/admin-api/rewards/users?q=" + member.email(), admin));
        assertEquals(1, byEmail.path("items").size(), byEmail.toString());
        assertEquals(member.id(), byEmail.path("items").get(0).path("id").asLong());
        JsonNode byId = ok(get("/admin-api/rewards/users?q=" + member.id(), admin));
        assertTrue(ids(byId).contains(member.id()), byId.toString());
        JsonNode byName = ok(get("/admin-api/rewards/users?q=adminrw_&size=2", admin));
        assertTrue(byName.path("items").size() <= 2 && byName.path("hasMore").asBoolean(), "paged, and _ is no wildcard");
        assertEquals(400, get("/admin-api/rewards/users?q=a", admin).status());
        assertEquals(0, ok(get("/admin-api/rewards/users?q=" + "%25%25", admin)).path("items").size(), "% is no wildcard");

        JsonNode detail = ok(get("/admin-api/rewards/users/" + member.id(), admin));
        JsonNode account = detail.path("account");
        assertEquals(10, account.path("points").asLong());
        assertEquals(300, account.path("xp").asLong());
        assertEquals(3, account.path("level").asInt(), "300 XP is level 3 (RewardRules.LEVEL_XP)");
        assertEquals(500, account.path("nextLevelXp").asInt());
        assertTrue(account.path("checkedInToday").asBoolean());
        assertEquals(0, account.path("freezes").asInt());
        assertEquals(2, detail.path("recentTransactions").size(), "check-in and the XP grant");
        assertEquals(1, detail.path("recentActions").size());
        assertEquals(404, get("/admin-api/rewards/users/987654321", admin).status());

        assertEquals(fingerprint, fingerprint(member), "looking changed nothing");
    }

    // ---- 5, 6, 12. Points and XP, recorded and audited ----

    @Test
    void pointsAndXpGoToTheOneMemberThroughTheLedgerAndAreAudited() throws Exception {
        Account member = member("Contest Winner");
        Account bystander = member("Bystander");

        JsonNode points = ok(post(grantsPath(member), admin, grant("POINTS", 100, REASON), key()));
        assertEquals("GRANT_POINTS", points.path("actionType").asString());
        assertEquals(10, points.path("pointsBefore").asLong());
        assertEquals(110, points.path("pointsAfter").asLong());
        assertFalse(points.path("replayed").asBoolean());
        assertEquals(110, points(member));

        JsonNode xp = ok(post(grantsPath(member), admin, grant("XP", 750, "Event participation"), key()));
        assertEquals(1, xp.path("levelBefore").asInt());
        assertEquals(5, xp.path("levelAfter").asInt(), "750 XP is level 5");
        assertEquals(750, xp(member));
        assertEquals(110, points(member), "XP and Points stay separate");

        assertEquals(10, points(bystander), "nobody else got anything");
        assertEquals(0, xp(bystander));

        List<Map<String, Object>> ledger = jdbc.queryForList("""
                select id, type, points_delta, xp_delta, idempotency_key from reward_transactions
                where user_id = ? and type = 'ADMIN_GRANT' order by id""", member.id());
        assertEquals(2, ledger.size());
        assertEquals(100, ((Number) ledger.get(0).get("points_delta")).intValue());
        assertEquals(750, ((Number) ledger.get(1).get("xp_delta")).intValue());

        Map<String, Object> audit = jdbc.queryForMap("select * from admin_reward_actions where id = ?",
                points.path("actionId").asLong());
        assertEquals(admin.id(), ((Number) audit.get("admin_user_id")).longValue());
        assertEquals(member.id(), ((Number) audit.get("target_user_id")).longValue());
        assertEquals("GRANT_POINTS", audit.get("action_type"));
        assertEquals(100, ((Number) audit.get("points_delta")).intValue());
        assertEquals(REASON, audit.get("reason"));
        assertEquals(ledger.get(0).get("id"), audit.get("transaction_id"));
        assertTrue(audit.get("created_at") != null);

        // The audit log, filtered several ways.
        JsonNode byMember = ok(get("/admin-api/rewards/actions?userId=" + member.id(), admin));
        assertEquals(2, byMember.path("items").size());
        JsonNode byAdmin = ok(get("/admin-api/rewards/actions?adminId=" + admin.id() + "&userId=" + member.id()
                + "&type=GRANT_XP", admin));
        assertEquals(1, byAdmin.path("items").size());
        assertEquals("Event participation", byAdmin.path("items").get(0).path("reason").asString());
        JsonNode byTransaction = ok(get("/admin-api/rewards/actions?transactionId=" + ledger.get(0).get("id"), admin));
        assertEquals(points.path("actionId").asLong(), byTransaction.path("items").get(0).path("id").asLong());
        assertEquals(0, ok(get("/admin-api/rewards/actions?adminId=" + secondAdmin.id() + "&userId=" + member.id(), admin))
                .path("items").size());
        JsonNode ledgerList = ok(get("/admin-api/rewards/transactions?userId=" + member.id() + "&type=ADMIN_GRANT", admin));
        assertEquals(2, ledgerList.path("items").size());
        assertEquals(400, get("/admin-api/rewards/actions?type=NOPE", admin).status());

        // The member sees the bonus in their own history, without who gave it or why.
        JsonNode own = ok(get("/rewards/transactions?page=0&size=10", member));
        assertTrue(own.toString().contains("ADMIN_GRANT"));
        assertFalse(own.toString().contains(REASON));

        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
        assertEquals(Map.of(), violations("rewards_admin_verify.sql", "D"));
    }

    // ---- 8, 9, 13. refusals leave nothing behind ----

    @Test
    void invalidGrantsAreRefusedAndWriteNothing() throws Exception {
        Account member = member("Careful Member");
        Account banned = member("Banned Member");
        jdbc.update("update users set banned = true where id = ?", banned.id());
        Account fresh = register("Never Checked In");
        long audit = auditRows();

        List<Object> bad = new ArrayList<>(List.of(
                grant("POINTS", 0, REASON), grant("POINTS", -5, REASON), grant("POINTS", 1001, REASON),
                grant("XP", 2501, REASON), grant("POINTS", null, REASON), grant("COINS", 10, REASON),
                grant(null, 10, REASON), grant("POINTS", 10, null), grant("POINTS", 10, "   ab   "),
                grant("POINTS", 10, "x".repeat(301)), grant("POINTS", 10, "line one\nline two"),
                "{\"kind\":\"POINTS\",\"amount\":\"lots\",\"reason\":\"Contest reward\"}", "not json"));
        for (Object body : bad) {
            Reply reply = post(grantsPath(member), admin, body, key());
            assertEquals(400, reply.status(), body + " -> " + reply.body());
            assertFalse(reply.body().contains("Exception") || reply.body().contains("at com."), reply.body());
        }
        assertEquals(400, post(grantsPath(member), admin, grant("POINTS", 10, REASON), null).status(), "no key");
        assertEquals(400, post(grantsPath(member), admin, grant("POINTS", 10, REASON), "short").status());
        assertEquals(400, post(grantsPath(member), admin, grant("POINTS", 10, REASON), "bad key with spaces").status());

        assertEquals(404, post("/admin-api/rewards/users/987654321/grants", admin, grant("POINTS", 10, REASON), key()).status());
        assertEquals(400, post("/admin-api/rewards/users/abc/grants", admin, grant("POINTS", 10, REASON), key()).status());
        Reply toAdmin = post(grantsPath(secondAdmin), admin, grant("POINTS", 10, REASON), key());
        assertEquals(409, toAdmin.status());
        assertTrue(toAdmin.message().contains("members"), toAdmin.body());
        assertEquals(409, post(grantsPath(banned), admin, grant("POINTS", 10, REASON), key()).status());
        Reply notStarted = post(grantsPath(fresh), admin, grant("POINTS", 10, REASON), key());
        assertEquals(409, notStarted.status());
        assertTrue(notStarted.message().contains("not started Rewards"), notStarted.body());
        assertEquals(0, count("select count(*) from reward_accounts where user_id = ?", fresh.id()), "no account was made");

        // A body far larger than any grant is refused before it is read.
        assertEquals(413, post(grantsPath(member), admin,
                "{\"kind\":\"POINTS\",\"amount\":1,\"reason\":\"" + "x".repeat(5000) + "\"}", key()).status());

        assertEquals(10, points(member));
        assertEquals(0, adminRows(member));
        assertEquals(audit, auditRows());
    }

    // ---- 10, 11. once per request ----

    @Test
    void aRepeatedRequestGrantsOnce() throws Exception {
        Account member = member("Double Clicker");
        String requestKey = key();
        JsonNode first = ok(post(grantsPath(member), admin, grant("POINTS", 40, REASON), requestKey));
        JsonNode again = ok(post(grantsPath(member), admin, grant("POINTS", 40, REASON), requestKey));
        assertTrue(again.path("replayed").asBoolean());
        assertEquals(first.path("actionId").asLong(), again.path("actionId").asLong());
        assertEquals(50, points(member));
        assertEquals(1, adminRows(member));

        Reply different = post(grantsPath(member), admin, grant("POINTS", 41, REASON), requestKey);
        assertEquals(409, different.status());
        assertEquals(409, post(giftsPath(member), admin, gift("STREAK_FREEZE", REASON, false), requestKey).status());

        // The same key for another member: refused, and that member's half-written grant rolled back.
        Account other = member("Other Member");
        Reply elsewhere = post(grantsPath(other), admin, grant("POINTS", 40, REASON), requestKey);
        assertEquals(409, elsewhere.status());
        assertEquals(10, points(other));
        assertEquals(0, adminRows(other));
        assertEquals(50, points(member));
    }

    @Test
    void simultaneousRequestsGrantOnceEach() throws Exception {
        Account member = member("Busy Member");
        String shared = key();
        List<Reply> same = parallel(8, () -> post(grantsPath(member), admin, grant("POINTS", 25, REASON), shared));
        same.forEach(reply -> assertTrue(reply.status() == 200 || reply.status() == 409, reply.body()));
        assertTrue(same.stream().anyMatch(reply -> reply.status() == 200));
        assertEquals(35, points(member), "eight copies of one request granted 25 once");
        assertEquals(1, adminRows(member));
        assertEquals(1, count("select count(*) from admin_reward_actions where request_key = ?", shared));

        List<Reply> distinct = parallel(8, () -> post(grantsPath(member), admin, grant("XP", 10, REASON), key()));
        distinct.forEach(reply -> assertEquals(200, reply.status(), reply.body()));
        assertEquals(80, xp(member), "eight different requests granted 10 XP each, none lost");
        assertEquals(9, adminRows(member));
        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
    }

    // ---- 7, 14, 15. gifts ----

    @Test
    void giftsFollowTheCatalogOwnershipAndLimitsWithoutCharging() throws Exception {
        Account member = member("Gifted Member");

        Reply locked = post(giftsPath(member), admin, gift("NEON_FRAME", REASON, false), key());
        assertEquals(409, locked.status());
        assertTrue(locked.message().contains("level 3"), locked.body());
        assertEquals(0, count("select count(*) from user_reward_items where user_id = ?", member.id()));

        JsonNode frame = ok(post(giftsPath(member), admin, gift("NEON_FRAME", REASON, true), key()));
        assertEquals("NEON_FRAME", frame.path("itemCode").asString());
        assertEquals(10, frame.path("pointsAfter").asLong(), "nothing charged");
        Map<String, Object> owned = jdbc.queryForMap("select equipped, slot from user_reward_items where user_id = ? and item_code = 'NEON_FRAME'",
                member.id());
        assertEquals(false, owned.get("equipped"));
        assertEquals("PROFILE_FRAME", owned.get("slot"));
        assertEquals(0, count("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE'", member.id()),
                "no fake purchase");
        assertEquals(1, count("select count(*) from reward_transactions where user_id = ? and type = 'ADMIN_GIFT' and points_delta = 0",
                member.id()));

        long audit = auditRows();
        Reply twice = post(giftsPath(member), admin, gift("NEON_FRAME", REASON, true), key());
        assertEquals(409, twice.status());
        assertTrue(twice.message().contains("already owns"), twice.body());
        assertEquals(400, post(giftsPath(member), admin, gift("GOLD_CROWN", REASON, true), key()).status());
        assertEquals(400, post(giftsPath(member), admin, gift(null, REASON, true), key()).status());
        assertEquals(audit, auditRows());

        // The member can equip the gift, and the shop shows it as owned.
        assertEquals(200, send("PUT", "/rewards/inventory/NEON_FRAME/equip", member, null, null).status());
        JsonNode shop = ok(get("/rewards/shop", member));
        for (JsonNode item : shop.path("items")) {
            if (item.path("code").asString().equals("NEON_FRAME")) {
                assertTrue(item.path("owned").asBoolean() && item.path("equipped").asBoolean(), item.toString());
            }
        }

        // Freezes: up to the limit of 2, then refused.
        ok(post(giftsPath(member), admin, gift("STREAK_FREEZE", REASON, false), key()));
        JsonNode second = ok(post(giftsPath(member), admin, gift("STREAK_FREEZE", REASON, false), key()));
        assertEquals(1, second.path("freezesBefore").asInt());
        assertEquals(2, second.path("freezesAfter").asInt());
        Reply third = post(giftsPath(member), admin, gift("STREAK_FREEZE", REASON, false), key());
        assertEquals(409, third.status());
        assertTrue(third.message().contains("most Streak Freezes"), third.body());
        assertEquals(2, freezes(member));
        assertEquals(10, points(member));

        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
        assertEquals(Map.of(), violations("rewards_admin_verify.sql", "D"));
    }

    // ---- 16. corrections ----

    @Test
    void correctionsTakeBackOnlyWhatIsStillThereAndOnlyOnce() throws Exception {
        Account member = member("Corrected Member");
        JsonNode points = ok(post(grantsPath(member), admin, grant("POINTS", 200, "Accidental grant"), key()));
        JsonNode xp = ok(post(grantsPath(member), admin, grant("XP", 300, "Accidental XP"), key()));
        long pointsAction = points.path("actionId").asLong();

        Reply noReason = post("/admin-api/rewards/actions/" + pointsAction + "/corrections", secondAdmin, Map.of(), key());
        assertEquals(400, noReason.status());
        JsonNode undone = ok(post("/admin-api/rewards/actions/" + pointsAction + "/corrections", secondAdmin,
                Map.of("reason", "Granted to the wrong member"), key()));
        assertEquals("CORRECTION", undone.path("actionType").asString());
        assertEquals(-200, undone.path("pointsDelta").asInt());
        assertEquals(210, undone.path("pointsBefore").asLong());
        assertEquals(10, undone.path("pointsAfter").asLong());
        assertEquals(pointsAction, undone.path("correctsActionId").asLong());
        Map<String, Object> correction = jdbc.queryForMap("select * from admin_reward_actions where id = ?",
                undone.path("actionId").asLong());
        assertEquals(secondAdmin.id(), ((Number) correction.get("admin_user_id")).longValue());
        assertEquals(pointsAction, ((Number) correction.get("corrects_action_id")).longValue());
        assertEquals(1, count("select count(*) from reward_transactions where user_id = ? and type = 'ADMIN_CORRECTION' and points_delta = -200",
                member.id()));
        assertEquals(2, count("select count(*) from reward_transactions where user_id = ? and type = 'ADMIN_GRANT'", member.id()),
                "the original grant is still in the ledger");

        Reply twice = post("/admin-api/rewards/actions/" + pointsAction + "/corrections", admin,
                Map.of("reason", "Trying again"), key());
        assertEquals(409, twice.status());
        assertTrue(twice.message().contains("already corrected"), twice.body());
        Reply ofCorrection = post("/admin-api/rewards/actions/" + undone.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "Undo the undo"), key());
        assertEquals(409, ofCorrection.status());
        assertEquals(404, post("/admin-api/rewards/actions/987654321/corrections", admin, Map.of("reason", "No such action"), key()).status());

        JsonNode xpBack = ok(post("/admin-api/rewards/actions/" + xp.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "XP given by mistake"), key()));
        assertEquals(3, xpBack.path("levelBefore").asInt());
        assertEquals(1, xpBack.path("levelAfter").asInt());
        assertEquals(0, xp(member));

        // Spent Points are never taken back into a negative balance.
        Account spender = member("Quick Spender");
        JsonNode bonus = ok(post(grantsPath(spender), admin, grant("POINTS", 500, "Contest prize"), key()));
        assertEquals(200, post("/rewards/shop/STREAK_FREEZE/purchase", spender, null, key()).status());
        assertEquals(110, points(spender));
        long rows = count("select count(*) from reward_transactions where user_id = ?", spender.id());
        Reply spent = post("/admin-api/rewards/actions/" + bonus.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "Wrong winner"), key());
        assertEquals(409, spent.status());
        assertTrue(spent.message().contains("110 Points"), spent.body());
        assertEquals(110, points(spender));
        assertEquals(rows, count("select count(*) from reward_transactions where user_id = ?", spender.id()));

        // A gifted item comes off and goes; a gifted Freeze goes while it is held.
        Account gifted = member("Gift Taken Back");
        JsonNode badge = ok(post(giftsPath(gifted), admin, gift("ELITE_BADGE", "Badge for the meetup", true), key()));
        assertEquals(200, send("PUT", "/rewards/inventory/ELITE_BADGE/equip", gifted, null, null).status());
        JsonNode badgeBack = ok(post("/admin-api/rewards/actions/" + badge.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "Meetup was cancelled"), key()));
        assertTrue(badgeBack.path("note").asString().contains("equipped"), badgeBack.toString());
        assertEquals(0, count("select count(*) from user_reward_items where user_id = ?", gifted.id()));
        JsonNode freeze = ok(post(giftsPath(gifted), admin, gift("STREAK_FREEZE", "Sorry for the outage", false), key()));
        ok(post("/admin-api/rewards/actions/" + freeze.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "Outage did not affect them"), key()));
        assertEquals(0, freezes(gifted));
        assertEquals(10, points(gifted));

        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
        assertEquals(Map.of(), violations("rewards_admin_verify.sql", "D"));
    }

    // ---- the audit log is append-only in the database too ----

    @Test
    void theAuditLogCannotBeEditedOrDeleted() throws Exception {
        Account member = member("Audited Member");
        long id = ok(post(grantsPath(member), admin, grant("POINTS", 5, REASON), key())).path("actionId").asLong();
        assertThrows(DataAccessException.class, () -> jdbc.update("update admin_reward_actions set reason = 'edited' where id = ?", id));
        assertThrows(DataAccessException.class, () -> jdbc.update("delete from admin_reward_actions where id = ?", id));
        assertThrows(DataAccessException.class, () -> jdbc.execute("truncate admin_reward_actions"));
        assertEquals(REASON, jdbc.queryForObject("select reason from admin_reward_actions where id = ?", String.class, id));
        // And it can be applied again without changing anything.
        String before = schema();
        applyAdminMigration();
        assertEquals(before, schema());
    }

    // ---- 18. members' own Rewards unchanged ----

    @Test
    void checkInAndPurchasesWorkAsBefore() throws Exception {
        Account member = register("Ordinary Member");
        JsonNode checkIn = ok(post("/rewards/check-in", member, null, null));
        assertEquals(10, checkIn.path("pointsAwarded").asInt(), checkIn.toString());
        JsonNode again = ok(post("/rewards/check-in", member, null, null));
        assertFalse(again.path("granted").asBoolean(), "once a day");
        ok(post(grantsPath(member), admin, grant("POINTS", 400, REASON), key()));
        String requestKey = key();
        JsonNode bought = ok(post("/rewards/shop/STREAK_FREEZE/purchase", member, null, requestKey));
        assertEquals(400, bought.path("pointsSpent").asInt(), bought.toString());
        JsonNode replay = ok(post("/rewards/shop/STREAK_FREEZE/purchase", member, null, requestKey));
        assertTrue(replay.path("replayed").asBoolean());
        assertEquals(10, points(member));
        assertEquals(1, freezes(member));
        Reply locked = post("/rewards/shop/AURORA_THEME/purchase", member, null, key());
        assertEquals(409, locked.status(), "the shop's level lock is unchanged by admin gifting");
        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
    }

    // ---- 20. the Admin Panel in a browser ----

    @Test
    void theAdminPanelWorksOnDesktopAndPhone() throws Exception {
        String chrome = findChrome();
        Assumptions.assumeTrue(chrome != null && nodeAvailable(), "Chrome or node not found");
        Account member = member("Browser Member");
        Map<String, Object> fixtures = new LinkedHashMap<>();
        fixtures.put("base", "http://127.0.0.1:" + port);
        fixtures.put("mode", "on");
        fixtures.put("adminToken", admin.token());
        fixtures.put("memberId", member.id());
        fixtures.put("memberEmail", member.email());
        Path dir = Files.createTempDirectory("admin-rewards-browser");
        JsonNode results = runBrowser(chrome, dir, fixtures);

        for (String width : List.of("1280", "390")) {
            JsonNode view = results.path("overview-" + width);
            assertEquals(List.of("overview", "members", "ledger", "audit"), strings(view.path("tabs")), view.toString());
            assertEquals(8, view.path("cards").asInt(), view.toString());
            assertTrue(view.path("chart").asBoolean(), view.toString());
            assertTrue(view.path("overflow").asInt() <= 1, width + " px: " + view);
            assertTrue(view.path("sidebarHasRewards").asBoolean());
        }
        JsonNode found = results.path("search");
        assertEquals(1, found.path("rows").asInt(), found.toString());
        JsonNode detail = results.path("detail");
        assertEquals(String.valueOf(member.id()), detail.path("memberId").asString(), detail.toString());
        assertEquals("10", detail.path("points").asString(), detail.toString());
        assertFalse(detail.path("grantDisabled").asBoolean());

        JsonNode grantFlow = results.path("grant");
        assertTrue(grantFlow.path("review").asString().contains("User id" + member.id()), grantFlow.toString());
        assertTrue(grantFlow.path("review").asString().contains("Points after (expected)35"), grantFlow.toString());
        assertTrue(grantFlow.path("pendingDisabled").asBoolean(), "Confirm is disabled while the request runs");
        assertTrue(grantFlow.path("notice").asString().contains("Points granted"), grantFlow.toString());
        assertEquals("35", grantFlow.path("pointsAfter").asString(), grantFlow.toString());
        assertEquals(35, points(member));
        assertEquals(1, count("select count(*) from reward_transactions where user_id = ? and type = 'ADMIN_GRANT'", member.id()),
                "one grant from one confirmation");

        JsonNode giftFlow = results.path("gift");
        assertTrue(giftFlow.path("lockedError").asString().contains("level"), giftFlow.toString());
        assertTrue(giftFlow.path("items").asString().contains("Elite Badge"), giftFlow.toString());
        // Given in the browser (and taken back below): one gift row, no Points charged.
        assertEquals(1, count("select count(*) from reward_transactions where user_id = ? and type = 'ADMIN_GIFT'"
                + " and item_code = 'ELITE_BADGE' and points_delta = 0", member.id()));

        JsonNode audit = results.path("audit");
        assertTrue(audit.path("rows").asInt() >= 2, audit.toString());
        assertTrue(audit.path("correctedTag").asBoolean(), audit.toString());
        assertEquals(0, count("select count(*) from user_reward_items where user_id = ? and item_code = 'ELITE_BADGE'", member.id()),
                "corrected from the audit log");

        JsonNode phone = results.path("detail-390");
        assertTrue(phone.path("overflow").asInt() <= 1, phone.toString());
        JsonNode autumn = results.path("autumn");
        assertEquals("autumn", autumn.path("theme").asString());
        assertNotEquals(autumn.path("cardBackground").asString(), results.path("overview-1280").path("cardBackground").asString());
        assertTrue(results.path("dashboard").path("sidebarHasRewards").asBoolean(), "other admin pages keep their menu, plus Rewards");
        assertEquals(List.of(), strings(results.path("errors")));
        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
    }

    // ---- helpers ----

    JsonNode runBrowser(String chrome, Path dir, Map<String, Object> fixtures) throws Exception {
        Files.writeString(dir.resolve("fixtures.json"), json.writeValueAsString(fixtures));
        Process process = new ProcessBuilder(
                "node", "src/test/e2e/admin-rewards-check.mjs", chrome,
                dir.resolve("fixtures.json").toString(), dir.resolve("results.json").toString()
        ).redirectErrorStream(true).redirectOutput(dir.resolve("node.log").toFile()).start();
        if (!process.waitFor(5, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new AssertionError("Browser check timed out: " + readQuietly(dir.resolve("node.log")));
        }
        assertEquals(0, process.exitValue(), () -> readQuietly(dir.resolve("node.log")));
        return json.readTree(Files.readString(dir.resolve("results.json")));
    }

    private static List<String> strings(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.forEach(value -> values.add(value.asString()));
        return values;
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> values = new ArrayList<>();
        page.path("items").forEach(item -> values.add(item.path("id").asLong()));
        return values;
    }

    // Everything of one member's Rewards, to show that reading changed nothing.
    private String fingerprint(Account member) {
        return jdbc.queryForObject("""
                select concat_ws('|',
                    (select row(a.*)::text from reward_accounts a where a.user_id = ?),
                    (select string_agg(row(t.*)::text, ',' order by t.id) from reward_transactions t where t.user_id = ?),
                    (select string_agg(row(d.*)::text, ',' order by d.id) from streak_days d where d.user_id = ?),
                    (select string_agg(row(s.*)::text, ',' order by s.id) from streak_active_days s where s.user_id = ?),
                    (select string_agg(row(i.*)::text, ',' order by i.id) from user_reward_items i where i.user_id = ?))
                """, String.class, member.id(), member.id(), member.id(), member.id(), member.id());
    }

    private String schema() {
        return jdbc.queryForObject("""
                select string_agg(x, ',' order by x) from (
                    select conname || ':' || pg_get_constraintdef(oid) as x from pg_constraint
                    where conrelid in ('admin_reward_actions'::regclass, 'reward_transactions'::regclass)
                    union all select indexname from pg_indexes where tablename in ('admin_reward_actions', 'reward_transactions')
                    union all select tgname from pg_trigger where tgrelid = 'admin_reward_actions'::regclass and not tgisinternal
                ) s""", String.class);
    }

    private List<Reply> parallel(int times, Callable<Reply> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(times);
        try {
            List<Future<Reply>> futures = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                futures.add(pool.submit(call));
            }
            List<Reply> replies = new ArrayList<>();
            for (Future<Reply> future : futures) {
                replies.add(future.get(60, TimeUnit.SECONDS));
            }
            return replies;
        } finally {
            pool.shutdownNow();
        }
    }
}
