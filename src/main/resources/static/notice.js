// QA2-008: the site's replacement for the browser's native alert(). One accessible dialog with an
// OK button: role="alertdialog", labelled and described, and handled by dialogs.js like every other
// dialog (focus moves in and Tab stays inside, Escape presses OK, focus goes back to what was
// focused before). Several messages in a row are shown one after the other. The text is always set
// as text, never as HTML.
//
//   CopyMyLifeNotice.show("Failed to load saved routines");
//   CopyMyLifeNotice.show("Choose a smaller image.", {title: "Image too large"});
//
// show() returns a promise that resolves when the dialog is closed. cmlNotice is the short name.
(function () {
  "use strict";

  const queue = [];
  let dialog = null;
  let current = null;

  function build() {
    const overlay = document.createElement("div");
    overlay.className = "cml-notice";
    overlay.hidden = true;
    overlay.setAttribute("role", "alertdialog");
    overlay.setAttribute("aria-modal", "true");
    overlay.setAttribute("aria-labelledby", "cmlNoticeTitle");
    overlay.setAttribute("aria-describedby", "cmlNoticeText");
    overlay.setAttribute("data-dialog", "");

    const box = document.createElement("div");
    box.className = "cml-notice__box";

    const icon = document.createElement("div");
    icon.className = "cml-notice__icon";
    icon.setAttribute("aria-hidden", "true");
    icon.textContent = "!";

    const title = document.createElement("h2");
    title.id = "cmlNoticeTitle";
    title.className = "cml-notice__title";

    const text = document.createElement("p");
    text.id = "cmlNoticeText";
    text.className = "cml-notice__text";

    const ok = document.createElement("button");
    ok.type = "button";
    ok.className = "cml-notice__ok";
    ok.setAttribute("data-dialog-close", "");
    ok.textContent = "OK";
    ok.addEventListener("click", close);

    box.append(icon, title, text, ok);
    overlay.appendChild(box);

    // A click on the dark area closes it too (the box itself does not).
    overlay.addEventListener("mousedown", function (event) {
      if (event.target === overlay) {
        close();
      }
    });

    document.body.appendChild(overlay);
    return overlay;
  }

  function close() {
    if (!current) {
      return;
    }
    const done = current.resolve;
    current = null;
    dialog.hidden = true;
    done();
    next();
  }

  function next() {
    if (current || queue.length === 0) {
      return;
    }
    if (!dialog) {
      dialog = build();
    }
    current = queue.shift();
    dialog.querySelector(".cml-notice__title").textContent = current.title;
    dialog.querySelector(".cml-notice__text").textContent = current.message;
    dialog.hidden = false;
  }

  function show(message, options) {
    const settings = options || {};
    return new Promise(function (resolve) {
      queue.push({
        message: message === undefined || message === null ? "" : String(message),
        title: settings.title ? String(settings.title) : "Notice",
        resolve: resolve
      });
      if (document.body) {
        next();
      } else {
        document.addEventListener("DOMContentLoaded", next, {once: true});
      }
    });
  }

  window.CopyMyLifeNotice = Object.freeze({show: show});
  window.cmlNotice = show;
})();
