package com.copymylife.copymylife.feature;

import com.copymylife.copymylife.service.EmailService;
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
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

// Rewards 1.0, Phase 1, against PostgreSQL with Rewards switched on: the tables and constraints
// Hibernate creates, simultaneous requests, and grants made by real routine runs.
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
                "app.rewards.enabled=true"
        }
)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RewardsRegressionTest {

    private static final String BOUNDARY = "RewardsBoundary";

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();
    // A zone well away from midnight, so the reward day cannot turn over mid-test.
    private final String zone = calmZone();

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private EmailService emailService;

    private record Reply(int status, String body) {
    }

    private record Account(long id, String token) {
    }

    private record Plan(Account owner, long routine, List<Long> steps) {
    }

    @Test
    void theLedgerTablesKeepTheirConstraints() {
        List<String> constraints = jdbc.queryForList("""
                select conname from pg_constraint
                where conrelid in ('reward_accounts'::regclass, 'reward_transactions'::regclass)
                order by conname
                """, String.class);
        for (String name : List.of("ck_reward_accounts_points", "ck_reward_accounts_xp", "fk_reward_accounts_user",
                "fk_reward_transactions_user", "uk_reward_transactions_user_key",
                "ck_reward_accounts_streak", "ck_reward_accounts_freezes")) {
            assertEquals(true, constraints.contains(name), name + " in " + constraints);
        }
        List<String> streakConstraints = jdbc.queryForList(
                "select conname from pg_constraint where conrelid = 'streak_days'::regclass", String.class);
        assertEquals(true, streakConstraints.containsAll(List.of("uk_streak_days_user_date", "fk_streak_days_user")),
                streakConstraints.toString());
        assertNotNull(jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_name = 'routine_completions' and column_name = 'planned_step_ids'
                """, String.class));
    }

    @Test
    void simultaneousCheckInsGiveTenPointsOnce() throws Exception {
        Account account = register();
        List<Reply> replies = parallel(8, () -> post("/rewards/check-in", account));

        assertEquals(1, replies.stream().filter(reply -> reply.status() == 200 && reply.body().contains("\"granted\":true")).count(),
                replies.toString());
        assertEquals(8, replies.stream().filter(reply -> reply.status() == 200).count(), replies.toString());
        assertEquals(10L, balance(account));
        assertEquals(1, ledgerRows(account));

        JsonNode me = json.readTree(get("/rewards/me", account).body());
        assertEquals(10, me.path("pointsBalance").asInt());
        assertEquals(true, me.path("checkedInToday").asBoolean());
        assertEquals(zone, me.path("timeZone").asString());
    }

    @Test
    void eightyThenOneHundredPercentOfARealRunGivesFifteenThenFifteen() throws Exception {
        Plan plan = plan(5);
        JsonNode run = start(plan);
        assertEquals(join(plan.steps()), jdbc.queryForObject(
                "select planned_step_ids from routine_completions where routine_id = ?", String.class, plan.routine()));

        for (int i = 0; i < 3; i++) {
            finish(plan, i);
        }
        assertNull(balanceOrNull(plan.owner()), "60% earns nothing");

        finish(plan, 3);
        assertEquals(15L, balance(plan.owner()));
        assertEquals(15L, xp(plan.owner()));

        JsonNode done = finish(plan, 4);
        assertEquals(30L, balance(plan.owner()));
        assertEquals(30L, xp(plan.owner()));
        // The run itself ends exactly as it did before Rewards.
        assertEquals("COMPLETED", done.path("status").asString(), done.toString());
        assertEquals(5, done.path("completedCount").asInt());
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from routine_completions where routine_id = ? and completed_at is not null", Integer.class, plan.routine()));
        assertNotNull(run);
    }

    @Test
    void pausingTheLastHabitMidRunEndsTheRunButIsNotAHundredPercent() throws Exception {
        Plan plan = plan(5);
        start(plan);
        for (int i = 0; i < 3; i++) {
            finish(plan, i);
        }
        // The app already refuses edits during a run...
        Reply refused = post("/routines/" + plan.routine() + "/routine-habits/" + plan.steps().get(4) + "/pause", plan.owner());
        assertEquals(409, refused.status(), refused.body());
        // ...and even a habit paused around that guard cannot turn 4 of 5 into 100%.
        jdbc.update("update routine_habits set paused_at = now() where id = ?", plan.steps().get(4));

        JsonNode done = finish(plan, 3);
        assertEquals("COMPLETED", done.path("status").asString(), "the run closes without the paused habit, as before");
        assertEquals(15L, balance(plan.owner()), "4 of the 5 planned steps: the 80% reward only");
        assertEquals(15L, xp(plan.owner()));
    }

    @Test
    void completingTheLastStepTwiceAtOnceGivesTheRewardOnce() throws Exception {
        Plan plan = plan(1);
        start(plan);
        Reply started = act(plan, 0, "start");
        assertEquals(200, started.status(), started.body());
        backdate(plan, 0);

        // One request completes the step and the run; the others find the run already closed,
        // as before Rewards. Either way the reward is recorded once.
        List<Reply> replies = parallel(6, () -> act(plan, 0, "complete"));
        assertEquals(6, replies.stream().filter(reply -> reply.status() == 200
                || (reply.status() == 400 && reply.body().contains("Start the routine first"))).count(), replies.toString());
        assertEquals(1, replies.stream().filter(reply -> reply.body().contains("\"status\":\"COMPLETED\"")).count(), replies.toString());
        assertEquals(30L, balance(plan.owner()));
        assertEquals(2, ledgerRows(plan.owner()), "ROUTINE_80 and ROUTINE_100, once each");
        assertEquals(1, streakRows(plan.owner()), "one Streak day");
        assertEquals(1, account(plan.owner(), "streak_current"));
    }

    // ---- Phase 2 ----

    @Test
    void aSecondRunOfTheSameRoutineMayFinishTheDaysThirty() throws Exception {
        Plan plan = plan(5);
        start(plan);
        for (int i = 0; i < 4; i++) {
            finish(plan, i);
        }
        Reply stopped = post("/routine-runs/" + plan.routine() + "/stop", plan.owner());
        assertEquals(200, stopped.status(), stopped.body());
        assertEquals(15L, balance(plan.owner()), "the first run stopped at 80%");
        assertEquals(0, account(plan.owner(), "streak_current"), "80% earns no Streak");

        start(plan);
        for (int i = 0; i < 5; i++) {
            finish(plan, i);
        }
        assertEquals(30L, balance(plan.owner()), "the second run adds only the remaining 15");
        assertEquals(30L, xp(plan.owner()));
        assertEquals(1, account(plan.owner(), "streak_current"));
    }

    @Test
    void aRunWhoseDayIsOverIsRefusedAsBeforeAndEarnsNothing() throws Exception {
        Plan plan = plan(1);
        start(plan);
        Reply started = act(plan, 0, "start");
        assertEquals(200, started.status(), started.body());
        backdate(plan, 0);
        // Midnight has passed for this run: its day is over.
        jdbc.update("update routine_completions set expires_at = now() - interval '1 minute' where routine_id = ?", plan.routine());

        Reply late = act(plan, 0, "complete");
        assertEquals(400, late.status(), late.body());
        assertEquals(true, late.body().contains("that day is over"), late.body());
        assertNull(balanceOrNull(plan.owner()));
        assertEquals(0, streakRows(plan.owner()));
    }

    @Test
    void twoFullRoutinesOnOneDayGiveOneStreak() throws Exception {
        Plan first = plan(1);
        start(first);
        finish(first, 0);
        Plan second = sameOwner(first, 1);
        start(second);
        finish(second, 0);

        JsonNode me = json.readTree(get("/rewards/me", first.owner()).body());
        assertEquals(1, me.path("streakCurrent").asInt(), me.toString());
        assertEquals(1, me.path("streakBest").asInt());
        assertEquals(true, me.path("todayStreakEarned").asBoolean());
        assertEquals(true, me.path("todayScheduled").asBoolean());
        assertEquals(today().toString(), me.path("streakStartedOn").asString());
    }

    @Test
    void daysAfterAnAbsenceAreSettledOnceWithAFreeze() throws Exception {
        Plan plan = plan(1);                          // planned every day
        Reply checkIn = post("/rewards/check-in", plan.owner());
        assertEquals(200, checkIn.status(), checkIn.body());
        // Three days ago the Streak was 2 with one Freeze, and nothing happened since.
        jdbc.update("""
                update reward_accounts set streak_started_on = ?, streak_settled_through = ?,
                       streak_current = 2, streak_best = 2, freeze_count = 1 where user_id = ?
                """, today().minusDays(3), today().minusDays(3), plan.owner().id());

        List<Reply> replies = parallel(4, () -> get("/rewards/me", plan.owner()));
        assertEquals(4, replies.stream().filter(reply -> reply.status() == 200).count(), replies.toString());

        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today().minusDays(2) + "&to=" + today(), plan.owner()).body());
        assertEquals(List.of("FROZEN", "MISSED", "TODAY"), statuses(calendar));
        assertEquals(0, calendar.path("streakCurrent").asInt(), "the Freeze kept the first day, the second broke it");
        assertEquals(2, calendar.path("streakBest").asInt());
        assertEquals(0, calendar.path("freezes").asInt(), "one Freeze for one day, once");
        assertEquals(2, streakRows(plan.owner()));

        Reply bad = get("/rewards/streak?from=" + today() + "&to=" + today().minusDays(1), plan.owner());
        assertEquals(400, bad.status(), bad.body());
    }

    @Test
    void aScheduleChangeSettlesTheDaysThatAreOverFirst() throws Exception {
        Plan plan = plan(1);                          // planned every day
        assertEquals(200, post("/rewards/check-in", plan.owner()).status());
        jdbc.update("update reward_accounts set streak_started_on = ? where user_id = ?", today().minusDays(2), plan.owner().id());

        // Pausing the only habit makes every day from tomorrow a rest day...
        Reply paused = post("/routines/" + plan.routine() + "/routine-habits/" + plan.steps().get(0) + "/pause", plan.owner());
        assertEquals(200, paused.status(), paused.body());

        // ...but the two days that were over were settled before, as planned and missed.
        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today().minusDays(2) + "&to=" + today(), plan.owner()).body());
        assertEquals(List.of("MISSED", "MISSED", "TODAY"), statuses(calendar));
        assertEquals(true, calendar.path("days").get(0).path("scheduled").asBoolean());
        // Phase 6A.1: today was planned before the change, so it stays planned (tomorrow follows the new schedule).
        assertEquals(true, calendar.path("days").get(2).path("scheduled").asBoolean(), "today keeps its plan");
    }

    // Phase 6A: an administrator changing a member's routine settles the member's days that are
    // over first, with the schedule they had, as the member's own changes do; otherwise the
    // member's past planned days would later be read as rest days.
    @Test
    void anAdministratorsScheduleChangeSettlesTheOwnersPastDaysFirst() throws Exception {
        Plan plan = plan(1);                          // planned every day
        assertEquals(200, post("/rewards/check-in", plan.owner()).status());
        jdbc.update("update reward_accounts set streak_started_on = ? where user_id = ?", today().minusDays(2), plan.owner().id());
        Account admin = register();
        jdbc.update("update users set role = 'ADMIN' where id = ?", admin.id());

        Reply deleted = send("DELETE", "/admin-api/routines/" + plan.routine(), admin, null);
        assertEquals(200, deleted.status(), deleted.body());

        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today().minusDays(2) + "&to=" + today(), plan.owner()).body());
        assertEquals(List.of("MISSED", "MISSED", "TODAY"), statuses(calendar));
        assertEquals(true, calendar.path("days").get(0).path("scheduled").asBoolean(), "settled with the schedule it had");
        // Phase 6A.1: today was planned before the change, so it stays planned (tomorrow follows the new schedule).
        assertEquals(true, calendar.path("days").get(2).path("scheduled").asBoolean(), "today keeps its plan");
    }

    // Phase 6A.1: a day seen with a routine planned stays planned. Emptying today's plan does not
    // make it a rest day, and a past day seen planned settles as planned whatever the plan is now.
    @Test
    void todaysPlanSurvivesTheMemberEmptyingIt() throws Exception {
        Plan plan = plan(1);                          // planned every day
        assertEquals(200, post("/rewards/check-in", plan.owner()).status());

        Reply paused = post("/routines/" + plan.routine() + "/routine-habits/" + plan.steps().get(0) + "/pause", plan.owner());
        assertEquals(200, paused.status(), paused.body());
        assertEquals(1, activeRows(plan.owner(), today()), "today remembered as planned");
        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today() + "&to=" + today(), plan.owner()).body());
        assertEquals(true, calendar.path("days").get(0).path("scheduled").asBoolean(), "still planned after the pause");
        assertEquals(true, json.readTree(get("/rewards/me", plan.owner()).body()).path("todayScheduled").asBoolean());

        // One day on: yesterday was seen planned (the row written then); its plan is paused now.
        jdbc.update("update reward_accounts set streak_started_on = ? where user_id = ?", today().minusDays(1), plan.owner().id());
        jdbc.update("insert into streak_active_days (user_id, local_date, created_at) values (?, ?, now())",
                plan.owner().id(), today().minusDays(1));
        JsonNode past = json.readTree(get("/rewards/streak?from=" + today().minusDays(1) + "&to=" + today(), plan.owner()).body());
        assertEquals(List.of("MISSED", "TODAY"), statuses(past), "not a rest day");
        assertEquals(true, past.path("days").get(0).path("scheduled").asBoolean());
    }

    @Test
    void anAdministratorCannotEraseAMembersPlannedToday() throws Exception {
        Plan plan = plan(1);
        assertEquals(200, post("/rewards/check-in", plan.owner()).status());
        Account admin = register();
        jdbc.update("update users set role = 'ADMIN' where id = ?", admin.id());

        Reply deleted = send("DELETE", "/admin-api/routines/" + plan.routine(), admin, null);
        assertEquals(200, deleted.status(), deleted.body());

        assertEquals(1, activeRows(plan.owner(), today()));
        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today() + "&to=" + today(), plan.owner()).body());
        assertEquals(true, calendar.path("days").get(0).path("scheduled").asBoolean());
    }

    @Test
    void aCompletionRacingAScheduleEditStaysConsistent() throws Exception {
        Plan done = plan(1);
        Plan edited = sameOwner(done, 1);
        assertEquals(200, post("/rewards/check-in", done.owner()).status());
        start(done);
        assertEquals(200, act(done, 0, "start").status());
        backdate(done, 0);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Reply>> replies = pool.invokeAll(List.of(
                    () -> act(done, 0, "complete"),
                    () -> post("/routines/" + edited.routine() + "/routine-habits/" + edited.steps().get(0) + "/pause", edited.owner())));
            assertEquals(200, replies.get(0).get().status(), replies.get(0).get().body());
            assertEquals(200, replies.get(1).get().status(), replies.get(1).get().body());
        } finally {
            pool.shutdownNow();
        }

        assertEquals("COMPLETED", jdbc.queryForObject("select status from streak_days where user_id = ? and local_date = ?",
                String.class, done.owner().id(), today()));
        assertEquals(1, (int) jdbc.queryForObject("select streak_current from reward_accounts where user_id = ?",
                Integer.class, done.owner().id()));
        assertEquals(1, activeRows(done.owner(), today()));
    }

    @Test
    void aRepeatRunAndAThirdRoutineEarnNothing() throws Exception {
        Plan first = plan(1);
        start(first);
        finish(first, 0);
        start(first);
        finish(first, 0);
        assertEquals(30L, balance(first.owner()), "the same routine again the same day");
        assertEquals(2, jdbc.queryForObject(
                "select count(*) from routine_completions where routine_id = ? and completed_at is not null", Integer.class, first.routine()),
                "both runs are still recorded as completed");

        Plan second = sameOwner(first, 1);
        start(second);
        finish(second, 0);
        Plan third = sameOwner(first, 1);
        start(third);
        JsonNode done = finish(third, 0);
        assertEquals("COMPLETED", done.path("status").asString(), "the third routine completes normally");
        assertEquals(60L, balance(first.owner()), "two rewarded routines a day");

        JsonNode me = json.readTree(get("/rewards/me", first.owner()).body());
        assertEquals(2, me.path("routineSlotsUsed").asInt());
        assertEquals(60, me.path("todayXp").asInt());
    }

    // ---- Phase 3: shop, purchases, inventory ----

    @Test
    void theShopListsTheFirstFiveItemsFirstLockedOnesIncluded() throws Exception {
        Account account = register();
        JsonNode shop = json.readTree(get("/rewards/shop", account).body());
        List<String> codes = new ArrayList<>();
        shop.path("items").forEach(item -> codes.add(item.path("code").asString()));
        // Rewards 2.0 added 25 items after these (RewardsShopV2RegressionTest).
        assertEquals(List.of("STREAK_FREEZE", "NEON_FRAME", "ELITE_BADGE", "ANIMATED_USERNAME", "AURORA_THEME"), codes.subList(0, 5));
        assertEquals(30, codes.size());
        assertEquals("LOCKED", shop.path("items").get(4).path("blockedReason").asString());
        assertEquals("NOT_ENOUGH_POINTS", shop.path("items").get(0).path("blockedReason").asString());
    }

    @Test
    void simultaneousPurchasesCannotOverspend() throws Exception {
        Account account = funded(0, 500);
        List<Reply> replies = parallel(6, () -> purchase(account, "STREAK_FREEZE", UUID.randomUUID().toString()));

        assertEquals(1, replies.stream().filter(reply -> reply.status() == 200).count(), replies.toString());
        assertEquals(5, replies.stream().filter(reply -> reply.status() == 409 && reply.body().contains("Not enough Points")).count(),
                replies.toString());
        assertEquals(100L, balance(account));
        assertEquals(1, account(account, "freeze_count"));
    }

    @Test
    void oneRequestKeySentSixTimesAtOnceChargesOnce() throws Exception {
        Account account = funded(300, 1_000);
        String requestKey = UUID.randomUUID().toString();
        List<Reply> replies = parallel(6, () -> purchase(account, "NEON_FRAME", requestKey));

        assertEquals(6, replies.stream().filter(reply -> reply.status() == 200).count(), replies.toString());
        assertEquals(1, replies.stream().filter(reply -> reply.body().contains("\"replayed\":false")).count(), replies.toString());
        assertEquals(300L, balance(account));
        assertEquals(1, jdbc.queryForObject("select count(*) from user_reward_items where user_id = ?", Integer.class, account.id()));
        assertEquals(1, jdbc.queryForObject("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE'",
                Integer.class, account.id()));
    }

    @Test
    void ownedItemsPersistEquipPerSlotAndStayPrivate() throws Exception {
        Account account = funded(750, 3_000);
        assertEquals(200, purchase(account, "NEON_FRAME", UUID.randomUUID().toString()).status());
        assertEquals(200, purchase(account, "ELITE_BADGE", UUID.randomUUID().toString()).status());
        Reply again = purchase(account, "NEON_FRAME", UUID.randomUUID().toString());
        assertEquals(409, again.status(), again.body());
        assertEquals(1_400L, balance(account), "the second frame cost nothing");

        assertEquals(409, send("PUT", "/rewards/inventory/ANIMATED_USERNAME/equip", account, null).status(), "not owned");
        assertEquals(200, send("PUT", "/rewards/inventory/NEON_FRAME/equip", account, null).status());
        assertEquals(200, send("PUT", "/rewards/inventory/ELITE_BADGE/equip", account, null).status());

        // A fresh read, as after signing in again.
        JsonNode inventory = json.readTree(get("/rewards/inventory", account).body());
        assertEquals("NEON_FRAME", inventory.path("equipped").path("PROFILE_FRAME").asString(), inventory.toString());
        assertEquals("ELITE_BADGE", inventory.path("equipped").path("BADGE").asString());
        assertEquals(2, inventory.path("items").size());

        JsonNode off = json.readTree(send("DELETE", "/rewards/inventory/NEON_FRAME/equip", account, null).body());
        assertEquals(true, off.path("equipped").path("PROFILE_FRAME").isMissingNode(), off.toString());
        assertEquals(2, off.path("items").size(), "taken off, still owned");

        Account stranger = register();
        assertEquals(0, json.readTree(get("/rewards/inventory", stranger).body()).path("items").size());
        assertEquals(409, send("PUT", "/rewards/inventory/NEON_FRAME/equip", stranger, null).status());
    }

    // Phase 5A: what a member equipped shows beside their name for others, read from the
    // database in the user data pages already get, and nothing about their Rewards account.
    @Test
    void equippedCosmeticsReachPublicUserDataAndNothingElseDoes() throws Exception {
        Account wearer = funded(2_600, 5_000);
        Account viewer = register();
        for (String code : List.of("NEON_FRAME", "ELITE_BADGE", "ANIMATED_USERNAME")) {
            assertEquals(200, purchase(wearer, code, UUID.randomUUID().toString()).status());
            assertEquals(200, send("PUT", "/rewards/inventory/" + code + "/equip", wearer, null).status());
        }

        Reply profile = get("/users/" + wearer.id() + "/profile", viewer);
        JsonNode cosmetics = json.readTree(profile.body()).path("cosmetics");
        assertEquals("NEON_FRAME", cosmetics.path("frame").asString(), profile.body());
        assertEquals("ELITE_BADGE", cosmetics.path("badge").asString());
        assertEquals("ANIMATED_USERNAME", cosmetics.path("nameEffect").asString());
        assertEquals(3, cosmetics.size());
        for (String secret : List.of("pointsBalance", "xpTotal", "freezes", "items", "acquiredAt")) {
            assertEquals(false, profile.body().contains(secret), secret + " in " + profile.body());
        }
        assertEquals(true, json.readTree(get("/users/" + viewer.id() + "/profile", wearer).body()).path("cosmetics").isMissingNode(),
                "nothing equipped, nothing sent");

        // A list: the wearer's routine comments, one lookup for the whole list.
        long routine = routine(wearer, 10);
        assertEquals(200, send("POST", "/routine-comments/" + routine, wearer, Map.of("text", "Looks good")).status());
        JsonNode comments = json.readTree(get("/routine-comments/routine/" + routine, wearer).body());
        assertEquals("ELITE_BADGE", comments.path(0).path("cosmetics").path("badge").asString(), comments.toString());

        // Taken off on the server, gone from what others see; still owned.
        assertEquals(200, send("DELETE", "/rewards/inventory/NEON_FRAME/equip", wearer, null).status());
        JsonNode after = json.readTree(get("/users/" + wearer.id() + "/profile", viewer).body()).path("cosmetics");
        assertEquals(true, after.path("frame").isMissingNode(), after.toString());
        assertEquals(3, json.readTree(get("/rewards/inventory", wearer).body()).path("items").size());

        // Nobody else can change it: the viewer's request acts on the viewer's own inventory.
        assertEquals(409, send("PUT", "/rewards/inventory/ELITE_BADGE/equip", viewer, null).status());
        assertEquals("ELITE_BADGE", json.readTree(get("/users/" + wearer.id() + "/profile", viewer).body())
                .path("cosmetics").path("badge").asString());
    }

    // Phase 5B: Aurora is owned once bought and shown only while equipped (activeTheme); switching
    // it on and off never costs Points, and only its owner can switch it.
    @Test
    void auroraShowsOnlyWhileItsOwnerHasItOnAndSwitchingCostsNothing() throws Exception {
        Account owner = funded(2_600, 2_000);
        Account stranger = funded(2_600, 2_000);
        assertEquals(409, send("PUT", "/rewards/inventory/AURORA_THEME/equip", owner, null).status(), "not owned yet");

        assertEquals(200, purchase(owner, "AURORA_THEME", UUID.randomUUID().toString()).status());
        assertEquals(500L, balance(owner));
        JsonNode bought = json.readTree(get("/rewards/inventory", owner).body());
        assertEquals(true, bought.path("enabled").asBoolean(), bought.toString());
        assertEquals(true, bought.path("activeTheme").isNull(), "bought, not switched on");

        JsonNode on = json.readTree(send("PUT", "/rewards/inventory/AURORA_THEME/equip", owner, null).body());
        assertEquals("AURORA_THEME", on.path("activeTheme").asString(), on.toString());
        JsonNode off = json.readTree(send("DELETE", "/rewards/inventory/AURORA_THEME/equip", owner, null).body());
        assertEquals(true, off.path("activeTheme").isNull(), off.toString());
        assertEquals(1, off.path("items").size(), "switched off, still owned");
        assertEquals("AURORA_THEME", json.readTree(send("PUT", "/rewards/inventory/AURORA_THEME/equip", owner, null).body())
                .path("activeTheme").asString());
        assertEquals(500L, balance(owner), "switching never charges");

        assertEquals(409, send("PUT", "/rewards/inventory/AURORA_THEME/equip", stranger, null).status());
        assertEquals(409, send("DELETE", "/rewards/inventory/AURORA_THEME/equip", stranger, null).status());
        assertEquals(true, json.readTree(get("/rewards/inventory", stranger).body()).path("activeTheme").isNull());
        assertEquals("AURORA_THEME", json.readTree(get("/rewards/inventory", owner).body()).path("activeTheme").asString(),
                "the owner's theme is untouched");
    }

    @Test
    void aFreezeBoughtAfterAMissedDayDoesNotProtectIt() throws Exception {
        Plan plan = plan(1);                          // planned every day
        assertEquals(200, post("/rewards/check-in", plan.owner()).status());
        jdbc.update("""
                update reward_accounts set streak_started_on = ?, streak_settled_through = ?, streak_current = 3,
                       streak_best = 3, points_balance = 400 where user_id = ?
                """, today().minusDays(2), today().minusDays(2), plan.owner().id());

        Reply bought = purchase(plan.owner(), "STREAK_FREEZE", UUID.randomUUID().toString());
        assertEquals(200, bought.status(), bought.body());

        JsonNode calendar = json.readTree(get("/rewards/streak?from=" + today().minusDays(1) + "&to=" + today(), plan.owner()).body());
        assertEquals(List.of("MISSED", "TODAY"), statuses(calendar));
        assertEquals(0, calendar.path("streakCurrent").asInt());
        assertEquals(1, calendar.path("freezes").asInt(), "kept for the next missed day");
    }

    @Test
    void historyShowsPurchasesAndEarningsStayEarnings() throws Exception {
        Account account = register();
        assertEquals(200, post("/rewards/check-in", account).status());
        jdbc.update("update reward_accounts set points_balance = 410 where user_id = ?", account.id());
        String requestKey = UUID.randomUUID().toString();
        assertEquals(200, purchase(account, "STREAK_FREEZE", requestKey).status());

        JsonNode history = json.readTree(get("/rewards/transactions?page=0&size=10", account).body());
        JsonNode newest = history.path("items").get(0);
        assertEquals("PURCHASE", newest.path("type").asString(), history.toString());
        assertEquals(-400, newest.path("pointsDelta").asInt());
        assertEquals("STREAK_FREEZE", newest.path("itemCode").asString());
        assertEquals(requestKey, newest.path("requestId").asString());
        assertEquals("CHECK_IN", history.path("items").get(1).path("type").asString());
        assertEquals(false, history.path("hasMore").asBoolean());

        JsonNode me = json.readTree(get("/rewards/me", account).body());
        assertEquals(10, me.path("todayPoints").asInt(), "earned today");
        assertEquals(400, me.path("todayPointsSpent").asInt());
        assertEquals(10, me.path("pointsBalance").asInt());
    }

    @Test
    void theShopTablesKeepTheirConstraints() {
        assertEquals(true, jdbc.queryForObject("""
                select pg_get_constraintdef(oid) like '%PURCHASE%FREEZE_USED%' from pg_constraint
                where conname = 'reward_transactions_type_check'
                """, Boolean.class));
        List<String> constraints = jdbc.queryForList(
                "select conname from pg_constraint where conrelid = 'user_reward_items'::regclass", String.class);
        assertEquals(true, constraints.containsAll(List.of("uk_user_reward_items_user_item", "fk_user_reward_items_user")),
                constraints.toString());
    }

    // ---- helpers ----

    // A new member holding this much XP and these Points.
    private Account funded(long xp, long points) throws Exception {
        Account account = register();
        assertEquals(200, post("/rewards/check-in", account).status());
        jdbc.update("update reward_accounts set xp_total = ?, points_balance = ? where user_id = ?", xp, points, account.id());
        return account;
    }

    private Reply purchase(Account account, String code, String requestKey) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/rewards/shop/" + code + "/purchase"))
                .header("Authorization", "Bearer " + account.token())
                .header("X-Time-Zone", zone)
                .header("Idempotency-Key", requestKey)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    private Long balanceOrNull(Account account) {
        List<Long> rows = jdbc.queryForList("select points_balance from reward_accounts where user_id = ?", Long.class, account.id());
        return rows.isEmpty() || rows.get(0) == 0 ? null : rows.get(0);
    }

    private long balance(Account account) {
        return jdbc.queryForObject("select points_balance from reward_accounts where user_id = ?", Long.class, account.id());
    }

    private long xp(Account account) {
        return jdbc.queryForObject("select xp_total from reward_accounts where user_id = ?", Long.class, account.id());
    }

    private int ledgerRows(Account account) {
        return jdbc.queryForObject("select count(*) from reward_transactions where user_id = ?", Integer.class, account.id());
    }

    private int streakRows(Account account) {
        return jdbc.queryForObject("select count(*) from streak_days where user_id = ?", Integer.class, account.id());
    }

    private int account(Account account, String column) {
        return jdbc.queryForObject("select " + column + " from reward_accounts where user_id = ?", Integer.class, account.id());
    }

    private int activeRows(Account account, LocalDate day) {
        return jdbc.queryForObject("select count(*) from streak_active_days where user_id = ? and local_date = ?",
                Integer.class, account.id(), day);
    }

    private LocalDate today() {
        return LocalDate.now(ZoneId.of(zone));
    }

    private List<String> statuses(JsonNode calendar) {
        List<String> statuses = new ArrayList<>();
        calendar.path("days").forEach(day -> statuses.add(day.path("status").asString()));
        return statuses;
    }

    private <T> List<T> parallel(int count, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            List<Callable<T>> tasks = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                tasks.add(task);
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : pool.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static String calmZone() {
        for (String candidate : List.of("Asia/Almaty", "Europe/London", "America/New_York", "Asia/Tokyo", "Pacific/Honolulu")) {
            int hour = ZonedDateTime.now(ZoneId.of(candidate)).getHour();
            if (hour >= 1 && hour <= 21) {
                return candidate;
            }
        }
        return "Asia/Almaty";
    }

    private static String join(List<Long> ids) {
        return String.join(",", ids.stream().map(String::valueOf).toList());
    }

    // Habits of one minute each, so the routine's duration always matches and it can start.
    private Plan plan(int habits) throws Exception {
        return sameOwner(new Plan(register(), 0, List.of()), habits);
    }

    private Plan sameOwner(Plan other, int habits) throws Exception {
        Account owner = other.owner();
        long routine = routine(owner, habits);
        for (int i = 1; i <= habits; i++) {
            Reply reply = send("POST", "/routines/" + routine + "/habits", owner,
                    Map.of("title", "Habit " + i, "description", "Habit " + i + " description", "durationMinutes", 1));
            assertEquals(200, reply.status(), reply.body());
        }
        List<Long> steps = jdbc.queryForList(
                "select id from routine_habits where routine_id = ? order by position", Long.class, routine);
        return new Plan(owner, routine, steps);
    }

    private JsonNode start(Plan plan) throws Exception {
        Reply reply = post("/routine-runs/" + plan.routine() + "/start", plan.owner());
        assertEquals(200, reply.status(), reply.body());
        return json.readTree(reply.body());
    }

    private Reply act(Plan plan, int index, String action) throws Exception {
        return post("/routine-runs/" + plan.routine() + "/routine-habits/" + plan.steps().get(index) + "/" + action, plan.owner());
    }

    private void backdate(Plan plan, int index) {
        jdbc.update("""
                update habit_completions set started_at = started_at - interval '2 hours'
                where routine_habit_id = ? and started_at is not null and completed_at is null
                """, plan.steps().get(index));
    }

    // Starts the habit and moves its start back so its timer has already run out.
    private JsonNode finish(Plan plan, int index) throws Exception {
        Reply started = act(plan, index, "start");
        assertEquals(200, started.status(), started.body());
        backdate(plan, index);
        Reply reply = act(plan, index, "complete");
        assertEquals(200, reply.status(), reply.body());
        return json.readTree(reply.body());
    }

    private Account register() throws Exception {
        Reply reply = send("POST", "/auth/register", null, Map.of(
                "name", "Rewards QA",
                "email", "rewards_" + UUID.randomUUID().toString().substring(0, 12) + "@audit.test",
                "password", "Audit#12345"));
        assertEquals(200, reply.status(), reply.body());
        JsonNode node = json.readTree(reply.body());
        return new Account(node.path("user").path("id").asLong(), node.path("token").asString());
    }

    private long routine(Account owner, int minutes) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "Rewards " + UUID.randomUUID().toString().substring(0, 6));
        fields.put("description", "Rewards check");
        fields.put("category", "Morning");
        fields.put("durationMinutes", String.valueOf(minutes));
        fields.put("isPublic", "false");

        StringBuilder body = new StringBuilder();
        fields.forEach((key, value) -> body.append("--").append(BOUNDARY).append("\r\n")
                .append("Content-Disposition: form-data; name=\"").append(key).append("\"\r\n\r\n")
                .append(value).append("\r\n"));
        body.append("--").append(BOUNDARY).append("--\r\n");

        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/routines"))
                .header("Authorization", "Bearer " + owner.token())
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body()).path("id").asLong();
    }

    private Reply get(String path, Account account) throws Exception {
        return send("GET", path, account, null);
    }

    private Reply post(String path, Account account) throws Exception {
        return send("POST", path, account, null);
    }

    private Reply send(String method, String path, Account account, Map<String, ?> payload) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri(path)).header("X-Time-Zone", zone);
        if (account != null) {
            builder.header("Authorization", "Bearer " + account.token());
        }
        if (payload != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, payload == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
