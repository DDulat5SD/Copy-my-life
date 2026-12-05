package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rewards 2.0 against a real database, in one application context: 50 levels on every surface
 * that shows one, the 30-item shop priced and locked by the server, purchases that charge once
 * however often they are sent (also at the same moment) and never overdraw, one equipped item
 * per slot including the new profile background, which other members see on the public profile,
 * premium themes only for their owner, administrators gifting any new item to one member and
 * taking it back, and the ledger and db/manual/rewards_shop_v2_verify.sql staying clean. Ends
 * with the shop, inventory, profile backgrounds and themes in headless Chrome
 * (rewards-shop-v2-check.mjs). Points and XP come from administrator grants, so every balance
 * matches its ledger. Needs TEST_DB_URL (a local *_test database); the browser part also needs
 * node and Chrome.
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
                // Large enough to reach level 50 in a few grants.
                "app.rewards.admin.max-points=50000",
                "app.rewards.admin.max-xp=30000"
        }
)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RewardsShopV2RegressionTest extends AdminRewardsTestSupport {

    private static final String REASON = "Rewards 2.0 release test";

    private Account admin;

    @BeforeAll
    void prepare() throws Exception {
        refuseNonTestDatabase();
        // The production schema: Hibernate's tables, the one index of rewards_items.sql Hibernate
        // cannot make (the whole script again would narrow the ledger's type check once
        // administrator rows exist), and rewards_admin.sql.
        jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_user_reward_items_equipped_slot "
                + "ON user_reward_items (user_id, slot) WHERE equipped");
        applyAdminMigration();
        admin = admin("Rewards Two Admin");
    }

    private JsonNode ok(Reply reply) {
        assertEquals(200, reply.status(), reply.body());
        return reply.json();
    }

    // A member with this much XP and these Points (plus the check-in's 10), through the ledger.
    private Account rich(String name, int xp, int points) throws Exception {
        Account member = member(name);
        if (xp > 0) {
            ok(post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("XP", xp, REASON), key()));
        }
        if (points > 0) {
            ok(post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("POINTS", points, REASON), key()));
        }
        return member;
    }

    private Reply buy(Account who, String code, String requestKey) throws Exception {
        return post("/rewards/shop/" + code + "/purchase", who, null, requestKey);
    }

    private Reply equip(Account who, String code, boolean on) throws Exception {
        return send(on ? "PUT" : "DELETE", "/rewards/inventory/" + code + "/equip", who, null, null);
    }

    private Map<String, JsonNode> shopItems(Account who) throws Exception {
        Map<String, JsonNode> items = new LinkedHashMap<>();
        ok(get("/rewards/shop", who)).path("items").forEach(item -> items.put(item.path("code").asString(), item));
        return items;
    }

    // ---- levels and catalog ----

    @Test
    @Order(1)
    void fiftyLevelsShowTheSameEverywhere() throws Exception {
        Account member = rich("Level Climber", 2_490, 0);   // 2,500 XP with the check-in's nothing: grants only
        JsonNode me = ok(get("/rewards/me", member));
        assertEquals(9, me.path("level").asInt(), "2,490 XP");
        assertEquals(50, me.path("maxLevel").asInt());

        ok(post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("XP", 10, REASON), key()));
        me = ok(get("/rewards/me", member));
        assertEquals(10, me.path("level").asInt(), "2,500 XP is still level 10");
        assertEquals(2_900, me.path("nextLevelXp").asInt(), "and leads on to level 11");

        ok(post("/admin-api/rewards/users/" + member.id() + "/grants", admin, grant("XP", 27_500, REASON), key()));
        me = ok(get("/rewards/me", member));
        assertEquals(30_000, me.path("xpTotal").asLong());
        assertEquals(50, me.path("level").asInt());
        assertTrue(me.path("nextLevelXp").isNull(), "MAX LEVEL: " + me);
        assertEquals(100, me.path("levelProgressPercent").asInt());

        JsonNode detail = ok(get("/admin-api/rewards/users/" + member.id(), admin));
        assertEquals(50, detail.path("account").path("level").asInt(), "the administrator sees the same level");
        JsonNode config = ok(get("/admin-api/rewards/config", admin));
        assertEquals(50, config.path("levelXp").size());
        assertEquals(28_000, config.path("levelXp").get(49).asInt());
        assertEquals(30, config.path("catalog").size());
        assertEquals(50, ok(get("/rewards/shop", member)).path("level").asInt());
    }

    @Test
    @Order(2)
    void theShopHasThirtyItemsInSixCategoriesPricedByTheServer() throws Exception {
        Account member = member("Window Shopper");
        JsonNode shop = ok(get("/rewards/shop", member));
        assertEquals(2, shop.path("catalogVersion").asInt());
        assertEquals(30, shop.path("items").size());
        Map<String, Integer> perCategory = new LinkedHashMap<>();
        Set<String> rarities = new HashSet<>();
        shop.path("items").forEach(item -> {
            perCategory.merge(item.path("category").asString(), 1, Integer::sum);
            rarities.add(item.path("rarity").asString());
        });
        assertEquals(Map.of("STREAK_FREEZE", 1, "PROFILE_FRAME", 6, "BADGE", 6, "USERNAME_EFFECT", 6,
                "PROFILE_BACKGROUND", 6, "THEME", 5), perCategory);
        assertEquals(Set.of("COMMON", "RARE", "EPIC", "LEGENDARY"), rarities);

        Map<String, JsonNode> items = shopItems(member);
        assertEquals(400, items.get("STREAK_FREEZE").path("price").asInt(), "Rewards 1.0 prices unchanged");
        assertEquals(1500, items.get("AURORA_THEME").path("price").asInt());
        assertEquals(10, items.get("AURORA_THEME").path("requiredLevel").asInt());
        JsonNode nebula = items.get("NEBULA_THEME");
        assertEquals(7500, nebula.path("price").asInt());
        assertEquals(50, nebula.path("requiredLevel").asInt());
        assertEquals("LOCKED", nebula.path("blockedReason").asString());
        assertEquals(28_000, nebula.path("xpToUnlock").asLong());

        Reply locked = buy(member, "NEBULA_THEME", key());
        assertEquals(409, locked.status(), "the level is checked on the server");
        assertTrue(locked.message().contains("level 50"), locked.body());
        assertEquals(404, buy(member, "FREE_GOLD_FRAME", key()).status(), "no item outside the catalog");
    }

    // ---- purchases ----

    @Test
    @Order(3)
    void purchasesChargeOnceAndNeverOverdraw() throws Exception {
        Account buyer = rich("Careful Buyer", 28_000, 4_990);   // 5,000 Points with the check-in
        String requestKey = key();
        JsonNode first = ok(buy(buyer, "EMBER_FRAME", requestKey));
        JsonNode again = ok(buy(buyer, "EMBER_FRAME", requestKey));
        assertFalse(first.path("replayed").asBoolean());
        assertTrue(again.path("replayed").asBoolean(), "a double click replays the first answer");
        assertEquals(4_050, points(buyer));
        assertEquals(1, count("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE'", buyer.id()));
        assertEquals(409, buy(buyer, "EMBER_FRAME", key()).status(), "owned once");

        Reply tooDear = buy(buyer, "MYTHIC_BADGE", key());
        assertEquals(409, tooDear.status(), "6,200 of 4,050 Points");
        assertTrue(tooDear.message().contains("Not enough Points"), tooDear.body());
        assertEquals(4_050, points(buyer), "nothing charged when refused");

        // Five different items at the same moment, 10,150 Points between them, 4,050 held: what
        // goes through never takes the balance below zero, and each charge is one ledger row.
        List<String> codes = List.of("GALAXY_FRAME", "LEGEND_BADGE", "TYPEWRITER_NAME", "SUNSET_BACKGROUND", "SAKURA_THEME");
        // And the same request three times at once, which buys at most once.
        String sameKey = key();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Callable<Reply>> calls = new ArrayList<>();
        codes.forEach(code -> calls.add(() -> buy(buyer, code, key())));
        for (int i = 0; i < 3; i++) {
            calls.add(() -> buy(buyer, "OCEAN_WAVES_BACKGROUND", sameKey));
        }
        List<Integer> statuses = new ArrayList<>();
        List<Reply> replies = new ArrayList<>();
        for (Future<Reply> reply : pool.invokeAll(calls)) {
            Reply answered = reply.get();
            replies.add(answered);
            statuses.add(answered.status());
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        assertTrue(statuses.stream().allMatch(status -> status == 200 || status == 409), statuses.toString());

        long spent = jdbc.queryForObject("select -coalesce(sum(points_delta), 0) from reward_transactions "
                + "where user_id = ? and type = 'PURCHASE'", Long.class, buyer.id());
        assertTrue(points(buyer) >= 0, "never below zero");
        assertEquals(5_000 - spent, points(buyer), "the balance is exactly what the ledger says");
        // One key, at most one purchase, whatever the order. Whether the Ocean Waves request gets in at all
        // depends on who takes the user's lock first: the five other purchases can use up the balance before
        // it (then all three copies are refused for Points and nothing is written). What must hold in
        // every order: the three copies never buy twice, they agree with the ledger, and a refusal is for Points.
        List<Reply> sameKeyReplies = replies.subList(codes.size(), replies.size());
        long oceanRows = count("select count(*) from reward_transactions where user_id = ? and item_code = 'OCEAN_WAVES_BACKGROUND'",
                buyer.id());
        assertTrue(oceanRows <= 1, "one key, at most one purchase");
        assertEquals(oceanRows == 1, sameKeyReplies.stream().anyMatch(reply -> reply.status() == 200),
                "the answers agree with the ledger: " + sameKeyReplies);
        if (oceanRows == 1) {
            assertEquals(1, sameKeyReplies.stream().filter(reply -> reply.status() == 200 && !reply.json().path("replayed").asBoolean()).count(),
                    "exactly one copy does the purchase: " + sameKeyReplies);
        } else {
            assertTrue(sameKeyReplies.stream().allMatch(reply -> reply.status() == 409 && reply.message().contains("Not enough Points")),
                    "refused only for Points: " + sameKeyReplies);
        }
        assertEquals(count("select count(*) from reward_transactions where user_id = ? and type = 'PURCHASE'", buyer.id()),
                count("select count(*) from user_reward_items where user_id = ?", buyer.id()), "each charge one item");
    }

    // ---- equipment, the public profile and themes ----

    @Test
    @Order(4)
    void everySlotHoldsOneItemAndTheBackgroundIsPublic() throws Exception {
        Account wearer = rich("Profile Wearer", 28_000, 30_000);
        Account visitor = member("Profile Visitor");
        for (String code : List.of("EMBER_FRAME", "DIAMOND_FRAME", "EXPLORER_BADGE", "GRADIENT_NAME", "COSMIC_NAME",
                "SUNSET_BACKGROUND", "ROYAL_PALACE_BACKGROUND")) {
            ok(buy(wearer, code, key()));
        }
        assertEquals(409, equip(wearer, "NIGHT_CITY_BACKGROUND", true).status(), "not owned");
        assertEquals(400, equip(wearer, "STREAK_FREEZE", true).status(), "never equipped");
        for (String code : List.of("EMBER_FRAME", "DIAMOND_FRAME", "EXPLORER_BADGE", "GRADIENT_NAME", "COSMIC_NAME",
                "SUNSET_BACKGROUND", "ROYAL_PALACE_BACKGROUND")) {
            ok(equip(wearer, code, true));
        }
        JsonNode equipped = ok(get("/rewards/inventory", wearer)).path("equipped");
        assertEquals("DIAMOND_FRAME", equipped.path("PROFILE_FRAME").asString(), "the second frame took the first off");
        assertEquals("COSMIC_NAME", equipped.path("USERNAME_EFFECT").asString());
        assertEquals("ROYAL_PALACE_BACKGROUND", equipped.path("PROFILE_BACKGROUND").asString());
        assertEquals(0, count("select count(*) from (select slot from user_reward_items where user_id = ? and equipped "
                + "group by slot having count(*) > 1) twice", wearer.id()));

        JsonNode seen = ok(get("/users/" + wearer.id() + "/profile", visitor)).path("cosmetics");
        assertEquals("DIAMOND_FRAME", seen.path("frame").asString());
        assertEquals("EXPLORER_BADGE", seen.path("badge").asString());
        assertEquals("COSMIC_NAME", seen.path("nameEffect").asString());
        assertEquals("ROYAL_PALACE_BACKGROUND", seen.path("background").asString(), "others see the background");
        assertTrue(ok(get("/users/me", wearer)).path("cosmetics").path("background").asString().equals("ROYAL_PALACE_BACKGROUND"));

        ok(equip(wearer, "ROYAL_PALACE_BACKGROUND", false));
        assertTrue(ok(get("/users/" + wearer.id() + "/profile", visitor)).path("cosmetics").path("background").isMissingNode(),
                "taken off, gone from the public profile");
        assertEquals(2, count("select count(*) from user_reward_items where user_id = ? and slot = 'PROFILE_BACKGROUND'",
                wearer.id()), "both backgrounds still owned");
    }

    @Test
    @Order(5)
    void premiumThemesAreTheOwnersOnly() throws Exception {
        Account owner = rich("Theme Owner", 28_000, 20_000);
        Account stranger = rich("Theme Stranger", 28_000, 0);
        assertEquals(409, equip(owner, "OCEAN_THEME", true).status(), "a theme not bought cannot be switched on");
        assertNull(textOrNull(ok(get("/rewards/inventory", owner)).path("activeTheme")));

        ok(buy(owner, "OCEAN_THEME", key()));
        ok(buy(owner, "NEBULA_THEME", key()));
        assertEquals("OCEAN_THEME", ok(equip(owner, "OCEAN_THEME", true)).path("activeTheme").asString());
        assertEquals(409, equip(owner, "CYBERPUNK_THEME", true).status(), "owned themes only");
        assertEquals("OCEAN_THEME", ok(get("/rewards/inventory", owner)).path("activeTheme").asString(), "unchanged by the refusal");
        assertEquals("NEBULA_THEME", ok(equip(owner, "NEBULA_THEME", true)).path("activeTheme").asString(), "one theme at a time");
        assertEquals(1, count("select count(*) from user_reward_items where user_id = ? and slot = 'THEME' and equipped", owner.id()));

        assertNull(textOrNull(ok(get("/rewards/inventory", stranger)).path("activeTheme")), "nothing leaks to another account");
        assertEquals(409, equip(stranger, "NEBULA_THEME", true).status());
        assertTrue(ok(get("/users/" + owner.id() + "/profile", stranger)).path("cosmetics").path("theme").isMissingNode(),
                "themes are never part of the public cosmetics");
        assertNull(textOrNull(ok(equip(owner, "NEBULA_THEME", false)).path("activeTheme")));
    }

    private static String textOrNull(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : node.asString();
    }

    // ---- administrators ----

    @Test
    @Order(6)
    void administratorsGiftAnyNewItemToOneMemberAndTakeItBack() throws Exception {
        Account member = member("Gift Receiver");
        Account bystander = member("Gift Bystander");
        long audit = auditRows();

        Reply belowLevel = post("/admin-api/rewards/users/" + member.id() + "/gifts", admin,
                gift("MYTHIC_BADGE", REASON, false), key());
        assertEquals(409, belowLevel.status(), "the shop's level counts unless overridden: " + belowLevel.body());
        String giftKey = key();
        JsonNode given = ok(post("/admin-api/rewards/users/" + member.id() + "/gifts", admin,
                gift("MYTHIC_BADGE", REASON, true), giftKey));
        ok(post("/admin-api/rewards/users/" + member.id() + "/gifts", admin, gift("MYTHIC_BADGE", REASON, true), giftKey));
        ok(post("/admin-api/rewards/users/" + member.id() + "/gifts", admin, gift("NORTHERN_LIGHTS_BACKGROUND", REASON, true), key()));
        assertEquals(10, points(member), "gifts cost the member nothing");
        assertEquals(0, count("select count(*) from user_reward_items where user_id = ?", bystander.id()), "one member only");

        JsonNode detail = ok(get("/admin-api/rewards/users/" + member.id(), admin));
        Set<String> owned = new HashSet<>();
        detail.path("items").forEach(item -> owned.add(item.path("code").asString() + ":" + item.path("slot").asString()));
        assertEquals(Set.of("MYTHIC_BADGE:BADGE", "NORTHERN_LIGHTS_BACKGROUND:PROFILE_BACKGROUND"), owned);

        ok(equip(member, "MYTHIC_BADGE", true));
        ok(equip(member, "NORTHERN_LIGHTS_BACKGROUND", true));
        ok(post("/admin-api/rewards/actions/" + given.path("actionId").asLong() + "/corrections", admin,
                Map.of("reason", "Given to the wrong member"), key()));
        JsonNode after = ok(get("/rewards/inventory", member));
        assertEquals(1, after.path("items").size(), "the badge is taken back");
        assertEquals("NORTHERN_LIGHTS_BACKGROUND", after.path("equipped").path("PROFILE_BACKGROUND").asString());
        assertTrue(after.path("equipped").path("BADGE").isMissingNode());
        assertEquals(audit + 3, auditRows(), "two gifts and one correction, all in the audit log");

        assertEquals(403, post("/admin-api/rewards/users/" + member.id() + "/gifts", member,
                gift("NEBULA_THEME", REASON, true), key()).status(), "members cannot gift themselves");
        assertEquals(0, count("select count(*) from user_reward_items where user_id = ? and item_code = 'NEBULA_THEME'", member.id()));
        assertEquals(400, post("/admin-api/rewards/users/" + member.id() + "/gifts", admin,
                gift("NOT_AN_ITEM", REASON, true), key()).status(), "only catalog items");
    }

    // ---- the browser ----

    @Test
    @Order(7)
    void theShopInventoryBackgroundsAndThemesWorkInTheBrowser() throws Exception {
        String chrome = findChrome();
        Assumptions.assumeTrue(chrome != null && nodeAvailable(), "Chrome or node not found");

        Account owner = rich("Browser Owner", 28_000, 40_000);
        Account viewer = member("Browser Viewer");
        for (String code : List.of("EMBER_FRAME", "GRADIENT_NAME", "EXPLORER_BADGE", "SUNSET_BACKGROUND",
                "OCEAN_THEME", "NEBULA_THEME", "AURORA_THEME")) {
            ok(buy(owner, code, key()));
        }
        for (String code : List.of("EMBER_FRAME", "GRADIENT_NAME", "SUNSET_BACKGROUND")) {
            ok(equip(owner, code, true));
        }

        Map<String, Object> fixtures = new LinkedHashMap<>();
        fixtures.put("base", "http://127.0.0.1:" + port);
        fixtures.put("ownerToken", owner.token());
        fixtures.put("ownerId", owner.id());
        fixtures.put("viewerToken", viewer.token());
        fixtures.put("disposable", "FROST_FRAME");
        fixtures.put("restoreFrame", "EMBER_FRAME");
        Path dir = Files.createTempDirectory("rewards-v2-browser");
        Files.writeString(dir.resolve("fixtures.json"), json.writeValueAsString(fixtures));
        Process process = new ProcessBuilder("node", "src/test/e2e/rewards-shop-v2-check.mjs", chrome,
                dir.resolve("fixtures.json").toString(), dir.resolve("results.json").toString())
                .redirectErrorStream(true).redirectOutput(dir.resolve("node.log").toFile()).start();
        if (!process.waitFor(6, TimeUnit.MINUTES)) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            throw new AssertionError("Browser check timed out: " + readQuietly(dir.resolve("node.log")));
        }
        assertEquals(0, process.exitValue(), () -> readQuietly(dir.resolve("node.log")));
        JsonNode r = json.readTree(Files.readString(dir.resolve("results.json")));
        String all = r.toString();

        JsonNode shop = r.path("shop");
        assertEquals(30, shop.path("total").asInt(), all);
        assertEquals(Map.of("ALL", 30, "STREAK_FREEZE", 1, "PROFILE_FRAME", 6, "BADGE", 6, "USERNAME_EFFECT", 6,
                "PROFILE_BACKGROUND", 6, "THEME", 5), json.convertValue(shop.path("categories"), Map.class));
        assertEquals(6, shop.path("searchFrame").size(), shop.toString());
        assertEquals("NEBULA_THEME", shop.path("mostExpensive").asString());
        assertEquals("STREAK_FREEZE", shop.path("lowestLevel").asString());
        assertEquals(7, shop.path("owned").size(), shop.toString());
        assertEquals(0, shop.path("locked").asInt(), "level 50 unlocks everything");
        assertEquals(List.of("Common", "Epic", "Legendary", "Rare"), json.convertValue(shop.path("rarities"), List.class));
        assertTrue(shop.path("previewFrame").path("frame").asBoolean(), shop.toString());
        assertTrue(shop.path("previewFrame").path("name").asString().contains("Browser Owner"), "on the member's own name");
        assertTrue(shop.path("previewBackground").path("background").asBoolean(), shop.toString());
        assertTrue(shop.path("previewBackground").path("backgroundArt").asString().startsWith("url("), shop.toString());
        assertTrue(shop.path("previewTheme").path("theme").asBoolean(), shop.toString());
        assertTrue(shop.path("previewBadge").path("badge").asBoolean(), shop.toString());
        assertTrue(shop.path("unchangedByPreview").asBoolean(), "previews never equip anything");
        assertEquals("original", shop.path("themeAfterPreview").asString());
        assertTrue(shop.path("overflow").asInt() <= 0, "no sideways scrolling: " + shop.path("overflow"));

        JsonNode bought = r.path("buy");
        assertEquals("Purchase complete", bought.path("done").asString(), bought.toString());
        assertEquals("Owned", bought.path("chip").asString());
        assertEquals("FROST_FRAME", bought.path("equipped").path("PROFILE_FRAME").asString(), bought.toString());
        assertTrue(bought.path("after").path("PROFILE_FRAME").isMissingNode(), "unequipped again");
        assertTrue(bought.path("ringOnProfile").asString().contains("cml-frame-frost"), "Profile redrew with it: " + bought);
        assertEquals(1, count("select count(*) from user_reward_items where user_id = ? and item_code = 'FROST_FRAME'", owner.id()));

        JsonNode own = r.path("ownCard");
        assertTrue(own.path("classes").asString().contains("cml-bg-sunset") && own.path("art").asBoolean(), own.toString());
        assertTrue(own.path("nameBelowBand").asBoolean(), "the band never covers the name: " + own);
        assertTrue(own.path("nameHtml").asString().contains("cml-name-gradient"), own.toString());

        JsonNode inventory = r.path("inventory");
        assertEquals(List.of("Profile Frames", "Badges", "Username Effects", "Profile Backgrounds", "Premium Themes"),
                json.convertValue(inventory.path("groups"), List.class));
        assertEquals(8, inventory.path("owned").size(), inventory.toString());
        assertTrue(r.path("purchases").size() >= 8, r.path("purchases").toString());

        JsonNode visit = r.path("publicCard");
        assertTrue(visit.path("classes").asString().contains("cml-bg-sunset"), "others see the background: " + visit);
        assertTrue(visit.path("nameBelowBand").asBoolean(), visit.toString());
        assertTrue(visit.path("avatar").asString().contains("cml-frame-ember"), visit.toString());

        JsonNode themes = r.path("themes");
        assertEquals("ocean", themes.path("ocean").path("theme").asString(), themes.toString());
        assertEquals("rgb(7, 26, 46)", themes.path("ocean").path("background").asString(), "Ocean's own page colour");
        assertEquals("OCEAN_THEME", themes.path("ocean").path("active").asString());
        assertEquals("ocean", themes.path("sakura").path("theme").asString(), "Sakura is not the owner's: nothing changes");
        assertTrue(themes.path("sakura").path("note").asString().contains("Rewards Shop"), themes.toString());
        assertEquals("nebula", themes.path("nebula").path("theme").asString());
        assertEquals("aurora", themes.path("aurora").path("theme").asString(), "Rewards 1.0's theme still works");
        assertEquals("ocean", themes.path("oceanOnOtherPage").asString(), "kept on the next page");
        assertEquals(List.of("original", "autumn", "dark", "aurora", "ocean", "sakura", "cyberpunk", "nebula"),
                json.convertValue(themes.path("dark").path("choices"), List.class));
        for (String free : List.of("dark", "autumn", "original")) {
            assertEquals(free, themes.path(free).path("theme").asString(), themes.toString());
            assertTrue(themes.path(free).path("active").isNull(), "a free theme switches the premium one off");
        }

        assertEquals("original", r.path("forged").path("theme").asString(), "a forged hint shows nothing: " + r.path("forged"));
        assertTrue(r.path("forged").path("hint").isNull(), "and is removed");

        assertEquals(30, r.path("phoneShop").path("cards").asInt());
        assertEquals(1, r.path("phoneShop").path("columns").asInt(), "one card per row on a phone");
        assertTrue(r.path("phoneShop").path("overflow").asInt() <= 0, r.path("phoneShop").toString());
        assertTrue(r.path("phoneInventory").path("overflow").asInt() <= 0, r.path("phoneInventory").toString());
        assertTrue(r.path("phonePublic").path("overflow").asInt() <= 0, r.path("phonePublic").toString());
        assertTrue(r.path("phonePublic").path("nameBelowBand").asBoolean(), r.path("phonePublic").toString());
        assertEquals(List.of(), json.convertValue(r.path("errors"), List.class), "no JavaScript errors");
    }

    // ---- the database stays consistent ----

    @Test
    @Order(8)
    void theLedgerAndTheVerifyScriptsStayClean() throws Exception {
        assertEquals(Map.of(), violations("rewards_shop_v2_verify.sql", "E"));
        assertEquals(Map.of(), violations("rewards_verify.sql", "B"));
        assertEquals(Map.of(), violations("rewards_admin_verify.sql", "D"));
    }
}
