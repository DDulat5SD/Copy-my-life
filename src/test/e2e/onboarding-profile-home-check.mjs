// Onboarding, profile personalization and the home page Create routine card, in headless Chrome:
// a new account goes from Sign Up to the two-step setup, picks presets and its own entries, goes
// Back and forth, finishes, and sees them on the profile (also after a reload); Edit profile offers
// the same presets; Skip leaves the account as it is; the home page Create routine card opens the
// Create Routine form, through Sign In for a visitor. Layouts are checked at 390, 820 and 1280 px.
// Started by OnboardingProfileHomeRegressionTest; talks only to 127.0.0.1.
//
// Usage: node onboarding-profile-home-check.mjs <chrome> <fixtures.json> <results.json>
import {spawn} from "node:child_process";
import {mkdtempSync, readFileSync, rmSync, writeFileSync} from "node:fs";
import {tmpdir} from "node:os";
import {join} from "node:path";

const [chromePath, fixturesPath, resultsPath] = process.argv.slice(2);
const fx = JSON.parse(readFileSync(fixturesPath, "utf8"));

if (!/^http:\/\/127\.0\.0\.1:\d+$/.test(fx.base)) {
    throw new Error("Refusing to run against a non-local target");
}

const pause = (ms) => new Promise((done) => setTimeout(done, ms));
const dialogs = [];
const errors = [];

// Sets fields the way typing does, so input listeners run.
const fill = (values) => `(() => {
    for (const [id, value] of Object.entries(${JSON.stringify(values)})) {
        const field = document.getElementById(id);
        field.value = value;
        field.dispatchEvent(new Event("input", {bubbles: true}));
    }
    return true;
})()`;

const click = (selector) => `(() => { document.querySelector(${JSON.stringify(selector)}).click(); return true; })()`;

const STEP = `(() => {
    const pressed = (grid) => [...document.querySelectorAll("#" + grid + " [aria-pressed=true]")].map((el) => el.dataset.option);
    const custom = (list) => [...document.querySelectorAll("#" + list + " li span")].map((el) => el.textContent);
    return {
        path: location.pathname,
        hash: location.hash,
        step1: !document.getElementById("stepGoals").hidden,
        step2: !document.getElementById("stepPersonalize").hidden,
        progress: document.getElementById("progressLabel").textContent,
        current: document.querySelector("[aria-current=step] .step-name")?.textContent || "",
        focused: document.activeElement?.id || "",
        goals: pressed("goalOptions"),
        customGoals: custom("goalCustomList"),
        interests: pressed("interestOptions"),
        customInterests: custom("interestCustomList"),
        professions: pressed("professionOptions"),
        customProfessions: custom("professionCustomList"),
        bio: document.getElementById("onboardingBio").value,
        summary: document.getElementById("summaryGoals").textContent,
        errors: [...document.querySelectorAll(".field-error")].filter((el) => !el.hidden).map((el) => el.textContent)
    };
})()`;

const PROFILE = `(() => ({
    path: location.pathname,
    name: document.getElementById("profileName").textContent.trim(),
    profession: document.getElementById("profileProfession").textContent.trim(),
    bio: document.getElementById("profileBio").textContent.trim(),
    interests: document.getElementById("profileInterests").textContent.trim(),
    goals: document.getElementById("profileGoals").textContent.trim(),
    modalOpen: document.getElementById("editProfileModal").classList.contains("show")
}))()`;

const EDIT = `(() => {
    const pressed = (id) => [...document.querySelectorAll("#" + id + " [aria-pressed=true]")].map((el) => el.textContent);
    return {
        profession: document.getElementById("editProfession").value,
        interests: document.getElementById("editInterests").value,
        goals: document.getElementById("editGoals").value,
        bio: document.getElementById("editBio").value,
        name: document.getElementById("editName").value,
        username: document.getElementById("editUsername").value,
        avatarUrl: document.getElementById("editAvatarUrl").value,
        professionChips: pressed("editProfessionPresets"),
        interestChips: pressed("editInterestsPresets"),
        goalChips: pressed("editGoalsPresets"),
        chipCount: document.querySelectorAll("#editProfileModal .preset-chip").length
    };
})()`;

const HOME = `(() => {
    const cards = [...document.querySelectorAll(".cards > .card")];
    return {
        count: cards.length,
        firstIsCreate: cards[0]?.classList.contains("create-card") || false,
        createTitle: (cards[0]?.querySelector(".create-card-title")?.textContent || "").trim(),
        createHref: document.getElementById("homeCreateRoutineBtn")?.getAttribute("href") || "",
        createText: (document.getElementById("homeCreateRoutineBtn")?.textContent || "").trim(),
        views: cards.slice(1).map((card) => ({
            name: card.querySelector(".card-name").textContent.trim(),
            href: card.querySelector(".card-btn").getAttribute("href"),
            tags: [...card.querySelectorAll(".card-tag")].map((el) => el.textContent.trim()),
            tagsShown: !card.querySelector(".card-tags").hidden,
            image: !!card.querySelector(".card-img img")
        }))
    };
})()`;

const LAYOUT = (root) => `(() => {
    const root = document.querySelector(${JSON.stringify(root)});
    const parts = [...root.querySelectorAll("button, a, input, textarea, .card, .option-card")].filter((el) => el.offsetParent !== null);
    const outside = parts.filter((el) => {
        const box = el.getBoundingClientRect();
        return box.width > 0 && (box.left < -1 || box.right > innerWidth + 1);
    });
    return {
        overflow: document.documentElement.scrollWidth - innerWidth,
        inside: outside.length === 0,
        outside: outside.slice(0, 3).map((el) => el.className || el.id || el.tagName).join(", ")
    };
})()`;

function startChrome(profile) {
    return new Promise((resolve, reject) => {
        const chrome = spawn(chromePath, [
            "--headless=new",
            "--remote-debugging-port=0",
            `--user-data-dir=${profile}`,
            "--no-first-run",
            "--disable-extensions",
            "--disable-gpu",
            "--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1"
        ], {stdio: ["ignore", "ignore", "pipe"]});

        let output = "";
        chrome.stderr.on("data", (chunk) => {
            output += chunk;
            const found = output.match(/DevTools listening on (ws:\/\/\S+)/);
            if (found) {
                resolve({chrome, endpoint: found[1]});
            }
        });
        chrome.on("error", reject);
        setTimeout(() => reject(new Error("Chrome did not start")), 30000);
    });
}

function connect(endpoint) {
    return new Promise((resolve, reject) => {
        const socket = new WebSocket(endpoint);
        const pending = new Map();
        let nextId = 1;
        const send = (method, params = {}, sessionId) => new Promise((ok, fail) => {
            const id = nextId++;
            pending.set(id, {ok, fail});
            socket.send(JSON.stringify({id, method, params, sessionId}));
        });

        socket.onerror = reject;
        socket.onmessage = (event) => {
            const message = JSON.parse(event.data);
            if (message.method === "Page.javascriptDialogOpening") {
                dialogs.push(message.params.message);
                send("Page.handleJavaScriptDialog", {accept: true}, message.sessionId).catch(() => {});
                return;
            }
            if (message.method === "Runtime.exceptionThrown") {
                errors.push(message.params.exceptionDetails.exception?.description
                    || message.params.exceptionDetails.text);
                return;
            }
            if (message.id && pending.has(message.id)) {
                const {ok, fail} = pending.get(message.id);
                pending.delete(message.id);
                message.error ? fail(new Error(message.error.message)) : ok(message.result);
            }
        };
        socket.onopen = () => resolve({send, close: () => socket.close()});
    });
}

// A tab; with a token it is signed in on every page it opens, without one it starts signed out. PUT /users/me calls are counted
// in sessionStorage, which survives the tab's own navigations.
async function open(client, {token, page, width = 1280, theme = "original", wait = 3000}) {
    const {targetId} = await client.send("Target.createTarget", {url: "about:blank"});
    const {sessionId} = await client.send("Target.attachToTarget", {targetId, flatten: true});

    await client.send("Page.enable", {}, sessionId);
    await client.send("Runtime.enable", {}, sessionId);
    await client.send("Emulation.setDeviceMetricsOverride", {
        width, height: width < 600 ? 844 : 900, deviceScaleFactor: width < 600 ? 2 : 1, mobile: width < 600
    }, sessionId);
    await client.send("Page.addScriptToEvaluateOnNewDocument", {
        // Tabs share one browser profile: a tab without a token starts signed out, once, so
        // signing in inside it still works.
        source: (token ? `localStorage.setItem("token", ${JSON.stringify(token)});`
                : `if (!sessionStorage.getItem("__guest")) { sessionStorage.setItem("__guest", "1"); localStorage.removeItem("token"); }`)
            + `localStorage.setItem("copymylife-theme", ${JSON.stringify(theme)});`
            + `(() => { const original = window.fetch; window.fetch = function (url, options) {
                if (options && options.method === "PUT" && String(url).endsWith("/users/me")) {
                    sessionStorage.setItem("__puts", String(Number(sessionStorage.getItem("__puts") || 0) + 1));
                }
                return original.apply(this, arguments);
            }; })();`
    }, sessionId);
    await client.send("Page.navigate", {url: fx.base + "/" + page}, sessionId);
    await pause(wait);

    const view = {
        evaluate: async (expression) => (await client.send("Runtime.evaluate", {
            expression, returnByValue: true, awaitPromise: true
        }, sessionId)).result.value,
        act: async (expression, ms = 400) => {
            await view.evaluate(expression);
            await pause(ms);
        },
        go: async (path, ms = 3000) => {
            await client.send("Page.navigate", {url: fx.base + "/" + path}, sessionId);
            await pause(ms);
        },
        // A real key press, as from a keyboard.
        press: async (key) => {
            const keys = {
                Enter: {key: "Enter", code: "Enter", windowsVirtualKeyCode: 13, text: "\r"},
                Space: {key: " ", code: "Space", windowsVirtualKeyCode: 32, text: " "}
            };
            await client.send("Input.dispatchKeyEvent", {type: "keyDown", ...keys[key]}, sessionId);
            await client.send("Input.dispatchKeyEvent", {type: "keyUp", ...keys[key], text: undefined}, sessionId);
            await pause(300);
        },
        // Screenshots only when CML_SNAP_DIR names a folder, for looking at the pages by eye.
        snap: async (name) => {
            if (!process.env.CML_SNAP_DIR) return;
            const {data} = await client.send("Page.captureScreenshot", {format: "png", captureBeyondViewport: true}, sessionId);
            writeFileSync(join(process.env.CML_SNAP_DIR, name + ".png"), Buffer.from(data, "base64"));
        },
        close: () => client.send("Target.closeTarget", {targetId})
    };
    return view;
}

const profile = mkdtempSync(join(tmpdir(), "cml-onboarding-"));
const {chrome, endpoint} = await startChrome(profile);

try {
    const client = await connect(endpoint);
    const results = {layouts: {}};

    // ---- Sign Up -> onboarding, step 1 ----
    const tab = await open(client, {page: "signin.html"});
    await tab.act(fill({fullname: "Onboarding Ada", email: fx.newEmail, password: fx.password}), 100);
    await tab.act(click("#registerForm button[type=submit]"), 3500);
    results.arrived = await tab.evaluate(STEP);
    results.arrived.hasToken = await tab.evaluate(`!!localStorage.getItem("token")`);
    results.arrived.heading = await tab.evaluate(`document.getElementById("goalsHeading").textContent`);
    results.arrived.presets = await tab.evaluate(`[...document.querySelectorAll("#goalOptions [data-option]")].map((el) => el.dataset.option)`);

    await tab.act(click('#goalOptions [data-option="Be more productive"]'));
    await tab.act(click('#goalOptions [data-option="Sleep earlier"]'));
    await tab.act(fill({customGoal: "Run a 5K, run a 5k , sleep earlier"}));
    await tab.act(click('[data-add="goals"]'));
    // Keyboard: Space presses a focused card, a second Space releases it.
    await tab.evaluate(`document.querySelector('#goalOptions [data-option="Get healthier"]').focus()`);
    await tab.press("Space");
    results.keyboardOn = (await tab.evaluate(STEP)).goals;
    await tab.press("Space");
    results.step1 = await tab.evaluate(STEP);
    await tab.snap("onboarding-step1-1280");

    await tab.act(click("#continueBtn"), 600);
    results.step2 = await tab.evaluate(STEP);

    await tab.act(click('#interestOptions [data-option="Fitness"]'));
    await tab.act(click('#interestOptions [data-option="Reading"]'));
    await tab.act(fill({customInterest: "Photography"}));
    await tab.evaluate(`document.getElementById("customInterest").focus()`);
    await tab.press("Enter");
    await tab.act(click('#professionOptions [data-option="Student"]'));
    await tab.act(click('#professionOptions [data-option="Developer"]'));
    await tab.act(fill({customProfession: "Nurse"}));
    await tab.act(click('[data-add="professions"]'));
    await tab.act(fill({onboardingBio: "  I like early mornings.  "}));
    results.step2Filled = await tab.evaluate(STEP);
    await tab.snap("onboarding-step2-1280");

    await tab.act(click("#backBtn"), 600);
    results.back = await tab.evaluate(STEP);
    await tab.act(click("#continueBtn"), 600);
    await tab.act(`history.back()`, 800);
    results.browserBack = await tab.evaluate(STEP);
    await tab.act(`history.forward()`, 800);
    results.browserForward = await tab.evaluate(STEP);

    // Two quick presses on Finish save once.
    await tab.act(`(() => { const b = document.getElementById("finishBtn"); b.click(); b.click(); return true; })()`, 3500);
    results.finished = await tab.evaluate(PROFILE);
    results.finished.puts = await tab.evaluate(`Number(sessionStorage.getItem("__puts") || 0)`);
    await tab.go("profile.html", 3000);
    results.reloaded = await tab.evaluate(PROFILE);
    await tab.snap("profile-after-setup");

    // ---- Edit profile with the same presets ----
    await tab.act(click("#editProfileBtn"), 500);
    results.editOpened = await tab.evaluate(EDIT);
    await tab.act(click('#editInterestsPresets .preset-chip:nth-child(2)'));
    await tab.act(`[...document.querySelectorAll("#editGoalsPresets .preset-chip")].find((el) => el.textContent === "Sleep earlier").click()`);
    // Typed by hand, then a preset added on top.
    await tab.act(fill({editProfession: "Student, Developer, Night nurse"}));
    await tab.act(`[...document.querySelectorAll("#editProfessionPresets .preset-chip")].find((el) => el.textContent === "Teacher").click()`);
    results.editChanged = await tab.evaluate(EDIT);
    await tab.snap("edit-profile-presets");
    await tab.act(click("#saveProfileBtn"), 2500);
    results.editSaved = await tab.evaluate(PROFILE);
    await tab.go("profile.html", 3000);
    results.editReloaded = await tab.evaluate(PROFILE);
    await tab.close();

    // ---- an account that already has a profile keeps it ----
    const keeper = await open(client, {token: fx.keeperToken, page: "onboarding.html"});
    results.keeperLoaded = await keeper.evaluate(STEP);
    await keeper.act(click('#goalOptions [data-option="Study better"]'));
    await keeper.act(click("#continueBtn"), 600);
    results.keeperStep2 = await keeper.evaluate(STEP);
    await keeper.act(click("#finishBtn"), 3500);
    results.keeperFinished = await keeper.evaluate(PROFILE);
    await keeper.close();

    // ---- Skip for now ----
    const skip = await open(client, {token: fx.skipToken, page: "onboarding.html"});
    await skip.act(click("#stepGoals [data-skip]"), 2500);
    results.skipped = await skip.evaluate(`({path: location.pathname, hasToken: !!localStorage.getItem("token"),
        puts: Number(sessionStorage.getItem("__puts") || 0)})`);

    // The stored text never goes past the server's 500 characters.
    await skip.go("onboarding.html", 3000);
    await skip.act(click("#continueBtn"), 500);
    for (let i = 0; i < 10; i++) {
        await skip.act(fill({customInterest: "Interest number " + i + " " + "x".repeat(40)}), 50);
        await skip.act(click('[data-add="interests"]'), 50);
    }
    results.limit = await skip.evaluate(`({
        joined: [...document.querySelectorAll("#interestCustomList li span")].map((el) => el.textContent).join(", ").length,
        chips: document.querySelectorAll("#interestCustomList li").length,
        error: document.getElementById("interestsError").hidden ? "" : document.getElementById("interestsError").textContent,
        kept: document.getElementById("customInterest").value.length > 0
    })`);
    await skip.close();

    // ---- home page: Create routine and the popular routines ----
    const home = await open(client, {token: fx.keeperToken, page: "main.html", wait: 3500});
    results.home = await home.evaluate(HOME);
    await home.evaluate(`document.querySelector(".popular").scrollIntoView(); true`);
    await home.snap("home-1280");
    await home.act(click("#homeCreateRoutineBtn"), 3500);
    results.homeCreate = await home.evaluate(`({path: location.pathname, hash: location.hash,
        modal: document.getElementById("addRoutineModal").classList.contains("show"),
        myRoutines: getComputedStyle(document.getElementById("accountContent")).display !== "none"})`);
    await home.go("main.html", 3500);
    await home.act(`[...document.querySelectorAll(".site-footer a")].find((a) => a.textContent.trim() === "Create Routine").click()`, 3500);
    results.footerCreate = await home.evaluate(`({path: location.pathname,
        modal: document.getElementById("addRoutineModal").classList.contains("show")})`);
    await home.go("main.html", 3500);
    const firstName = await home.evaluate(`document.querySelector(".cards .card:not(.create-card) .card-name").textContent.trim()`);
    await home.act(click(".cards .card:not(.create-card) .card-btn"), 3500);
    results.viewRoutine = await home.evaluate(`({path: location.pathname, search: location.search})`);
    results.viewRoutine.mentionsName = await home.evaluate(`document.body.innerText.includes(${JSON.stringify(firstName)})`);
    await home.close();

    // ---- a visitor goes through Sign In and lands on the form ----
    const guest = await open(client, {page: "main.html", wait: 3000});
    await guest.act(click("#homeCreateRoutineBtn"), 3000);
    results.guest = await guest.evaluate(`({path: location.pathname, search: location.search})`);
    results.nextChecks = await guest.evaluate(`(() => {
        const answers = {};
        for (const value of ["profile.html#create-routine", "https://evil.test/x.html", "//evil.test/a.html",
                "javascript:alert(1)", "../admin.html", "profile.html?x=1"]) {
            history.replaceState(null, "", "login.html?next=" + encodeURIComponent(value));
            answers[value] = nextPage();
        }
        history.replaceState(null, "", "login.html?next=" + encodeURIComponent("profile.html#create-routine"));
        return answers;
    })()`);
    await guest.act(fill({email: fx.keeperEmail, password: fx.password}), 100);
    await guest.act(click("#loginForm button[type=submit]"), 4500);
    results.guestSignedIn = await guest.evaluate(`({path: location.pathname, hash: location.hash,
        modal: document.getElementById("addRoutineModal")?.classList.contains("show") || false})`);
    await guest.close();

    // Signing in without a destination still opens the home page, not the setup.
    const plain = await open(client, {page: "login.html", wait: 2000});
    await plain.act(fill({email: fx.keeperEmail, password: fx.password}), 100);
    await plain.act(click("#loginForm button[type=submit]"), 3500);
    results.plainSignIn = await plain.evaluate(`({path: location.pathname})`);
    await plain.close();

    // ---- layouts ----
    for (const width of [390, 1280]) {
        const view = await open(client, {token: fx.layoutToken, page: "onboarding.html", width});
        results.layouts["onboarding1_" + width] = await view.evaluate(LAYOUT(".onboarding-page"));
        await view.snap("onboarding1-" + width);
        await view.act(click("#continueBtn"), 500);
        results.layouts["onboarding2_" + width] = await view.evaluate(LAYOUT(".onboarding-page"));
        await view.snap("onboarding2-" + width);
        await view.close();
    }
    for (const [width, theme] of [[390, "original"], [820, "original"], [1280, "original"], [390, "autumn"], [1280, "autumn"]]) {
        const view = await open(client, {token: fx.layoutToken, page: "main.html", width, theme, wait: 3500});
        await view.evaluate(`document.querySelector(".popular").scrollIntoView(); true`);
        await view.snap(`home-${theme}-${width}`);
        results.layouts[`home_${theme}_${width}`] = {
            ...(await view.evaluate(LAYOUT(".popular"))),
            sameRow: await view.evaluate(`(() => {
                const cards = [...document.querySelectorAll(".cards > .card")];
                return Math.abs(cards[0].getBoundingClientRect().top - cards[1].getBoundingClientRect().top) < 2;
            })()`)
        };
        await view.close();
    }
    for (const theme of ["original", "autumn"]) {
        const view = await open(client, {token: fx.layoutToken, page: "profile.html", width: 390, theme});
        await view.act(click("#editProfileBtn"), 500);
        results.layouts["editProfile_" + theme + "_390"] = await view.evaluate(LAYOUT("#editProfileModal"));
        await view.snap("edit-profile-" + theme + "-390");
        await view.close();
    }

    results.dialogs = dialogs;
    results.errors = errors;
    writeFileSync(resultsPath, JSON.stringify(results, null, 1));
    client.close();
} finally {
    chrome.kill();
    await pause(500);
    try {
        rmSync(profile, {recursive: true, force: true});
    } catch (error) {
        // Chrome can hold the profile briefly on Windows; it is only a temp folder.
    }
}
