package com.copymylife.copymylife.feature;

import com.copymylife.copymylife.model.RewardItem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rewards purchase concurrency, as invariants that hold in every thread order (the outcome of a
 * race between purchases that compete for one balance depends on who gets the lock first; what must
 * never depend on it is below). Several rounds each, with a start barrier so the requests really
 * overlap. The same Rewards 2.0 application context as the other Rewards tests. Needs TEST_DB_URL
 * (a local *_test database); every account is a synthetic test account.
 *
 * Invariants checked: one Idempotency-Key makes one purchase and one charge; a permanent item is
 * owned once however many requests ask for it; the balance never goes below zero and is exactly
 * the start minus the ledger's purchases; each charge is one ownership row and each ownership row
 * one charge; the Streak Freeze limit holds; a retry returns the first answer and charges nothing.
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
class RewardsPurchaseConcurrencyRegressionTest extends AdminRewardsTestSupport {

    private static final int ROUNDS = 12;
    private static final String REASON = "Purchase concurrency test";

    private Account admin;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_user_reward_items_equipped_slot "
                + "ON user_reward_items (user_id, slot) WHERE equipped");
        applyAdminMigration();
        admin = admin("Purchase Concurrency Admin");
    }

    // ---- helpers ----

    private static int price(String code) {
        return RewardItem.valueOf(code).getPrice();
    }

    /** A member with level 50 XP and exactly this many Points (the check-in adds 10, so one grant less). */
    private Account buyerWith(String name, int points) throws Exception {
        Account member = member(name);
        assertEquals(200, post("/admin-api/rewards/users/" + member.id() + "/grants", admin,
                grant("XP", 28_000, REASON), key()).status());
        assertEquals(200, post("/admin-api/rewards/users/" + member.id() + "/grants", admin,
                grant("POINTS", points - 10, REASON), key()).status());
        assertEquals(points, points(member));
        return member;
    }

    private Reply buy(Account who, String code, String requestKey) throws Exception {
        return post("/rewards/shop/" + code + "/purchase", who, null, requestKey);
    }

    /** Every call at the same moment, results in call order. */
    private List<Reply> together(List<Callable<Reply>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(2, calls.size()));
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Reply>> futures = new ArrayList<>();
        for (Callable<Reply> call : calls) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return call.call();
            }));
        }
        assertTrue(ready.await(20, TimeUnit.SECONDS));
        go.countDown();
        List<Reply> replies = new ArrayList<>();
        for (Future<Reply> future : futures) {
            replies.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        return replies;
    }

    private long purchaseRows(Account who) {
        return count("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE'", who.id());
    }

    private long spent(Account who) {
        return jdbc.queryForObject("select -coalesce(sum(points_delta), 0) from reward_transactions "
                + "where user_id = ? and type = 'PURCHASE'", Long.class, who.id());
    }

    private long ownedRows(Account who) {
        return count("select count(*) from user_reward_items where user_id = ?", who.id());
    }

    /** The invariants every buyer must satisfy after any mix of purchases. */
    private void assertConsistent(Account buyer, long startPoints, String context) {
        long balance = points(buyer);
        assertTrue(balance >= 0, context + ": balance below zero: " + balance);
        assertEquals(startPoints - spent(buyer), balance, context + ": the balance is the start minus the ledger's purchases");
        assertEquals(purchaseRows(buyer), ownedRows(buyer) + freezesBought(buyer), context + ": each charge is one item or Freeze");
        assertEquals(0, count("select count(*) from (select item_code from user_reward_items where user_id = ? "
                + "group by item_code having count(*) > 1) d", buyer.id()), context + ": no item owned twice");
        assertEquals(0, count("select count(*) from (select idempotency_key from reward_transactions where user_id = ? "
                + "and idempotency_key is not null group by idempotency_key having count(*) > 1) d", buyer.id()),
                context + ": a key is in the ledger once");
    }

    private long freezesBought(Account buyer) {
        return count("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE' and item_code = 'STREAK_FREEZE'",
                buyer.id());
    }

    // ---- one key ----

    @Test
    void oneKeySentManyTimesAtOnceBuysOnceAndChargesOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Same Key " + round, 5_000);
            String requestKey = key();
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> buy(buyer, "EMBER_FRAME", requestKey));
            }
            List<Reply> replies = together(calls);

            long fresh = 0;
            for (Reply reply : replies) {
                assertEquals(200, reply.status(), "round " + round + ": " + reply.body());
                if (!reply.json().path("replayed").asBoolean()) {
                    fresh++;
                }
            }
            assertEquals(1, fresh, "round " + round + ": exactly one request does the purchase, the rest replay it");
            assertEquals(1, purchaseRows(buyer), "round " + round);
            assertEquals(5_000 - price("EMBER_FRAME"), points(buyer), "round " + round + ": charged once");
            assertConsistent(buyer, 5_000, "same key, round " + round);
        }
    }

    @Test
    void theSameKeyForAnotherItemIsRefusedAndNeverBuysTwo() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Key Reuse " + round, 8_000);
            String requestKey = key();
            List<Callable<Reply>> calls = new ArrayList<>();
            for (String code : List.of("EMBER_FRAME", "FROST_FRAME", "EXPLORER_BADGE", "SUNSET_BACKGROUND")) {
                calls.add(() -> buy(buyer, code, requestKey));
            }
            List<Reply> replies = together(calls);

            long accepted = replies.stream().filter(reply -> reply.status() == 200).count();
            assertEquals(1, accepted, "round " + round + ": one key, one item: " + replies);
            assertTrue(replies.stream().filter(reply -> reply.status() != 200).allMatch(reply -> reply.status() == 409),
                    "round " + round + ": the others are refused with 409");
            assertEquals(1, purchaseRows(buyer), "round " + round);
            assertConsistent(buyer, 8_000, "key reuse, round " + round);
        }
    }

    @Test
    void aRetryAfterTheAnswerReturnsTheFirstResultAndChargesNothing() throws Exception {
        Account buyer = buyerWith("Retrying Buyer", 3_000);
        String requestKey = key();
        JsonNode first = buy(buyer, "FROST_FRAME", requestKey).json();
        long afterFirst = points(buyer);
        assertEquals(3_000 - price("FROST_FRAME"), afterFirst);

        for (int i = 0; i < 3; i++) {
            Reply retry = buy(buyer, "FROST_FRAME", requestKey);
            assertEquals(200, retry.status(), retry.body());
            assertTrue(retry.json().path("replayed").asBoolean());
            assertEquals(first.path("transactionId").asLong(), retry.json().path("transactionId").asLong(), "the same ledger row");
            assertEquals(afterFirst, points(buyer), "a retry charges nothing");
        }
        // Even after the Points are gone, the old key still answers with the first purchase.
        assertEquals(409, buy(buyer, "MYTHIC_BADGE", key()).status());
        assertEquals(200, buy(buyer, "FROST_FRAME", requestKey).status());
        assertEquals(1, purchaseRows(buyer));
        assertConsistent(buyer, 3_000, "retry");
    }

    // ---- one item, many keys ----

    @Test
    void aPermanentItemAskedForWithManyKeysAtOnceIsOwnedAndPaidOnce() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Many Keys " + round, 6_000);
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String requestKey = key();
                calls.add(() -> buy(buyer, "GALAXY_FRAME", requestKey));
            }
            List<Reply> replies = together(calls);

            assertEquals(1, replies.stream().filter(reply -> reply.status() == 200).count(), "round " + round + ": " + replies);
            assertTrue(replies.stream().filter(reply -> reply.status() != 200).allMatch(reply -> reply.status() == 409
                    && reply.message().contains("already own")), "round " + round + ": the rest are told they own it");
            assertEquals(6_000 - price("GALAXY_FRAME"), points(buyer), "round " + round + ": charged once");
            assertEquals(1, ownedRows(buyer), "round " + round);
            assertConsistent(buyer, 6_000, "many keys, round " + round);
        }
    }

    // ---- one balance, many items ----

    @Test
    void purchasesCompetingForOneBalanceNeverOverdrawAndStayConsistent() throws Exception {
        List<String> codes = List.of("GALAXY_FRAME", "LEGEND_BADGE", "TYPEWRITER_NAME", "SUNSET_BACKGROUND", "SAKURA_THEME",
                "OCEAN_WAVES_BACKGROUND");
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Competing " + round, 4_050);
            List<Callable<Reply>> calls = new ArrayList<>();
            for (String code : codes) {
                calls.add(() -> buy(buyer, code, key()));
            }
            List<Reply> replies = together(calls);

            Set<String> bought = new HashSet<>();
            for (int i = 0; i < replies.size(); i++) {
                Reply reply = replies.get(i);
                assertTrue(reply.status() == 200 || reply.status() == 409, "round " + round + ": " + reply);
                if (reply.status() == 200) {
                    bought.add(codes.get(i));
                } else {
                    assertTrue(reply.message().contains("Not enough Points"), "round " + round + ": " + reply.body());
                }
            }
            assertEquals(bought.stream().mapToLong(RewardsPurchaseConcurrencyRegressionTest::price).sum(), spent(buyer),
                    "round " + round + ": exactly the accepted purchases are charged");
            assertEquals(bought.size(), purchaseRows(buyer), "round " + round);
            assertTrue(!bought.isEmpty(), "round " + round + ": at least one purchase fits 4,050 Points");
            assertConsistent(buyer, 4_050, "competing, round " + round);
        }
    }

    @Test
    void twoPurchasesThatTogetherCostMoreThanTheBalanceAllowOnlyOne() throws Exception {
        // SUNSET_BACKGROUND (800) + NEON_FRAME (700) = 1,500 against 1,000 Points.
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Overdraw " + round, 1_000);
            List<Reply> replies = together(List.of(
                    () -> buy(buyer, "SUNSET_BACKGROUND", key()),
                    () -> buy(buyer, "NEON_FRAME", key())));
            assertEquals(1, replies.stream().filter(reply -> reply.status() == 200).count(), "round " + round + ": " + replies);
            long left = points(buyer);
            assertTrue(left == 200 || left == 300, "round " + round + ": balance " + left);
            assertConsistent(buyer, 1_000, "overdraw, round " + round);
        }
    }

    // ---- Streak Freeze limit ----

    @Test
    void theFreezeLimitHoldsWhenFreezesAreBoughtAtTheSameTime() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Account buyer = buyerWith("Freezes " + round, 5_000);
            List<Callable<Reply>> calls = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                calls.add(() -> buy(buyer, "STREAK_FREEZE", key()));
            }
            List<Reply> replies = together(calls);

            assertEquals(2, replies.stream().filter(reply -> reply.status() == 200).count(),
                    "round " + round + ": at most two Freezes can be held: " + replies);
            assertEquals(2, freezes(buyer), "round " + round);
            assertEquals(5_000 - 2L * price("STREAK_FREEZE"), points(buyer), "round " + round);
            assertConsistent(buyer, 5_000, "freezes, round " + round);
        }
    }
}
