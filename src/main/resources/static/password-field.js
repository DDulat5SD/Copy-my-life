// Password field helpers shared by Sign Up (signin.html) and Reset Password
// (reset-password.html): the four rules the server checks (PasswordRules.java), the strength
// bar with its rule list, and the eye button that shows or hides what was typed.
(function () {

  const EYE_CLOSED = `
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
          <path d="M2 2l20 20"/>
          <path d="M9.9 5.1A9.7 9.7 0 0 1 12 5c5 0 9 4.5 10 7-0.4 1-1.1 2.2-2.1 3.3M6.7 6.7C4.7 8.1 3.3 10 2 12c1 2.5 5 7 10 7 1.5 0 2.9-.4 4.1-1"/>
          <path d="M9.5 9.6a3 3 0 0 0 4.2 4.2"/>
        </svg>
      `;

  const EYE_OPEN = `
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
          <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/>
          <circle cx="12" cy="12" r="3"/>
        </svg>
      `;

  // The server's message when a password misses one of the rules.
  const RULES_MESSAGE = "Your password must meet all 4 requirements.";

  function rules(value) {
    return {
      length: value.length >= 8,
      letter: /\p{L}/u.test(value),
      number: /[0-9]/.test(value),
      special: /[!#$%^&*_]/.test(value)
    };
  }

  // The eye button: an open eye while the password is shown, a crossed-out one while hidden.
  function toggle(input, button) {
    button.addEventListener("click", function () {
      const show = input.type === "password";
      input.type = show ? "text" : "password";
      button.innerHTML = show ? EYE_OPEN : EYE_CLOSED;
      button.setAttribute("aria-pressed", String(show));
    });
  }

  // The strength bar and rule list, placed right after `after`. update() redraws them for what
  // is typed now and says whether all four rules are met.
  function strengthMeter(input, after) {
    const strength = document.createElement("div");
    strength.className = "signup-strength";

    strength.innerHTML = `
        <div class="signup-strength-track">
            <div class="signup-strength-fill"></div>
        </div>
        <div class="signup-strength-rules">
            <span data-rule="length">At least 8 characters</span>
            <span data-rule="letter">Contains a letter</span>
            <span data-rule="number">Contains a number</span>
            <span data-rule="special">Contains !#$%^&*_</span>
        </div>
    `;

    after.insertAdjacentElement("afterend", strength);

    const fill = strength.querySelector(".signup-strength-fill");

    function update() {
      const met = rules(input.value);
      const passed = Object.values(met).filter(Boolean).length;

      fill.style.width = (passed * 25) + "%";
      fill.style.background =
          passed === 4 ? "#16a34a" :
              passed >= 2 ? "#6366f1" : "#ef4444";

      Object.entries(met).forEach(([rule, valid]) => {
        strength.querySelector(`[data-rule="${rule}"]`).classList.toggle("passed", valid);
      });

      return passed === 4;
    }

    update();
    return {element: strength, update};
  }

  window.CopyMyLifePassword = {rules, toggle, strengthMeter, RULES_MESSAGE};
})();
