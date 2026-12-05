package com.copymylife.copymylife.feature;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Week 13 (code freeze) fixes that live in the pages. They read the files as served, so no database. */
class Week13FreezeFixesStaticTest {

    private static final Path STATIC = Path.of("src", "main", "resources", "static");

    @Test
    void signInClearsTheEarlierErrorBeforeValidatingAgain() throws IOException {
        String html = Files.readString(STATIC.resolve("login.html"));
        int handler = html.indexOf("loginForm.addEventListener(\"submit\"");
        int validate = html.indexOf("const emailValid = validateEmail();", handler);
        int cleared = html.indexOf("loginError.hidden = true;", handler);
        assertTrue(handler > 0 && validate > 0, "the sign-in submit handler was not found");
        assertTrue(cleared > 0 && cleared < validate,
                "the server's earlier message (for example a wrong password) must be cleared before the field checks, "
                        + "or it stays next to the new field errors");
    }
}
