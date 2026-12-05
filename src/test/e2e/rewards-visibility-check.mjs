// Rewards in Profile follows the server's switch (app.rewards.enabled), in headless Chrome:
// switched off, Profile looks as it did before Rewards (no Rewards entry, no Aurora choice, the
// #rewards address opens the first section, nothing flashes while loading); switched on, the
// entry, its tabs and Aurora are there, for its owner only. Original, Autumn and Dark, a 390 px
// phone, sign-out, account switching, console errors and the Rewards requests a page makes.
// Started by RewardsHiddenWhenOffRegressionTest and RewardsShownWhenOnRegressionTest; talks
// only to 127.0.0.1.
//
// Usage: node rewards-visibility-check.mjs <chrome> <fixtures.json> <results.json>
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
const errors = [];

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
                send("Page.handleJavaScriptDialog", {accept: true}, message.sessionId);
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

// From the first line of every page: each fetch with its answer's status, and whether the
// Rewards entry or the Aurora choice was ever on screen, checked on every frame while loading.
const PROBE = `
    window.__requests = [];
    const realFetch = window.fetch;
    window.fetch = function (url, options) {
        const entry = {url: String(url), method: (options && options.method) || "GET", status: null};
        window.__requests.push(entry);
        return realFetch.apply(this, arguments).then((response) => { entry.status = response.status; return response; });
    };
    window.__seen = {rewardsNav: false, aurora: false};
    const shown = (el) => !!el && el.getClientRects().length > 0 && getComputedStyle(el).display !== "none"
        && getComputedStyle(el).visibility !== "hidden";
    const look = () => {
        if (shown(document.getElementById("rewardsNav"))) window.__seen.rewardsNav = true;
        if (shown(document.querySelector('[data-theme-select="aurora"]'))) window.__seen.aurora = true;
    };
    const started = Date.now();
    (function frame() { look(); if (Date.now() - started < 4000) requestAnimationFrame(frame); })();
    new MutationObserver(look).observe(document, {subtree: true, childList: true, attributes: true});`;

async function open(client, {path, token, width = 1280, theme = "original", wait = 2500}) {
    const {targetId} = await client.send("Target.createTarget", {url: "about:blank"});
    const {sessionId} = await client.send("Target.attachToTarget", {targetId, flatten: true});
    await client.send("Page.enable", {}, sessionId);
    await client.send("Runtime.enable", {}, sessionId);
    await client.send("Emulation.setDeviceMetricsOverride", {
        width, height: width < 600 ? 844 : 900, deviceScaleFactor: width < 600 ? 2 : 1, mobile: width < 600
    }, sessionId);
    await client.send("Page.addScriptToEvaluateOnNewDocument", {
        source: `try {
                     if (!sessionStorage.getItem("checkStarted")) {
                         sessionStorage.setItem("checkStarted", "1");
                         localStorage.clear();
                         localStorage.setItem("token", ${JSON.stringify(token)});
                         localStorage.setItem("copymylife-theme", ${JSON.stringify(theme)});
                     }
                 } catch (error) {
                     // about:blank has no storage; the real pages do.
                 }
                 ${PROBE}`
    }, sessionId);

    const evaluate = async (expression) => {
        const reply = await client.send("Runtime.evaluate", {expression, returnByValue: true, awaitPromise: true}, sessionId);
        if (reply.exceptionDetails) {
            return {scriptError: reply.exceptionDetails.exception?.description || reply.exceptionDetails.text};
        }
        return reply.result.value;
    };
    const go = async (to, ms = wait) => {
        await client.send("Page.navigate", {url: `${fx.base}/${to}`}, sessionId);
        await pause(ms);
    };
    await go(path);
    return {evaluate, go, close: () => client.send("Target.closeTarget", {targetId})};
}

// What Profile shows right now.
const PROFILE = `(() => {
    const shown = (el) => !!el && el.getClientRects().length > 0 && getComputedStyle(el).display !== "none";
    const visibleSections = ["calendarContent", "accountContent", "habitsContent", "progressContent", "friendsContent",
        "todoListsContent", "postsContent", "creatorStatsContent", "rewardsContent", "aiAssistantContent", "themeSettingsContent"]
        .filter((id) => shown(document.getElementById(id)));
    const rewardsCalls = window.__requests.filter((r) => r.url.includes("/rewards/"));
    return {
        hash: location.hash,
        theme: document.documentElement.dataset.theme || "original",
        rewardsAttr: document.documentElement.getAttribute("data-rewards"),
        navItems: [...document.querySelectorAll(".profile-navigation .profile-nav-btn")].filter(shown).map((b) => b.id),
        rewardsNav: shown(document.getElementById("rewardsNav")),
        sections: visibleSections,
        rewardsTabs: [...document.querySelectorAll("#rewardsApp [data-rw-tab]")].filter(shown).map((t) => t.dataset.rwTab),
        activeTab: (document.querySelector("#rewardsApp [data-rw-tab][aria-selected='true'], #rewardsApp [data-rw-tab].active") || {}).dataset?.rwTab || null,
        themeChoices: [...document.querySelectorAll("[data-theme-select]")].filter(shown).map((b) => b.dataset.themeSelect),
        auroraNote: shown(document.getElementById("auroraThemeNote")),
        auroraChip: (document.querySelector('[data-theme-select="aurora"] [data-aurora-chip]') || {}).textContent || null,
        seen: window.__seen,
        overflow: document.documentElement.scrollWidth - window.innerWidth,
        inventoryGets: rewardsCalls.filter((r) => r.url.includes("/rewards/inventory") && r.method === "GET").length,
        rewardsCalls: rewardsCalls.map((r) => r.method + " " + r.url.replace(location.origin, "") + " " + r.status),
        refused: window.__requests.filter((r) => r.status === 401 || r.status === 403).map((r) => r.url.replace(location.origin, ""))
    };
})()`;

const choose = (theme) => `(async () => {
    document.getElementById("settingsNav").click();
    await new Promise((done) => setTimeout(done, 500));
    const option = document.querySelector('[data-theme-select="${theme}"]');
    if (option) option.click();
    await new Promise((done) => setTimeout(done, 1500));
    return {theme: document.documentElement.dataset.theme || "original", saved: localStorage.getItem("copymylife-theme")};
})()`;

const profile = mkdtempSync(join(tmpdir(), "cml-rewards-visibility-"));
const {chrome, endpoint} = await startChrome(profile);
try {
    const client = await connect(endpoint);
    const results = {mode: fx.mode};

    // Profile at a desktop and a phone width, in each free theme.
    for (const width of [1280, 390]) {
        for (const theme of ["original", "autumn", "dark"]) {
            const view = await open(client, {path: "profile.html", token: fx.ownerToken, width, theme});
            results[`profile-${theme}-${width}`] = await view.evaluate(PROFILE);
            await view.close();
        }
    }

    // The addresses that lead to Rewards.
    for (const hash of ["rewards", "rewards-shop"]) {
        const view = await open(client, {path: `profile.html#${hash}`, token: fx.ownerToken, wait: 3000});
        results[`address-${hash}`] = await view.evaluate(PROFILE);
        await view.close();
    }

    // Settings: the free themes switch and are kept; Aurora only where it is the member's.
    const settings = await open(client, {path: "profile.html#settings", token: fx.ownerToken});
    results.settings = await settings.evaluate(PROFILE);
    results.switches = [];
    for (const theme of ["autumn", "dark", "original"]) {
        results.switches.push(await settings.evaluate(choose(theme)));
    }
    results.ownerAurora = await settings.evaluate(choose("aurora"));
    results.ownerAuroraOnOtherPage = null;
    await settings.go("main.html");
    results.ownerAuroraOnOtherPage = await settings.evaluate(`document.documentElement.dataset.theme || "original"`);
    // Back to the free theme, so the owner's Aurora is off again.
    await settings.go("profile.html#settings");
    results.ownerBackToFree = await settings.evaluate(choose("original"));
    await settings.close();

    // Another member who owns nothing.
    const other = await open(client, {path: "profile.html#settings", token: fx.otherToken});
    results.otherSettings = await other.evaluate(PROFILE);
    results.otherAurora = await other.evaluate(choose("aurora"));
    await other.close();

    // The owner switches Aurora on, then this browser signs in as the other member: nothing of
    // the owner's Aurora may stay.
    if (fx.mode === "on") {
        const switching = await open(client, {path: "profile.html#settings", token: fx.ownerToken});
        await switching.evaluate(choose("aurora"));
        // A new page each time (a different query), not only a new #address on the same page.
        await switching.evaluate(`localStorage.setItem("token", ${JSON.stringify(fx.otherToken)}); true`);
        await switching.go("profile.html?account=other#settings", 3000);
        results.afterSwitch = await switching.evaluate(PROFILE);
        await switching.evaluate(`localStorage.setItem("token", ${JSON.stringify(fx.ownerToken)}); true`);
        await switching.go("profile.html?account=owner#settings");
        results.ownerAfterSwitchBack = await switching.evaluate(choose("original"));
        await switching.close();
    }

    // Signing out from the menu.
    const leaving = await open(client, {path: "profile.html", token: fx.leavingToken});
    await leaving.evaluate(`(async () => {
        const menu = document.getElementById("userTrigger");   // Profile has its own Sign out button
        if (menu) {
            menu.click();
            await new Promise((done) => setTimeout(done, 300));
        }
        document.getElementById("logoutBtn").click();
        return true;
    })()`);
    await pause(2500);
    results.signedOut = await leaving.evaluate(`({path: location.pathname, token: localStorage.getItem("token"),
        theme: document.documentElement.dataset.theme || "original"})`);
    await leaving.close();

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
