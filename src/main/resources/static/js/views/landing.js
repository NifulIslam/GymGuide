import { session } from "../api.js";
import { h, icon } from "../ui.js";

function showcase() {
  return h("div", { class: "showcase", "aria-hidden": "true" },
    h("div", { class: "card solid sc-main" },
      h("div", { class: "media flip" },
        h("img", { src: "/media/ex/bb_bench-0.jpg", alt: "", width: 560, height: 420, fetchpriority: "high" }),
        h("img", { src: "/media/ex/bb_bench-1.jpg", alt: "", width: 560, height: 420 }),
        h("div", { class: "flip-label" }, h("span", { class: "pill" }, "Start → finish"))),
      h("div", { style: { padding: "16px 4px 2px" } },
        h("div", { class: "spread" },
          h("div", null,
            h("div", { class: "h3" }, "Barbell bench press"),
            h("div", { class: "small muted" }, "Chest · triceps · front delts")),
          h("span", { class: "pill accent" }, "Exercise 1 of 6")),
        h("div", { class: "rx", style: { margin: "14px 0 0" } },
          h("div", null, h("b", null, "4"), h("span", null, "sets")),
          h("div", null, h("b", null, "4–6"), h("span", null, "reps")),
          h("div", null, h("b", null, "62.5"), h("span", null, "kg")),
          h("div", null, h("b", null, "2:30"), h("span", null, "rest"))))),
    h("div", { class: "card solid sc-side" },
      h("div", { class: "tiny muted", style: { fontWeight: 600, marginBottom: "10px" } }, "THIS WEEK"),
      h("div", { class: "week-mini" },
        h("span", { class: "d" }, "M"), h("span", null, "T"), h("span", { class: "m" }, "W"),
        h("span", { class: "t" }, "T"), h("span", null, "F"), h("span", null, "S"), h("span", null, "S")),
      h("div", { class: "small muted", style: { marginTop: "12px" } }, "Missed Wednesday? It waits for you in grey.")),
    h("div", { class: "card solid sc-bottom" },
      h("div", { class: "row", style: { marginBottom: "10px" } },
        h("span", { class: "pill good" }, icon("check"), "Done"),
        h("span", { class: "small muted" }, "Up next")),
      ...[["Lat pulldown", "3 × 8–12"], ["Incline DB press", "3 × 8–12"], ["Cable fly", "3 × 10–15"]].map(([n, m], i) =>
        h("div", { class: "spread small", style: { padding: "7px 0", borderTop: i ? "1px solid var(--line)" : "0" } },
          h("span", { style: { fontWeight: 550 } }, n), h("span", { class: "muted num" }, m)))));
}

const FEATURES = [
  ["target", "Built around your gym", "Tick the machines, racks and dumbbells you actually have. Every exercise in your plan works with that kit — nothing you can't do."],
  ["user", "Fitted to your body", "Height, weight, age, sex, experience and goals shape the sets, reps, rest and a sensible starting load for each lift."],
  ["layers", "Goals you can combine", "Build muscle with a strength bias, lose fat while keeping strength — pick a main goal and an optional second one."],
  ["calendar", "Your days, your hours", "Choose which days you train and how long each session lasts. There's always at least one rest day a week."],
  ["play", "Coached one move at a time", "Clear photos, steps, cues and the mistakes to avoid. Hit Done and the next exercise is ready — you can always see what's coming."],
  ["chart", "Progress that adds up", "Log your sets. Each good week adds a rep, then a set, and the weight moves only after 4 weeks. Missed work stays available to catch up."],
];

export function landingView() {
  const authed = !!session.token;
  const primary = authed
    ? h("a", { class: "btn accent lg", href: "#/week" }, "Open my week", icon("arrowRight"))
    : h("a", { class: "btn accent lg", href: "#/signup" }, "Build my plan — free", icon("arrowRight"));
  const secondary = authed ? null : h("a", { class: "btn ghost lg", href: "#/login" }, "I have an account");

  return h("main", null,
    h("section", { class: "wrap hero" },
      h("div", null,
        h("span", { class: "eyebrow" }, "Personal training, minus the guesswork"),
        h("h1", { class: "display", style: { marginTop: "22px" } }, "Walk in knowing ", h("em", null, "exactly"), " what to do."),
        h("p", { class: "lead" }, "GymGuide turns the equipment in your gym into a week of training that fits your body, your goals and your schedule — then walks you through every exercise, set by set."),
        h("div", { class: "hero-cta" }, primary, secondary),
        h("div", { class: "hero-meta" },
          h("div", null, h("strong", null, "80"), "illustrated exercises"),
          h("div", null, h("strong", null, "28"), "machines & tools"),
          h("div", null, h("strong", null, "2026"), "ACSM-based guidance"))),
      showcase()),

    h("section", { class: "section wrap" },
      h("div", { class: "section-head" },
        h("span", { class: "eyebrow" }, "What you get"),
        h("h2", { class: "h1" }, "A coach in your pocket that ", h("em", null, "knows your gym"), ".")),
      h("div", { class: "grid features" },
        FEATURES.map(([ic, title, text]) => h("div", { class: "card feature" },
          h("div", { class: "ico" }, icon(ic)), h("h3", { class: "h3" }, title), h("p", null, text))))),

    h("section", { class: "section wrap" },
      h("div", { class: "section-head" },
        h("span", { class: "eyebrow" }, "How it works"),
        h("h2", { class: "h1" }, "Three minutes to set up. ", h("em", null, "Then just train.")) ),
      h("div", { class: "grid steps" },
        h("div", { class: "step" }, h("h3", { class: "h3" }, "Tell us about you"), h("p", null, "Body stats, experience, a main goal and an optional second one.")),
        h("div", { class: "step" }, h("h3", { class: "h3" }, "Pick days & equipment"), h("p", null, "Choose your training days, how long each one is, and tap the equipment your gym has.")),
        h("div", { class: "step" }, h("h3", { class: "h3" }, "Press start"), h("p", null, "Follow today's session one exercise at a time. Your plan only changes when you change something.")))),

    h("section", { class: "section wrap" },
      h("div", { class: "grid science" },
        h("div", null,
          h("span", { class: "eyebrow" }, "Grounded in research"),
          h("h2", { class: "h1", style: { marginTop: "14px" } }, "Numbers that come from ", h("em", null, "evidence"), ", not hype."),
          h("p", { class: "lead", style: { marginTop: "20px" } }, "Prescriptions follow the American College of Sports Medicine's 2026 position stand on resistance training, physical-activity guidelines for cardio, and age-adjusted heart-rate zones.")),
        h("ul", null,
          h("li", null, h("strong", null, "≥80%"), h("span", null, "Heavy loads, done early in the session and at least twice a week, build strength best.")),
          h("li", null, h("strong", null, "10–20"), h("span", null, "Hard sets per muscle each week are linked with more muscle growth.")),
          h("li", null, h("strong", null, "1–3 RIR"), h("span", null, "Ending sets a rep or few short of failure gives most of the benefit with less fatigue.")),
          h("li", null, h("strong", null, "150–300"), h("span", null, "Minutes of moderate activity a week — cardio finishers and zone-2 work count toward it.")),
          h("li", null, h("strong", null, "208 − 0.7×age"), h("span", null, "Tanaka's formula estimates your max heart rate for personal cardio zones."))))),

    h("section", { class: "section wrap" },
      h("div", { class: "card dark cta-band" },
        h("h2", { class: "h1" }, "Your next session, ", h("em", { style: { color: "#ffb08f" } }, "already planned"), "."),
        h("p", { class: "muted", style: { margin: "0 auto 28px", maxWidth: "46ch" } }, "No email needed. Pick a username, set a password and save your recovery code."),
        authed ? h("a", { class: "btn accent lg", href: "#/week" }, "Open my week")
          : h("a", { class: "btn accent lg", href: "#/signup" }, "Create my account", icon("arrowRight")))));
}
