// Admin Rewards Management (admin-rewards.html): Rewards analytics, one member's Rewards, the
// ledger and the administrator audit log, and grants, gifts and corrections for ONE member at a
// time. Loaded before admin.js, which calls window.adminRewardsPage() once the administrator is
// confirmed; it uses admin.js's api(), safe(), notice() and table(). The server decides everything
// (balances, levels, limits, who may receive what) and checks it again; this page only asks. Each
// dialog carries one Idempotency-Key from opening to success, so a retry never grants twice, and a
// result is shown only once the server has answered.
(function () {
    "use strict";

    const TX_TYPES = {
        CHECK_IN: "Daily check-in",
        ROUTINE_80: "Routine 80%",
        ROUTINE_100: "Routine 100%",
        PURCHASE: "Purchase",
        FREEZE_USED: "Freeze used",
        ADMIN_GRANT: "Admin grant",
        ADMIN_CORRECTION: "Admin correction",
        ADMIN_GIFT: "Admin gift",
        ADMIN_GIFT_REVOKE: "Admin gift taken back"
    };
    const ACTION_TYPES = {
        GRANT_POINTS: "Points granted",
        GRANT_XP: "XP granted",
        GIFT_ITEM: "Item given",
        CORRECTION: "Correction"
    };

    const state = {
        config: null,
        tab: "overview",
        search: {q: "", page: 0},
        member: null,
        ledger: {page: 0, filters: {}},
        audit: {page: 0, filters: {}}
    };

    const number = value => Number(value || 0).toLocaleString("en-US");
    const when = value => value ? new Date(value).toLocaleString("en-US",
        {year: "numeric", month: "short", day: "numeric", hour: "2-digit", minute: "2-digit"}) : "—";
    const signed = (value, unit) => {
        const n = Number(value || 0);
        if (!n) return "";
        return `<span class="${n > 0 ? "ar-plus" : "ar-minus"}">${n > 0 ? "+" : "−"}${number(Math.abs(n))} ${unit}</span>`;
    };
    const itemName = code => {
        const item = state.config && state.config.catalog.find(candidate => candidate.code === code);
        return item ? item.name : code;
    };
    // Rewards 2.0: the shop's six kinds of item, in the shop's order.
    const CATEGORIES = [["STREAK_FREEZE", "Streak & Utility"], ["PROFILE_FRAME", "Profile Frames"], ["BADGE", "Badges"],
        ["USERNAME_EFFECT", "Username Effects"], ["PROFILE_BACKGROUND", "Profile Backgrounds"], ["THEME", "Premium Themes"]];
    const categoryName = code => (CATEGORIES.find(([key]) => key === code) || [code, code])[1];
    const who = (name, id) => `${safe(name || "Unknown")} <span class="muted">#${safe(id)}</span>`;

    function requestKey() {
        if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
        const bytes = new Uint8Array(16);
        crypto.getRandomValues(bytes);
        return Array.from(bytes, b => b.toString(16).padStart(2, "0")).join("");
    }

    function query(params) {
        const search = new URLSearchParams();
        Object.entries(params).forEach(([key, value]) => {
            if (value !== undefined && value !== null && String(value).trim() !== "") search.set(key, String(value).trim());
        });
        return search.toString();
    }

    // ---- page ----

    async function page() {
        state.config = await api("rewards/config");
        const c = state.config;
        $("pageContent").innerHTML = `
            <div class="ar-status" id="arStatus">
                <span class="tag ${c.rewardsEnabled ? "ok" : "bad"}">Rewards ${c.rewardsEnabled ? "on" : "off"}</span>
                <span class="tag ${c.grantsEnabled ? "ok" : ""}" id="arGrantsTag">Manual grants ${c.grantsEnabled ? "on" : "off"}</span>
            </div>
            ${c.grantsEnabled ? "" : `
            <div class="card ar-off" id="arGrantsOff">
                <p class="muted">Manual grants, gifts and corrections are switched off
                    (APP_REWARDS_ADMIN_GRANTS_ENABLED). Everything here is read-only.</p>
            </div>`}
            <div class="ar-tabs" role="tablist" aria-label="Rewards Management">
                ${[["overview", "Overview"], ["members", "Members"], ["ledger", "Transactions"], ["audit", "Audit log"]]
                    .map(([key, label]) => `<button type="button" class="ar-tab" role="tab" id="arTab-${key}"
                        aria-controls="arPanel-${key}" data-tab="${key}" aria-selected="false">${label}</button>`).join("")}
            </div>
            <section class="ar-panel" id="arPanel-overview" role="tabpanel" aria-labelledby="arTab-overview"></section>
            <section class="ar-panel" id="arPanel-members" role="tabpanel" aria-labelledby="arTab-members" hidden></section>
            <section class="ar-panel" id="arPanel-ledger" role="tabpanel" aria-labelledby="arTab-ledger" hidden></section>
            <section class="ar-panel" id="arPanel-audit" role="tabpanel" aria-labelledby="arTab-audit" hidden></section>
        `;
        document.querySelectorAll(".ar-tab").forEach(button =>
            button.addEventListener("click", () => openTab(button.dataset.tab)));

        const hash = location.hash.replace("#", "");
        const memberMatch = hash.match(/^member-(\d+)$/);
        if (memberMatch) {
            await openTab("members");
            await openMember(Number(memberMatch[1]));
        } else {
            await openTab(["members", "ledger", "audit"].includes(hash) ? hash : "overview");
        }
    }

    async function openTab(tab) {
        state.tab = tab;
        document.querySelectorAll(".ar-tab").forEach(button =>
            button.setAttribute("aria-selected", String(button.dataset.tab === tab)));
        document.querySelectorAll(".ar-panel").forEach(panel => panel.hidden = panel.id !== "arPanel-" + tab);
        history.replaceState(null, "", "#" + tab);
        notice("");
        try {
            if (tab === "overview") await drawOverview();
            if (tab === "members") drawMembers();
            if (tab === "ledger") await drawLedger();
            if (tab === "audit") await drawAudit();
        } catch (error) {
            notice(error.message);
        }
    }

    // ---- overview ----

    // Rewards 2.0: the whole shop catalog (from the server's config), by category, collapsed.
    function catalogCard() {
        const catalog = (state.config && state.config.catalog) || [];
        const top = (state.config && state.config.levelXp) || [];
        return `
            <details class="card ar-catalog">
                <summary><h2>Shop catalog: ${catalog.length} items, levels 1–${top.length}</h2></summary>
                ${CATEGORIES.map(([key, label]) => {
                    const items = catalog.filter(item => item.category === key);
                    return items.length ? `
                        <h3>${safe(label)}</h3>
                        <ul class="ar-items">${items.map(item => `
                            <li><span>${safe(item.name)} <span class="muted">${safe(item.code)}</span></span>
                                <span>${number(item.price)} Points · level ${safe(item.requiredLevel)}</span></li>`).join("")}</ul>` : "";
                }).join("")}
                ${top.length ? `<p class="ar-note">Level 10 at ${number(top[9])} XP, level ${top.length} at ${number(top[top.length - 1])} XP.</p>` : ""}
            </details>`;
    }

    async function drawOverview() {
        const panel = $("arPanel-overview");
        panel.innerHTML = `<div id="loading">Loading Rewards activity…</div>`;
        const o = await api("rewards/overview");
        const t = o.totals;
        const cards = [
            ["Points granted", number(t.pointsGranted), "all earned Points, administrator grants included"],
            ["XP granted", number(t.xpGranted), ""],
            ["Points spent", number(t.pointsSpent), "in the shop"],
            ["Rewards accounts", number(t.accounts), number(t.activeAccounts30Days) + " active in 30 days"],
            ["Purchases", number(t.purchases), ""],
            ["Active streaks", number(t.activeStreaks), ""],
            ["Freezes used", number(t.freezesUsed), ""],
            ["Admin grants", number(t.adminPointsGranted) + " P · " + number(t.adminXpGranted) + " XP",
                number(t.adminGifts) + " gifts · " + number(t.adminPointsCorrected) + " P / "
                + number(t.adminXpCorrected) + " XP corrected"]
        ];
        panel.innerHTML = `
            <div class="stats ar-stats">
                ${cards.map(([label, value, hint]) => `
                    <div class="card">
                        <div class="stat-label">${label}</div>
                        <div class="stat-number">${value}</div>
                        ${hint ? `<div class="stat-hint">${hint}</div>` : ""}
                    </div>`).join("")}
            </div>
            <div class="card">
                <h2>Daily Rewards activity</h2>
                ${chart(o.daily)}
                <div class="ar-legend"><span>Points earned</span><span class="ar-legend-spent">Points spent</span></div>
                <p class="ar-note">The last ${o.daily.length} reward days, each member's own date.
                    ${number(o.daily.reduce((sum, day) => sum + day.transactions, 0))} ledger rows.</p>
            </div>
            <div class="card">
                <h2>Recent Rewards transactions</h2>
                ${transactionTable(o.recentTransactions)}
            </div>
            <div class="card">
                <h2>Recent administrator actions</h2>
                ${actionTable(o.recentActions, false)}
            </div>
            ${catalogCard()}
        `;
        bindRowButtons(panel);
    }

    function chart(days) {
        if (!days.length) return `<div class="empty">No activity yet</div>`;
        const width = 640, height = 180, pad = 24;
        const max = Math.max(1, ...days.map(day => Math.max(day.pointsEarned, day.pointsSpent)));
        const slot = (width - pad * 2) / days.length;
        const bar = Math.max(2, slot / 2 - 1);
        const y = value => height - pad - (value / max) * (height - pad * 2);
        const bars = days.map((day, index) => {
            const x = pad + index * slot;
            return `<rect class="ar-bar-earned" x="${x.toFixed(1)}" y="${y(day.pointsEarned).toFixed(1)}"
                        width="${bar.toFixed(1)}" height="${(height - pad - y(day.pointsEarned)).toFixed(1)}">
                        <title>${safe(day.day)}: ${number(day.pointsEarned)} earned, ${number(day.pointsSpent)} spent,
                        ${number(day.members)} members</title></rect>
                    <rect class="ar-bar-spent" x="${(x + bar + 1).toFixed(1)}" y="${y(day.pointsSpent).toFixed(1)}"
                        width="${bar.toFixed(1)}" height="${(height - pad - y(day.pointsSpent)).toFixed(1)}"></rect>`;
        }).join("");
        return `
            <svg class="ar-chart" viewBox="0 0 ${width} ${height}" role="img"
                 aria-label="Points earned and spent per day over the last ${days.length} days">
                <line class="ar-axis" x1="${pad}" y1="${height - pad}" x2="${width - pad}" y2="${height - pad}"></line>
                ${bars}
                <text x="${pad}" y="${height - 6}">${safe(days[0].day)}</text>
                <text x="${width - pad}" y="${height - 6}" text-anchor="end">${safe(days[days.length - 1].day)}</text>
                <text x="${pad}" y="14">${number(max)} Points</text>
            </svg>`;
    }

    // ---- tables ----

    function transactionTable(rows) {
        return table(["When", "Member", "Type", "Change", "Item / routine", "Reward day", "Id"], rows.map(row => `
            <tr>
                <td>${when(row.createdAt)}</td>
                <td><button type="button" class="action" data-member="${safe(row.userId)}">${who(row.userName, row.userId)}</button></td>
                <td>${safe(TX_TYPES[row.type] || row.type)}</td>
                <td>${signed(row.pointsDelta, "P")} ${signed(row.xpDelta, "XP")}${!row.pointsDelta && !row.xpDelta ? "—" : ""}</td>
                <td>${row.itemCode ? safe(itemName(row.itemCode)) : row.routineId ? "Routine #" + safe(row.routineId) : "—"}</td>
                <td>${safe(row.localDate)}</td>
                <td>${safe(row.id)}</td>
            </tr>`));
    }

    function correctable(row) {
        return state.config.grantsEnabled && row.actionType !== "CORRECTION" && !row.correctedByActionId;
    }

    function actionTable(rows, withCorrect) {
        return table(["When", "Administrator", "Member", "Action", "Change", "Reason", "Ledger", "Status"], rows.map(row => `
            <tr data-action-row="${safe(row.id)}">
                <td>${when(row.createdAt)}</td>
                <td>${who(row.adminName, row.adminUserId)}</td>
                <td><button type="button" class="action" data-member="${safe(row.targetUserId)}">${who(row.targetName, row.targetUserId)}</button></td>
                <td>${safe(ACTION_TYPES[row.actionType] || row.actionType)}${row.correctsActionId ? " of #" + safe(row.correctsActionId) : ""}</td>
                <td>${signed(row.pointsDelta, "P")} ${signed(row.xpDelta, "XP")}${row.itemCode ? safe(itemName(row.itemCode)) : ""}</td>
                <td class="ar-reason">${safe(row.reason)}</td>
                <td>${row.transactionId ? "#" + safe(row.transactionId) : "—"}</td>
                <td>${row.correctedByActionId
                    ? `<span class="tag">Corrected by #${safe(row.correctedByActionId)}</span>`
                    : withCorrect && correctable(row)
                        ? `<button type="button" class="action" data-correct="${safe(row.id)}">Correct</button>`
                        : `<span class="tag ok">Recorded #${safe(row.id)}</span>`}</td>
            </tr>`));
    }

    function bindRowButtons(root, actions) {
        root.querySelectorAll("[data-member]").forEach(button => button.addEventListener("click", async () => {
            await openTab("members");
            await openMember(Number(button.dataset.member));
        }));
        root.querySelectorAll("[data-correct]").forEach(button => button.addEventListener("click", () => {
            const action = (actions || []).find(row => String(row.id) === button.dataset.correct);
            if (action) correctDialog(action);
        }));
    }

    function pager(id, current, hasMore) {
        return `
            <div class="ar-pager" id="${id}">
                <button type="button" class="action" data-page="${current - 1}" ${current <= 0 ? "disabled" : ""}>‹ Previous</button>
                <span class="muted">Page ${current + 1}</span>
                <button type="button" class="action" data-page="${current + 1}" ${hasMore ? "" : "disabled"}>Next ›</button>
            </div>`;
    }

    function bindPager(id, go) {
        const element = $(id);
        if (!element) return;
        element.querySelectorAll("[data-page]").forEach(button =>
            button.addEventListener("click", () => go(Number(button.dataset.page))));
    }

    // ---- members ----

    function drawMembers() {
        const panel = $("arPanel-members");
        if (panel.dataset.ready) return;
        panel.dataset.ready = "1";
        panel.innerHTML = `
            <div class="card">
                <h2>Find a member</h2>
                <form class="ar-search" id="arSearchForm" role="search" novalidate>
                    <input class="field" id="arSearchInput" type="search" maxlength="100" autocomplete="off"
                           placeholder="Username, email, name or user id" aria-label="Search members">
                    <button type="submit" class="action">Search</button>
                </form>
                <div id="arSearchResults"><div class="empty">Search by username, email, name or user id.</div></div>
            </div>
            <div id="arMemberDetail"></div>
        `;
        $("arSearchForm").addEventListener("submit", event => {
            event.preventDefault();
            state.search = {q: $("arSearchInput").value, page: 0};
            search();
        });
    }

    async function search() {
        const box = $("arSearchResults");
        box.innerHTML = `<div id="loading">Searching…</div>`;
        try {
            const result = await api("rewards/users?" + query({q: state.search.q, page: state.search.page, size: 10}));
            box.innerHTML = (result.items.length ? table(["Id", "Name", "Username", "Email", "Account", "Rewards", ""],
                result.items.map(m => `
                    <tr>
                        <td>${safe(m.id)}</td>
                        <td>${safe(m.name)}</td>
                        <td>${safe(m.username || "—")}</td>
                        <td>${safe(m.email)}</td>
                        <td>${m.role === "ADMIN" ? `<span class="tag">Administrator</span>`
                            : m.banned ? `<span class="tag bad">Banned</span>` : `<span class="tag ok">Member</span>`}</td>
                        <td>${m.hasAccount ? `${number(m.points)} P · ${number(m.xp)} XP · L${safe(m.level)}` : `<span class="muted">Not started</span>`}</td>
                        <td><button type="button" class="action" data-open-member="${safe(m.id)}">Open</button></td>
                    </tr>`))
                : `<div class="empty">No member matches “${safe(state.search.q)}”.</div>`)
                + pager("arSearchPager", result.page, result.hasMore);
            box.querySelectorAll("[data-open-member]").forEach(button =>
                button.addEventListener("click", () => openMember(Number(button.dataset.openMember))));
            bindPager("arSearchPager", next => { state.search.page = next; search(); });
        } catch (error) {
            box.innerHTML = `<div class="empty">${safe(error.message)}</div>`;
        }
    }

    async function openMember(id) {
        drawMembers();
        const box = $("arMemberDetail");
        box.innerHTML = `<div class="card"><div id="loading">Loading member #${safe(id)}…</div></div>`;
        try {
            const detail = await api("rewards/users/" + encodeURIComponent(id));
            state.member = detail;
            history.replaceState(null, "", "#member-" + detail.member.id);
            drawMember(detail);
        } catch (error) {
            box.innerHTML = `<div class="card"><div class="empty">${safe(error.message)}</div></div>`;
        }
    }

    function canReceive(detail) {
        const m = detail.member;
        return state.config.grantsEnabled && m.role === "USER" && !m.banned && !!detail.account;
    }

    function drawMember(detail) {
        const m = detail.member, a = detail.account;
        const allowed = canReceive(detail);
        const why = !state.config.grantsEnabled ? "Manual grants are switched off."
            : m.role !== "USER" ? "Administrator accounts do not receive Rewards."
            : m.banned ? "Banned members do not receive Rewards."
            : !a ? "This member has not started Rewards yet; their account is created at their first check-in." : "";
        const stats = a ? [
            ["Points", number(a.points)],
            ["Total XP", number(a.xp)],
            ["Level", `${safe(a.level)} / ${safe(a.maxLevel)}`],
            ["Smart Streak", `${safe(a.streakCurrent)} days (best ${safe(a.streakBest)})`],
            ["Streak Freezes", `${safe(a.freezes)} / ${safe(state.config.maxFreezes)}`],
            ["Checked in today", a.checkedInToday ? "Yes" : "No"]
        ] : [];
        const items = detail.items;
        $("arMemberDetail").innerHTML = `
            <div class="card" id="arMemberCard" data-member-id="${safe(m.id)}">
                <div class="ar-member-head">
                    <div>
                        <h2>${safe(m.name)} <span class="muted">#${safe(m.id)}</span></h2>
                        <p class="muted">${safe(m.username ? "@" + m.username + " · " : "")}${safe(m.email)}</p>
                    </div>
                    <div class="ar-buttons">
                        <button type="button" class="action" id="arGrantPoints" ${allowed ? "" : "disabled"}>Grant Points</button>
                        <button type="button" class="action" id="arGrantXp" ${allowed ? "" : "disabled"}>Grant XP</button>
                        <button type="button" class="action" id="arGiftItem" ${allowed ? "" : "disabled"}>Give item</button>
                    </div>
                </div>
                ${why ? `<p class="ar-note" id="arWhyNot">${safe(why)}</p>` : ""}
            </div>
            ${a ? `
            <div class="stats ar-stats" id="arMemberStats">
                ${stats.map(([label, value]) => `
                    <div class="card"><div class="stat-label">${label}</div><div class="stat-number">${value}</div></div>`).join("")}
            </div>
            <p class="ar-note">Day ${safe(a.today)} in ${safe(a.timeZone)}. Streak settled through
                ${safe(a.streakSettledThrough || "—")}; the member's next visit settles the days since.
                ${a.nextLevelXp ? number(a.xpForNextLevel) + " XP per level step; next level at " + number(a.nextLevelXp) + " XP." : "Highest level."}</p>` : ""}
            <div class="card">
                <h2>Owned cosmetics</h2>
                ${items.length ? `<ul class="ar-items">${items.map(item => `
                    <li><span>${safe(item.name)} <span class="muted">${safe(categoryName(item.slot))}</span></span>
                        <span>${item.equipped ? `<span class="tag ok">Equipped</span>` : `<span class="tag">Owned</span>`}
                        <span class="muted">${when(item.acquiredAt)}</span></span></li>`).join("")}</ul>`
                    : `<div class="empty">No cosmetics owned</div>`}
            </div>
            <div class="card">
                <h2>Recent Rewards transactions</h2>
                ${transactionTable(detail.recentTransactions)}
            </div>
            <div class="card">
                <h2>Recent administrator actions for this member</h2>
                ${actionTable(detail.recentActions, true)}
            </div>
        `;
        if (allowed) {
            $("arGrantPoints").addEventListener("click", () => grantDialog(detail, "POINTS"));
            $("arGrantXp").addEventListener("click", () => grantDialog(detail, "XP"));
            $("arGiftItem").addEventListener("click", () => giftDialog(detail));
        }
        bindRowButtons($("arMemberDetail"), detail.recentActions);
    }

    async function refreshMember(id) {
        const detail = await api("rewards/users/" + encodeURIComponent(id));
        state.member = detail;
        drawMember(detail);
    }

    // ---- ledger ----

    async function drawLedger() {
        const panel = $("arPanel-ledger");
        if (!panel.dataset.ready) {
            panel.dataset.ready = "1";
            panel.innerHTML = `
                <div class="card">
                    <h2>Rewards transactions</h2>
                    <form class="ar-filters" id="arLedgerForm" novalidate>
                        <label>User id<input class="field" name="userId" inputmode="numeric" pattern="\\d*"></label>
                        <label>Type<select class="field" name="type"><option value="">All</option>
                            ${Object.entries(TX_TYPES).map(([key, label]) => `<option value="${key}">${label}</option>`).join("")}</select></label>
                        <label>From<input class="field" name="from" type="date"></label>
                        <label>To<input class="field" name="to" type="date"></label>
                        <label>Transaction id<input class="field" name="transactionId" inputmode="numeric" pattern="\\d*"></label>
                        <label>&nbsp;<button type="submit" class="action">Filter</button></label>
                    </form>
                    <div id="arLedgerRows"></div>
                </div>`;
            $("arLedgerForm").addEventListener("submit", event => {
                event.preventDefault();
                state.ledger = {page: 0, filters: Object.fromEntries(new FormData(event.target))};
                drawLedger();
            });
        }
        const box = $("arLedgerRows");
        box.innerHTML = `<div id="loading">Loading…</div>`;
        try {
            const result = await api("rewards/transactions?" + query({...state.ledger.filters, page: state.ledger.page, size: 20}));
            box.innerHTML = transactionTable(result.items) + pager("arLedgerPager", result.page, result.hasMore);
            bindRowButtons(box);
            bindPager("arLedgerPager", next => { state.ledger.page = next; drawLedger(); });
        } catch (error) {
            box.innerHTML = `<div class="empty">${safe(error.message)}</div>`;
        }
    }

    // ---- audit ----

    async function drawAudit() {
        const panel = $("arPanel-audit");
        if (!panel.dataset.ready) {
            panel.dataset.ready = "1";
            panel.innerHTML = `
                <div class="card">
                    <h2>Administrator audit log</h2>
                    <p class="muted">Every grant, gift and correction, kept for good. Corrections add an opposite
                        entry; nothing is edited or deleted.</p>
                    <form class="ar-filters" id="arAuditForm" novalidate>
                        <label>Administrator id<input class="field" name="adminId" inputmode="numeric" pattern="\\d*"></label>
                        <label>Member id<input class="field" name="userId" inputmode="numeric" pattern="\\d*"></label>
                        <label>Action<select class="field" name="type"><option value="">All</option>
                            ${Object.entries(ACTION_TYPES).map(([key, label]) => `<option value="${key}">${label}</option>`).join("")}</select></label>
                        <label>From<input class="field" name="from" type="date"></label>
                        <label>To<input class="field" name="to" type="date"></label>
                        <label>Transaction id<input class="field" name="transactionId" inputmode="numeric" pattern="\\d*"></label>
                        <label>&nbsp;<button type="submit" class="action">Filter</button></label>
                    </form>
                    <div id="arAuditRows"></div>
                </div>`;
            $("arAuditForm").addEventListener("submit", event => {
                event.preventDefault();
                state.audit = {page: 0, filters: Object.fromEntries(new FormData(event.target))};
                drawAudit();
            });
        }
        const box = $("arAuditRows");
        box.innerHTML = `<div id="loading">Loading…</div>`;
        try {
            const result = await api("rewards/actions?" + query({...state.audit.filters, page: state.audit.page, size: 20}));
            box.innerHTML = actionTable(result.items, true) + pager("arAuditPager", result.page, result.hasMore);
            bindRowButtons(box, result.items);
            bindPager("arAuditPager", next => { state.audit.page = next; drawAudit(); });
        } catch (error) {
            box.innerHTML = `<div class="empty">${safe(error.message)}</div>`;
        }
    }

    // ---- dialogs ----

    // One modal with two steps: the form, then a review of exactly what will be sent. `review`
    // returns [rows, payload] or throws an Error with what to fix; `send` posts the payload.
    function stepDialog({title, form, review, send, confirmText}) {
        const key = requestKey();
        const previousFocus = document.activeElement;
        const backdrop = document.createElement("div");
        backdrop.className = "admin-confirm-backdrop";
        backdrop.innerHTML = `
            <div class="admin-confirm-modal" role="dialog" aria-modal="true" aria-labelledby="arDialogTitle">
                <h2 class="admin-confirm-title" id="arDialogTitle"></h2>
                <form class="ar-form" id="arDialogForm" novalidate>
                    <div id="arDialogBody"></div>
                    <p class="ar-dialog-error" id="arDialogError" role="alert"></p>
                    <div class="admin-confirm-actions">
                        <button type="button" class="admin-confirm-btn admin-confirm-cancel" id="arDialogCancel">Cancel</button>
                        <button type="submit" class="admin-confirm-btn admin-confirm-submit primary" id="arDialogSubmit">Review</button>
                    </div>
                </form>
            </div>`;
        backdrop.querySelector("#arDialogTitle").textContent = title;
        const body = backdrop.querySelector("#arDialogBody");
        const error = backdrop.querySelector("#arDialogError");
        const submit = backdrop.querySelector("#arDialogSubmit");
        const cancel = backdrop.querySelector("#arDialogCancel");
        body.innerHTML = form;
        let step = "form", payload = null, pending = false;

        function close() {
            if (pending) return;
            document.removeEventListener("keydown", onKey);
            backdrop.remove();
            document.body.style.overflow = "";
            if (previousFocus && previousFocus.isConnected) previousFocus.focus();
        }

        function onKey(event) {
            if (event.key === "Escape") close();
        }

        cancel.addEventListener("click", () => {
            if (step === "review" && !pending) {
                step = "form";
                body.innerHTML = form;
                submit.textContent = "Review";
                cancel.textContent = "Cancel";
                error.textContent = "";
                return;
            }
            close();
        });

        backdrop.querySelector("#arDialogForm").addEventListener("submit", async event => {
            event.preventDefault();
            if (pending) return;
            error.textContent = "";
            if (step === "form") {
                try {
                    const [rows, data] = review(body);
                    payload = data;
                    body.innerHTML = `<dl class="ar-summary" id="arReview">${rows.map(([label, value]) =>
                        `<dt>${safe(label)}</dt><dd>${safe(value)}</dd>`).join("")}</dl>`;
                    step = "review";
                    submit.textContent = confirmText;
                    cancel.textContent = "Back";
                    submit.focus();
                } catch (problem) {
                    error.textContent = problem.message;
                }
                return;
            }
            pending = true;
            submit.disabled = true;
            cancel.disabled = true;
            submit.textContent = "Saving…";
            try {
                const result = await send(payload, key);
                pending = false;
                close();
                await afterChange(result);
            } catch (problem) {
                pending = false;
                submit.disabled = false;
                cancel.disabled = false;
                submit.textContent = "Try again";
                // The same Idempotency-Key is sent again: a grant the server already recorded is
                // answered as recorded, never given twice.
                error.textContent = problem.message;
            }
        });

        document.body.appendChild(backdrop);
        document.body.style.overflow = "hidden";
        document.addEventListener("keydown", onKey);
        const first = body.querySelector("input, select, textarea");
        (first || submit).focus();
    }

    function reasonField() {
        const c = state.config;
        return `<label>Reason (shown in the audit log)
            <textarea class="field" name="reason" rows="3" minlength="${c.reasonMin}" maxlength="${c.reasonMax}" required></textarea></label>`;
    }

    function readReason(body) {
        const reason = body.querySelector("[name=reason]").value.trim();
        const c = state.config;
        if (reason.length < c.reasonMin || reason.length > c.reasonMax) {
            throw new Error(`Give a reason of ${c.reasonMin} to ${c.reasonMax} characters.`);
        }
        return reason;
    }

    function memberRows(detail) {
        const m = detail.member;
        return [["Member", m.name + (m.username ? " (@" + m.username + ")" : "")], ["User id", String(m.id)], ["Email", m.email]];
    }

    function grantDialog(detail, kind) {
        const a = detail.account;
        const points = kind === "POINTS";
        const limit = points ? state.config.maxPoints : state.config.maxXp;
        stepDialog({
            title: points ? "Grant Points" : "Grant XP",
            confirmText: points ? "Grant Points" : "Grant XP",
            form: `
                <p class="muted">For ${safe(detail.member.name)} (#${safe(detail.member.id)}) only.</p>
                <label>${points ? "Points" : "XP"} to add (1 to ${number(limit)})
                    <input class="field" name="amount" type="number" min="1" max="${limit}" step="1" required></label>
                ${reasonField()}`,
            review(body) {
                const amount = Number(body.querySelector("[name=amount]").value);
                if (!Number.isInteger(amount) || amount < 1 || amount > limit) {
                    throw new Error(`Enter a whole number from 1 to ${number(limit)}.`);
                }
                const reason = readReason(body);
                const before = points ? a.points : a.xp;
                return [[...memberRows(detail),
                    ["Reward", points ? "Points" : "XP"],
                    ["Amount", "+" + number(amount)],
                    ["Reason", reason],
                    [points ? "Points before" : "XP before", number(before)],
                    [points ? "Points after (expected)" : "XP after (expected)", number(before + amount)],
                    ...(points ? [] : [["Level before", String(a.level)]])],
                    {kind, amount, reason}];
            },
            send: (data, key) => api("rewards/users/" + encodeURIComponent(detail.member.id) + "/grants",
                {method: "POST", headers: {"Idempotency-Key": key}, ...jsonBody(data)})
        });
    }

    function giftDialog(detail) {
        const a = detail.account;
        const owned = new Set(detail.items.map(item => item.code));
        const option = item => {
            const blocked = item.consumable ? a.freezes >= state.config.maxFreezes : owned.has(item.code);
            return `<option value="${safe(item.code)}" ${blocked ? "disabled" : ""}>${safe(item.name)}
                (${number(item.price)} Points, shop level ${safe(item.requiredLevel)}${blocked ? item.consumable ? ", Freeze limit reached" : ", owned" : ""})</option>`;
        };
        const options = CATEGORIES.map(([key, label]) => {
            const items = state.config.catalog.filter(item => item.category === key);
            return items.length ? `<optgroup label="${safe(label)}">${items.map(option).join("")}</optgroup>` : "";
        }).join("") + state.config.catalog.filter(item => !CATEGORIES.some(([key]) => key === item.category)).map(option).join("");
        stepDialog({
            title: "Give a Rewards item",
            confirmText: "Give item",
            form: `
                <p class="muted">For ${safe(detail.member.name)} (#${safe(detail.member.id)}), level ${safe(a.level)}. No Points are charged.</p>
                <label>Item<select class="field" name="itemCode" required><option value="">Choose…</option>${options}</select></label>
                <label class="ar-check"><input type="checkbox" name="overrideLevel">
                    <span>Give it even if the member is below the shop's level for it</span></label>
                ${reasonField()}`,
            review(body) {
                const code = body.querySelector("[name=itemCode]").value;
                const item = state.config.catalog.find(candidate => candidate.code === code);
                if (!item) throw new Error("Choose an item.");
                const override = body.querySelector("[name=overrideLevel]").checked;
                if (a.level < item.requiredLevel && !override) {
                    throw new Error(`The member is at level ${a.level}; the shop sells ${item.name} from level ${item.requiredLevel}. Tick the override to give it anyway.`);
                }
                const reason = readReason(body);
                return [[...memberRows(detail),
                    ["Item", item.name],
                    ["Category", categoryName(item.category)],
                    ["Points charged", "0"],
                    ...(item.consumable ? [["Freezes before", String(a.freezes)], ["Freezes after (expected)", String(a.freezes + 1)]]
                        : [["After", "Owned, not equipped"]]),
                    ...(a.level < item.requiredLevel ? [["Level override", `Member level ${a.level} < shop level ${item.requiredLevel}`]] : []),
                    ["Reason", reason]],
                    {itemCode: item.code, reason, overrideLevel: override}];
            },
            send: (data, key) => api("rewards/users/" + encodeURIComponent(detail.member.id) + "/gifts",
                {method: "POST", headers: {"Idempotency-Key": key}, ...jsonBody(data)})
        });
    }

    function correctDialog(action) {
        const what = action.itemCode ? itemName(action.itemCode)
            : action.pointsDelta ? number(action.pointsDelta) + " Points" : number(action.xpDelta) + " XP";
        stepDialog({
            title: "Correct action #" + action.id,
            confirmText: "Take it back",
            form: `
                <p class="muted">Adds an opposite entry for ${safe(action.targetName || "the member")} (#${safe(action.targetUserId)}).
                    Nothing is deleted. Refused if the member has already spent or used it.</p>
                ${reasonField()}`,
            review(body) {
                const reason = readReason(body);
                return [[["Member", action.targetName || "—"], ["User id", String(action.targetUserId)],
                    ["Correcting", `#${action.id} ${ACTION_TYPES[action.actionType] || action.actionType}`],
                    ["Taken back", what], ["Original reason", action.reason], ["Reason", reason]],
                    {reason}];
            },
            send: (data, key) => api("rewards/actions/" + encodeURIComponent(action.id) + "/corrections",
                {method: "POST", headers: {"Idempotency-Key": key}, ...jsonBody(data)})
        });
    }

    async function afterChange(result) {
        const parts = [];
        if (result.pointsDelta) parts.push(`${result.pointsDelta > 0 ? "+" : "−"}${number(Math.abs(result.pointsDelta))} Points`);
        if (result.xpDelta) parts.push(`${result.xpDelta > 0 ? "+" : "−"}${number(Math.abs(result.xpDelta))} XP`);
        if (result.itemCode) parts.push(itemName(result.itemCode));
        const summary = `${ACTION_TYPES[result.actionType] || result.actionType} #${result.actionId}`
            + (parts.length ? ": " + parts.join(", ") : "")
            + `. Now ${number(result.pointsAfter)} Points, ${number(result.xpAfter)} XP, level ${result.levelAfter}`
            + `, ${result.freezesAfter} Freezes.` + (result.replayed ? " (Already recorded; nothing was changed again.)" : "");
        try {
            await refreshMember(result.userId);
        } finally {
            notice(summary, true);
        }
    }

    window.adminRewardsPage = page;
})();
