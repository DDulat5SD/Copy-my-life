(function () {
    const STORAGE_KEY = "copymylife-theme";
    const THEMES = {
        ORIGINAL: "original",
        AUTUMN: "autumn",
        DARK: "dark"
    };

    // Rewards: the premium themes (Aurora since Rewards 1.0, the other four since 2.0), each a
    // Rewards Shop item. Unlike the free themes they are not a browser setting: one shows only
    // while the server says it is the member's active theme (activeTheme in GET
    // /rewards/inventory), and they are switched on and off with the inventory's equip calls.
    // The free theme kept under STORAGE_KEY stays as it was and is what shows whenever no
    // premium theme does. Each has its own stylesheet (<name>.css), loaded only for its owner.
    // PREMIUM_HINT remembers, for this session's token only, which premium theme the server
    // last said is on ("<name>:<end of token>"). It never shows a premium theme by itself: on
    // the next page the one-line script in <head> only asks the server at once
    // (CopyMyLifeAuroraCheck), preloads that stylesheet and holds the page back
    // (html[data-aurora-pending], at most 2.5 s); the theme appears only if the answer says so,
    // and the free theme otherwise. So a stale, copied or edited hint shows nothing premium.
    const PREMIUM = {
        aurora: {code: "AURORA_THEME", name: "Aurora"},
        ocean: {code: "OCEAN_THEME", name: "Ocean"},
        sakura: {code: "SAKURA_THEME", name: "Sakura"},
        cyberpunk: {code: "CYBERPUNK_THEME", name: "Cyberpunk"},
        nebula: {code: "NEBULA_THEME", name: "Nebula"}
    };
    const PREMIUM_HINT = "copymylife-premium";
    // Rewards 1.0's hint (Aurora only): read once as a reason to ask the server, then removed.
    const OLD_HINT = "copymylife-aurora";
    // sessionStorage: this tab already asked the server for this session.
    const CHECKED = "copymylife-aurora-checked";
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || "";

    // The admin pages are not styled for Dark or the premium themes: they show Original there,
    // and the saved choice is kept for the rest of the site.
    const DARK_ALLOWED = !/^\/admin/.test(location.pathname);

    function normalize(theme) {
        return theme === THEMES.AUTUMN || theme === THEMES.DARK ? theme : THEMES.ORIGINAL;
    }

    // The premium theme's page name for a shop item code, or null.
    function premiumOf(code) {
        return Object.keys(PREMIUM).find(name => PREMIUM[name].code === code) || null;
    }

    function read(storage, key) {
        try {
            return storage.getItem(key);
        } catch (error) {
            return null;
        }
    }

    function write(storage, key, value) {
        try {
            if (value === null) {
                storage.removeItem(key);
            } else {
                storage.setItem(key, value);
            }
        } catch (error) {
            // Storage blocked: the theme still applies to this page.
        }
    }

    function getSavedTheme() {
        return normalize(read(localStorage, STORAGE_KEY));
    }

    function shownTheme(theme) {
        return theme === THEMES.DARK && !DARK_ALLOWED ? THEMES.ORIGINAL : theme;
    }

    // What ties the hint to one sign-in: the end of its token. Another account, signing out
    // or a new sign-in all change or remove it.
    function session() {
        const token = read(localStorage, "token");
        return token ? token.slice(-32) : null;
    }

    let premium = null;        // the premium theme shown on this page; only ever set by the server's answer
    let known = null;          // the last inventory the server sent on this page
    let turn = 0;              // the latest change asked for; older ones step aside
    let busy = false;
    let message = null;
    let wanted = null;         // a premium theme chosen that is not the member's: the note says where to get it

    // Whether Rewards is switched on, from the same inventory answer (its "enabled"). Until the
    // server says so, html has no data-rewards="on" and Profile shows no Rewards entry and no
    // premium theme choices (rewards.css), so a site with Rewards off looks as it did before
    // Rewards. rewardsAnswer settles once with true or false, for Profile's #rewards address.
    let settleRewards;
    const rewardsAnswer = new Promise(resolve => settleRewards = resolve);

    function followRewards(on) {
        if (on) {
            document.documentElement.setAttribute("data-rewards", "on");
        } else {
            document.documentElement.removeAttribute("data-rewards");
        }
        settleRewards(on);
    }

    // Set the theme on <html> as soon as this script runs; pages that also set it in <head>
    // (see the one-line script there) avoid a light flash before the first paint.
    document.documentElement.setAttribute("data-theme", shownTheme(getSavedTheme()));

    // The page held back for the server's answer is shown again, whatever the answer was.
    function reveal() {
        document.documentElement.removeAttribute("data-aurora-pending");
    }

    function buildLeaves() {
        const existing = document.querySelector(".theme-leaves");
        if (existing) {
            existing.remove();
        }

        if (document.documentElement.getAttribute("data-theme") !== THEMES.AUTUMN) {
            return;
        }

        const container = document.createElement("div");
        container.className = "theme-leaves";

        const images = [
            ["top-left", "/img/themes/autumn-top-left.png"],
            ["top-right", "/img/themes/autumn-top-right.png"],
            ["bottom-left", "/img/themes/autumn-bottom-left.png"],
            ["bottom-right", "/img/themes/autumn-bottom-right.png"]
        ];

        images.forEach(([position, src]) => {
            const leaf = document.createElement("img");
            leaf.src = src;
            leaf.alt = "";
            leaf.setAttribute("aria-hidden", "true");
            leaf.className = `theme-leaf ${position}`;
            container.appendChild(leaf);
        });

        document.body.prepend(container);
    }

    function syncThemeButtons(theme) {
        document.querySelectorAll("[data-theme-select]").forEach(button => {
            const isActive = button.getAttribute("data-theme-select") === theme;
            button.classList.toggle("active", isActive);
        });
    }

    function show(theme) {
        document.documentElement.setAttribute("data-theme", theme);
        document.body.setAttribute("data-theme", theme);
        buildLeaves();
    }

    // A free theme: the one chosen, kept in this browser as before.
    function applyTheme(theme) {
        turn++;
        premium = null;
        const safeTheme = normalize(theme);
        show(shownTheme(safeTheme));
        write(localStorage, STORAGE_KEY, safeTheme);
        syncThemeButtons(safeTheme);
        renderPremiumOptions();
        reveal();
    }

    // A premium theme's stylesheet, loaded for a member the server said has it on (or
    // preloaded by the <head> script, harmless until data-theme names it). Waits at most 4 s,
    // then gives up.
    function loadStyles(name, ready) {
        const id = "cml-theme-" + name;
        let link = document.getElementById(id);
        if (link && link.sheet) {
            ready(true);
            return;
        }
        if (!link) {
            link = document.createElement("link");
            link.id = id;
            link.rel = "stylesheet";
            link.href = name + ".css";
            document.head.appendChild(link);
        }
        let answered = false;
        const once = (loaded) => {
            if (!answered) {
                answered = true;
                ready(loaded);
            }
        };
        link.addEventListener("load", () => once(true), {once: true});
        link.addEventListener("error", () => once(false), {once: true});
        setTimeout(() => once(Boolean(link.sheet)), 4000);
    }

    function showPremium(name) {
        const mine = ++turn;
        loadStyles(name, function (loaded) {
            if (mine !== turn) {
                return;
            }
            if (!loaded) {
                applyTheme(getSavedTheme());
                return;
            }
            premium = name;
            show(name);
            syncThemeButtons(name);
            renderPremiumOptions();
            reveal();
        });
    }

    // ---- the server decides ----

    async function inventoryCall(method, code) {
        const path = method === "GET" ? "/rewards/inventory" : "/rewards/inventory/" + encodeURIComponent(code) + "/equip";
        const response = await fetch(path, {
            method,
            cache: "no-store",
            headers: {"Authorization": "Bearer " + read(localStorage, "token"), "X-Time-Zone": zone}
        });
        const data = await response.json().catch(() => null);
        if (!response.ok) {
            const failure = new Error((data && data.message) || "Your theme could not be changed. Please try again.");
            failure.status = response.status;
            throw failure;
        }
        return data;
    }

    function owns(inventory, name) {
        return Boolean(inventory && inventory.items && inventory.items.some(item => item.code === PREMIUM[name].code));
    }

    // Shows what the server said: the member's active premium theme, the free theme otherwise.
    // Rewards (rewards.js) calls this with the inventory its own changes return.
    function followInventory(inventory) {
        if (!inventory || !DARK_ALLOWED) {
            return;
        }
        known = inventory;
        followRewards(inventory.enabled === true);
        write(sessionStorage, CHECKED, session());
        write(localStorage, OLD_HINT, null);
        const active = premiumOf(inventory.activeTheme);
        if (active && session()) {
            write(localStorage, PREMIUM_HINT, active + ":" + session());
            if (premium !== active) {
                showPremium(active);
                return;
            }
        } else {
            write(localStorage, PREMIUM_HINT, null);
            if (premium) {
                applyTheme(getSavedTheme());
                return;
            }
        }
        renderPremiumOptions();
        reveal();
    }

    // No answer (signed out, session over, offline): the free theme, and nothing is retried
    // until the next page. What the member owns is untouched.
    function failSafely() {
        known = null;
        followRewards(false);
        write(localStorage, PREMIUM_HINT, null);
        write(localStorage, OLD_HINT, null);
        if (premium) {
            applyTheme(getSavedTheme());
        }
    }

    async function check() {
        // The answer the <head> script already asked for, used once instead of asking again.
        const early = window.CopyMyLifeAuroraCheck;
        window.CopyMyLifeAuroraCheck = null;
        if (!DARK_ALLOWED) {
            reveal();
            return;
        }
        if (!session()) {
            // Signed out meanwhile (for example the page found the session over).
            failSafely();
            reveal();
            return;
        }
        // Asked on every page whose member had a premium theme on, once per tab otherwise, and
        // wherever the theme choices are on screen.
        const needed = early || read(localStorage, PREMIUM_HINT) !== null || read(localStorage, OLD_HINT) !== null
            || premiumOptions().length > 0 || read(sessionStorage, CHECKED) !== session();
        if (!needed) {
            reveal();
            return;
        }
        try {
            const inventory = early ? await early : await inventoryCall("GET");
            if (!inventory) {
                throw new Error("no answer");
            }
            followInventory(inventory);
        } catch (error) {
            failSafely();
            message = premiumOptions().length ? "Premium themes could not be checked right now. Your other themes work as usual." : null;
            renderPremiumOptions();
            reveal();
        }
    }

    function announce() {
        window.dispatchEvent(new CustomEvent("copymylife:rewards-changed"));
    }

    async function change(method, code) {
        busy = true;
        renderPremiumOptions();
        try {
            followInventory(await inventoryCall(method, code));
            message = null;
            announce();
            return true;
        } catch (error) {
            message = error.message;
            // Whatever happened, show what the server now says.
            await check();
            return false;
        } finally {
            busy = false;
            renderPremiumOptions();
        }
    }

    async function choose(theme) {
        if (busy) {
            return;
        }
        if (PREMIUM[theme]) {
            choosePremium(theme);
            return;
        }
        message = null;
        wanted = null;
        const on = premium || premiumOf(known && known.activeTheme);
        if (!on) {
            applyTheme(theme);
            return;
        }
        // The premium theme comes off on the server first, so the page and the server agree.
        const previous = read(localStorage, STORAGE_KEY);
        write(localStorage, STORAGE_KEY, normalize(theme));
        if (!(await change("DELETE", PREMIUM[on].code))) {
            write(localStorage, STORAGE_KEY, previous);
            return;
        }
        applyTheme(theme);
    }

    // Equipping one premium theme takes any other off (one theme slot, on the server).
    async function choosePremium(name) {
        if (premium === name) {
            return;
        }
        message = null;
        wanted = null;
        if (!known) {
            await check();
        }
        if (!known || !known.enabled || !owns(known, name)) {
            wanted = known && known.enabled ? name : null;
            renderPremiumOptions();
            const link = document.querySelector("#auroraThemeNote a");
            if (link) {
                link.focus();
            }
            return;
        }
        await change("PUT", PREMIUM[name].code);
    }

    // ---- the premium choices in Profile > Settings ----

    function premiumOptions() {
        return [...document.querySelectorAll("[data-theme-select]")].filter(option => PREMIUM[option.getAttribute("data-theme-select")]);
    }

    function renderPremiumOptions() {
        const options = premiumOptions();
        const note = document.getElementById("auroraThemeNote");
        if (!options.length || !note) {
            return;
        }
        const ready = Boolean(known && known.enabled);
        const mine = Object.keys(PREMIUM).filter(name => ready && owns(known, name));
        options.forEach(option => {
            const name = option.getAttribute("data-theme-select");
            const available = mine.includes(name);
            option.classList.toggle("locked", !available);
            option.setAttribute("aria-disabled", String(!available || busy));
            const chip = option.querySelector("[data-premium-chip]");
            if (chip) {
                chip.textContent = available ? "Yours" : "Premium";
            }
        });

        let text;
        let shopLink = false;
        if (busy) {
            text = "Changing your theme…";
        } else if (message) {
            text = message;
        } else if (!known) {
            text = session() ? "Checking your premium themes…" : "Sign in to use premium themes.";
        } else if (!known.enabled) {
            text = "Premium themes are not available right now. Original, Autumn and Dark work as usual.";
        } else if (wanted && !mine.includes(wanted)) {
            text = PREMIUM[wanted].name + " is a premium theme from the Rewards Shop. ";
            shopLink = true;
        } else if (premium) {
            text = PREMIUM[premium].name + " is on across CopyMyLife. Choose another theme to switch it off; it stays yours.";
        } else if (!mine.length) {
            text = "Aurora, Ocean, Sakura, Cyberpunk and Nebula are premium themes from the Rewards Shop. ";
            shopLink = true;
        } else {
            text = mine.map(name => PREMIUM[name].name).join(", ") + (mine.length === 1 ? " is" : " are")
                + " yours. Choose one to use it on every page.";
            if (mine.length < options.length) {
                text += " The others are in the Rewards Shop. ";
                shopLink = true;
            }
        }

        note.replaceChildren(document.createTextNode(text));
        if (shopLink) {
            const link = document.createElement("a");
            link.href = "profile.html#rewards-shop";
            link.textContent = "Open the Rewards Shop";
            note.appendChild(link);
        }
    }

    function initThemeSelectors() {
        document.querySelectorAll("[data-theme-select]").forEach(button => {
            button.addEventListener("click", function () {
                choose(this.getAttribute("data-theme-select"));
            });
        });
    }

    document.addEventListener("DOMContentLoaded", function () {
        // The free theme until the server says otherwise; a held-back page stays hidden until
        // check() has its answer (or the <head> script's 2.5 s limit).
        const pending = document.documentElement.hasAttribute("data-aurora-pending");
        applyTheme(getSavedTheme());
        if (pending) {
            document.documentElement.setAttribute("data-aurora-pending", "");
        }
        initThemeSelectors();
        check();
    });

    window.CopyMyLifeTheme = {
        applyTheme,
        followInventory,
        rewardsAnswer,
        PREMIUM
    };
})();
