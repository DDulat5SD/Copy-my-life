// Rewards (Rewards 1.0, the shop and inventory redone for 2.0): the profile section with the
// member's Points, XP and Rewards level, the Smart Streak calendar, the shop (six categories,
// search, sorting, filters and previews on the member's own photo and name), owned items by
// kind and the Points and XP history, all from /rewards.
// The Rewards level and Smart Streak are separate from Progress's status level and streak.
// mount() draws into its root once; mounting it again reloads. The server decides everything
// (prices, levels, what may be bought or equipped); this page only shows its answers, and draws
// every value with DOM calls and text, never as HTML.
(function () {

  const TABS = [["overview", "Overview"], ["shop", "Shop"], ["inventory", "Inventory"], ["history", "History"]];
  const NUMBER = new Intl.NumberFormat("en-US");
  const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
  const DAY_LOOK = {
    COMPLETED: ["🔥", "Completed: Streak +1"],
    REST: ["💤", "Rest day"],
    FROZEN: ["🛡️", "Protected by a Streak Freeze"],
    MISSED: ["✕", "Missed"],
    TODAY: ["•", "Today"],
    UPCOMING: ["", "Coming up"],
    NOT_TRACKED: ["", "Before your Smart Streak started"],
    UNSETTLED: ["", "Not counted yet"]
  };
  // Rewards 2.0: the shop's six kinds of item, in the shop's order, and its rarity labels.
  const CATEGORIES = [
    ["STREAK_FREEZE", "Streak & Utility", "🛡️"],
    ["PROFILE_FRAME", "Profile Frames", "🖼️"],
    ["BADGE", "Badges", "🏅"],
    ["USERNAME_EFFECT", "Username Effects", "✨"],
    ["PROFILE_BACKGROUND", "Profile Backgrounds", "🌄"],
    ["THEME", "Premium Themes", "🎨"]
  ];
  const RARITY = {COMMON: "Common", RARE: "Rare", EPIC: "Epic", LEGENDARY: "Legendary"};
  // Premium theme item -> its page name and stylesheet (theme.js); their Settings cards are
  // the shop's previews.
  const THEME_PAGES = {AURORA_THEME: "aurora", OCEAN_THEME: "ocean", SAKURA_THEME: "sakura",
    CYBERPUNK_THEME: "cyberpunk", NEBULA_THEME: "nebula"};

  function categoryName(key) {
    const found = CATEGORIES.find(([candidate]) => candidate === key);
    return found ? found[1] : key;
  }

  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || "";

  function el(tag, attributes, children) {
    const node = document.createElement(tag);
    Object.entries(attributes || {}).forEach(([name, value]) => {
      if (name === "text") {
        node.textContent = value;
      } else if (value !== null && value !== undefined && value !== false) {
        node.setAttribute(name, value === true ? "" : String(value));
      }
    });
    (children || []).forEach((child) => child && node.append(child));
    return node;
  }

  function count(value) {
    const number = Number(value);
    return NUMBER.format(Number.isFinite(number) ? number : 0);
  }

  function points(value) {
    return count(value) + " " + (Number(value) === 1 ? "Point" : "Points");
  }

  function signed(value, unit) {
    const number = Number(value) || 0;
    return (number > 0 ? "+" : number < 0 ? "−" : "") + count(Math.abs(number)) + " " + unit;
  }

  function isoDate(date) {
    return date.getFullYear() + "-" + String(date.getMonth() + 1).padStart(2, "0") + "-" + String(date.getDate()).padStart(2, "0");
  }

  function parseDate(text) {
    const [year, month, day] = String(text).split("-").map(Number);
    return new Date(year, month - 1, day);
  }

  function newKey() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
      return window.crypto.randomUUID();
    }
    const bytes = new Uint8Array(16);
    window.crypto.getRandomValues(bytes);
    return Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
  }

  function notify(icon, title, detail) {
    if (window.CopyMyLifeRewardNotices) {
      window.CopyMyLifeRewardNotices.show(icon, title, detail);
    }
  }

  function mount(root, options) {
    // profile.html#rewards-shop (the link under the Aurora theme in Settings) opens the shop.
    const asked = location.hash === "#rewards-shop" ? "shop" : null;
    if (root.rewardsApp) {
      root.rewardsApp.reload(asked);
      return root.rewardsApp;
    }

    const token = options.token;
    const state = {tab: asked || "overview", me: null, shop: null, inventory: null, month: null, self: null,
      shopUi: null, filters: {category: "ALL", query: "", sort: "featured", show: "all"},
      history: {items: [], page: -1, hasMore: false, loading: false}};

    // ---- requests ----

    async function api(method, path, headers) {
      const sent = {"Authorization": "Bearer " + token, "X-Time-Zone": zone, ...(headers || {})};
      let response;
      try {
        response = await fetch(path, {method, headers: sent, cache: "no-store"});
      } catch (error) {
        const failure = new Error("Could not reach CopyMyLife. Check your connection and try again.");
        failure.network = true;
        throw failure;
      }
      const data = await response.json().catch(() => null);
      if (response.status === 401 || (response.status === 403 && !(data && data.message))) {
        window.CopyMyLifeSession.sessionEnded();
        throw new Error("Your session has ended. Please sign in again.");
      }
      if (!response.ok) {
        const failure = new Error((data && data.message) || "Something went wrong. Please try again.");
        failure.status = response.status;
        throw failure;
      }
      return data;
    }

    // ---- frame ----

    const message = el("p", {class: "page-message", role: "alert", hidden: true});
    const loading = el("p", {class: "mc-status", role: "status", text: "Loading your rewards…"});
    const off = el("div", {class: "mc-empty", hidden: true}, [
      el("p", {text: "Rewards are not available yet. Your routines, streaks and progress work as usual."})
    ]);
    const tabs = el("div", {class: "post-tabs", role: "tablist", "aria-label": "Rewards", hidden: true});
    const panels = {};
    TABS.forEach(([name, label]) => {
      tabs.append(el("button", {
        type: "button", class: "mc-btn mc-btn--ghost post-tab", role: "tab", "data-rw-tab": name,
        "aria-selected": String(name === state.tab), text: label
      }));
      panels[name] = el("div", {class: "rw-panel", role: "tabpanel", hidden: true});
    });

    root.classList.add("rw-app");
    root.replaceChildren(message, loading, off, tabs, ...Object.values(panels));

    function showMessage(text) {
      message.textContent = text || "";
      message.hidden = !text;
    }

    function openTab(name) {
      state.tab = name;
      tabs.querySelectorAll("[data-rw-tab]").forEach((tab) => {
        tab.setAttribute("aria-selected", String(tab.dataset.rwTab === name));
      });
      Object.entries(panels).forEach(([key, panel]) => {
        panel.hidden = key !== name;
      });
      if (name === "shop") loadShop();
      if (name === "inventory") loadInventory();
      if (name === "history" && state.history.page < 0) loadHistory(true);
    }

    tabs.addEventListener("click", (event) => {
      const tab = event.target.closest("[data-rw-tab]");
      if (tab) openTab(tab.dataset.rwTab);
    });

    // ---- overview ----

    async function loadMe() {
      showMessage("");
      try {
        state.me = await api("GET", "/rewards/me");
      } catch (error) {
        loading.hidden = true;
        showMessage("Rewards could not be loaded. " + error.message);
        return false;
      }
      loading.hidden = true;
      const enabled = state.me.enabled === true;
      off.hidden = enabled;
      tabs.hidden = !enabled;
      if (!enabled) {
        Object.values(panels).forEach((panel) => panel.hidden = true);
        return false;
      }
      if (!state.month) {
        const today = parseDate(state.me.today);
        state.month = new Date(today.getFullYear(), today.getMonth(), 1);
      }
      renderOverview();
      return true;
    }

    function stat(label, value, hint) {
      const item = el("div", {class: "cs-stat"}, [
        el("dt", {class: "cs-stat__label", text: label}),
        el("dd", {class: "cs-stat__value", text: value})
      ]);
      if (hint) item.append(el("dd", {class: "cs-stat__hint", text: hint}));
      return item;
    }

    function todayStreakText(me) {
      if (me.todayStreakEarned) return "Earned today 🔥";
      if (me.todayScheduled) return "Not yet: fully complete a planned routine today";
      return "Rest day: nothing is planned today";
    }

    const calendar = el("section", {class: "mc-card", "aria-label": "Smart Streak calendar"});
    // Each load of the calendar is numbered; only the latest one draws it.
    let calendarTurn = 0;

    function renderOverview() {
      const me = state.me;
      panels.overview.replaceChildren(
          el("dl", {class: "cs-overview rw-stats"}, [
            stat("Smart Streak", count(me.streakCurrent) + (Number(me.streakCurrent) === 1 ? " day" : " days")),
            stat("Best Streak", count(me.streakBest) + (Number(me.streakBest) === 1 ? " day" : " days")),
            stat("Points", count(me.pointsBalance)),
            stat("Rewards level", String(me.level)),
            stat("Streak Freezes", me.freezes + " of " + me.maxFreezes)
          ]),
          levelCard(me),
          todayCard(me),
          calendar,
          el("p", {class: "rw-note", text: "Your Smart Streak grows by one on each day you fully complete a planned routine; "
                + "rest days keep it. It is separate from the streak and status in Progress."})
      );
      if (state.tab === "overview") panels.overview.hidden = false;
      loadCalendar();
    }

    // The Rewards level, all from the server's numbers (RewardRules): nothing is worked out here
    // but the XP still to go, the difference of two of them.
    function levelCard(me) {
      const top = me.nextLevelXp === null || me.nextLevelXp === undefined;
      const percent = top ? 100 : Math.max(0, Math.min(100, Number(me.levelProgressPercent) || 0));
      const facts = top
          ? [["Total XP", count(me.xpTotal)], ["Level " + me.level + " from", count(me.levelXp) + " XP"],
            ["Highest level", String(me.maxLevel || me.level)]]
          : [["Total XP", count(me.xpTotal)], ["Next level", "Level " + (me.level + 1) + " at " + count(me.nextLevelXp) + " XP"],
            ["XP to go", count(me.nextLevelXp - me.xpTotal)], ["Progress", percent + "%"]];
      return el("section", {class: "mc-card rw-level" + (top ? " rw-level--max" : ""), "aria-label": "Rewards level"}, [
        el("div", {class: "rw-level__top"}, [
          el("div", {class: "rw-level__badge", "aria-hidden": "true"}, [
            el("span", {class: "rw-level__badge-label", text: "LVL"}),
            el("span", {class: "rw-level__badge-number", text: String(me.level)})
          ]),
          el("div", {class: "rw-level__titles"}, [
            el("span", {class: "rw-level__name", text: "Level " + me.level + (me.maxLevel ? " of " + me.maxLevel : "")}),
            top ? el("span", {class: "rw-level__max", text: "MAX LEVEL"})
                : el("span", {class: "rw-level__xp", text: count(me.xpIntoLevel) + " / " + count(me.xpForNextLevel) + " XP this level"})
          ])
        ]),
        el("div", {class: "rw-bar", role: "progressbar", "aria-label": top ? "Highest Rewards level reached" : "Progress to Rewards level " + (me.level + 1),
          "aria-valuemin": "0", "aria-valuemax": "100", "aria-valuenow": String(percent)}, [
          el("div", {class: "rw-bar__fill", style: "width:" + percent + "%"})
        ]),
        el("dl", {class: "rw-level__facts"}, facts.map(([label, value]) =>
            el("div", {}, [el("dt", {text: label}), el("dd", {text: value})]))),
        el("p", {class: "rw-note", text: top
              ? "You have reached the highest Rewards level. Your XP keeps adding up."
              : count(me.nextLevelXp - me.xpTotal) + " XP to level " + (me.level + 1) + ". XP comes from completing routines; "
              + "it is never spent."})
      ]);
    }

    function todayCard(me) {
      return el("section", {class: "mc-card", "aria-label": "Today"}, [
        el("h2", {class: "rw-heading", text: "Today"}),
        el("dl", {class: "rw-today"}, [
          el("div", {}, [el("dt", {text: "Points earned"}), el("dd", {text: count(me.todayPoints)})]),
          el("div", {}, [el("dt", {text: "Points spent"}), el("dd", {text: count(me.todayPointsSpent)})]),
          el("div", {}, [el("dt", {text: "XP earned"}), el("dd", {text: count(me.todayXp)})]),
          // BUG-010: Points an administrator added or took back are shown apart from earnings.
          me.todayAdminPoints ? el("div", {}, [el("dt", {text: "From administrators"}),
            el("dd", {text: (me.todayAdminPoints > 0 ? "+" : "") + count(me.todayAdminPoints)})]) : null,
          el("div", {}, [el("dt", {text: "Routine rewards"}), el("dd", {text: me.routineSlotsUsed + " of " + me.routineSlotsPerDay + " routines"})]),
          el("div", {}, [el("dt", {text: "Daily check-in"}), el("dd", {text: me.checkedInToday ? "Received (+10 Points)" : "Not yet today"})]),
          el("div", {}, [el("dt", {text: "Smart Streak"}), el("dd", {text: todayStreakText(me)})])
        ])
      ]);
    }

    // ---- Smart Streak calendar ----

    async function loadCalendar() {
      const mine = ++calendarTurn;
      const first = state.month;
      const last = new Date(first.getFullYear(), first.getMonth() + 1, 0);
      const title = first.toLocaleDateString("en-US", {month: "long", year: "numeric"});
      const previous = el("button", {type: "button", class: "mc-btn mc-btn--ghost", "aria-label": "Previous month", text: "‹"});
      const next = el("button", {type: "button", class: "mc-btn mc-btn--ghost", "aria-label": "Next month", text: "›"});
      previous.addEventListener("click", () => moveMonth(-1));
      next.addEventListener("click", () => moveMonth(1));
      const status = el("p", {class: "mc-status", role: "status", text: "Loading the calendar…"});
      calendar.replaceChildren(
          el("div", {class: "rw-cal__head"}, [previous, el("h3", {class: "rw-cal__month", text: title}), next]),
          status);

      let data;
      try {
        data = await api("GET", "/rewards/streak?from=" + isoDate(first) + "&to=" + isoDate(last));
      } catch (error) {
        status.textContent = "The calendar could not be loaded. " + error.message;
        return;
      }
      if (mine !== calendarTurn) return;   // another month, or a newer load, was asked for meanwhile

      const grid = el("div", {class: "rw-cal__grid"});
      WEEKDAYS.forEach((day) => grid.append(el("span", {class: "rw-cal__weekday", "aria-hidden": "true", text: day})));
      const blanks = (first.getDay() + 6) % 7;
      for (let i = 0; i < blanks; i++) grid.append(el("span", {class: "rw-day rw-day--blank", "aria-hidden": "true"}));

      data.days.forEach((day) => {
        const date = parseDate(day.date);
        const [mark, label] = DAY_LOOK[day.status] || ["", day.status];
        let describe = label;
        if (day.status === "TODAY") describe += day.scheduled ? ": a routine is planned" : ": rest day";
        if (day.status === "UPCOMING") describe += day.scheduled ? ": a routine is planned" : ": rest day";
        const full = date.toLocaleDateString("en-US", {weekday: "long", month: "long", day: "numeric"})
            + (day.date === data.today && day.status !== "TODAY" ? " (today)" : "") + ". " + describe;
        grid.append(el("div", {
          class: "rw-day rw-day--" + day.status.toLowerCase() + (day.date === data.today ? " rw-day--today" : ""),
          title: full, "aria-label": full, role: "img"
        }, [
          el("span", {class: "rw-day__date", text: String(date.getDate())}),
          el("span", {class: "rw-day__mark", "aria-hidden": "true",
            text: mark || ((day.status === "UPCOMING" || day.status === "TODAY") && day.scheduled ? "○" : "")})
        ]));
      });

      status.remove();
      calendar.append(grid, el("ul", {class: "rw-legend", "aria-label": "What the marks mean"}, [
        el("li", {text: "🔥 Completed"}), el("li", {text: "💤 Rest day"}), el("li", {text: "🛡️ Freeze used"}),
        el("li", {text: "✕ Missed"}), el("li", {text: "○ Planned"})
      ]));
      if (!data.days.some((day) => ["COMPLETED", "REST", "MISSED", "FROZEN"].includes(day.status))) {
        calendar.append(el("p", {class: "rw-note", text: "No days counted here yet. A day counts once it is over, "
              + "or as soon as you fully complete a planned routine."}));
      }
    }

    function moveMonth(step) {
      state.month = new Date(state.month.getFullYear(), state.month.getMonth() + step, 1);
      loadCalendar();
    }

    // ---- the member's own look, for previews ----

    // Name, photo and what is equipped now, from /users/me, asked once per visit (and again
    // after an equip). Previews draw an item on these; nothing is saved by a preview.
    async function loadSelf(fresh) {
      if (state.self && !fresh) return state.self;
      try {
        const user = await api("GET", "/users/me");
        state.self = {name: user.name || "You", avatarUrl: user.avatarUrl || "", cosmetics: user.cosmetics || {}};
      } catch (error) {
        state.self = state.self || {name: "You", avatarUrl: "", cosmetics: {}};
      }
      return state.self;
    }

    function self() {
      return state.self || {name: "You", avatarUrl: "", cosmetics: {}};
    }

    function sampleAvatar(cosmetics) {
      const me = self();
      const avatar = el("span", {class: "rw-sample-avatar"});
      const src = window.SafeDom ? window.SafeDom.safeImageUrl(me.avatarUrl) : "";
      if (src) {
        avatar.append(el("img", {src, alt: ""}));
      } else {
        avatar.textContent = (String(me.name).trim()[0] || "?").toUpperCase();
      }
      window.CopyMyLifeCosmetics.setFrame(avatar, cosmetics);
      return avatar;
    }

    function sampleName(cosmetics) {
      const node = el("span", {class: "rw-sample-name"});
      window.CopyMyLifeCosmetics.setName(node, self().name, cosmetics);
      return node;
    }

    // A small profile header: the member's photo and name on the background.
    function sampleProfile(cosmetics) {
      const card = el("div", {class: "rw-sample-profile"}, [sampleAvatar(cosmetics), sampleName(cosmetics)]);
      window.CopyMyLifeCosmetics.setBackground(card, cosmetics);
      return card;
    }

    // The Settings > Themes card of a premium theme: its own colours on the site's layout.
    function themeSample(code) {
      const page = THEME_PAGES[code] || "aurora";
      const div = (className, children) => el("div", {class: className}, children);
      const cells = [0, 1, 2, 3].map(() => div("theme-preview-cell")).concat(div("theme-preview-cell theme-preview-accent-cell"));
      return div("theme-preview theme-preview-" + page + " rw-theme-sample", [
        div("theme-preview-topbar", [div("theme-preview-brand"), div("theme-preview-actions", [el("span"), el("span")])]),
        div("theme-preview-layout", [
          div("theme-preview-sidebar", [div("theme-preview-avatar"), div("theme-preview-side-line"), div("theme-preview-side-line")]),
          div("theme-preview-main", [div("theme-preview-title"),
            div("theme-preview-row", [div("theme-preview-pill"), div("theme-preview-pill")]),
            div("theme-preview-grid", cells)])
        ])
      ]);
    }

    // An item on the member: with what they wear now, the item in its own slot instead.
    function preview(item, size) {
      const large = size === "large";
      const box = el("div", {class: "rw-preview" + (large ? " rw-preview--large" : ""), "aria-hidden": "true"});
      const worn = {...(self().cosmetics || {})};
      const wearing = (key) => ({...worn, [key]: item.code});
      switch (item.category) {
        case "PROFILE_FRAME":
          box.append(sampleAvatar({frame: item.code}));
          if (large) box.append(sampleName(worn));
          break;
        case "BADGE":
          box.append(sampleName(large ? wearing("badge") : {badge: item.code}));
          break;
        case "USERNAME_EFFECT":
          box.append(sampleName(large ? wearing("nameEffect") : {nameEffect: item.code}));
          break;
        case "PROFILE_BACKGROUND":
          box.classList.add("rw-preview--bg");
          box.append(sampleProfile(large ? wearing("background") : {background: item.code}));
          break;
        case "THEME":
          box.append(themeSample(item.code));
          break;
        case "STREAK_FREEZE":
          box.append(el("span", {class: "rw-sample-freeze", text: "🛡️"}));
          break;
        default:
          box.append(el("span", {class: "rw-sample-name", text: item.name || item.code}));
      }
      return box;
    }

    // ---- shop ----

    // What the member may do with an item, as the chip on its card says it.
    function itemState(item) {
      if (item.equipped) return ["Equipped", "rw-chip rw-chip--ok"];
      if (item.owned) return ["Owned", "rw-chip rw-chip--ok"];
      switch (item.blockedReason) {
        case "LOCKED": return ["Locked · requires Level " + item.requiredLevel, "rw-chip rw-chip--locked"];
        case "NOT_ENOUGH_POINTS": return ["Not enough Points", "rw-chip"];
        case "FREEZE_LIMIT": return ["Freeze inventory full", "rw-chip"];
        case "REWARDS_OFF": return ["Not available", "rw-chip"];
        case "NOT_A_MEMBER": return ["For members", "rw-chip"];
        default: return ["Available to buy", "rw-chip rw-chip--buy"];
      }
    }

    // What still stands between the member and the item, or null.
    function itemHint(item) {
      if (item.owned) return null;
      if (item.blockedReason === "LOCKED") {
        return "Reach Level " + item.requiredLevel + ": " + count(item.xpToUnlock) + " XP to go.";
      }
      if (item.blockedReason === "NOT_ENOUGH_POINTS" && state.shop) {
        return count(item.price - state.shop.pointsBalance) + " more Points needed.";
      }
      return null;
    }

    function ownedOrHeld(item) {
      return item.owned || (item.category === "STREAK_FREEZE" && state.shop && state.shop.freezes > 0);
    }

    async function loadShop() {
      if (!state.shop) panels.shop.replaceChildren(el("p", {class: "mc-status", role: "status", text: "Loading the shop…"}));
      try {
        const [shop] = await Promise.all([api("GET", "/rewards/shop"), loadSelf()]);
        state.shop = shop;
      } catch (error) {
        state.shopUi = null;
        panels.shop.replaceChildren(el("p", {class: "page-message", role: "alert", text: "The shop could not be loaded. " + error.message}));
        return;
      }
      renderShop();
    }

    // The toolbar is built once and kept, so typing in the search box never loses its place;
    // the summary and the grid are drawn again from the latest answer.
    function renderShop() {
      if (!state.shopUi || !panels.shop.contains(state.shopUi.toolbar)) buildShopUi();
      const ui = state.shopUi;
      const shop = state.shop;
      ui.summary.replaceChildren(
          el("span", {class: "rw-pill", text: "💰 " + points(shop.pointsBalance)}),
          el("span", {class: "rw-pill", text: "⭐ Level " + shop.level}),
          el("span", {class: "rw-pill", text: "✨ " + count(shop.xpTotal) + " XP"}),
          el("span", {class: "rw-pill", text: "🛡️ " + shop.freezes + " of " + shop.maxFreezes + " Freezes"}));
      ui.tabs.querySelectorAll("[data-rw-cat]").forEach((tab) => {
        const key = tab.dataset.rwCat;
        const total = shop.items.filter((item) => key === "ALL" || item.category === key).length;
        tab.querySelector(".rw-cat__count").textContent = String(total);
        tab.setAttribute("aria-pressed", String(state.filters.category === key));
      });
      renderShopGrid();
    }

    function buildShopUi() {
      const filters = state.filters;
      const summary = el("div", {class: "rw-shop__summary", "aria-label": "Your balance"});
      const tabs = el("div", {class: "rw-cats", role: "group", "aria-label": "Shop categories"});
      [["ALL", "All items", "🛍️"], ...CATEGORIES].forEach(([key, label, icon]) => {
        tabs.append(el("button", {type: "button", class: "rw-cat", "data-rw-cat": key, "aria-pressed": String(filters.category === key)}, [
          el("span", {"aria-hidden": "true", text: icon}), el("span", {text: label}), el("span", {class: "rw-cat__count"})
        ]));
      });
      tabs.addEventListener("click", (event) => {
        const tab = event.target.closest("[data-rw-cat]");
        if (!tab) return;
        filters.category = tab.dataset.rwCat;
        tabs.querySelectorAll("[data-rw-cat]").forEach((other) => other.setAttribute("aria-pressed", String(other === tab)));
        renderShopGrid();
      });

      const search = el("input", {type: "search", class: "rw-field", placeholder: "Search items", "aria-label": "Search items by name",
        maxlength: "40", value: filters.query});
      search.addEventListener("input", () => {
        filters.query = search.value;
        renderShopGrid();
      });
      const select = (label, name, options) => {
        const node = el("select", {class: "rw-field", "aria-label": label});
        options.forEach(([value, text]) => node.append(el("option", {value, text, selected: filters[name] === value})));
        node.addEventListener("change", () => {
          filters[name] = node.value;
          renderShopGrid();
        });
        return node;
      };
      const toolbar = el("div", {class: "rw-toolbar"}, [
        search,
        select("Sort items", "sort", [["featured", "Sort: by category"], ["price-asc", "Price: low to high"],
          ["price-desc", "Price: high to low"], ["level-asc", "Level: low to high"], ["level-desc", "Level: high to low"]]),
        select("Show items", "show", [["all", "Show: all items"], ["available", "Available to buy"], ["owned", "Owned"],
          ["locked", "Locked"]])
      ]);
      const status = el("p", {class: "rw-shop__status", role: "status", "aria-live": "polite"});
      const grid = el("div", {class: "rw-grid rw-shop__grid"});
      grid.addEventListener("click", (event) => {
        const card = event.target.closest("[data-code]");
        if (!card) return;
        const item = state.shop.items.find((candidate) => candidate.code === card.dataset.code);
        if (!item) return;
        const action = event.target.closest("[data-rw-action]");
        const kind = action ? action.dataset.rwAction : "preview";
        if (kind === "buy") confirmPurchase(item);
        else if (kind === "equip" || kind === "unequip") equip(item, kind === "equip", action);
        else openPreview(item);
      });
      state.shopUi = {summary, tabs, toolbar, status, grid, search};
      panels.shop.replaceChildren(
          el("div", {class: "rw-shop__head"}, [
            el("div", {}, [el("h2", {class: "rw-heading", text: "Rewards Shop"}),
              el("p", {class: "rw-note", text: "Reach a level to unlock its rewards; buying spends Points, never XP. "
                    + "Previews never buy or equip anything."})]),
            summary]),
          tabs, toolbar, status, grid);
    }

    function shownItems() {
      const filters = state.filters;
      const query = filters.query.trim().toLowerCase();
      const order = (item) => CATEGORIES.findIndex(([key]) => key === item.category);
      const items = state.shop.items.filter((item) =>
          (filters.category === "ALL" || item.category === filters.category)
          && (!query || item.name.toLowerCase().includes(query))
          && (filters.show === "all"
              || (filters.show === "available" && item.canPurchase)
              || (filters.show === "owned" && ownedOrHeld(item))
              || (filters.show === "locked" && item.blockedReason === "LOCKED")));
      const by = {
        "featured": (a, b) => order(a) - order(b) || a.requiredLevel - b.requiredLevel || a.price - b.price,
        "price-asc": (a, b) => a.price - b.price || a.requiredLevel - b.requiredLevel,
        "price-desc": (a, b) => b.price - a.price || b.requiredLevel - a.requiredLevel,
        "level-asc": (a, b) => a.requiredLevel - b.requiredLevel || a.price - b.price,
        "level-desc": (a, b) => b.requiredLevel - a.requiredLevel || b.price - a.price
      }[filters.sort] || (() => 0);
      return items.sort(by);
    }

    function renderShopGrid() {
      const ui = state.shopUi;
      const items = shownItems();
      ui.status.textContent = "Showing " + items.length + " of " + state.shop.items.length + " items";
      if (!items.length) {
        const clear = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "Clear search and filters"});
        clear.addEventListener("click", () => {
          Object.assign(state.filters, {category: "ALL", query: "", show: "all"});
          state.shopUi = null;
          renderShop();
        });
        ui.grid.replaceChildren(el("div", {class: "mc-empty rw-shop__empty"}, [el("p", {text: "No items match."}), clear]));
        return;
      }
      ui.grid.replaceChildren(...items.map(shopCard));
    }

    function rarityLabel(item) {
      const rarity = RARITY[item.rarity] ? item.rarity : "COMMON";
      return el("span", {class: "rw-rarity rw-rarity--" + rarity.toLowerCase(), text: RARITY[rarity]});
    }

    function equipButton(item) {
      if (!item.owned || !item.slot) return null;
      const theme = item.slot === "THEME";
      return item.equipped
          ? el("button", {type: "button", class: "mc-btn mc-btn--ghost", "data-rw-action": "unequip", text: theme ? "Switch off" : "Unequip"})
          : el("button", {type: "button", class: "mc-btn", "data-rw-action": "equip", text: theme ? "Switch on" : "Equip"});
    }

    function shopCard(item) {
      const [label, chip] = itemState(item);
      const hint = itemHint(item);
      const locked = item.blockedReason === "LOCKED";
      return el("article", {class: "mc-card rw-item rw-item--" + String(item.rarity || "common").toLowerCase()
            + (locked ? " rw-item--locked" : "") + (item.equipped ? " rw-item--equipped" : ""), "data-code": item.code}, [
        el("div", {class: "rw-item__top"}, [rarityLabel(item), el("span", {class: "rw-item__kind", text: categoryName(item.category)})]),
        preview(item),
        el("h3", {class: "rw-item__name", text: item.name}),
        el("span", {class: chip, text: label}),
        el("p", {class: "rw-item__text", text: item.description}),
        el("p", {class: "rw-item__meta"}, [
          el("span", {text: "💰 " + points(item.price)}), el("span", {text: "Level " + item.requiredLevel})]),
        hint ? el("p", {class: "rw-item__hint", text: hint}) : null,
        el("div", {class: "mc-actions"}, [
          el("button", {type: "button", class: "mc-btn mc-btn--ghost", "data-rw-action": "preview", text: "Preview",
            "aria-label": "Preview " + item.name}),
          item.canPurchase ? el("button", {type: "button", class: "mc-btn", "data-rw-action": "buy", text: "Buy",
            "aria-label": "Buy " + item.name}) : null,
          equipButton(item)
        ])
      ]);
    }

    // ---- dialog (the Report dialog's look and keyboard handling) ----

    let dialog = null;

    function buildDialog() {
      const backdrop = el("div", {class: "cml-report-backdrop", hidden: true});
      const box = el("div", {class: "cml-report rw-dialog rw-app", role: "dialog", "aria-modal": "true", tabindex: "-1",
        "aria-labelledby": "rwDialogTitle"});
      const close = el("button", {type: "button", class: "cml-report__close", "aria-label": "Close", text: "×"});
      const title = el("h2", {class: "cml-report__title", id: "rwDialogTitle"});
      const body = el("div");
      box.append(close, title, body);
      backdrop.append(box);
      document.body.append(backdrop);
      close.addEventListener("click", () => closeDialog());
      backdrop.addEventListener("mousedown", (event) => {
        if (event.target === backdrop) closeDialog();
      });
      document.addEventListener("keydown", (event) => {
        if (backdrop.hidden) return;
        if (event.key === "Escape") {
          event.preventDefault();
          closeDialog();
        } else if (event.key === "Tab") {
          const nodes = [...box.querySelectorAll("button, [href]")].filter((node) => !node.disabled && node.offsetParent !== null);
          if (!nodes.length) return;
          if (event.shiftKey && document.activeElement === nodes[0]) {
            event.preventDefault();
            nodes[nodes.length - 1].focus();
          } else if (!event.shiftKey && document.activeElement === nodes[nodes.length - 1]) {
            event.preventDefault();
            nodes[0].focus();
          }
        }
      }, true);
      return {backdrop, box, close, title, body, busy: false, returnFocus: null};
    }

    function showDialog(titleText, content) {
      dialog = dialog || buildDialog();
      if (dialog.backdrop.hidden) dialog.returnFocus = document.activeElement;
      dialog.title.textContent = titleText;
      dialog.body.replaceChildren(...content);
      dialog.backdrop.hidden = false;
      document.documentElement.classList.add("cml-report-open");
      dialog.box.focus();
    }

    function closeDialog() {
      if (!dialog || dialog.busy) return;
      dialog.backdrop.hidden = true;
      document.documentElement.classList.remove("cml-report-open");
      if (dialog.returnFocus && dialog.returnFocus.isConnected) dialog.returnFocus.focus();
    }

    function actions(...buttons) {
      return el("div", {class: "cml-report__actions"}, buttons);
    }

    function button(text, primary, onClick) {
      const node = el("button", {type: "button", class: "cml-report__btn " + (primary ? "cml-report__btn--primary" : "cml-report__btn--ghost"), text});
      node.addEventListener("click", onClick);
      return node;
    }

    // A larger preview of the item on the member's own photo, name or profile, with what it
    // costs and what stands in the way. Nothing is bought, equipped or saved by looking.
    function openPreview(item) {
      const [label] = itemState(item);
      const hint = itemHint(item);
      const notes = [];
      if (item.category === "THEME") {
        notes.push(el("p", {class: "cml-report__intro", text: "A premium theme recolours every page of CopyMyLife; the layout "
              + "stays the same. Once it is yours, switch it on here, in your Inventory or in Settings, and back to Original, "
              + "Autumn or Dark at any time."}));
      } else if (item.category === "PROFILE_BACKGROUND") {
        notes.push(el("p", {class: "cml-report__intro", text: "Shown across the top of your profile card, to you and to "
              + "everyone who opens your profile."}));
      } else if (item.slot) {
        notes.push(el("p", {class: "cml-report__intro", text: "Once equipped, it shows with your name and photo across CopyMyLife."}));
      }
      if (item.category === "STREAK_FREEZE" && state.shop) {
        notes.push(el("p", {class: "cml-report__intro", text: "You hold " + state.shop.freezes + " of " + state.shop.maxFreezes
              + ". A Freeze is used by itself when you miss a planned day while you have a Streak."}));
      }
      const buttons = [button("Close", false, () => closeDialog())];
      if (item.canPurchase) {
        buttons.push(button("Buy for " + points(item.price), true, () => confirmPurchase(item)));
      }
      if (item.owned && item.slot) {
        const theme = item.slot === "THEME";
        const on = !item.equipped;
        const toggle = button(on ? (theme ? "Switch on" : "Equip") : (theme ? "Switch off" : "Unequip"), on, async () => {
          if (await equip(item, on, toggle)) closeDialog();
        });
        buttons.push(toggle);
      }
      showDialog(item.name, [
        el("p", {class: "cml-report__intro", text: item.description}),
        preview(item, "large"),
        el("p", {class: "rw-preview-note", text: "Preview only: nothing is bought or equipped."}),
        el("dl", {class: "rw-facts"}, [
          el("dt", {text: "Category"}), el("dd", {text: categoryName(item.category)}),
          el("dt", {text: "Rarity"}), el("dd", {text: RARITY[item.rarity] || "Common"}),
          el("dt", {text: "Price"}), el("dd", {text: points(item.price)}),
          el("dt", {text: "Required level"}), el("dd", {text: "Rewards level " + item.requiredLevel}),
          el("dt", {text: "Status"}), el("dd", {text: label})
        ]),
        hint ? el("p", {class: "cml-report__intro rw-item__hint", text: hint}) : null,
        ...notes,
        actions(...buttons)
      ].filter(Boolean));
    }

    // ---- purchase ----

    // One key per confirmation: a retry after a lost answer sends the same key, so the server
    // charges once; a new confirmation is a new purchase and gets a new key.
    function confirmPurchase(item) {
      const balance = state.shop ? Number(state.shop.pointsBalance) : Number(state.me && state.me.pointsBalance);
      const attempt = {key: newKey()};
      const error = el("p", {class: "cml-report__error", role: "alert", hidden: true});
      const cancel = button("Cancel", false, () => closeDialog());
      const confirm = button("Confirm purchase", true, () => send());

      async function send() {
        if (dialog.busy) return;
        dialog.busy = true;
        confirm.disabled = cancel.disabled = dialog.close.disabled = true;
        confirm.textContent = "Buying…";
        error.hidden = true;
        try {
          const result = await api("POST", "/rewards/shop/" + encodeURIComponent(item.code) + "/purchase",
              {"Idempotency-Key": attempt.key});
          dialog.busy = false;
          dialog.close.disabled = false;
          done(result);
        } catch (failure) {
          dialog.busy = false;
          confirm.disabled = cancel.disabled = dialog.close.disabled = false;
          confirm.textContent = failure.network ? "Try again" : "Confirm purchase";
          error.textContent = failure.network
              ? failure.message + " If it went through, trying again will not charge you twice."
              : failure.message;
          error.hidden = false;
          // Refused by the server: what is shown behind the dialog is out of date.
          if (!failure.network) refreshAfterChange();
        }
      }

      function done(result) {
        const lines = [el("p", {class: "cml-report__intro", text: (result.replayed ? "Already bought: " : "")
              + item.name + " is yours. Your balance is now " + points(result.pointsBalance) + "."})];
        if (item.code === "STREAK_FREEZE") {
          lines.push(el("p", {class: "cml-report__intro", text: "You now hold " + result.freezes + " Streak "
                + (result.freezes === 1 ? "Freeze" : "Freezes") + "; they are used by themselves."}));
        } else if (item.category === "THEME") {
          lines.push(el("p", {class: "cml-report__intro", text: "Switch it on in the Shop, your Inventory or in Settings, under Themes."}));
        } else {
          lines.push(el("p", {class: "cml-report__intro", text: "Equip it here in the Shop or in your Inventory."}));
        }
        showDialog("Purchase complete", [...lines, actions(button("Close", true, () => closeDialog()))]);
        if (!result.replayed) notify("🛍️", "Bought " + item.name, "−" + points(result.pointsSpent));
        refreshAfterChange();
      }

      showDialog("Buy " + item.name + "?", [
        el("dl", {class: "rw-facts"}, [
          el("dt", {text: "Cost"}), el("dd", {text: points(item.price)}),
          el("dt", {text: "Your balance"}), el("dd", {text: points(balance)}),
          el("dt", {text: "After buying"}), el("dd", {text: points(balance - item.price)})
        ]),
        error,
        actions(cancel, confirm)
      ].filter(Boolean));
    }

    function refreshAfterChange() {
      loadMe();
      if (state.shop) loadShop();
      if (state.inventory) loadInventory();
      if (state.history.page >= 0) loadHistory(true);
    }

    // ---- inventory ----

    async function loadInventory() {
      if (!state.inventory) panels.inventory.replaceChildren(el("p", {class: "mc-status", role: "status", text: "Loading your inventory…"}));
      try {
        const [inventory, shop] = await Promise.all([api("GET", "/rewards/inventory"),
          state.shop ? Promise.resolve(state.shop) : api("GET", "/rewards/shop"), loadSelf()]);
        state.inventory = inventory;
        state.shop = shop;
        followTheme(state.inventory);
      } catch (error) {
        panels.inventory.replaceChildren(el("p", {class: "page-message", role: "alert", text: "Your inventory could not be loaded. " + error.message}));
        return;
      }
      renderInventory();
    }

    function shopItem(code) {
      return state.shop && state.shop.items.find((candidate) => candidate.code === code);
    }

    function renderInventory() {
      const inventory = state.inventory;
      const freezes = el("section", {class: "mc-card", "aria-label": "Streak Freezes"}, [
        el("h2", {class: "rw-heading", text: "🛡️ Streak Freezes: " + inventory.freezes + " of " + inventory.maxFreezes}),
        el("p", {class: "rw-note", text: "Used by themselves when you miss a planned day while you have a Smart Streak. "
              + "They are not equipped."})
      ]);

      const groups = CATEGORIES.filter(([key]) => key !== "STREAK_FREEZE").map(([key, label, icon]) => {
        const owned = inventory.items.filter((item) => item.slot === key);
        const worn = owned.find((item) => item.equipped);
        const head = el("div", {class: "rw-group__head"}, [
          el("h2", {class: "rw-heading", text: icon + " " + label}),
          el("span", {class: worn ? "rw-chip rw-chip--ok" : "rw-chip", text: worn ? "Equipped: " + worn.name : "Nothing equipped"})
        ]);
        if (!owned.length) {
          const browse = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "Browse " + label.toLowerCase()});
          browse.addEventListener("click", () => {
            state.filters.category = key;
            state.filters.show = "all";
            state.shopUi = null;
            openTab("shop");
          });
          return el("section", {class: "mc-card rw-group rw-group--empty", "aria-label": label}, [head,
            el("div", {class: "rw-group__empty"}, [el("p", {class: "rw-note", text: "None owned yet."}), browse])]);
        }
        const grid = el("div", {class: "rw-grid"});
        owned.forEach((item) => grid.append(inventoryCard(item)));
        return el("section", {class: "mc-card rw-group", "aria-label": label}, [head, grid]);
      });

      const historyBox = el("div", {class: "rw-purchases"});
      const showHistory = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "Show purchase history"});
      showHistory.addEventListener("click", () => loadPurchases(historyBox, showHistory));
      const purchases = el("section", {class: "mc-card", "aria-label": "Purchase history"}, [
        el("div", {class: "rw-group__head"}, [el("h2", {class: "rw-heading", text: "🧾 Purchase history"}), showHistory]),
        historyBox]);

      panels.inventory.replaceChildren(
          el("p", {class: "rw-note", text: inventory.items.length
                ? "One reward per kind can be equipped at a time; equipping another of the same kind takes the first off. "
                + "Equipped rewards show with your name and photo across CopyMyLife."
                : "You do not own any rewards yet. Buy them in the Shop with the Points you earn."}),
          freezes, ...groups, purchases);
    }

    function inventoryCard(item) {
      const known = shopItem(item.code);
      const theme = item.slot === "THEME";
      const toggle = el("button", {type: "button", class: item.equipped ? "mc-btn mc-btn--ghost" : "mc-btn",
        text: item.equipped ? (theme ? "Switch off" : "Unequip") : (theme ? "Switch on" : "Equip"), disabled: !item.inCatalog});
      toggle.addEventListener("click", () => equip(item, !item.equipped, toggle));
      const look = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "Preview", disabled: !known,
        "aria-label": "Preview " + item.name});
      look.addEventListener("click", () => known && openPreview(known));
      return el("article", {class: "mc-card rw-item rw-item--" + String((known && known.rarity) || "common").toLowerCase()
            + (item.equipped ? " rw-item--equipped" : ""), "data-code": item.code}, [
        el("div", {class: "rw-item__top"}, [known ? rarityLabel(known) : el("span"), el("span", {class: "rw-item__kind",
          text: categoryName(item.slot)})]),
        preview(known || item),
        el("h3", {class: "rw-item__name", text: item.name}),
        el("span", {class: item.equipped ? "rw-chip rw-chip--ok" : "rw-chip", text: item.equipped ? "Equipped" : "Not equipped"}),
        el("p", {class: "rw-item__text", text: "Yours since "
              + new Date(item.acquiredAt).toLocaleDateString("en-US", {year: "numeric", month: "short", day: "numeric"})}),
        theme ? el("p", {class: "rw-item__text", text: "Colours every page. Switching it off brings back your free theme."}) : null,
        el("div", {class: "mc-actions"}, [look, toggle])
      ]);
    }

    // The purchases and gifts of the History tab, without the rest (one page of 50).
    async function loadPurchases(box, trigger) {
      trigger.disabled = true;
      box.replaceChildren(el("p", {class: "mc-status", role: "status", text: "Loading your purchases…"}));
      let page;
      try {
        page = await api("GET", "/rewards/transactions?only=items&page=0&size=50");
      } catch (error) {
        trigger.disabled = false;
        box.replaceChildren(el("p", {class: "page-message", role: "alert", text: "Your purchases could not be loaded. " + error.message}));
        return;
      }
      trigger.hidden = true;
      if (!page.items.length) {
        box.replaceChildren(el("p", {class: "rw-note", text: "No purchases yet."}));
        return;
      }
      box.replaceChildren(historyList(page.items));
      if (page.hasMore) {
        const more = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "See everything in History"});
        more.addEventListener("click", () => openTab("history"));
        box.append(el("div", {class: "mc-actions"}, [more]));
      }
    }

    // The page's theme follows the server's answer (theme.js), so premium themes go on and off here.
    function followTheme(inventory) {
      if (window.CopyMyLifeTheme && window.CopyMyLifeTheme.followInventory) {
        window.CopyMyLifeTheme.followInventory(inventory);
      }
    }

    // Equips or takes off an owned item (inventory, shop or preview). True when it worked.
    async function equip(item, on, toggle) {
      if (toggle) toggle.disabled = true;
      showMessage("");
      try {
        state.inventory = await api(on ? "PUT" : "DELETE", "/rewards/inventory/" + encodeURIComponent(item.code) + "/equip");
      } catch (error) {
        if (toggle) toggle.disabled = false;
        showMessage(error.message);
        return false;
      }
      notify(on ? "✨" : "↩️", (on ? "Equipped: " : "Taken off: ") + item.name);
      // The server has the new equipment; pages showing the member redraw from it.
      window.dispatchEvent(new CustomEvent("copymylife:cosmetics-changed"));
      followTheme(state.inventory);
      await loadSelf(true);
      if (state.shop) await loadShop();
      if (state.tab === "inventory") renderInventory();
      return true;
    }

    // ---- history ----

    const HISTORY = {
      CHECK_IN: ["📅", "Daily check-in"],
      ROUTINE_80: ["✅", "Routine 80% complete"],
      ROUTINE_100: ["🏁", "Routine fully completed"],
      PURCHASE: ["🛍️", "Bought a reward"],
      FREEZE_USED: ["🛡️", "Streak Freeze used"],
      // Admin Rewards Management: from the CopyMyLife team (who and why stay in the admin audit log).
      ADMIN_GRANT: ["🎁", "Bonus from CopyMyLife"],
      ADMIN_CORRECTION: ["↩️", "Bonus corrected by CopyMyLife"],
      ADMIN_GIFT: ["🎁", "Gift from CopyMyLife"],
      ADMIN_GIFT_REVOKE: ["↩️", "Gift withdrawn by CopyMyLife"]
    };

    function itemName(code) {
      const item = state.shop && state.shop.items.find((candidate) => candidate.code === code);
      return item ? item.name : code;
    }

    async function loadHistory(fresh) {
      const history = state.history;
      if (history.loading) return;
      history.loading = true;
      if (fresh) {
        history.items = [];
        history.page = -1;
        panels.history.replaceChildren(el("p", {class: "mc-status", role: "status", text: "Loading your history…"}));
      }
      try {
        if (!state.shop) {
          state.shop = await api("GET", "/rewards/shop").catch(() => null);
        }
        const page = await api("GET", "/rewards/transactions?page=" + (history.page + 1) + "&size=20");
        history.items = history.items.concat(page.items);
        history.page = page.page;
        history.hasMore = page.hasMore;
        renderHistory();
      } catch (error) {
        panels.history.append(el("p", {class: "page-message", role: "alert", text: "Your history could not be loaded. " + error.message}));
      } finally {
        history.loading = false;
      }
    }

    function historyList(entries) {
      const list = el("ul", {class: "rw-history"});
      entries.forEach((entry) => {
        const [icon, title] = HISTORY[entry.type] || ["•", entry.type];
        const when = new Date(entry.createdAt).toLocaleString("en-US", {year: "numeric", month: "short", day: "numeric",
          hour: "2-digit", minute: "2-digit"});
        const details = [el("span", {text: when})];
        if (entry.type === "FREEZE_USED") {
          details.push(document.createTextNode(" · kept your Streak on "
              + parseDate(entry.localDate).toLocaleDateString("en-US", {month: "short", day: "numeric"})));
        }
        if (entry.routineId) {
          details.push(document.createTextNode(" · "),
              el("a", {href: "routine.html?id=" + encodeURIComponent(Number(entry.routineId)), text: "Open routine"}));
        }
        const delta = [];
        const pointsDelta = Number(entry.pointsDelta) || 0;
        const xpDelta = Number(entry.xpDelta) || 0;
        delta.push(el("div", {class: pointsDelta > 0 ? "rw-plus" : pointsDelta < 0 ? "rw-minus" : "rw-zero",
          text: signed(pointsDelta, "Points")}));
        if (xpDelta !== 0) delta.push(el("div", {class: xpDelta > 0 ? "rw-plus" : "rw-minus", text: signed(xpDelta, "XP")}));
        list.append(el("li", {class: "rw-entry"}, [
          el("span", {class: "rw-entry__icon", "aria-hidden": "true", text: icon}),
          el("div", {class: "rw-entry__body"}, [
            el("p", {class: "rw-entry__title", text: entry.type === "PURCHASE" ? "Bought " + itemName(entry.itemCode)
                : entry.itemCode && (entry.type === "ADMIN_GIFT" || entry.type === "ADMIN_GIFT_REVOKE")
                  ? title + ": " + itemName(entry.itemCode) : title}),
            el("p", {class: "rw-entry__detail"}, details)
          ]),
          el("div", {class: "rw-entry__delta"}, delta)
        ]));
      });
      return list;
    }

    function renderHistory() {
      const history = state.history;
      if (!history.items.length) {
        panels.history.replaceChildren(el("div", {class: "mc-empty"}, [
          el("p", {text: "Nothing here yet. Check in each day and complete routines to earn Points and XP."})]));
        return;
      }
      const children = [el("section", {class: "mc-card", "aria-label": "Points and XP history"}, [historyList(history.items)])];
      if (history.hasMore) {
        const more = el("button", {type: "button", class: "mc-btn mc-btn--ghost", text: "Load more"});
        more.addEventListener("click", () => {
          more.disabled = true;
          more.textContent = "Loading…";
          loadHistory(false);
        });
        children.push(el("div", {class: "mc-actions"}, [more]));
      }
      panels.history.replaceChildren(...children);
    }

    // ---- start ----

    async function reload(tab) {
      if (tab) state.tab = tab;
      const ready = await loadMe();
      if (ready) {
        openTab(state.tab);
      }
    }

    // The check-in and Rewards notices (rewards-notices.js) say when something changed.
    window.addEventListener("copymylife:rewards-changed", () => {
      if (root.isConnected && state.me && state.me.enabled) refreshAfterChange();
    });

    root.rewardsApp = {reload};
    reload();
    return root.rewardsApp;
  }

  window.CopyMyLifeRewards = {mount};
})();
