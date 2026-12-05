"""Generate the Dark theme overrides in theme.css, and the premium themes' (Aurora in aurora.css;
since Rewards 2.0 also Ocean, Cyberpunk and Nebula, and the light Sakura theme) in their own
files, from the site's own stylesheets.

Every rule in the user-facing stylesheets (and the <style> blocks of their pages) that sets
a background, text, border or SVG colour gets a twin under html[data-theme="dark"] (and one
under html[data-theme="aurora"]) with that colour mapped to the theme's palette: white and off-white surfaces become dark panels,
pastels become deep tints of the same hue, dark text becomes light, grey text becomes the
secondary text colour, coloured text is lightened, and accent colours stay. The twin has
the same selector one attribute stronger, so states such as :hover and .active keep their
order, and it is !important only where the original rule was.

All dark themes come from the same rules and differ only in their palette. Sakura is a light
theme ("mode": "light"): surfaces stay light and turn cream and blush, the site's blue and
violet accents turn pink, and navy text becomes deep plum. Each output replaces
the block between its markers (DARK THEME in theme.css, AURORA THEME in aurora.css), so run
this again after changing a stylesheet:

    python scripts/generate_dark_theme.py

Standard library only. Hand-written Dark rules live above the generated block in theme.css;
hand-written Aurora rules around the generated block in aurora.css.
"""
import colorsys
import re
from pathlib import Path

STATIC = Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "static"

# Admin pages keep their own look, the Halloween page has its own dark design, theme.css
# holds the theme rules themselves, aurora.css is this script's own output, and
# user-cosmetics.css sets its own colours per theme.
SKIP_CSS = {"theme.css", "halloween-theme.css", "admin.css", "admin-theme.css",
            "admin-detail.css", "admin-simple-detail.css", "admin-rewards.css", "user-cosmetics.css", "aurora.css",
            "ocean.css", "sakura.css", "cyberpunk.css", "nebula.css"}
PAGES_WITH_STYLE = ["Explore.html"]
# Explore's Halloween category (body.halloween-mode) is its own full-page dark design: every
# twin steps aside while it is on, so neither the Dark page background nor other pages'
# header, card or footer colours (theme.css applies on every page) repaint it.

# The themes this script writes: where, under which selector, and with which palette.
# Dark: deep navy with violet accents. Aurora: night blue with teal controls (the site's
# violet and blue accents stay as they are), for members who own it in Rewards.
DARK = {
    "name": "dark",
    "file": STATIC / "theme.css",
    "begin": "/* ==== DARK THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== DARK THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#0F111B",
    "PANEL": "#161B2C",
    "CARD": "#202638",
    "RAISED": "#282F46",
    "TEXT": "#F4F5FF",
    "MUTED": "#A9B2C8",
    "BORDER": "#363D53",
    "BORDER_STRONG": "#4A5270",
    "ACCENT_BG": "#6F61F0",
    "ACCENT_HOVER": "#8274FF",
}
AURORA = {
    "name": "aurora",
    "file": STATIC / "aurora.css",
    "begin": "/* ==== AURORA THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== AURORA THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#0B1322",
    "PANEL": "#101B2E",
    "CARD": "#16243A",
    "RAISED": "#1D2D47",
    "TEXT": "#EEF3FF",
    "MUTED": "#A5B4CB",
    "BORDER": "#283A56",
    "BORDER_STRONG": "#3A5174",
    "ACCENT_BG": "#127A73",
    "ACCENT_HOVER": "#15887F",
}
# Rewards 2.0's premium themes. Ocean: deep navy with aqua controls. Cyberpunk: near-black
# with electric purple controls. Nebula: deep space with violet controls (gold and blue light
# are hand-written in nebula.css). Sakura: cream and blush with pink controls.
OCEAN = {
    "name": "ocean",
    "file": STATIC / "ocean.css",
    "begin": "/* ==== OCEAN THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== OCEAN THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#071A2E",
    "PANEL": "#0B2440",
    "CARD": "#0F2D4D",
    "RAISED": "#14385C",
    "TEXT": "#E8F6FF",
    "MUTED": "#9FC0D6",
    "BORDER": "#1E4468",
    "BORDER_STRONG": "#2B5A85",
    "ACCENT_BG": "#0B7A99",
    "ACCENT_HOVER": "#0E8DB0",
}
CYBERPUNK = {
    "name": "cyberpunk",
    "file": STATIC / "cyberpunk.css",
    "begin": "/* ==== CYBERPUNK THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== CYBERPUNK THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#07060F",
    "PANEL": "#0E0B1C",
    "CARD": "#151127",
    "RAISED": "#1D1736",
    "TEXT": "#F3EEFF",
    "MUTED": "#B3A8D6",
    "BORDER": "#2E2552",
    "BORDER_STRONG": "#45387A",
    "ACCENT_BG": "#8B2BE2",
    "ACCENT_HOVER": "#9D3FF2",
}
NEBULA = {
    "name": "nebula",
    "file": STATIC / "nebula.css",
    "begin": "/* ==== NEBULA THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== NEBULA THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#0A0818",
    "PANEL": "#120F26",
    "CARD": "#1A1634",
    "RAISED": "#231E44",
    "TEXT": "#F2EEFF",
    "MUTED": "#B2AAD3",
    "BORDER": "#2F2858",
    "BORDER_STRONG": "#443A7C",
    "ACCENT_BG": "#5B3FD1",
    "ACCENT_HOVER": "#6C50E3",
}
SAKURA = {
    "name": "sakura",
    "mode": "light",
    "file": STATIC / "sakura.css",
    "begin": "/* ==== SAKURA THEME: GENERATED (scripts/generate_dark_theme.py) — do not edit by hand ==== */",
    "end": "/* ==== SAKURA THEME: END OF GENERATED BLOCK ==== */",
    "MAIN_BG": "#FFF7F9",
    "PANEL": "#FDEFF3",
    "CARD": "#FFFCFD",
    "RAISED": "#F9E3EA",
    "TEXT": "#3D2030",
    "MUTED": "#7B5566",     # QA2-013: 5.1:1 or better on every blush surface (was #8C6574, 4.0 to 4.4:1)
    "BORDER": "#F2D6DF",
    "BORDER_STRONG": "#E3B3C3",
    "ACCENT_BG": "#C2416F",
    "ACCENT_HOVER": "#A93460",
    # The hue (0..1) the site's blue and violet accents turn to: cherry-blossom pink.
    "HUE": 0.935,
}
THEMES = [DARK, AURORA, OCEAN, CYBERPUNK, NEBULA, SAKURA]

NAMED = {
    "white": (255, 255, 255), "black": (0, 0, 0), "whitesmoke": (245, 245, 245),
    "ghostwhite": (248, 248, 255), "aliceblue": (240, 248, 255), "snow": (255, 250, 250),
    "ivory": (255, 255, 240), "lavender": (230, 230, 250), "gainsboro": (220, 220, 220),
    "lightgray": (211, 211, 211), "lightgrey": (211, 211, 211), "silver": (192, 192, 192),
    "gray": (128, 128, 128), "grey": (128, 128, 128), "navy": (0, 0, 128),
}
COLOR_RE = re.compile(
    r"#[0-9a-fA-F]{8}\b|#[0-9a-fA-F]{6}\b|#[0-9a-fA-F]{3,4}\b"
    r"|rgba?\([^()]*\)"
    r"|(?<![\w-])(?:" + "|".join(NAMED) + r")(?![\w-])",
    re.IGNORECASE,
)
URL_RE = re.compile(r"url\([^)]*\)", re.IGNORECASE)


def other_theme_re(theme):
    """A selector for one particular other theme (Autumn, or Dark for Aurora). Bare
    html[data-theme] rules apply in every theme, so they do get a twin."""
    return re.compile(r"""data-theme\s*=\s*(?!["']?""" + theme["name"] + r"""\b)""", re.IGNORECASE)

CONTROL_RE = re.compile(r"btn|button|tab|chip|pill|primary|selected|active|accept|signup|save|create|add-", re.I)
HALLOWEEN = "halloween"

BG_PROPS = {"background", "background-color", "background-image"}
FG_PROPS = {"color", "fill", "stroke", "caret-color", "text-decoration-color", "-webkit-text-fill-color",
            "outline", "outline-color"}
BD_PROPS = {"border", "border-color", "border-top", "border-right", "border-bottom", "border-left",
            "border-top-color", "border-right-color", "border-bottom-color", "border-left-color",
            "column-rule", "column-rule-color"}


# ---------------------------------------------------------------- colours

def parse_color(token):
    t = token.strip().lower()
    if t in NAMED:
        return (*NAMED[t], 1.0)
    if t.startswith("#"):
        h = t[1:]
        if len(h) in (3, 4):
            h = "".join(c * 2 for c in h)
        r, g, b = int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16)
        a = int(h[6:8], 16) / 255 if len(h) == 8 else 1.0
        return r, g, b, a
    parts = re.split(r"[\s,/]+", t[t.index("(") + 1:-1].strip())
    parts = [p for p in parts if p]
    if len(parts) < 3:
        return None

    def channel(p):
        return float(p[:-1]) * 2.55 if p.endswith("%") else float(p)

    try:
        r, g, b = (channel(p) for p in parts[:3])
        a = 1.0
        if len(parts) > 3:
            a = float(parts[3][:-1]) / 100 if parts[3].endswith("%") else float(parts[3])
    except ValueError:
        return None
    return r, g, b, a


def hsl(rgb):
    r, g, b = (c / 255 for c in rgb[:3])
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    return h, s, l


def from_hsl(h, s, l, a=1.0):
    r, g, b = colorsys.hls_to_rgb(h, max(0.0, min(1.0, l)), max(0.0, min(1.0, s)))
    r, g, b = round(r * 255), round(g * 255), round(b * 255)
    if a < 1:
        return f"rgba({r}, {g}, {b}, {round(a, 3)})"
    return f"#{r:02X}{g:02X}{b:02X}"


def with_alpha(hex_color, a):
    r, g, b = int(hex_color[1:3], 16), int(hex_color[3:5], 16), int(hex_color[5:7], 16)
    return f"rgba({r}, {g}, {b}, {round(a, 3)})" if a < 1 else hex_color


def map_bg(c, t, page_background=False, control=False, hover=False):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35:
        return None                                   # faint overlays and veils stay
    if page_background and l >= 0.85:
        return with_alpha(t["MAIN_BG"], a)
    if s >= 0.45 and 0.30 <= l <= 0.72:
        return None                                   # accent buttons and badges stay
    if l < 0.30:
        # Dark buttons, tabs and chips of the light design (navy, slate) become the accent;
        # other dark surfaces (overlays on photos, tooltips) already suit the dark theme.
        if control and s < 0.75 and l > 0.06:
            return with_alpha(t["ACCENT_HOVER"] if hover else t["ACCENT_BG"], a)
        return None
    # Near white, HSL saturation says little; the RGB spread tells a tint from a neutral.
    chroma = max(c[:3]) - min(c[:3])
    if l >= 0.90 and chroma >= 12:
        return from_hsl(h, min(max(s * 0.40, 0.18), 0.32), 0.19, a)
    if l >= 0.985:
        return with_alpha(t["CARD"], a)
    if l >= 0.90:
        return with_alpha(t["PANEL"], a)
    if l >= 0.80:
        if s < 0.15:
            return with_alpha(t["RAISED"], a)
        return from_hsl(h, min(max(s * 0.40, 0.18), 0.32), 0.19, a)
    if l >= 0.55:
        if s >= 0.25:
            return from_hsl(h, min(s, 0.50), 0.30, a)
        return with_alpha(t["BORDER"], a)
    return with_alpha(t["RAISED"], a)                      # mid greys


def map_fg(c, t):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35 or l >= 0.75:
        return None                                   # light text stays light
    if l < 0.25 and s < 0.70:
        return with_alpha(t["TEXT"], a)                    # navy / near-black headings and body text
    if s >= 0.40:
        # QA2-013: lightened to 0.76 (was 0.72) so links stay 4.5:1 on Ocean's lighter card (4.35:1 before).
        return from_hsl(h, min(s, 0.85), max(l, 0.76), a)   # coloured text, lightened
    if l < 0.35:
        return with_alpha(t["TEXT"], a)
    return with_alpha(t["MUTED"], a)                       # grey secondary text


def map_border(c, t):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35 or (s >= 0.45 and l <= 0.75):
        return None                                   # accent borders (selected, focused) stay
    if l >= 0.80:
        return from_hsl(h, min(s, 0.45), 0.30, a) if s >= 0.35 else with_alpha(t["BORDER"], a)
    if l >= 0.55:
        return from_hsl(h, s * 0.7, 0.42, a) if s >= 0.35 else with_alpha(t["BORDER_STRONG"], a)
    return None


# ---------------------------------------------------------------- light themes (Sakura)

def is_cool(h, s):
    """The site's blue, indigo and violet: the colours a light theme gives its own hue."""
    return s >= 0.15 and 0.52 <= h <= 0.83


def recolor(c, t, l=None, s=None):
    h, sat, light = hsl(c)
    return from_hsl(t["HUE"], sat if s is None else s, light if l is None else l, c[3])


def map_bg_light(c, t, page_background=False, control=False, hover=False):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35:
        return None
    if page_background and l >= 0.85:
        return with_alpha(t["MAIN_BG"], a)
    if s >= 0.45 and 0.30 <= l <= 0.72:
        # accent buttons and badges: pink, deep enough for their white text (QA2-013)
        return recolor(c, t, l=min(l, 0.46)) if is_cool(h, s) else None
    if l < 0.30:
        # Navy and slate buttons, tabs and chips become the theme's deep pink.
        if control and s < 0.75 and l > 0.06:
            return with_alpha(t["ACCENT_HOVER"] if hover else t["ACCENT_BG"], a)
        return None
    chroma = max(c[:3]) - min(c[:3])
    if l >= 0.90 and chroma >= 12:
        return recolor(c, t, s=min(max(s, 0.45), 0.85)) if is_cool(h, s) else None
    if l >= 0.985:
        return with_alpha(t["CARD"], a)
    if l >= 0.90:
        return with_alpha(t["PANEL"], a)
    if l >= 0.80:
        if s < 0.15:
            return with_alpha(t["RAISED"], a)
        return recolor(c, t) if is_cool(h, s) else None
    if l >= 0.55 and s >= 0.25 and is_cool(h, s):
        return recolor(c, t)
    return None


def map_fg_light(c, t):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35 or l >= 0.75:
        return None
    if l < 0.25 and s < 0.70:
        return with_alpha(t["TEXT"], a)                    # navy headings and body text: deep plum
    if s >= 0.40:
        return recolor(c, t, l=min(l, 0.40)) if is_cool(h, s) else None
    if l < 0.35:
        return with_alpha(t["TEXT"], a)
    return with_alpha(t["MUTED"], a)


def map_border_light(c, t):
    h, s, l = hsl(c)
    a = c[3]
    if a < 0.35:
        return None
    if s >= 0.45 and l <= 0.75:
        return recolor(c, t) if is_cool(h, s) else None
    if l >= 0.80:
        return recolor(c, t, s=min(s, 0.6)) if s >= 0.35 and is_cool(h, s) else with_alpha(t["BORDER"], a)
    if l >= 0.55:
        return with_alpha(t["BORDER_STRONG"], a) if s < 0.35 else None
    return None


def map_value(prop, value, page_background, control, hover, t):
    if t.get("mode") == "light":
        bg, fg, border = map_bg_light, map_fg_light, map_border_light
    else:
        bg, fg, border = map_bg, map_fg, map_border
    if prop in BG_PROPS:
        mapper = lambda c: bg(c, t, page_background, control, hover)
    elif prop in FG_PROPS:
        mapper = lambda c: fg(c, t)
    else:
        mapper = lambda c: border(c, t)

    # Leave url(...) alone: photos and icons are never recoloured.
    protected = {}

    def protect(m):
        key = f"\0{len(protected)}\0"
        protected[key] = m.group(0)
        return key

    text = URL_RE.sub(protect, value)
    changed = False

    def replace(m):
        nonlocal changed
        parsed = parse_color(m.group(0))
        if parsed is None:
            return m.group(0)
        mapped = mapper(parsed)
        if mapped is None:
            return m.group(0)
        changed = True
        return mapped

    text = COLOR_RE.sub(replace, text)
    for key, original in protected.items():
        text = text.replace(key, original)
    return text if changed else None


# ---------------------------------------------------------------- CSS reading

def strip_comments(css):
    return re.sub(r"/\*.*?\*/", "", css, flags=re.S)


def blocks(css):
    """Yield (prelude, body) for each top-level block, matching braces."""
    i, n = 0, len(css)
    while i < n:
        start = css.find("{", i)
        if start < 0:
            return
        prelude = css[i:start]
        if ";" in prelude and prelude.strip().startswith("@"):
            # Statements such as @import ...; before the block.
            prelude = prelude[prelude.rindex(";") + 1:]
        depth, j = 1, start + 1
        quote = None
        while j < n and depth:
            ch = css[j]
            if quote:
                if ch == quote and css[j - 1] != "\\":
                    quote = None
            elif ch in "\"'":
                quote = ch
            elif ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
            j += 1
        yield prelude.strip(), css[start + 1:j - 1]
        i = j


def declarations(body):
    out = []
    for part in re.split(r";(?![^(]*\))", body):
        if ":" not in part:
            continue
        prop, value = part.split(":", 1)
        out.append((prop.strip().lower(), value.strip()))
    return out


def split_selectors(prelude):
    parts, depth, current = [], 0, ""
    for ch in prelude:
        if ch in "([":
            depth += 1
        elif ch in ")]":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append(current.strip())
            current = ""
        else:
            current += ch
    if current.strip():
        parts.append(current.strip())
    return parts


def prefix(selector, t, step_aside=False):
    """The theme's twin of a selector. With step_aside the twin does not apply while the page
    shows its own dark view (Explore's Halloween category), so that view stays as designed."""
    PREFIX = f'html[data-theme="{t["name"]}"]'
    s = selector.strip()
    if s.startswith(":root"):
        return PREFIX + s[len(":root"):]
    if s.startswith("html[data-theme]"):
        # Rules for every theme: same selector, one attribute stronger.
        return PREFIX + "[data-theme]" + s[len("html[data-theme]"):]
    if re.match(r"html(?![\w-])", s):
        return PREFIX + s[4:]
    if step_aside:
        body = re.match(r"body((?:[.#\[:][^\s>+~]*)?)", s)
        if body:
            return f"{PREFIX} body{body.group(1)}:not(.{HALLOWEEN}-mode){s[body.end():]}"
        return f"{PREFIX} body:not(.{HALLOWEEN}-mode) {s}"
    return f"{PREFIX} {s}"


def is_page_background(selector):
    last = re.split(r"[\s>+~]+", selector.strip())[-1]
    return re.match(r"(html|body)(?![\w-])", last) is not None


def resolve_vars(value, variables, depth=0):
    """Replace var(--x) by the variable's single value. A variable set to different values
    in different rules (per-card colours) stays a var(); its definitions are remapped."""
    if "var(" not in value or depth > 5:
        return value

    def repl(m):
        name, fallback = m.group(1), m.group(2)
        if name in variables:
            return variables[name] if variables[name] is not None else m.group(0)
        return fallback.strip() if fallback else m.group(0)

    resolved = re.sub(r"var\(\s*(--[\w-]+)\s*(?:,\s*([^()]*(?:\([^()]*\))?[^()]*))?\)", repl, value)
    return resolve_vars(resolved, variables, depth + 1) if resolved != value else resolved


def collect_vars(css, t):
    """Variables of a stylesheet: name -> value, or None when rules give it different values."""
    variables = {}

    def note(body):
        for prop, value in declarations(body):
            if prop.startswith("--"):
                if prop in variables and variables[prop] != value:
                    variables[prop] = None
                else:
                    variables.setdefault(prop, value)

    # Theme-scoped definitions (the Autumn variants) are not the light design's values.
    other = other_theme_re(t)
    for prelude, body in blocks(css):
        if prelude.startswith("@"):
            if prelude.startswith("@media") or prelude.startswith("@supports"):
                for inner_prelude, inner in blocks(body):
                    if not other.search(inner_prelude):
                        note(inner)
            continue
        if not other.search(prelude):
            note(body)
    return variables


def variable_role(name, per_rule=False):
    """How a colour variable is remapped where it is defined, judged by its name:
    (property whose mapping it gets, whether it is a page background). A bare "accent" is
    both a button fill and a text colour, so it is only remapped for per-card colours."""
    n = name.lower()
    if n in ("--bg", "--page-bg", "--body-bg"):
        return "background-color", True
    if any(w in n for w in ("border", "line", "ring", "outline")):
        return "border-color", False
    if any(w in n for w in ("bg", "background", "surface", "soft", "tint", "fill")):
        return "background-color", False
    if any(w in n for w in ("text", "color", "ink", "fg", "icon", "muted", "danger")):
        return "color", False
    if "accent" in n and per_rule:
        return "color", False
    return None, False


def convert_rules(css, variables, t, step_aside=False):
    out = []
    other = other_theme_re(t)
    for prelude, body in blocks(css):
        if prelude.startswith("@"):
            if prelude.startswith("@media") or prelude.startswith("@supports"):
                inner = convert_rules(body, variables, t, step_aside)
                if inner:
                    out.append(prelude + " {\n" + "\n".join("  " + line for line in "\n".join(inner).split("\n")) + "\n}")
            continue                                  # @keyframes, @font-face, ...
        selectors = split_selectors(prelude)
        if any(HALLOWEEN in s for s in selectors):
            continue                                  # the Halloween view is dark already
        selectors = [s for s in selectors if not other.search(s)]
        if not selectors:
            continue                                  # rules of another theme
        prefixed = [p for p in (prefix(s, t, step_aside) for s in selectors) if p]
        if not prefixed:
            continue
        page_bg = any(is_page_background(s) for s in selectors)
        control = CONTROL_RE.search(prelude) is not None
        hover = ":hover" in prelude
        mapped = []
        light_text = None
        declares_bg = False
        var_bg = var_fg = None
        for prop, value in declarations(body):
            if prop in BG_PROPS:
                declares_bg = True
                if "var(" in value and prop in ("background", "background-color"):
                    var_bg = f"  {prop}: {value.strip()};"
            if prop == "color" and "var(" in value:
                var_fg = f"  color: {value.strip()};"
            if prop == "color":
                try:
                    own = parse_color(value.replace("!important", "").strip())
                except (ValueError, IndexError):
                    own = None
                if own is not None and own[3] >= 0.9 and hsl(own)[2] >= 0.9:
                    light_text = value.strip()
            if prop.startswith("--"):
                # Remapping the variable itself also covers its uses in other stylesheets,
                # in scripts' inline styles, and in per-card colours.
                role, page = variable_role(prop, variables.get(prop, "") is None)
                plain = value.replace("!important", "").strip()
                if role:
                    plain = resolve_vars(plain, variables)
                new = map_value(role, plain, page, control, hover, t) if role and "var(" not in plain else None
                if new is not None:
                    mapped.append(f"  {prop}: {new};")
                continue
            if prop not in BG_PROPS | FG_PROPS | BD_PROPS:
                continue
            important = "!important" in value
            plain = value.replace("!important", "").strip()
            plain = resolve_vars(plain, variables)
            if "var(" in plain:
                continue
            new = map_value(prop, plain, page_bg, control, hover, t)
            if new is not None:
                mapped.append(f"  {prop}: {new}{' !important' if important else ''};")
        # QA2-013: a light theme turns a dark or accent background pink. When the same rule gives
        # that background its own light text (white on navy), the twin must say so too: the twin of
        # the plain button rule is more specific than the original and would otherwise paint the
        # text plum on the pink (Rewards tabs in Sakura: 2.96:1).
        # QA2-013: a rule that colours a control with a pair of variables (an active tab or filter:
        # background: var(--mc-primary); color: var(--mc-on-primary)) has no twin of its own, because
        # variables are remapped where they are defined. The twin of the plain rule (muted text) is
        # more specific and won, leaving muted or plum text on the accent colour (2.5 to 4.5:1).
        # Repeating the pair at the twin's specificity keeps the original text colour on it.
        if var_bg and var_fg and not any(m.strip().startswith("color:") for m in mapped):
            mapped.append(var_fg)
            if not any(m.strip().startswith(("background:", "background-color:")) for m in mapped):
                mapped.append(var_bg)
        if t.get("mode") == "light" and light_text and declares_bg:
            has_color = any(m.strip().startswith("color:") for m in mapped)
            if not has_color:
                mapped.append(f"  color: {light_text};")
        if mapped:
            out.append(",\n".join(prefixed) + " {\n" + "\n".join(mapped) + "\n}")
    return out


def main():
    sources = []
    for path in sorted(STATIC.glob("*.css")):
        if path.name not in SKIP_CSS:
            sources.append((path.name, path.read_text(encoding="utf-8")))
    for page in PAGES_WITH_STYLE:
        html = (STATIC / page).read_text(encoding="utf-8")
        for i, style in enumerate(re.findall(r"<style[^>]*>(.*?)</style>", html, re.S)):
            sources.append((f"{page} <style> {i + 1}", style))

    for t in THEMES:
        write_theme(t, sources)


def write_theme(t, sources):
    # Variables may be defined in one stylesheet and used in another (my-content.css for
    # creator-stats.css); a page's own definitions come first.
    site_vars = collect_vars("\n".join(strip_comments(css) for _, css in sources), t)
    sections = []
    for name, css in sources:
        css = strip_comments(css)
        rules = convert_rules(css, {**site_vars, **collect_vars(css, t)}, t, step_aside=True)
        if rules:
            sections.append(f"/* from {name} */\n" + "\n\n".join(rules))

    begin, end, target = t["begin"], t["end"], t["file"]
    generated = begin + "\n\n" + "\n\n".join(sections) + "\n\n" + end
    theme = target.read_text(encoding="utf-8")
    crlf = "\r\n" in theme
    theme = theme.replace("\r\n", "\n")
    if begin in theme:
        theme = theme[:theme.index(begin)] + generated + theme[theme.index(end) + len(end):]
    else:
        theme = theme.rstrip("\n") + "\n\n" + generated + "\n"
    if crlf:
        theme = theme.replace("\n", "\r\n")
    target.write_text(theme, encoding="utf-8", newline="")
    print(f"{t['name']}: {sum(s.count('{') for s in sections)} rule blocks from {len(sources)} sources -> {target.name}")


if __name__ == "__main__":
    main()
