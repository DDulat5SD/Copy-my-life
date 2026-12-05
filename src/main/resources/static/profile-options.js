// The preset goals, interests and professions offered at sign-up and in Edit profile.
// Every list is stored in its profile field as plain text, "Student, Developer", so the
// profile shows it as written and it can still be edited by hand.
(function () {

    const presets = {
        goals: ["Be more productive", "Get healthier", "Study better", "Sleep earlier", "Feel less stressed",
            "Build discipline", "Improve focus", "Exercise regularly", "Read more books", "Manage time better"],
        interests: ["Fitness", "Learning", "Productivity", "Wellness", "Career", "Creativity", "Reading", "Sleep",
            "Technology", "Business", "Music", "Sports"],
        professions: ["Student", "Creator", "Developer", "Entrepreneur", "Teacher", "Designer",
            "Engineer", "Freelancer", "Athlete", "Researcher"]
    };

    // The same limits as the server (ProfileRules).
    const limits = {profession: 100, bio: 500, interests: 500, goals: 500};

    const SEPARATOR = ", ";

    function key(entry) {
        return entry.trim().replace(/\s+/g, " ").toLocaleLowerCase();
    }

    // A typed "sleep earlier" becomes the preset "Sleep earlier".
    function canonical(entry, presetList) {
        const clean = entry.trim().replace(/\s+/g, " ");
        return (presetList || []).find(preset => key(preset) === key(clean)) || clean;
    }

    // "Fitness,  reading , Fitness" -> ["Fitness", "reading"]; the first spelling wins.
    function split(text, presetList) {
        const seen = new Set();
        const entries = [];

        String(text || "").split(/[,\n;]/).forEach(function (part) {
            const entry = canonical(part, presetList);
            if (entry && !seen.has(key(entry))) {
                seen.add(key(entry));
                entries.push(entry);
            }
        });

        return entries;
    }

    function join(entries) {
        return entries.join(SEPARATOR);
    }

    function has(entries, entry) {
        return entries.some(item => key(item) === key(entry));
    }

    // Preset buttons above a text field: pressing one adds or removes it in the field, and
    // typing in the field updates which buttons are pressed. The field stays the real value.
    function linkPresets(field, container, presetList, onLimit) {
        container.replaceChildren();

        const buttons = presetList.map(function (preset) {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "preset-chip";
            button.textContent = preset;
            button.setAttribute("aria-pressed", "false");

            button.addEventListener("click", function () {
                const entries = split(field.value, presetList);
                const next = has(entries, preset)
                    ? entries.filter(item => key(item) !== key(preset))
                    : entries.concat(preset);
                const text = join(next);
                const max = field.maxLength > 0 ? field.maxLength : Infinity;

                if (text.length > max) {
                    if (onLimit) {
                        onLimit("That would be more than " + max + " characters. Remove something first.");
                    }
                    return;
                }

                field.value = text;
                field.dispatchEvent(new Event("input", {bubbles: true}));
            });

            container.appendChild(button);
            return button;
        });

        function refresh() {
            const entries = split(field.value, presetList);
            buttons.forEach(function (button) {
                button.setAttribute("aria-pressed", String(has(entries, button.textContent)));
            });
        }

        field.addEventListener("input", refresh);
        refresh();

        return {refresh: refresh};
    }

    window.CopyMyLifeProfileOptions = {
        presets: presets,
        limits: limits,
        key: key,
        split: split,
        join: join,
        has: has,
        linkPresets: linkPresets
    };
})();
