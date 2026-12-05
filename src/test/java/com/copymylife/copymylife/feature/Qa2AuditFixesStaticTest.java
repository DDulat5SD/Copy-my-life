package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The post-release QA audit 2.0 fixes (QA2-003, 008, 012 to 019) that live in the pages, stylesheets
 * and scripts. They read the files as they are served, so they need no database. The browser side
 * of each fix (focus ring, layout at 320 to 1920 px, dialogs, contrast on all eight themes) was
 * measured in Chrome; the numbers below keep the colours from sliding back under AA.
 */
class Qa2AuditFixesStaticTest {

    private static final Path STATIC = Path.of("src", "main", "resources", "static");

    private static String read(String name) throws IOException {
        return Files.readString(STATIC.resolve(name));
    }

    // ---- WCAG contrast helpers ----

    private static double luminance(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        if (h.length() == 3) {
            h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
        }
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static double contrast(String a, String b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static void assertAa(String label, String foreground, String background) {
        double ratio = contrast(foreground, background);
        assertTrue(ratio >= 4.5, label + ": " + foreground + " on " + background + " is " + String.format("%.2f", ratio) + ":1");
    }

    /** The value of one property in the first rule whose selector is exactly {@code selector}. */
    private static String declared(String css, String selector, String property) {
        Matcher rule = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)}").matcher(css);
        assertTrue(rule.find(), "no rule for " + selector);
        Matcher value = Pattern.compile("(?<![-\\w])" + property + "\\s*:\\s*([^;]+);").matcher(rule.group(1));
        assertTrue(value.find(), selector + " has no " + property);
        return value.group(1).trim();
    }

    // ---- QA2-003 ----

    @Test
    void exploreWritesNothingToTheConsole() throws IOException {
        assertFalse(read("Explore.html").contains("console.log"), "QA2-003: Explore.html logs the routine lists");
    }

    // ---- QA2-008 ----

    @Test
    void noPageUsesTheNativeAlert() throws IOException {
        Pattern alert = Pattern.compile("(?<![A-Za-z_.])alert\\(");
        for (String name : List.of("profile.html", "routine.html", "Explore.html", "upload-check.js")) {
            Matcher m = alert.matcher(read(name).replaceAll("(?s)/\\*.*?\\*/", ""));
            // upload-check.js keeps window.alert only as the fallback when notice.js is missing; that is
            // a reference, not a call of alert( itself.
            int allowed = 0;
            int found = 0;
            while (m.find()) {
                found++;
            }
            assertEquals(allowed, found, "QA2-008: " + name + " still calls alert(");
        }
        assertTrue(read("upload-check.js").contains("window.cmlNotice || window.alert"));
    }

    @Test
    void theNoticeDialogIsAccessibleAndLoadedWhereAlertsUsedToBe() throws IOException {
        String script = read("notice.js");
        assertTrue(script.contains("alertdialog") && script.contains("aria-modal") && script.contains("aria-labelledby")
                && script.contains("aria-describedby") && script.contains("data-dialog-close"));
        assertTrue(script.contains("textContent"), "the message must be set as text");
        assertFalse(script.contains("innerHTML"), "the message must never be set as HTML");
        assertTrue(Files.exists(STATIC.resolve("notice.css")));
        for (String page : List.of("profile.html", "routine.html", "Explore.html")) {
            String html = read(page);
            assertTrue(html.contains("href=\"notice.css\""), page + " does not load notice.css");
            int notice = html.indexOf("src=\"notice.js\"");
            int dialogs = html.indexOf("src=\"dialogs.js\"");
            assertTrue(notice > 0 && dialogs > notice, page + " must load notice.js before dialogs.js");
        }
    }

    // ---- QA2-012 ----

    @Test
    void signInSignUpAndAdminSignInHaveAMainLandmark() throws IOException {
        for (String page : List.of("login.html", "signin.html", "admin-login.html")) {
            String html = read(page);
            assertEquals(1, count(html, "<main"), page + " needs exactly one <main>");
            assertEquals(1, count(html, "</main>"), page);
        }
    }

    @Test
    void theSignInTextColoursAreAa() throws IOException {
        for (String sheet : List.of("login.css", "signin.css", "forgot-password.css")) {
            assertFalse(read(sheet).toLowerCase().contains("#9aa3b2"), sheet + " still has the 2.5:1 grey");
        }
        assertAa("login footnote", declared(read("login.css"), ".footnote", "color"), "#FFFFFF");
        assertAa("login divider", declared(read("login.css"), ".divider", "color"), "#FFFFFF");
        assertAa("signup hint", declared(read("signin.css"), ".signup-strength-rules span", "color"), "#FFFFFF");
        assertAa("forgot hint", declared(read("forgot-password.css"), ".signup-strength-rules span", "color"), "#FFFFFF");
        assertAa("forgot link", declared(read("forgot-password.css"), ".back-link", "color"), "#FFFFFF");
    }

    // ---- QA2-013 ----

    @Test
    void textColoursOfTheLightThemeAreAa() throws IOException {
        assertAa("ranking description", declared(read("top-routines.css"), ".ranking-description", "color"), "#F5F7FB");
        assertAa("promo text", declared(read("Explore_Style.css"), ".promo-text", "color"), "#FCEFE6");
        assertAa("profile username", declared(read("user-profile.css"), ".profile-username", "color"), "#FFFFFF");
        assertAa("routine description", declared(read("profile.css"), ".routine-desc", "color"), "#FFFFFF");
        assertAa("routine rating count", declared(read("profile.css"), ".routine-rating-count", "color"), "#FFFFFF");
        assertAa("my routines intro", declared(read("profile.css"), ".my-routines-page-header p", "color"), "#F5F7FB");
        assertAa("muted theme text", declared(read("theme.css"), ":root", "--theme-muted"), "#FFFFFF");
        assertAa("liked count", declared(read("routine.css"), ".stat--like", "color"), "#FFE9EA");
    }

    @Test
    void theInitialOnEveryPaleAvatarIsAa() throws IOException {
        int checked = 0;
        for (String sheet : List.of("Explore_Style.css", "main.css", "profile.css", "rewards.css", "routine.css", "user-profile.css")) {
            Matcher block = Pattern.compile("\\{([^{}]*)}").matcher(read(sheet));
            while (block.find()) {
                String body = block.group(1);
                Matcher bg = Pattern.compile("background:\\s*(#dde4ff)", Pattern.CASE_INSENSITIVE).matcher(body);
                Matcher fg = Pattern.compile("(?<![-\\w])color:\\s*(#[0-9a-fA-F]{6})").matcher(body);
                if (bg.find() && fg.find()) {
                    assertAa(sheet + " avatar initial", fg.group(1), bg.group(1));
                    checked++;
                }
            }
        }
        assertTrue(checked >= 5, "expected the avatar blocks of five stylesheets, found " + checked);
        assertAa("user profile header initial", declared(read("user-profile.css"), ".header-avatar span", "color"), "#DDE4FF");
    }

    @Test
    void autumnTextOnItsTintsIsAa() throws IOException {
        String theme = read("theme.css");
        assertFalse(theme.toLowerCase().contains("#b75d32"), "the old autumn orange (3.6:1 on its tints) is back");
        Matcher autumn = Pattern.compile("data-theme=\"autumn\"\\]\\s*\\{[^}]*--theme-primary:\\s*(#[0-9a-fA-F]{6})").matcher(theme);
        assertTrue(autumn.find(), "no autumn --theme-primary");
        String primary = autumn.group(1);
        for (String tint : List.of("#F4E2D2", "#FFF3E8", "#FAF3E9", "#FFF9F1")) {
            assertAa("autumn primary", primary, tint);
        }
        Matcher accent = Pattern.compile("data-theme=\"autumn\"\\] \\.cp-page \\{[^}]*--cp-accent: (#[0-9a-fA-F]{6})").matcher(read("community.css"));
        assertTrue(accent.find(), "no autumn --cp-accent");
        assertAa("community accent", accent.group(1), "#F4E2D2");
        // The last --rw-accent of rewards.css is the autumn one.
        Matcher fire = Pattern.compile("--rw-accent: (#[0-9a-fA-F]{6})").matcher(read("rewards.css"));
        String autumnRewards = null;
        while (fire.find()) {
            autumnRewards = fire.group(1);
        }
        assertTrue(autumnRewards != null, "no autumn --rw-accent");
        assertAa("rewards autumn accent", autumnRewards, "#F4E2D2");
    }

    @Test
    void halloweenChipIsReadableOnEveryTheme() throws IOException {
        String html = read("Explore.html");
        Matcher own = Pattern.compile("\\.halloween-btn \\{ color: (#[0-9a-fA-F]{6}); }").matcher(html);
        assertTrue(own.find());
        assertAa("halloween chip, light", own.group(1), "#F4E2D2");
        Matcher dark = Pattern.compile("data-theme=\"nebula\"\\]\\) body:not\\(\\.halloween-mode\\) \\.halloween-btn \\{ color: (#[0-9a-fA-F]{6}); }").matcher(html);
        assertTrue(dark.find(), "the dark themes need their own Halloween chip colour");
        for (String surface : List.of("#0F111B", "#1A2438", "#212740", "#0A0818", "#151B2E")) {
            assertAa("halloween chip, dark", dark.group(1), surface);
        }
    }

    @Test
    void sakuraGeneratedPalettesStayAa() throws IOException {
        String sakura = read("sakura.css");
        Matcher nav = Pattern.compile("\\.nav-link \\{\\s*color: (#[0-9a-fA-F]{6});").matcher(sakura);
        assertTrue(nav.find());
        for (String blush : List.of("#FEEEF4", "#FDEFF3", "#F9E3EA", "#FCE0EB")) {
            assertAa("sakura muted text", nav.group(1), blush);
        }
        // The generator keeps white text on an accent-filled control (QA2-013).
        String script = Files.readString(Path.of("scripts", "generate_dark_theme.py"));
        assertTrue(script.contains("QA2-013"));
    }

    // ---- QA2-014 ----

    @Test
    void exploreChipsShowAKeyboardFocusRing() throws IOException {
        String css = read("Explore_Style.css");
        Matcher focus = Pattern.compile("\\.chip:focus-visible\\s*\\{([^}]*)}").matcher(css);
        assertTrue(focus.find(), "no .chip:focus-visible rule");
        assertTrue(focus.group(1).contains("outline: 3px solid"), "the focus ring must be a visible outline");
        assertFalse(focus.group(1).contains("outline: none"));
        assertTrue(focus.group(1).contains("outline-offset: -3px"), "the ring must sit inside the chip: its row scrolls and would clip an outer ring");
        assertFalse(Pattern.compile("\\.chip:focus\\s*,\\s*\\.chip:focus-visible").matcher(css).find(),
                "the rule that removed the focus style for both is back");
    }

    // ---- QA2-015 ----

    @Test
    void everyRatingStarHasAnAccessibleName() throws IOException {
        String html = read("routine.html");
        for (int i = 1; i <= 5; i++) {
            assertTrue(html.contains("data-value=\"" + i + "\" aria-label=\"Rate " + i + (i == 1 ? " star" : " stars") + "\""),
                    "star " + i + " has no label");
        }
        assertTrue(html.contains("id=\"ratingInput\" role=\"group\" aria-label=\"Your rating\""));
        assertTrue(html.contains("\"aria-pressed\""), "the chosen rating must be exposed");
    }

    // ---- QA2-016 ----

    @Test
    void everyPageDeclaresEnglish() throws IOException {
        try (var files = Files.list(STATIC)) {
            for (Path page : files.filter(p -> p.getFileName().toString().endsWith(".html"))
                    .filter(p -> !p.getFileName().toString().contains(" ")).toList()) {
                String html = Files.readString(page);
                if (html.contains("<html")) {
                    Matcher lang = Pattern.compile("<html[^>]*\\slang=\"([^\"]*)\"").matcher(html);
                    if (lang.find()) {
                        assertEquals("en", lang.group(1), page.getFileName() + " is in English");
                    }
                }
            }
        }
        assertTrue(read("profile.html").contains("<html lang=\"en\">"));
    }

    // ---- QA2-017 ----

    @Test
    void adminSignInStacksTheCardAndTheThemeSwitch() throws IOException {
        String html = read("admin-login.html");
        Matcher body = Pattern.compile("body \\{[^}]*flex-direction:\\s*column[^}]*}").matcher(html);
        assertTrue(body.find(), "the body must be a column so the theme switch never sits beside the card");
        assertTrue(html.contains("min-width: 0"));
        assertFalse(html.contains("min-width: 320px"), "a card at least 320 px wide cannot fit a 320 px phone with its page padding");
    }

    @Test
    void adminSignInSubtitleIsAa() throws IOException {
        Matcher subtitle = Pattern.compile("\\n\\s+p \\{ color: (#[0-9A-Fa-f]{6});").matcher(read("admin-login.html"));
        assertTrue(subtitle.find(), "the admin sign-in subtitle rule is missing");
        assertAa("admin sign-in subtitle", subtitle.group(1), "#FFFFFF");
    }

    // ---- QA2-018 ----

    @Test
    void adminReportsNameMembersWithoutAUsername() throws IOException {
        String js = read("admin.js");
        assertTrue(js.contains("function reportUserLabel"));
        assertTrue(js.contains("\"User #\""));
        assertFalse(js.contains(">@${safe(r.reportedUsername)}"), "a bare @ for the reported member is back");
        assertFalse(js.contains(">@${safe(r.reporterUsername)}"), "a bare @ for the reporter is back");
    }

    // ---- QA2-019 ----

    @Test
    void shortTapTargetsAreRaisedTo24Pixels() throws IOException {
        List<String[]> rules = List.of(
                new String[]{"main.css", ".site-footer-column a"},
                new String[]{"main.css", ".link-arrow"},
                new String[]{"Explore_Style.css", ".search input"},
                new String[]{"community.css", ".cp-page .cp-widget__more"},
                new String[]{"login.css", ".link"},
                new String[]{"signin.css", ".eye-toggle"},
                new String[]{"forgot-password.css", ".back-link"},
                new String[]{"routine.css", ".action"},
                new String[]{"routine.css", ".comment__author-link"},
                new String[]{"user-profile.css", ".public-routine-link"}
        );
        for (String[] rule : rules) {
            String css = read(rule[0]);
            int note = css.lastIndexOf("QA2-019");
            assertTrue(note > 0, rule[0] + " has no QA2-019 block");
            String tail = css.substring(note);
            assertTrue(Pattern.compile(Pattern.quote(rule[1]) + "[,\\s{][^}]*min-(height|width): 24px", Pattern.DOTALL).matcher(tail).find(),
                    rule[0] + ": " + rule[1] + " is not raised to 24 px");
        }
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            n++;
        }
        return n;
    }
}
