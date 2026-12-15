import { api, catalog, session } from "../api.js";
import { loadProfile, signOut, state } from "../app.js";
import { DAY_KEYS, SHORT_DAYS, busy, confirmDialog, field, formError, h, icon, modal, titleCase, toast } from "../ui.js";
import { recoveryCodeStep } from "./auth.js";
import { GOALS } from "./setup.js";

const goalName = (g) => GOALS.find((x) => x[0] === g)?.[1] || "—";

function section(id, title, sub, ...body) {
  return h("section", { id, class: "card stack", style: { "--gap": "18px" } },
    h("div", null, h("h2", { class: "h3", style: { fontSize: "19px" } }, title), sub ? h("p", { class: "muted small", style: { margin: "4px 0 0" } }, sub) : null),
    ...body);
}

function pwInput(autocomplete) {
  return h("input", { class: "input", type: "password", autocomplete, maxLength: 128, required: true });
}

export async function settingsView() {
  const [profile, account, questions, cat] = await Promise.all([loadProfile(true), api("/account"), api("/auth/questions"), catalog()]);

  // ---------------------------------------------------------- profile summary
  const facts = [
    ["Name", profile.displayName || "—"],
    ["Height", profile.heightCm ? `${profile.heightCm} cm` : "—"],
    ["Weight", profile.weightKg ? `${profile.weightKg} kg` : "—"],
    ["Age", profile.age ?? "—"],
    ["BMI", profile.bmi ?? "—"],
    ["Experience", profile.experience ? titleCase(profile.experience) : "—"],
    ["Main goal", goalName(profile.primaryGoal)],
    ["Second goal", profile.secondaryGoal ? goalName(profile.secondaryGoal) : "None"],
  ];
  const days = DAY_KEYS.map((k, i) => profile.schedule?.[k] ? `${SHORT_DAYS[i]} ${profile.schedule[k]}m` : null).filter(Boolean);
  const profileCard = section("profile", "Training profile", "Changing anything here rebuilds this week's plan. Logged history is kept.",
    h("div", { class: "stats facts" },
      facts.map(([k, v]) => h("div", { class: "stat" }, h("span", null, k), h("div", { style: { fontWeight: 600, fontSize: "16px", marginTop: "4px" } }, String(v))))),
    h("div", { class: "row wrapable" },
      h("span", { class: "pill" }, icon("calendar"), days.join(" · ") || "No days"),
      h("span", { class: "pill" }, icon("dumbbell"), `${profile.equipment?.length || 0} of ${cat.equipment.length} equipment`),
      h("span", { class: "pill" }, icon("clock"), profile.timezone || "UTC")),
    h("div", null, h("a", { class: "btn", href: "#/setup" }, icon("edit"), profile.onboarded ? "Edit profile & plan" : "Finish setup")));

  // ---------------------------------------------------------- password
  const pwErr = h("div");
  const cur = pwInput("current-password");
  const nw = pwInput("new-password");
  const pwBtn = h("button", { class: "btn", type: "submit" }, "Update password");
  const pwForm = h("form", { class: "stack", style: { "--gap": "14px" }, onsubmit: (e) => {
    e.preventDefault();
    pwErr.replaceChildren();
    busy(pwBtn, async () => {
      try {
        const auth = await api("/account/password", { method: "PUT", body: { currentPassword: cur.value, newPassword: nw.value } });
        session.save(auth);
        cur.value = nw.value = "";
        toast("Password updated. Other devices were signed out.");
      } catch (err) { pwErr.replaceChildren(formError(err)); }
    });
  } }, pwErr, h("div", { class: "form-grid" }, field("Current password", cur), field("New password", nw, { hint: "10+ characters with a letter and a number." })), h("div", null, pwBtn));

  // ---------------------------------------------------------- security question
  const sqErr = h("div");
  const q = h("select", { class: "input" }, questions.map((x) => h("option", { value: x.id }, x.text)));
  q.value = account.securityQuestion;
  const ans = h("input", { class: "input", maxLength: 100, minLength: 2, required: true, autocomplete: "off" });
  const sqPw = pwInput("current-password");
  const sqBtn = h("button", { class: "btn", type: "submit" }, "Save security question");
  const sqForm = h("form", { class: "stack", style: { "--gap": "14px" }, onsubmit: (e) => {
    e.preventDefault();
    sqErr.replaceChildren();
    busy(sqBtn, async () => {
      try {
        await api("/account/security", { method: "PUT", body: { currentPassword: sqPw.value, question: q.value, answer: ans.value } });
        ans.value = sqPw.value = "";
        toast("Security question updated");
      } catch (err) { sqErr.replaceChildren(formError(err)); }
    });
  } }, sqErr, field("Question", q), h("div", { class: "form-grid" }, field("New answer", ans), field("Current password", sqPw)), h("div", null, sqBtn));

  // ---------------------------------------------------------- recovery code
  const rcBtn = h("button", { class: "btn ghost", onclick: () => {
    const err = h("div");
    const p = pwInput("current-password");
    const go = h("button", { class: "btn block", type: "submit" }, "Generate new code");
    const body = h("div");
    let close;
    const form = h("form", { class: "stack", onsubmit: (e) => {
      e.preventDefault();
      busy(go, async () => {
        try {
          const { recoveryCode } = await api("/account/recovery-code", { method: "POST", body: { currentPassword: p.value } });
          body.replaceChildren(h("div", { class: "stack" }, ...recoveryCodeStep(recoveryCode, "New code created", () => close())));
        } catch (ex) { err.replaceChildren(formError(ex)); }
      });
    } }, h("p", { class: "muted", style: { margin: 0 } }, "Your old recovery code will stop working immediately."), err, field("Current password", p), go);
    body.append(form);
    close = modal("New recovery code", body);
    p.focus();
  } }, icon("key"), "Generate a new recovery code");

  // ---------------------------------------------------------- sessions & deletion
  const allOut = h("button", { class: "btn ghost", onclick: async () => {
    if (!await confirmDialog("Sign out everywhere?", "Every device, including this one, will need to sign in again.", { confirm: "Sign out everywhere" })) return;
    await busy(allOut, async () => {
      try {
        await api("/account/logout-all", { method: "POST" });
        signOut();
      } catch (e) { toast(e.message, "error"); }
    });
  } }, icon("shield"), "Sign out of all devices");

  const del = h("button", { class: "btn danger", onclick: () => {
    const err = h("div");
    const p = pwInput("current-password");
    const confirmBox = h("input", { class: "input", placeholder: account.username, autocomplete: "off", spellcheck: false });
    const go = h("button", { class: "btn danger block", type: "submit" }, "Delete my account forever");
    const close = modal("Delete account", h("form", { class: "stack", onsubmit: (e) => {
      e.preventDefault();
      if (confirmBox.value.trim().toLowerCase() !== account.username) {
        err.replaceChildren(formError({ message: "Type your username exactly to confirm." }));
        return;
      }
      busy(go, async () => {
        try {
          await api("/account/delete", { method: "POST", body: { currentPassword: p.value } });
          close();
          toast("Your account and all its data were deleted");
          signOut();
        } catch (ex) { err.replaceChildren(formError(ex)); }
      });
    } },
    h("p", { class: "muted", style: { margin: 0 } }, "This permanently removes your profile, plans, progress and logged sets. It can't be undone."),
    err, field(`Type “${account.username}” to confirm`, confirmBox), field("Current password", p), go));
    confirmBox.focus();
  } }, icon("trash"), "Delete account");

  const since = new Date(account.createdAt).toLocaleDateString(undefined, { day: "numeric", month: "long", year: "numeric" });

  return h("main", { class: "page" }, h("div", { class: "wrap" },
    h("span", { class: "eyebrow" }, `Signed in as ${account.username}`),
    h("h1", { class: "h1", style: { margin: "12px 0 32px" } }, "Settings"),
    h("div", { class: "settings" },
      h("nav", { class: "side-nav", "aria-label": "Settings sections" },
        h("a", { href: "#/settings", onclick: (e) => { e.preventDefault(); document.getElementById("profile").scrollIntoView({ behavior: "smooth" }); } }, "Training profile"),
        h("a", { href: "#/settings", onclick: (e) => { e.preventDefault(); document.getElementById("security").scrollIntoView({ behavior: "smooth" }); } }, "Password & recovery"),
        h("a", { href: "#/settings", onclick: (e) => { e.preventDefault(); document.getElementById("sessions").scrollIntoView({ behavior: "smooth" }); } }, "Sessions"),
        h("a", { href: "#/settings", onclick: (e) => { e.preventDefault(); document.getElementById("danger").scrollIntoView({ behavior: "smooth" }); } }, "Delete account")),
      h("div", { class: "stack", style: { "--gap": "20px" } },
        profileCard,
        section("security", "Password & recovery", "Changing your password signs out every other device.",
          pwForm, h("hr", { class: "divider" }), sqForm, h("hr", { class: "divider" }),
          h("div", { class: "spread", style: { flexWrap: "wrap" } },
            h("div", null, h("div", { style: { fontWeight: 600 } }, "Recovery code"), h("div", { class: "small muted" }, "Lost it? Make a new one — the old one stops working.")), rcBtn),
          h("div", { class: "notice" }, icon("info"), "Email-based password recovery is coming in a later update. Until then, keep your recovery code somewhere safe.")),
        section("sessions", "Sessions", `Account created ${since}.`,
          h("div", { class: "row wrapable" }, h("button", { class: "btn ghost", onclick: () => signOut() }, icon("logout"), "Sign out"), allOut)),
        section("danger", "Delete account", "Remove everything GymGuide stores about you.", h("div", null, del))))));
}
