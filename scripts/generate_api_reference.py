"""Regenerates the endpoint tables of docs/architecture/API_REFERENCE.md from the controllers.

Run from the repository root:  python scripts/generate_api_reference.py
Check only (what pull-request CI does):  python scripts/generate_api_reference.py --check
  exits 1 when the committed tables differ from what the controllers produce now, ignoring the one line that names the commit.
It reads src/main/java/com/copymylife/copymylife/controller/*.java (class-level @RequestMapping plus
@Get/Post/Put/Patch/DeleteMapping) and classifies access from the rules in SecurityConfig. It changes
nothing else and needs no database, network or credentials. The access classification is a copy of the
SecurityConfig rules written below (ACCESS_RULES): when SecurityConfig changes, change them too and
read the generated file once, because the classification is not derived from SecurityConfig itself.
"""
import glob
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONTROLLERS = os.path.join(ROOT, "src", "main", "java", "com", "copymylife", "copymylife", "controller")
OUT = os.path.join(ROOT, "docs", "architecture", "API_REFERENCE.md")

# (HTTP method or None for any, regular expression for the whole path) -> access, first match wins.
# Mirrors SecurityConfig.securityFilterChain.
ACCESS_RULES = [
    (None, r"/admin-api/.*", "Administrator"),
    (None, r"/reports(/.*)?", "Signed in (role USER)"),
    ("GET", r"/users", "Administrator"),
    ("GET", r"/[^/]+\.(html|css|js)", "Public (page or asset)"),
    (None, r"/auth/.*", "Public"),
    (None, r"/site-stats", "Public"),
    (None, r"/top-routines", "Public"),
    (None, r"/routines/public", "Public"),
    (None, r"/routines/built-in", "Public"),
    ("GET", r"/routines/\{[^}/]+\}", "Public (private routines are hidden by the service)"),
    ("GET", r"/routines/\{[^}/]+\}/routine-habits", "Public (private routines are hidden by the service)"),
    ("GET", r"/routines/search", "Public (public and built-in routines only)"),
    ("GET", r"/categories", "Public"),
    ("GET", r"/users/search", "Public"),
    ("GET", r"/users/\{[^}/]+\}/profile", "Public (public profile)"),
    ("GET", r"/users/\{[^}/]+\}/routines/public", "Public"),
]

AREAS = {
    "AuthController": "Authentication",
    "UserController": "Members and profile",
    "UserReportController": "Reports (member side)",
    "RoutineController": "Routines",
    "RoutineHabitController": "Activities inside a routine",
    "HabitController": "Habits",
    "HabitLibraryController": "Personal habit library",
    "RoutineRunController": "Running a routine (tracking)",
    "ProgressController": "Progress",
    "CalendarEventController": "Calendar",
    "CategoryController": "Categories",
    "CategoryVoteController": "Community category voting",
    "TopRoutineController": "Top routines",
    "RoutineCommentController": "Routine comments",
    "RoutineRatingController": "Routine ratings",
    "LikedRoutineController": "Routine likes",
    "SavedRoutineController": "Saved routines",
    "SavedHabitController": "Saved habits",
    "SavedPostController": "Saved posts",
    "PostController": "Posts",
    "TodoListController": "To-do lists",
    "FriendshipController": "Friends",
    "ReminderController": "Reminders",
    "SiteRatingController": "Website rating",
    "SiteStatsController": "Site statistics",
    "RewardController": "Rewards and Shop",
    "LifestyleMatchingController": "AI: lifestyle matching",
    "RoutineAssistantController": "AI: routine assistant",
    "AiAssistantRedirectController": "Redirects",
    "AdminUserController": "Admin: members",
    "AdminProfileController": "Admin: profiles",
    "AdminRoutineController": "Admin: routines",
    "AdminHabitController": "Admin: habits",
    "AdminCommentController": "Admin: comments",
    "AdminPostController": "Admin: posts",
    "AdminCategoryController": "Admin: categories",
    "AdminReportController": "Admin: reports",
    "AdminRewardController": "Admin: Rewards grants",
}


def access(verb, path):
    for rule_verb, pattern, label in ACCESS_RULES:
        if (rule_verb is None or rule_verb == verb) and re.fullmatch(pattern, path):
            return label
    return "Signed in"


def endpoints():
    rows = []
    for source in sorted(glob.glob(os.path.join(CONTROLLERS, "*.java"))):
        text = open(source, encoding="utf-8").read()
        cls = os.path.basename(source)[:-5]
        base = re.search(r'@RequestMapping\(\s*(?:value\s*=\s*)?"([^"]*)"', text)
        base = base.group(1) if base else ""
        for m in re.finditer(r"@(Get|Post|Put|Patch|Delete)Mapping(\([^)]*\))?[ \t]*\n", text):
            verb, arg = m.group(1).upper(), m.group(2) or ""
            rest = text[m.end():]
            end = re.search(r"\)\s*(?:throws [\w, ]+)?\s*\{", rest)
            signature = re.sub(r"^(\s*@\w+(\([^)]*\))?\s*)+", "", rest[:end.end()])
            name = re.search(r"([\w<>\[\]?, .]+?)\s+(\w+)\(", signature)
            params = signature[name.end():] if name else ""
            sub = re.search(r'"([^"]*)"', arg)
            path = (base + (sub.group(1) if sub else "")) or "/"
            inputs = []
            inputs += ["header " + h for h in re.findall(r'@RequestHeader\(\s*(?:name\s*=\s*|value\s*=\s*)?"([^"]*)"', params)]
            inputs += ["query " + q for q in re.findall(r'@RequestParam\(\s*(?:name\s*=\s*|value\s*=\s*)?"([^"]*)"', params)]
            inputs += ["query " + q for q in re.findall(r"@RequestParam(?:\([^)]*\))?\s+[\w<>\[\]]+\s+(\w+)", params)
                       if not re.search(r'@RequestParam\(\s*(?:name\s*=\s*|value\s*=\s*)?"', params)]
            inputs += ["file " + f for f in re.findall(r'@RequestPart\(\s*(?:name\s*=\s*|value\s*=\s*)?"([^"]*)"', params)]
            if "@RequestBody" in params:
                inputs.append("JSON body")
            if "@RequestParam" not in params and "MultipartFile" in params and not any(i.startswith("file") for i in inputs):
                inputs.append("file")
            rows.append((cls, verb, path, name.group(2) if name else "?", access(verb, path), ", ".join(inputs) or ""))
    return rows


def main():
    rows = endpoints()
    commit = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=ROOT, capture_output=True, text=True).stdout.strip()
    out = ["<!-- GENERATED by scripts/generate_api_reference.py from the controllers at commit %s. Do not edit the tables by hand; edit the script or the controller. -->" % commit, ""]
    out.append("## Endpoint tables (generated)")
    out.append("")
    out.append("%d endpoints in %d controllers. Access is the rule of `SecurityConfig` that applies to the path; \"Signed in\" means any valid token (a method may add its own checks, for example owner-only). Input lists what the handler declares; it is not a full schema." % (len(rows), len({r[0] for r in rows})))
    out.append("")
    current = None
    for cls, verb, path, name, acc, inputs in sorted(rows, key=lambda r: (list(AREAS).index(r[0]) if r[0] in AREAS else 99, r[2], r[1])):
        if cls != current:
            current = cls
            out += ["", "### %s (`%s`)" % (AREAS.get(cls, cls), cls), "", "| Method | Path | Handler | Access | Input |", "|---|---|---|---|---|"]
        out.append("| %s | `%s` | `%s` | %s | %s |" % (verb, path, name, acc, inputs))
    text = "\n".join(out) + "\n"
    marker_start, marker_end = "<!-- BEGIN GENERATED -->", "<!-- END GENERATED -->"
    existing = open(OUT, encoding="utf-8").read() if os.path.exists(OUT) else ""
    if marker_start in existing and marker_end in existing:
        head = existing.split(marker_start)[0]
        tail = existing.split(marker_end)[1]
        new = head + marker_start + "\n" + text + marker_end + tail
    else:
        sys.exit("docs/architecture/API_REFERENCE.md must contain the markers %s and %s" % (marker_start, marker_end))
    if "--check" in sys.argv:
        def strip(text):
            lines = text.replace("\r\n", "\n").split("\n")
            return [line for line in lines if not line.startswith("<!-- GENERATED by scripts/generate_api_reference.py")]
        if strip(new) != strip(existing):
            sys.exit("API_REFERENCE.md is out of date: run `python scripts/generate_api_reference.py` and commit the result")
        print("API_REFERENCE.md is up to date (%d endpoints)" % len(rows))
        return
    open(OUT, "w", encoding="utf-8", newline="\n").write(new)
    print("wrote", OUT, len(rows), "endpoints")


if __name__ == "__main__":
    main()
