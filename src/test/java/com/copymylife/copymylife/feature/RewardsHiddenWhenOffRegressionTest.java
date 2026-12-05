package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * With Rewards switched off (the default), Profile looks and behaves as it did before Rewards
 * 1.0: no Rewards entry, no Aurora choice, nothing of either on screen even while the page loads,
 * and the #rewards addresses open the first section. Original, Autumn and Dark work as before.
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
                "app.rewards.enabled=false"
        }
)
class RewardsHiddenWhenOffRegressionTest extends RewardsVisibilityBrowserCheck {

    @Override
    boolean rewardsOn() {
        return false;
    }

    @Test
    void profileShowsTheMenuItHadBeforeRewardsInEveryThemeAndWidth() {
        for (int width : new int[]{1280, 390}) {
            for (String theme : FREE_THEMES) {
                JsonNode view = page("profile-" + theme + "-" + width);
                String where = theme + " " + width + ": " + view;
                assertEquals(MENU_WITHOUT_REWARDS, strings(view.path("navItems")), where);
                assertEquals(theme, view.path("theme").asString(), where);
                assertEquals(List.of("calendarContent"), strings(view.path("sections")), where);
                assertTrue(view.path("rewardsAttr").isNull(), where);
                assertTrue(view.path("overflow").asInt() <= 1, where);
                requestsAreQuiet(view);
            }
        }
    }

    @Test
    void nothingOfRewardsIsOnScreenEvenWhileThePageLoads() {
        for (String name : List.of("profile-original-1280", "profile-dark-390", "address-rewards", "address-rewards-shop", "settings")) {
            JsonNode seen = page(name).path("seen");
            assertFalse(seen.path("rewardsNav").asBoolean(), name);
            assertFalse(seen.path("aurora").asBoolean(), name);
        }
    }

    @Test
    void theRewardsAddressesOpenTheFirstSection() {
        for (String hash : List.of("rewards", "rewards-shop")) {
            JsonNode view = page("address-" + hash);
            assertEquals(List.of("calendarContent"), strings(view.path("sections")), view.toString());
            assertEquals("", view.path("hash").asString(), view.toString());
            assertEquals(List.of(), strings(view.path("rewardsTabs")), view.toString());
        }
    }

    @Test
    void settingsOffersOnlyTheFreeThemesAndKeepsTheChosenOne() {
        JsonNode settings = page("settings");
        assertEquals(List.of("themeSettingsContent"), strings(settings.path("sections")), settings.toString());
        assertEquals(FREE_THEMES, strings(settings.path("themeChoices")), settings.toString());
        assertFalse(settings.path("auroraNote").asBoolean(), settings.toString());

        List<String> chosen = List.of("autumn", "dark", "original");
        for (int i = 0; i < chosen.size(); i++) {
            JsonNode change = page("switches").get(i);
            assertEquals(chosen.get(i), change.path("theme").asString(), change.toString());
            assertEquals(chosen.get(i), change.path("saved").asString(), change.toString());
        }
        // Even a direct click on the hidden choice changes nothing.
        assertEquals("original", page("ownerAurora").path("theme").asString());
        assertEquals("original", page("ownerAuroraOnOtherPage").asString());
        assertEquals("original", page("otherAurora").path("theme").asString());
    }

    @Test
    void signingOutStillWorksAndNoPageThrew() {
        JsonNode out = page("signedOut");
        assertTrue(out.path("token").isNull(), out.toString());
        assertFalse(out.path("path").asString().endsWith("/profile.html"), out.toString());
        assertEquals(List.of(), strings(page("errors")));
    }
}
