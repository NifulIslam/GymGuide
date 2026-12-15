import { api, session } from "../api.js";
import { go, loadProfile, refreshNav, state } from "../app.js";
import { busy, field, formError, h, icon, toast } from "../ui.js";

const EMAIL_NOTICE = "Email-based recovery is coming in a later update. For now your account is protected by a security question and a one-time recovery code. If you lose your password and both of those, you'll need to create a new account.";

function shell(...children) {
  return h("main", { class: "auth" }, h("div", { class: "card solid auth-card stack", style: { "--gap": "18px" } }, ...children));
}

function input(props) {
  return h("input", { class: "input", ...props });
}

function passwordScore(pw, username) {
  if (!pw) return 0;
  let s = 0;
  if (pw.length >= 10) s++;
  if (pw.length >= 14) s++;
  if (/[a-z]/i.test(pw) && /\d/.test(pw)) s++;
  if (/[^a-z0-9]/i.test(pw) || /[A-Z]/.test(pw) && /[a-z]/.test(pw)) s++;
  if (pw.length < 10 || (username && pw.toLowerCase().includes(username.toLowerCase()))) s = Math.min(s, 1);
  return s;
}

function passwordInput(id, usernameInput, autocomplete = "new-password") {
  const meter = h("div", { class: "strength", "data-score": "0" }, h("i"), h("i"), h("i"), h("i"));
  const pw = input({ id, type: "password", autocomplete, required: true, minLength: 10, maxLength: 128 });
  const toggle = h("button", { type: "button", class: "btn quiet sm", style: { position: "absolute", right: "6px", top: "7px" }, onclick: () => {
    pw.type = pw.type === "password" ? "text" : "password";
    toggle.textContent = pw.type === "password" ? "Show" : "Hide";
  } }, "Show");
  pw.addEventListener("input", () => { meter.dataset.score = passwordScore(pw.value, usernameInput?.value); });
  return { pw, node: h("div", { class: "stack", style: { "--gap": "8px" } }, h("div", { style: { position: "relative" } }, pw, toggle), meter) };
}

function finishAuth(auth) {
  session.save(auth);
  state.profile = null;
  refreshNav();
}

// ------------------------------------------------------------------ sign in

export function loginView() {
  const errorSlot = h("div");
  const user = input({ autocomplete: "username", required: true, maxLength: 64, autocapitalize: "none", spellcheck: false });
  const pw = input({ type: "password", autocomplete: "current-password", required: true, maxLength: 128 });
  const submit = h("button", { class: "btn block lg", type: "submit" }, "Sign in");

  const form = h("form", { class: "stack", style: { "--gap": "16px" }, onsubmit: (e) => {
    e.preventDefault();
    errorSlot.replaceChildren();
    busy(submit, async () => {
      try {
        const auth = await api("/auth/login", { method: "POST", body: { username: user.value, password: pw.value } });
        finishAuth(auth);
        await loadProfile(true);
        go(auth.onboarded ? "/week" : "/setup");
      } catch (err) {
        errorSlot.replaceChildren(formError(err));
        pw.select();
      }
    });
  } }, errorSlot, field("Username", user), field("Password", pw), submit);

  setTimeout(() => user.focus());
  return shell(
    h("div", null, h("h1", { class: "h2" }, "Welcome back"), h("p", { class: "muted", style: { margin: 0 } }, "Sign in to pick up where you left off.")),
    form,
    h("div", { class: "auth-foot" }, h("a", { class: "link", href: "#/recover" }, "Forgot password?"), " · ",
      "New here? ", h("a", { class: "link", href: "#/signup" }, "Create an account")));
}

// ------------------------------------------------------------------ sign up

export async function signupView() {
  const questions = await api("/auth/questions");
  const errorSlot = h("div");
  const user = input({ autocomplete: "username", required: true, minLength: 3, maxLength: 32, autocapitalize: "none", spellcheck: false, pattern: "[A-Za-z0-9._\\-]{3,32}" });
  const { pw, node: pwNode } = passwordInput("su-pw", user);
  const question = h("select", { class: "input", required: true }, questions.map((q) => h("option", { value: q.id }, q.text)));
  const answer = input({ required: true, minLength: 2, maxLength: 100, autocomplete: "off" });
  const submit = h("button", { class: "btn accent block lg", type: "submit" }, "Create account", icon("arrowRight"));

  const card = h("div", { class: "card solid auth-card stack", style: { "--gap": "18px" } });
  const form = h("form", { class: "stack", style: { "--gap": "16px" }, onsubmit: (e) => {
    e.preventDefault();
    errorSlot.replaceChildren();
    busy(submit, async () => {
      try {
        const auth = await api("/auth/register", { method: "POST", body: {
          username: user.value, password: pw.value, securityQuestion: question.value, securityAnswer: answer.value,
        } });
        finishAuth(auth);
        card.replaceChildren(...recoveryCodeStep(auth.recoveryCode, "Account created", () => go("/setup")));
      } catch (err) {
        errorSlot.replaceChildren(formError(err));
      }
    });
  } },
  errorSlot,
  field("Username", user, { hint: "3–32 characters: letters, numbers, dot, dash or underscore. This is how you sign in." }),
  h("div", { class: "field" }, h("label", { for: "su-pw" }, "Password"), pwNode, h("div", { class: "hint" }, "At least 10 characters with a letter and a number. A short phrase works well.")),
  field("Security question", question),
  field("Your answer", answer, { hint: "Not case-sensitive. Pick something only you would know." }),
  submit);

  card.append(
    h("div", null, h("h1", { class: "h2" }, "Create your account"), h("p", { class: "muted", style: { margin: 0 } }, "No email needed — just a username only you use.")),
    form,
    h("div", { class: "notice" }, icon("info"), EMAIL_NOTICE),
    h("div", { class: "auth-foot" }, "Already have an account? ", h("a", { class: "link", href: "#/login" }, "Sign in")));
  setTimeout(() => user.focus());
  return h("main", { class: "auth" }, card);
}

/** Shows a recovery code once, and makes the user confirm they saved it. */
export function recoveryCodeStep(code, heading, onContinue) {
  const cont = h("button", { class: "btn accent block lg", disabled: true, onclick: onContinue }, "Continue", icon("arrowRight"));
  const box = h("input", { type: "checkbox", onchange: () => { cont.disabled = !box.checked; } });
  return [
    h("div", null,
      h("span", { class: "pill good" }, icon("check"), heading),
      h("h1", { class: "h2", style: { marginTop: "14px" } }, "Save your recovery code"),
      h("p", { class: "muted", style: { margin: 0 } }, "This is the only time it will be shown. It lets you reset your password if you forget it and your security answer.")),
    h("div", { class: "code-box" }, code),
    h("div", { class: "row" },
      h("button", { class: "btn ghost", onclick: async () => {
        try {
          await navigator.clipboard.writeText(code);
          toast("Copied to clipboard");
        } catch {
          toast("Select the code and copy it manually", "error");
        }
      } }, icon("copy"), "Copy code"),
      h("button", { class: "btn ghost", onclick: () => {
        const blob = new Blob([`GymGuide recovery code\nUsername: ${session.read()?.username || ""}\nCode: ${code}\n`], { type: "text/plain" });
        const a = h("a", { href: URL.createObjectURL(blob), download: "gymguide-recovery-code.txt" });
        a.click();
        setTimeout(() => URL.revokeObjectURL(a.href), 1000);
      } }, "Download")),
    h("label", { class: "check" }, box, h("span", null, "I've stored this code somewhere safe, like a password manager.")),
    cont,
  ];
}

// ------------------------------------------------------------------ recovery

export function recoverView() {
  const card = h("div", { class: "card solid auth-card stack", style: { "--gap": "18px" } });
  const errorSlot = h("div");
  const user = input({ autocomplete: "username", required: true, maxLength: 64, autocapitalize: "none", spellcheck: false });
  const next = h("button", { class: "btn block lg", type: "submit" }, "Continue");

  const stepOne = h("form", { class: "stack", style: { "--gap": "16px" }, onsubmit: (e) => {
    e.preventDefault();
    errorSlot.replaceChildren();
    busy(next, async () => {
      try {
        const { question } = await api("/auth/recovery/question", { method: "POST", body: { username: user.value } });
        showStepTwo(user.value, question);
      } catch (err) {
        errorSlot.replaceChildren(formError(err));
      }
    });
  } }, errorSlot, field("Username", user), next);

  function showStepTwo(username, question) {
    let mode = "answer";
    const err = h("div");
    const answer = input({ autocomplete: "off", maxLength: 100 });
    const code = input({ autocomplete: "off", maxLength: 40, placeholder: "XXXX-XXXX-XXXX-XXXX", autocapitalize: "characters", spellcheck: false });
    const answerField = field(question, answer);
    const codeField = field("Recovery code", code, { hint: "Dashes and capitals don't matter." });
    codeField.classList.add("hide");
    const { pw, node: pwNode } = passwordInput("rc-pw", { value: username });
    const seg = (key, label) => h("button", { type: "button", "aria-pressed": String(mode === key), onclick: (e) => {
      mode = key;
      for (const b of e.currentTarget.parentElement.children) b.setAttribute("aria-pressed", String(b === e.currentTarget));
      answerField.classList.toggle("hide", mode !== "answer");
      codeField.classList.toggle("hide", mode !== "code");
    } }, label);
    const submit = h("button", { class: "btn accent block lg", type: "submit" }, "Reset password");
    const form = h("form", { class: "stack", style: { "--gap": "16px" }, onsubmit: (e) => {
      e.preventDefault();
      err.replaceChildren();
      busy(submit, async () => {
        try {
          const auth = await api("/auth/recovery/reset", { method: "POST", body: {
            username, newPassword: pw.value,
            securityAnswer: mode === "answer" ? answer.value : null,
            recoveryCode: mode === "code" ? code.value : null,
          } });
          finishAuth(auth);
          await loadProfile(true);
          const target = auth.onboarded ? "/week" : "/setup";
          if (auth.recoveryCode) {
            card.replaceChildren(...recoveryCodeStep(auth.recoveryCode, "Password reset", () => go(target)));
          } else {
            toast("Password updated. You're signed in.");
            go(target);
          }
        } catch (ex) {
          err.replaceChildren(formError(ex));
        }
      });
    } },
    err,
    h("div", { class: "segmented" }, seg("answer", "Security answer"), seg("code", "Recovery code")),
    answerField, codeField,
    h("div", { class: "field" }, h("label", { for: "rc-pw" }, "New password"), pwNode),
    submit);

    card.replaceChildren(
      h("div", null, h("h1", { class: "h2" }, "Prove it's you"), h("p", { class: "muted", style: { margin: 0 } }, "Answer your security question or use your recovery code. Resetting signs you out everywhere else.")),
      form,
      h("div", { class: "notice warn" }, icon("lock"), "For your security, attempts are limited. Too many wrong tries locks recovery for this account for up to an hour."),
      h("div", { class: "auth-foot" }, h("a", { class: "link", href: "#/login" }, "Back to sign in")));
    answer.focus();
  }

  card.append(
    h("div", null, h("h1", { class: "h2" }, "Reset your password"), h("p", { class: "muted", style: { margin: 0 } }, "Start with your username.")),
    stepOne,
    h("div", { class: "notice" }, icon("info"), EMAIL_NOTICE),
    h("div", { class: "auth-foot" }, h("a", { class: "link", href: "#/login" }, "Back to sign in")));
  setTimeout(() => user.focus());
  return h("main", { class: "auth" }, card);
}
