// Rewards 1.0 on every signed-in page: the daily check-in (+10 Points, once a day; the server
// decides) and short notices for what the server recorded: check-ins, routine milestones,
// automatic Streak Freezes, a higher Rewards level and a longer Smart Streak. A notice is shown
// only for a ledger row the server wrote since the last one seen, so refreshing, other tabs and
// retries do not repeat it. Notices use the reminders' cards (reminders.css). Nothing runs for
// visitors, and while Rewards is switched off nothing is asked again that day.
(function () {

    const STORE = "copymylife-rewards";
    const POLL_MS = 60 * 1000;
    const SHOW_MS = 9000;
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || "";
    let running = null;
    let stopped = false;

    function token() {
        return localStorage.getItem("token");
    }

    // Who the stored progress belongs to, so another account on this browser starts afresh.
    function owner() {
        try {
            const user = JSON.parse(localStorage.getItem("user") || "null");
            if (user && user.id != null) {
                return "u" + user.id;
            }
        } catch (error) {
            // Not stored as JSON: fall back to the token.
        }
        return "t" + String(token() || "").slice(-16);
    }

    function today() {
        const now = new Date();
        return now.getFullYear() + "-" + String(now.getMonth() + 1).padStart(2, "0") + "-" + String(now.getDate()).padStart(2, "0");
    }

    function read() {
        try {
            const saved = JSON.parse(localStorage.getItem(STORE) || "null");
            if (saved && saved.owner === owner()) {
                return saved;
            }
        } catch (error) {
            // Unreadable: start again.
        }
        return {owner: owner()};
    }

    function write(saved) {
        try {
            localStorage.setItem(STORE, JSON.stringify(saved));
        } catch (error) {
            // Storage full or blocked: notices may repeat, nothing else changes.
        }
    }

    async function call(method, path) {
        const response = await fetch(path, {
            method,
            cache: "no-store",
            headers: {"Authorization": "Bearer " + token(), "X-Time-Zone": zone}
        });
        // Signed out or the session ended: other code on the page handles that; stop asking.
        if (response.status === 401 || response.status === 403) {
            stopped = true;
            throw new Error("signed out");
        }
        if (!response.ok) {
            throw new Error("HTTP " + response.status);
        }
        return response.json();
    }

    // ---- notices ----

    function element(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }

    function stack() {
        if (!document.querySelector('link[href="reminders.css"]')) {
            const link = document.createElement("link");
            link.rel = "stylesheet";
            link.href = "reminders.css";
            document.head.appendChild(link);
        }
        // The same stack as reminders.js, so both kinds of card share one corner.
        let box = document.getElementById("cmlReminders");
        if (!box) {
            box = element("div", "cml-reminders");
            box.id = "cmlReminders";
            box.setAttribute("role", "region");
            box.setAttribute("aria-label", "Reminders");
            box.setAttribute("aria-live", "polite");
            document.body.appendChild(box);
        }
        return box;
    }

    function show(icon, title, detail) {
        const box = stack();
        const card = element("div", "cml-reminder");
        card.setAttribute("role", "status");
        const body = element("div", "cml-reminder-body");
        body.appendChild(element("strong", "cml-reminder-title", title));
        if (detail) {
            body.appendChild(element("span", "cml-reminder-detail", detail));
        }
        const dismiss = element("button", "cml-reminder-dismiss", "Dismiss");
        dismiss.type = "button";
        dismiss.addEventListener("click", function () {
            card.remove();
        });
        const actions = element("div", "cml-reminder-actions");
        actions.appendChild(dismiss);
        body.appendChild(actions);
        card.appendChild(element("span", "cml-reminder-icon", icon));
        card.appendChild(body);
        box.appendChild(card);
        setTimeout(function () {
            card.remove();
        }, SHOW_MS);
        while (box.children.length > 3) {
            box.firstElementChild.remove();
        }
    }

    function noticeFor(entry) {
        switch (entry.type) {
            case "CHECK_IN":
                return ["📅", "+" + entry.pointsDelta + " Points", "Daily check-in"];
            case "ROUTINE_80":
                return ["✅", "+" + entry.pointsDelta + " Points · +" + entry.xpDelta + " XP", "A routine is 80% complete"];
            case "ROUTINE_100":
                return ["🏁", "+" + entry.pointsDelta + " Points · +" + entry.xpDelta + " XP", "Routine fully completed"];
            case "FREEZE_USED":
                return ["🛡️", "Streak Freeze used", "It kept your Smart Streak on a missed day"];
            default:
                // Purchases are confirmed on the Rewards page itself.
                return null;
        }
    }

    // ---- the check ----

    // The highest ledger id: ids only grow, whatever order the rows are listed in.
    function newest(items) {
        return items.reduce(function (most, entry) {
            return Math.max(most, entry.id);
        }, 0);
    }

    async function check() {
        if (stopped || !token() || document.visibilityState !== "visible") {
            return;
        }
        const saved = read();
        if (saved.offOn === today()) {
            return;
        }

        // First visit: remember where history stands, so old rows are never announced.
        if (saved.seen === undefined) {
            const me = await call("GET", "/rewards/me");
            if (!me.enabled) {
                saved.offOn = today();
                write(saved);
                return;
            }
            const first = await call("GET", "/rewards/transactions?page=0&size=20");
            saved.seen = newest(first.items);
            saved.level = me.level;
            saved.streak = me.streakCurrent;
            write(saved);
        }

        if (saved.checkedIn !== today()) {
            const answer = await call("POST", "/rewards/check-in");
            if (!answer.enabled) {
                saved.offOn = today();
                write(saved);
                return;
            }
            saved.checkedIn = today();
            write(saved);
        }

        const page = await call("GET", "/rewards/transactions?page=0&size=20");
        const fresh = page.items.filter(function (entry) {
            return entry.id > saved.seen;
        }).reverse();
        if (!fresh.length) {
            return;
        }

        const current = read();
        if (current.seen !== undefined && current.seen > saved.seen) {
            return;   // another tab announced them already
        }
        saved.seen = newest(fresh);
        write(saved);

        fresh.forEach(function (entry) {
            const notice = noticeFor(entry);
            if (notice) show(notice[0], notice[1], notice[2]);
        });

        // A level or the Streak can only have grown with new XP or a fully completed routine.
        if (fresh.some(function (entry) { return entry.xpDelta > 0 || entry.type === "FREEZE_USED"; })) {
            const me = await call("GET", "/rewards/me");
            if (me.level > (saved.level || 1)) {
                show("⭐", "Rewards level " + me.level, "You reached a new Rewards level");
            }
            if (me.todayStreakEarned && me.streakCurrent > (saved.streak || 0)) {
                show("🔥", "Smart Streak: " + me.streakCurrent + (me.streakCurrent === 1 ? " day" : " days"),
                    "You fully completed a planned routine today");
            }
            saved.level = me.level;
            saved.streak = me.streakCurrent;
            write(saved);
        }

        window.dispatchEvent(new CustomEvent("copymylife:rewards-changed"));
    }

    // One check at a time, however many things ask for it.
    function checkOnce() {
        if (!running) {
            running = check().catch(function () {
                // Offline or refused for a moment: the next check tries again.
            }).finally(function () {
                running = null;
            });
        }
        return running;
    }

    function start() {
        if (!token()) {
            return;
        }
        checkOnce();
        setInterval(checkOnce, POLL_MS);
        document.addEventListener("visibilitychange", checkOnce);
    }

    window.CopyMyLifeRewardNotices = {show: show, check: checkOnce};

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", start);
    } else {
        start();
    }
})();
