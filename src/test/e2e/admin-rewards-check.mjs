// Admin Rewards Management in headless Chrome, against this application only (127.0.0.1): the
// Rewards section of the Admin Panel at 1280 and 390 px, searching for one member, granting Points
// through the review step, a gift refused for its level and then given with the override, a
// correction from the audit log, the Autumn theme, and the other admin pages keeping their menu.
// With mode "off" (manual grants switched off): the controls are disabled and say why.
// Started by AdminRewardsRegressionTest and AdminRewardsGrantsOffRegressionTest.
//
// Usage: node admin-rewards-check.mjs <chrome> <fixtures.json> <results.json>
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

async function open(client, {path, width = 1280, theme = "original", wait = 3000}) {
    const {targetId} = await client.send("Target.createTarget", {url: "about:blank"});
    const {sessionId} = await client.send("Target.attachToTarget", {targetId, flatten: true});
    await client.send("Page.enable", {}, sessionId);
    await client.send("Runtime.enable", {}, sessionId);
    await client.send("Emulation.setDeviceMetricsOverride", {
        width, height: width < 600 ? 844 : 900, deviceScaleFactor: width < 600 ? 2 : 1, mobile: width < 600
    }, sessionId);
    await client.send("Page.addScriptToEvaluateOnNewDocument", {
        source: `try {
                     sessionStorage.setItem("adminToken", ${JSON.stringify(fx.adminToken)});
                     localStorage.setItem("copymylife-theme", ${JSON.stringify(theme)});
                 } catch (error) {
                     // about:blank has no storage; the real pages do.
                 }`
    }, sessionId);

    const evaluate = async (expression) => {
        const reply = await client.send("Runtime.evaluate", {expression, returnByValue: true, awaitPromise: true}, sessionId);
        if (reply.exceptionDetails) {
            return {scriptError: reply.exceptionDetails.exception?.description || reply.exceptionDetails.text};
        }
        return reply.result.value;
    };
    await client.send("Page.navigate", {url: `${fx.base}/${path}`}, sessionId);
    await pause(wait);
    return {evaluate, close: () => client.send("Target.closeTarget", {targetId})};
}

// In-page helpers, defined once per page.
const HELPERS = `(() => {
    window.__t = {
        wait: (ms) => new Promise((done) => setTimeout(done, ms)),
        until: async (test, ms = 6000) => {
            const end = Date.now() + ms;
            while (Date.now() < end) { if (test()) return true; await new Promise((d) => setTimeout(d, 100)); }
            return false;
        },
        overflow: () => document.documentElement.scrollWidth - window.innerWidth,
        text: (selector) => (document.querySelector(selector) || {}).textContent || ""
    };
    return true;
})()`;

const OVERVIEW = `(() => ({
    tabs: [...document.querySelectorAll(".ar-tab")].map((tab) => tab.dataset.tab),
    cards: document.querySelectorAll("#arPanel-overview .ar-stats .card").length,
    chart: !!document.querySelector("#arPanel-overview svg.ar-chart"),
    overflow: __t.overflow(),
    sidebarHasRewards: !!document.querySelector('a.side-link[href="admin-rewards.html"]'),
    cardBackground: getComputedStyle(document.querySelector(".card")).backgroundColor
}))()`;

const profile = mkdtempSync(join(tmpdir(), "cml-admin-rewards-"));
const {chrome, endpoint} = await startChrome(profile);
try {
    const client = await connect(endpoint);
    const results = {mode: fx.mode};

    if (fx.mode === "off") {
        const view = await open(client, {path: `admin-rewards.html#member-${fx.memberId}`, wait: 3500});
        await view.evaluate(HELPERS);
        results.off = await view.evaluate(`(async () => {
            await __t.until(() => document.getElementById("arMemberCard"));
            return {
                banner: !!document.getElementById("arGrantsOff"),
                grantDisabled: document.getElementById("arGrantPoints").disabled,
                xpDisabled: document.getElementById("arGrantXp").disabled,
                giftDisabled: document.getElementById("arGiftItem").disabled,
                why: __t.text("#arWhyNot"),
                correctButtons: document.querySelectorAll("[data-correct]").length,
                overflow: __t.overflow()
            };
        })()`);
        await view.close();
    } else {
        for (const width of [1280, 390]) {
            const view = await open(client, {path: "admin-rewards.html", width});
            await view.evaluate(HELPERS);
            results[`overview-${width}`] = await view.evaluate(`(async () => {
                await __t.until(() => document.querySelector("#arPanel-overview .ar-stats"));
                return ${OVERVIEW};
            })()`);
            await view.close();
        }

        const page = await open(client, {path: "admin-rewards.html"});
        await page.evaluate(HELPERS);

        results.search = await page.evaluate(`(async () => {
            document.getElementById("arTab-members").click();
            await __t.until(() => document.getElementById("arSearchInput"));
            document.getElementById("arSearchInput").value = ${JSON.stringify(fx.memberEmail)};
            document.getElementById("arSearchForm").requestSubmit();
            await __t.until(() => document.querySelector("#arSearchResults [data-open-member]"));
            return {rows: document.querySelectorAll("#arSearchResults tbody tr").length};
        })()`);

        results.detail = await page.evaluate(`(async () => {
            document.querySelector('[data-open-member="${fx.memberId}"]').click();
            await __t.until(() => document.getElementById("arMemberStats"));
            return {
                memberId: document.getElementById("arMemberCard").dataset.memberId,
                points: document.querySelector("#arMemberStats .stat-number").textContent.trim(),
                grantDisabled: document.getElementById("arGrantPoints").disabled
            };
        })()`);

        results.grant = await page.evaluate(`(async () => {
            document.getElementById("arGrantPoints").click();
            await __t.until(() => document.querySelector("#arDialogForm [name=amount]"));
            document.querySelector("[name=amount]").value = "25";
            document.querySelector("[name=reason]").value = "Browser contest reward";
            document.getElementById("arDialogSubmit").click();
            await __t.until(() => document.getElementById("arReview"));
            const review = [...document.querySelectorAll("#arReview dt")].map((dt) => dt.textContent + dt.nextElementSibling.textContent).join(";");
            const submit = document.getElementById("arDialogSubmit");
            submit.click();
            const pendingDisabled = submit.disabled;
            submit.click();   // a second click while the first is running sends nothing
            await __t.until(() => !document.getElementById("arDialogForm") && __t.text("#notice").length > 0);
            await __t.until(() => document.getElementById("arMemberStats"));
            return {
                review,
                pendingDisabled,
                notice: __t.text("#notice"),
                pointsAfter: document.querySelector("#arMemberStats .stat-number").textContent.trim()
            };
        })()`);

        results.gift = await page.evaluate(`(async () => {
            document.getElementById("arGiftItem").click();
            await __t.until(() => document.querySelector("#arDialogForm [name=itemCode]"));
            document.querySelector("[name=itemCode]").value = "ELITE_BADGE";
            document.querySelector("[name=reason]").value = "Badge for the browser meetup";
            document.getElementById("arDialogSubmit").click();
            await __t.wait(200);
            const lockedError = __t.text("#arDialogError");
            document.querySelector("[name=overrideLevel]").checked = true;
            document.getElementById("arDialogSubmit").click();
            await __t.until(() => document.getElementById("arReview"));
            document.getElementById("arDialogSubmit").click();
            await __t.until(() => !document.getElementById("arDialogForm"));
            await __t.until(() => __t.text("#arMemberDetail .ar-items").includes("Elite Badge"));
            return {lockedError, items: __t.text("#arMemberDetail .ar-items")};
        })()`);

        results.audit = await page.evaluate(`(async () => {
            document.getElementById("arTab-audit").click();
            await __t.until(() => document.querySelector("#arAuditRows tbody tr"));
            const rows = document.querySelectorAll("#arAuditRows tbody tr").length;
            const giftRow = [...document.querySelectorAll("#arAuditRows tbody tr")]
                .find((row) => row.textContent.includes("Item given") && row.textContent.includes("Elite Badge"));
            giftRow.querySelector("[data-correct]").click();
            await __t.until(() => document.querySelector("#arDialogForm [name=reason]"));
            document.querySelector("[name=reason]").value = "Meetup moved to next month";
            document.getElementById("arDialogSubmit").click();
            await __t.until(() => document.getElementById("arReview"));
            document.getElementById("arDialogSubmit").click();
            await __t.until(() => !document.getElementById("arDialogForm"));
            await __t.wait(500);
            document.getElementById("arTab-audit").click();
            const correctedTag = await __t.until(() => [...document.querySelectorAll("#arAuditRows tbody tr")]
                .some((row) => row.textContent.includes("Elite Badge") && row.textContent.includes("Corrected by #")));
            return {rows, correctedTag, overflow: __t.overflow()};
        })()`);
        await page.close();

        const phone = await open(client, {path: `admin-rewards.html#member-${fx.memberId}`, width: 390, wait: 3500});
        await phone.evaluate(HELPERS);
        results["detail-390"] = await phone.evaluate(`(async () => {
            await __t.until(() => document.getElementById("arMemberStats"));
            return {overflow: __t.overflow(), buttons: document.querySelectorAll("#arMemberCard .action").length};
        })()`);
        await phone.close();

        const autumn = await open(client, {path: "admin-rewards.html", theme: "autumn"});
        await autumn.evaluate(HELPERS);
        results.autumn = await autumn.evaluate(`(async () => {
            await __t.until(() => document.querySelector("#arPanel-overview .ar-stats"));
            return {theme: document.documentElement.dataset.adminTheme,
                    cardBackground: getComputedStyle(document.querySelector(".card")).backgroundColor,
                    overflow: __t.overflow()};
        })()`);
        await autumn.close();

        const dashboard = await open(client, {path: "admin-dashboard.html"});
        await dashboard.evaluate(HELPERS);
        results.dashboard = await dashboard.evaluate(`(async () => {
            await __t.until(() => document.querySelector(".stats"));
            return {sidebarHasRewards: !!document.querySelector('a.side-link[href="admin-rewards.html"]'),
                    links: document.querySelectorAll("a.side-link").length};
        })()`);
        await dashboard.close();
    }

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
