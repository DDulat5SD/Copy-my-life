// Signing out ends the session on the server too, so a copied or leftover token cannot be reused.
(function () {

    function forget() {
        localStorage.removeItem("token");
        localStorage.removeItem("user");
        // The premium theme belonged to that sign-in; the free theme stays (theme.js).
        localStorage.removeItem("copymylife-aurora");
        localStorage.removeItem("copymylife-premium");
    }

    async function signOut() {
        const token = localStorage.getItem("token");

        forget();

        if (token) {
            try {
                await fetch("/auth/logout", {
                    method: "POST",
                    headers: {"Authorization": "Bearer " + token},
                    keepalive: true
                });
            } catch (error) {
                // Offline: the token is gone from this browser and expires on its own.
            }
        }

        window.location.href = "login.html?signedout=1";
    }

    // The server refused the token (expired, signed out elsewhere, or reset): sign in again.
    // BUG-015: signing in again leads back to this page and section; login.html only follows a
    // plain page of this site (anything else goes to the home page).
    function sessionEnded() {
        forget();
        const page = location.pathname.replace(/^\//, "") + location.hash;
        const next = /^[A-Za-z0-9_-]+\.html(?:#[A-Za-z0-9_-]+)?$/.test(page)
            ? "&next=" + encodeURIComponent(page)
            : "";
        window.location.href = "login.html?session=expired" + next;
    }

    window.CopyMyLifeSession = {
        signOut: signOut,
        sessionEnded: sessionEnded
    };
})();
