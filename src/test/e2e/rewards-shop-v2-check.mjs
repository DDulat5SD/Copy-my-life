// Rewards 2.0 in headless Chrome: the shop's 30 items in six categories, its search, sorting
// and filters, previews that change nothing, buying one item and equipping it, a profile
// background on Profile and on the public profile, the premium themes switching (and a forged
// browser hint showing nothing), and the 390 px phone layout. Started by
// RewardsShopV2RegressionTest; talks only to 127.0.0.1.
//
// Usage: node rewards-shop-v2-check.mjs <chrome> <fixtures.json> <results.json>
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

// Each fetch with its answer's status, from the first line of every page.
const PROBE = `
    window.__requests = [];
    const realFetch = window.fetch;
    window.fetch = function (url, options) {
        const entry = {url: String(url), method: (options && options.method) || "GET", status: null};
        window.__requests.push(entry);
        return realFetch.apply(this, arguments).then((response) => { entry.status = response.status; return response; });
    };`;

async function open(client, {path, token, width = 1280, theme = "original", wait = 3000, storage = {}}) {
    const {targetId} = await client.send("Target.createTarget", {url: "about:blank"});
    const {sessionId} = await client.send("Target.attachToTarget", {targetId, flatten: true});
    await client.send("Page.enable", {}, sessionId);
    await client.send("Runtime.enable", {}, sessionId);
    await client.send("Emulation.setDeviceMetricsOverride", {
        width, height: width < 600 ? 844 : 900, deviceScaleFactor: 1, mobile: width < 600
    }, sessionId);
    await client.send("Page.addScriptToEvaluateOnNewDocument", {
        source: `try {
                     if (!sessionStorage.getItem("checkStarted")) {
                         sessionStorage.setItem("checkStarted", "1");
                         localStorage.clear();
                         localStorage.setItem("token", ${JSON.stringify(token)});
                         localStorage.setItem("copymylife-theme", ${JSON.stringify(theme)});
                         const extra = ${JSON.stringify(storage)};
                         Object.keys(extra).forEach((key) => localStorage.setItem(key,
                             extra[key].replace("{session}", ${JSON.stringify(token)}.slice(-32))));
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

const HELPERS = `
    const wait = (ms) => new Promise((done) => setTimeout(done, ms));
    const shown = (el) => !!el && el.getClientRects().length > 0 && getComputedStyle(el).display !== "none";
    const cards = () => [...document.querySelectorAll("#rewardsApp .rw-shop__grid > [data-code]")];
    const codes = () => cards().map((card) => card.dataset.code);
    const overflow = () => document.documentElement.scrollWidth - window.innerWidth;
    const inventory = async () => (await fetch("/rewards/inventory", {cache: "no-store",
        headers: {Authorization: "Bearer " + localStorage.getItem("token")}})).json();
    const until = async (test, ms = 6000) => { const end = Date.now() + ms; while (Date.now() < end) { if (test()) return true; await wait(100); } return false; };
`;

// The shop: categories, search, sorting, filters and previews (nothing equipped by a preview).
const SHOP = `(async () => {
    ${HELPERS}
    await until(() => cards().length > 0);
    const result = {total: codes().length, categories: {}, overflow: overflow()};
    const before = (await inventory()).equipped;
    for (const tab of document.querySelectorAll("#rewardsApp [data-rw-cat]")) {
        tab.click();
        await wait(150);
        result.categories[tab.dataset.rwCat] = codes().length;
    }
    document.querySelector('#rewardsApp [data-rw-cat="ALL"]').click();
    const search = document.querySelector("#rewardsApp .rw-toolbar input");
    search.value = "frame"; search.dispatchEvent(new Event("input"));
    await wait(150);
    result.searchFrame = codes();
    search.value = ""; search.dispatchEvent(new Event("input"));
    const [sort, show] = document.querySelectorAll("#rewardsApp .rw-toolbar select");
    const choose = async (select, value) => { select.value = value; select.dispatchEvent(new Event("change")); await wait(150); };
    await choose(sort, "price-desc");
    result.mostExpensive = codes()[0];
    await choose(sort, "level-asc");
    result.lowestLevel = codes()[0];
    await choose(sort, "featured");
    await choose(show, "owned");
    result.owned = codes();
    await choose(show, "locked");
    result.locked = codes().length;
    await choose(show, "available");
    result.available = codes();
    await choose(show, "all");
    result.rarities = [...new Set(cards().map((card) => card.querySelector(".rw-rarity").textContent))].sort();
    result.lockedHint = (document.querySelector('[data-code="NEBULA_THEME"] .rw-item__hint') || {}).textContent || null;

    const preview = async (code) => {
        document.querySelector('[data-code="' + code + '"] [data-rw-action="preview"]').click();
        await wait(300);
        const dialog = document.querySelector(".rw-dialog");
        const big = dialog && dialog.querySelector(".rw-preview--large");
        const look = {
            open: shown(dialog),
            title: dialog && dialog.querySelector(".cml-report__title").textContent,
            frame: !!(big && big.querySelector(".cml-frame-galaxy")),
            background: !!(big && big.querySelector(".cml-bg-royal")),
            backgroundArt: big && big.querySelector(".cml-bg-royal") ? getComputedStyle(big.querySelector(".cml-bg-royal"), "::before").backgroundImage.slice(0, 40) : null,
            theme: !!(big && big.querySelector(".theme-preview-cyberpunk")),
            badge: !!(big && big.querySelector(".cml-badge-mythic")),
            name: big ? big.textContent.trim() : null
        };
        dialog.querySelector(".cml-report__close").click();
        await wait(200);
        return look;
    };
    result.previewFrame = await preview("GALAXY_FRAME");
    result.previewBackground = await preview("ROYAL_PALACE_BACKGROUND");
    result.previewTheme = await preview("CYBERPUNK_THEME");
    result.previewBadge = await preview("MYTHIC_BADGE");
    result.unchangedByPreview = JSON.stringify((await inventory()).equipped) === JSON.stringify(before);
    result.themeAfterPreview = document.documentElement.dataset.theme;
    return result;
})()`;

// Buys the disposable item from its card, equips it there and takes it off again.
const BUY = (code) => `(async () => {
    ${HELPERS}
    await until(() => cards().length > 0);
    const card = () => document.querySelector('.rw-shop__grid [data-code="${code}"]');
    card().querySelector('[data-rw-action="buy"]').click();
    await wait(300);
    const confirm = [...document.querySelectorAll(".rw-dialog .cml-report__btn--primary")].find((b) => b.textContent.includes("Confirm"));
    confirm.click();
    await until(() => (document.querySelector(".rw-dialog .cml-report__title") || {}).textContent === "Purchase complete");
    const done = document.querySelector(".rw-dialog .cml-report__title").textContent;
    document.querySelector(".rw-dialog .cml-report__close").click();
    await until(() => card() && card().querySelector('[data-rw-action="equip"]'));
    const chip = card().querySelector(".rw-chip").textContent;
    card().querySelector('[data-rw-action="equip"]').click();
    await until(() => card() && card().querySelector('[data-rw-action="unequip"]'));
    const equipped = (await inventory()).equipped;
    const ringOnProfile = document.querySelector(".profile-card .profile-avatar").className;
    card().querySelector('[data-rw-action="unequip"]').click();
    await until(() => card() && card().querySelector('[data-rw-action="equip"]'));
    const after = (await inventory()).equipped;
    // Equipping it took the earlier frame off; that one goes back on for the public profile.
    await fetch("/rewards/inventory/${fx.restoreFrame}/equip", {method: "PUT",
        headers: {Authorization: "Bearer " + localStorage.getItem("token")}});
    return {done, chip, equipped, ringOnProfile, after};
})()`;

// The member's own profile card and its background band, the name below it.
const CARD = (selector, nameSelector) => `(async () => {
    ${HELPERS}
    await wait(500);
    const card = document.querySelector(${JSON.stringify(selector)});
    const name = document.querySelector(${JSON.stringify(nameSelector)});
    const band = card ? parseFloat(getComputedStyle(card, "::before").height) : 0;
    return {
        classes: card ? card.className : null,
        art: card ? getComputedStyle(card, "::before").backgroundImage !== "none" : false,
        band,
        nameBelowBand: !!(card && name) && name.getBoundingClientRect().top >= card.getBoundingClientRect().top + band - 1,
        nameHtml: name ? name.innerHTML.slice(0, 300) : null,
        avatar: (document.querySelector(".profile-card .profile-avatar, .profile-avatar-large") || {}).className || null,
        overflow: overflow()
    };
})()`;

// Settings: a theme chosen, then what the page and the server show.
const THEME = (theme) => `(async () => {
    ${HELPERS}
    document.getElementById("settingsNav").click();
    await wait(400);
    const option = document.querySelector('[data-theme-select="${theme}"]');
    if (option) option.click();
    await wait(1800);
    return {
        theme: document.documentElement.dataset.theme || "original",
        background: getComputedStyle(document.body).backgroundColor,
        sheet: !!document.getElementById("cml-theme-${theme}"),
        active: (await inventory()).activeTheme,
        note: (document.getElementById("auroraThemeNote") || {}).textContent || "",
        choices: [...document.querySelectorAll("[data-theme-select]")].filter(shown).map((b) => b.dataset.themeSelect)
    };
})()`;

const profile = mkdtempSync(join(tmpdir(), "cml-rewards-v2-"));
const {chrome, endpoint} = await startChrome(profile);
try {
    const client = await connect(endpoint);
    const results = {};

    // Desktop: the shop, a purchase, the own profile card.
    const shop = await open(client, {path: "profile.html#rewards-shop", token: fx.ownerToken, wait: 4000});
    results.shop = await shop.evaluate(SHOP);
    results.buy = await shop.evaluate(BUY(fx.disposable));
    results.ownCard = await shop.evaluate(CARD(".profile-card", "#profileName"));
    await shop.evaluate(`document.querySelector('#rewardsApp [data-rw-tab="inventory"]').click(); true`);
    await pause(1500);
    results.inventory = await shop.evaluate(`({
        groups: [...document.querySelectorAll("#rewardsApp .rw-group")].map((g) => g.getAttribute("aria-label")),
        owned: [...document.querySelectorAll("#rewardsApp .rw-group [data-code]")].map((c) => c.dataset.code),
        equippedChips: [...document.querySelectorAll("#rewardsApp .rw-group__head .rw-chip")].map((c) => c.textContent)
    })`);
    await shop.evaluate(`[...document.querySelectorAll("#rewardsApp button")].find((b) => b.textContent === "Show purchase history").click(); true`);
    await pause(1200);
    results.purchases = await shop.evaluate(`[...document.querySelectorAll("#rewardsApp .rw-purchases .rw-entry__title")].map((t) => t.textContent)`);
    await shop.close();

    // Another member opens the owner's public profile.
    const visit = await open(client, {path: `user-profile.html?id=${fx.ownerId}`, token: fx.viewerToken});
    results.publicCard = await visit.evaluate(CARD(".user-profile-card", "#userProfileName"));
    await visit.close();

    // Themes: free and premium, kept across pages, never one the member does not own.
    const themes = await open(client, {path: "profile.html#settings", token: fx.ownerToken});
    results.themes = {};
    for (const theme of ["ocean", "sakura", "nebula", "aurora"]) {
        results.themes[theme] = await themes.evaluate(THEME(theme));
    }
    await themes.evaluate(THEME("ocean"));
    await themes.go("main.html");
    results.themes.oceanOnOtherPage = await themes.evaluate(`document.documentElement.dataset.theme`);
    await themes.go("profile.html#settings");
    for (const theme of ["dark", "autumn", "original"]) {
        results.themes[theme] = await themes.evaluate(THEME(theme));
    }
    await themes.close();

    // A forged hint for a theme the viewer does not own shows nothing premium.
    const forged = await open(client, {path: "main.html", token: fx.viewerToken, wait: 3500,
        storage: {"copymylife-premium": "cyberpunk:{session}"}});
    results.forged = await forged.evaluate(`({theme: document.documentElement.dataset.theme || "original",
        hint: localStorage.getItem("copymylife-premium"), pending: document.documentElement.hasAttribute("data-aurora-pending")})`);
    await forged.close();

    // A 390 px phone: the shop, the inventory and the public profile.
    const phone = await open(client, {path: "profile.html#rewards-shop", token: fx.ownerToken, width: 390, wait: 4000});
    results.phoneShop = await phone.evaluate(`(async () => { ${HELPERS} await until(() => cards().length > 0);
        const grid = document.querySelector(".rw-shop__grid");
        return {cards: codes().length, columns: getComputedStyle(grid).gridTemplateColumns.split(" ").length, overflow: overflow()}; })()`);
    await phone.evaluate(`document.querySelector('#rewardsApp [data-rw-tab="inventory"]').click(); true`);
    await pause(1500);
    results.phoneInventory = await phone.evaluate(`({overflow: document.documentElement.scrollWidth - window.innerWidth,
        groups: document.querySelectorAll("#rewardsApp .rw-group").length})`);
    await phone.go(`user-profile.html?id=${fx.ownerId}`);
    results.phonePublic = await phone.evaluate(CARD(".user-profile-card", "#userProfileName"));
    await phone.close();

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
