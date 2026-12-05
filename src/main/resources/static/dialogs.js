// UX-05: keyboard and screen-reader behaviour for the site's modal dialogs. A dialog is an element
// with data-dialog (and role="dialog", aria-modal and a label in its markup); its own scripts still
// open and close it. While one is shown: focus moves into it, Tab stays inside it, and Escape
// presses its own close control ([data-dialog-close]); when it closes, focus goes back to the
// element that opened it. Dialogs without data-dialog are left to their own scripts.
(function () {
  "use strict";

  const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), '
      + 'select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';
  const openers = new WeakMap();
  let shown = new Set();

  function visible(element) {
    if (!element.isConnected || element.hidden) return false;
    const style = getComputedStyle(element);
    if (style.display === "none" || style.visibility === "hidden" || Number(style.opacity) === 0) return false;
    const box = element.getBoundingClientRect();
    return box.width > 0 && box.height > 0;
  }

  function focusables(dialog) {
    return [...dialog.querySelectorAll(FOCUSABLE)].filter(visible);
  }

  function topmost() {
    const open = [...document.querySelectorAll("[data-dialog]")].filter(visible);
    return open[open.length - 1] || null;
  }

  function opened(dialog) {
    openers.set(dialog, document.activeElement);
    // A field to fill in first; otherwise the first button (not the close cross).
    const items = focusables(dialog);
    const field = items.find(item => item.matches("input, select, textarea"))
        || items.find(item => !item.matches("[data-dialog-close]"))
        || items[0];
    if (field) {
      field.focus({preventScroll: true});
    } else {
      dialog.setAttribute("tabindex", "-1");
      dialog.focus({preventScroll: true});
    }
  }

  function closed(dialog) {
    const opener = openers.get(dialog);
    openers.delete(dialog);
    if (opener && opener.isConnected && typeof opener.focus === "function"
        && (!document.activeElement || document.activeElement === document.body || dialog.contains(document.activeElement))) {
      opener.focus({preventScroll: true});
    }
  }

  function check() {
    const now = new Set([...document.querySelectorAll("[data-dialog]")].filter(visible));
    now.forEach(dialog => {
      if (!shown.has(dialog)) opened(dialog);
    });
    shown.forEach(dialog => {
      if (!now.has(dialog)) closed(dialog);
    });
    shown = now;
  }

  let scheduled = false;
  new MutationObserver(function () {
    if (scheduled) return;
    scheduled = true;
    requestAnimationFrame(function () {
      scheduled = false;
      check();
    });
  }).observe(document.documentElement, {
    subtree: true,
    childList: true,
    attributes: true,
    attributeFilter: ["class", "style", "hidden", "open"]
  });

  document.addEventListener("keydown", function (event) {
    const dialog = topmost();
    if (!dialog) return;

    if (event.key === "Escape") {
      const close = dialog.querySelector("[data-dialog-close]");
      if (close && visible(close)) {
        event.preventDefault();
        close.click();
      }
      return;
    }

    if (event.key === "Tab") {
      const items = focusables(dialog);
      if (items.length === 0) {
        event.preventDefault();
        return;
      }
      const first = items[0];
      const last = items[items.length - 1];
      if (!dialog.contains(document.activeElement)) {
        event.preventDefault();
        first.focus();
      } else if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }
  });
})();
