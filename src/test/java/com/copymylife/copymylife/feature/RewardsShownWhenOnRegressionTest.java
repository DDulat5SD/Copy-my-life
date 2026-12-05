package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * With Rewards switched on, Profile has its Rewards entry (after Creator Statistics), the
 * #rewards and #rewards-shop addresses open it, and Settings offers Aurora as a fourth theme:
 * the owner's to switch on and off, locked for everyone else, and never carried over to another
 * account signing in on the same browser.
 * Needs TEST_DB_URL (a local *_test database), node and Chrome.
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
                "app.rewards.enabled=true"
        }
)
class RewardsShownWhenOnRegressionTest extends RewardsVisibilityBrowserCheck {

    private static final List<String> MENU_WITH_REWARDS = withRewards();
    // Rewards 2.0: four more premium themes after Aurora, each locked until owned.
    private static final List<String> ALL_THEMES = List.of("original", "autumn", "dark", "aurora", "ocean", "sakura",
            "cyberpunk", "nebula");

    private static List<String> withRewards() {
        List<String> menu = new ArrayList<>(MENU_WITHOUT_REWARDS);
        menu.add(menu.indexOf("creatorStatsNav") + 1, "rewardsNav");
        return menu;
    }

    @Override
    boolean rewardsOn() {
        return true;
    }

    @Test
    void profileHasTheRewardsEntryInEveryThemeAndWidth() {
        for (int width : new int[]{1280, 390}) {
            for (String theme : FREE_THEMES) {
                JsonNode view = page("profile-" + theme + "-" + width);
                String where = theme + " " + width + ": " + view;
                assertEquals(MENU_WITH_REWARDS, strings(view.path("navItems")), where);
                assertEquals(theme, view.path("theme").asString(), where);
                assertEquals("on", view.path("rewardsAttr").asString(), where);
                assertTrue(view.path("overflow").asInt() <= 1, where);
                requestsAreQuiet(view);
            }
        }
    }

    @Test
    void theRewardsAddressesOpenRewardsAndItsShop() {
        JsonNode overview = page("address-rewards");
        assertEquals(List.of("rewardsContent"), strings(overview.path("sections")), overview.toString());
        assertEquals(List.of("overview", "shop", "inventory", "history"), strings(overview.path("rewardsTabs")), overview.toString());
        assertEquals("overview", overview.path("activeTab").asString(), overview.toString());
        assertEquals("#rewards", overview.path("hash").asString());

        JsonNode shop = page("address-rewards-shop");
        assertEquals(List.of("rewardsContent"), strings(shop.path("sections")), shop.toString());
        assertEquals("shop", shop.path("activeTab").asString(), shop.toString());
        requestsAreQuiet(overview);
        requestsAreQuiet(shop);
    }

    @Test
    void auroraIsTheOwnersFourthThemeAndLockedForOthers() {
        JsonNode settings = page("settings");
        assertEquals(ALL_THEMES, strings(settings.path("themeChoices")), settings.toString());
        assertEquals("Yours", settings.path("auroraChip").asString(), settings.toString());
        List<String> chosen = List.of("autumn", "dark", "original");
        for (int i = 0; i < chosen.size(); i++) {
            assertEquals(chosen.get(i), page("switches").get(i).path("theme").asString());
        }
        assertEquals("aurora", page("ownerAurora").path("theme").asString());
        assertEquals("original", page("ownerAurora").path("saved").asString(), "the free theme is kept underneath");
        assertEquals("aurora", page("ownerAuroraOnOtherPage").asString());
        assertEquals("original", page("ownerBackToFree").path("theme").asString());

        JsonNode other = page("otherSettings");
        assertEquals(ALL_THEMES, strings(other.path("themeChoices")), other.toString());
        assertEquals("Premium", other.path("auroraChip").asString(), other.toString());
        assertEquals("original", page("otherAurora").path("theme").asString());
    }

    @Test
    void anotherAccountOnTheSameBrowserGetsNoAurora() {
        JsonNode after = page("afterSwitch");
        assertNotEquals("aurora", after.path("theme").asString(), after.toString());
        assertEquals("Premium", after.path("auroraChip").asString(), after.toString());
        assertEquals("original", page("ownerAfterSwitchBack").path("theme").asString());
    }

    @Test
    void signingOutLeavesNoAuroraAndNoPageThrew() {
        JsonNode out = page("signedOut");
        assertTrue(out.path("token").isNull(), out.toString());
        assertNotEquals("aurora", out.path("theme").asString(), out.toString());
        assertEquals(List.of(), strings(page("errors")));
    }
}
