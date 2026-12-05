// Rewards 1.0: the cosmetics a member equipped, drawn beside their avatar and name wherever
// pages show them: a frame around the avatar, a badge after the name and a username effect;
// since Rewards 2.0 also a background across the top of their profile card. The server sends
// each member's equipped codes ("cosmetics" or "authorCosmetics"); nothing here decides who has
// what, and a code this file does not know draws nothing. A member without any looks exactly
// as before: no extra classes, wrappers or elements.
//
// Pages that build HTML strings use avatarClass() and nameHtml(); pages that build elements use
// setFrame(), setName() and setBackground(). Calling either again replaces what was drawn,
// never adds twice.
(function () {

  const FRAMES = {
    NEON_FRAME: "cml-frame-neon",
    EMBER_FRAME: "cml-frame-ember",
    FROST_FRAME: "cml-frame-frost",
    EMERALD_FRAME: "cml-frame-emerald",
    GALAXY_FRAME: "cml-frame-galaxy",
    DIAMOND_FRAME: "cml-frame-diamond"
  };
  const NAME_EFFECTS = {
    ANIMATED_USERNAME: "cml-name-animated",
    GRADIENT_NAME: "cml-name-gradient",
    TYPEWRITER_NAME: "cml-name-typewriter",
    HOLOGRAPHIC_NAME: "cml-name-holographic",
    COSMIC_NAME: "cml-name-cosmic",
    GOLDEN_SPARKLE_NAME: "cml-name-golden"
  };
  const BADGES = {
    ELITE_BADGE: "cml-badge-elite",
    EXPLORER_BADGE: "cml-badge-explorer",
    FOCUS_MASTER_BADGE: "cml-badge-focus",
    LEGEND_BADGE: "cml-badge-legend",
    CHAMPION_BADGE: "cml-badge-champion",
    MYTHIC_BADGE: "cml-badge-mythic"
  };
  const BADGE_LABEL = {
    ELITE_BADGE: "Elite Badge, a Rewards item",
    EXPLORER_BADGE: "Explorer Badge, a Rewards item",
    FOCUS_MASTER_BADGE: "Focus Master Badge, a Rewards item",
    LEGEND_BADGE: "Legend Badge, a Rewards item",
    CHAMPION_BADGE: "Champion Badge, a Rewards item",
    MYTHIC_BADGE: "Mythic Badge, a Rewards item"
  };
  const BACKGROUNDS = {
    SUNSET_BACKGROUND: "cml-bg-sunset",
    OCEAN_WAVES_BACKGROUND: "cml-bg-ocean",
    SAKURA_GARDEN_BACKGROUND: "cml-bg-sakura",
    NIGHT_CITY_BACKGROUND: "cml-bg-city",
    NORTHERN_LIGHTS_BACKGROUND: "cml-bg-northern",
    ROYAL_PALACE_BACKGROUND: "cml-bg-royal"
  };
  const ALL_FRAMES = Object.values(FRAMES);
  const ALL_BACKGROUNDS = ["cml-has-bg", ...Object.values(BACKGROUNDS)];

  function pick(table, code) {
    return typeof code === "string" && Object.prototype.hasOwnProperty.call(table, code) ? code : null;
  }

  // ---- for pages that build HTML strings ----

  // " cml-frame-neon" or "", to add to the avatar element's class list.
  function avatarClass(cosmetics) {
    const frame = pick(FRAMES, cosmetics && cosmetics.frame);
    return frame ? " " + FRAMES[frame] : "";
  }

  // The name, already escaped by the caller, with the effect and badge when equipped. With a
  // badge both sit in one wrapper, so that where a page shortens names to one line the name
  // is shortened and the badge still shows (user-cosmetics.css).
  function nameHtml(escapedName, cosmetics) {
    const effect = pick(NAME_EFFECTS, cosmetics && cosmetics.nameEffect);
    const badge = pick(BADGES, cosmetics && cosmetics.badge);
    if (!badge) {
      return effect ? `<span class="${NAME_EFFECTS[effect]}">${escapedName}</span>` : escapedName;
    }
    const nameClass = "cml-name" + (effect ? " " + NAME_EFFECTS[effect] : "");
    return `<span class="cml-named"><span class="${nameClass}">${escapedName}</span>`
        + `<span class="cml-badge ${BADGES[badge]}" role="img" aria-label="${BADGE_LABEL[badge]}" title="${BADGE_LABEL[badge]}"></span></span>`;
  }

  // ---- for pages that build elements ----

  function setFrame(avatar, cosmetics) {
    if (!avatar) return;
    avatar.classList.remove(...ALL_FRAMES);
    const frame = pick(FRAMES, cosmetics && cosmetics.frame);
    if (frame) avatar.classList.add(FRAMES[frame]);
  }

  // Replaces the element's contents with the name as text, plus the effect and badge, in the
  // same shape as nameHtml().
  function setName(element, name, cosmetics) {
    if (!element) return;
    const text = name == null ? "" : String(name);
    const effect = pick(NAME_EFFECTS, cosmetics && cosmetics.nameEffect);
    const badge = pick(BADGES, cosmetics && cosmetics.badge);
    if (!effect && !badge) {
      element.textContent = text;
      return;
    }
    const span = (className) => {
      const node = document.createElement("span");
      node.className = className;
      return node;
    };
    if (!badge) {
      const named = span(NAME_EFFECTS[effect]);
      named.textContent = text;
      element.replaceChildren(named);
      return;
    }
    const row = span("cml-named");
    const label = span("cml-name" + (effect ? " " + NAME_EFFECTS[effect] : ""));
    label.textContent = text;
    const mark = span("cml-badge " + BADGES[badge]);
    mark.setAttribute("role", "img");
    mark.setAttribute("aria-label", BADGE_LABEL[badge]);
    mark.title = BADGE_LABEL[badge];
    row.append(label, mark);
    element.replaceChildren(row);
  }

  // A profile card (Profile, a member's public profile, the shop's preview) with the member's
  // background across its top; the card's own content stays above it (user-cosmetics.css).
  function setBackground(card, cosmetics) {
    if (!card) return;
    card.classList.remove(...ALL_BACKGROUNDS);
    const background = pick(BACKGROUNDS, cosmetics && cosmetics.background);
    if (background) card.classList.add("cml-has-bg", BACKGROUNDS[background]);
  }

  // The stylesheet, for pages that load this script without it; checked once the page's own
  // links are all read, since this script usually runs before them.
  function ensureStyles() {
    if (!document.querySelector('link[href="user-cosmetics.css"]')) {
      const link = document.createElement("link");
      link.rel = "stylesheet";
      link.href = "user-cosmetics.css";
      document.head.appendChild(link);
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", ensureStyles);
  } else {
    ensureStyles();
  }

  window.CopyMyLifeCosmetics = {avatarClass, nameHtml, setFrame, setName, setBackground};
})();
