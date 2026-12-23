import { api, catalog } from "../api.js";
import { go, state } from "../app.js";
import { DAY_KEYS, SHORT_DAYS, busy, formError, h, icon, showWeight, toast, toKg, unitLabel, weightUnit } from "../ui.js";

export const GOALS = [
  ["STRENGTH", "Get stronger", "Heavy main lifts, low reps and longer rests to move more weight."],
  ["HYPERTROPHY", "Build muscle", "10–20 hard sets per muscle a week in the classic 6–15 rep range."],
  ["FAT_LOSS", "Lose fat", "Keep lifting heavy to hold muscle, plus a cardio finisher each session."],
  ["ENDURANCE", "Build endurance", "Higher reps, short rests and heart-rate-zone conditioning."],
  ["GENERAL", "General fitness", "A balanced mix of strength, muscle and conditioning."],
];
const EXPERIENCE = [
  ["BEGINNER", "Beginner", "New to lifting or under 6 months of consistent training."],
  ["INTERMEDIATE", "Intermediate", "6 months to 2 years. You know the main lifts."],
  ["ADVANCED", "Advanced", "2+ years of structured training and solid technique."],
];
const SPLITS = [
  ["AUTO", "Let GymGuide decide", "Picks the split that trains each muscle about twice a week for your days.", 2],
  ["FULL_BODY", "Full body", "Every session hits everything. Great for 2–3 days.", 2],
  ["UPPER_LOWER", "Upper / Lower", "Alternate upper- and lower-body days.", 2],
  ["PUSH_PULL_LEGS", "Push / Pull / Legs", "Pushing muscles, pulling muscles, then legs.", 3],
  ["MUSCLE_PAIRS", "Two muscle groups a day", "Chest + Triceps, Back + Biceps, Legs + Core, Shoulders + Arms.", 2],
];
const PRESETS = {
  "Full commercial gym": null,
  "Home: dumbbells + bench": ["dumbbells", "bench", "pullup_bar"],
  "Bodyweight only": [],
};
const DURATIONS = [30, 45, 60, 75, 90, 105, 120];

function fmtMinutes(m) {
  const hours = Math.floor(m / 60);
  const mins = m % 60;
  return hours ? `${hours} h${mins ? ` ${mins} min` : ""}` : `${mins} min`;
}

function choiceGrid(items, selected, onPick, { secondary = false, disabledFn } = {}) {
  const grid = h("div", { class: "choices" });
  const paint = () => {
    for (const el of grid.children) el.setAttribute("aria-pressed", String(el.dataset.v === selected()));
  };
  for (const [value, title, text] of items) {
    grid.append(h("button", { type: "button", class: `choice ${secondary ? "secondary" : ""}`, dataset: { v: value },
      disabled: disabledFn ? disabledFn(value) : false,
      onclick: () => { onPick(value); paint(); } },
    h("div", { class: "h3" }, title), h("p", null, text)));
  }
  paint();
  grid.repaint = () => {
    for (const el of grid.children) el.disabled = disabledFn ? disabledFn(el.dataset.v) : false;
    paint();
  };
  return grid;
}

function numberField(label, unit, value, min, max, step, onInput) {
  const el = h("input", { class: "input num", type: "number", inputMode: "decimal", min, max, step, value: value ?? "", required: true,
    oninput: () => onInput(el.value === "" ? null : Number(el.value)) });
  return h("div", { class: "field" }, h("label", null, label), h("div", { class: "input-unit" }, el, h("span", null, unit)));
}

export async function setupView() {
  const cat = await catalog();
  const p = state.profile || {};
  const editing = !!p.onboarded;
  const allEquipment = cat.equipment.map((e) => e.id);
  const model = {
    displayName: p.displayName || "",
    heightCm: p.heightCm ?? null,
    weightKg: p.weightKg ?? null,
    weightUnit: weightUnit(p),
    age: p.age ?? null,
    sex: p.sex || null,
    experience: p.experience || null,
    primaryGoal: p.primaryGoal || null,
    secondaryGoal: p.secondaryGoal || null,
    split: p.split || "AUTO",
    timezone: Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC",
    equipment: new Set(p.equipment?.length || editing ? p.equipment : allEquipment),
    schedule: new Map(Object.entries(p.schedule || { MONDAY: 60, WEDNESDAY: 60, FRIDAY: 60 })),
  };

  const steps = ["About you", "Goals", "Schedule", "Equipment"];
  let current = 0;
  const body = h("div");
  const errorSlot = h("div", { style: { marginBottom: "16px" } });
  const progress = h("div", { class: "progress-steps" });
  const back = h("button", { class: "btn ghost", type: "button", onclick: () => show(current - 1) }, icon("arrowLeft"), "Back");
  const next = h("button", { class: "btn accent lg", type: "button", onclick: () => advance() });

  function validate(i) {
    if (i === 0) {
      if (!model.heightCm || model.heightCm < 120 || model.heightCm > 230) return "Enter a height between 120 and 230 cm.";
      const kg = model.weightKg;
      if (!kg || kg < 35 || kg > 250) return model.weightUnit === "KG" ? "Enter a weight between 35 and 250 kg." : "Enter a weight between 77 and 550 lb.";
      if (!model.age || model.age < 14 || model.age > 90) return "Enter an age between 14 and 90.";
      if (!model.sex) return "Choose an option for sex — it's used to estimate starting weights.";
      if (!model.experience) return "Pick your training experience.";
    }
    if (i === 1 && !model.primaryGoal) return "Pick a main goal.";
    if (i === 2) {
      if (model.schedule.size < 2) return "Pick at least 2 training days.";
      if (model.schedule.size > 6) return "Keep at least one rest day.";
    }
    return null;
  }

  function show(i) {
    current = Math.max(0, Math.min(steps.length - 1, i));
    errorSlot.replaceChildren();
    progress.replaceChildren(...steps.map((s, idx) => h("button", { type: "button",
      class: idx < current ? "done" : idx === current ? "current" : "",
      onclick: () => { if (idx <= current || editing) show(idx); } }, `${idx + 1}. ${s}`)));
    body.replaceChildren([aboutStep, goalStep, scheduleStep, equipmentStep][current]());
    back.style.visibility = current === 0 ? "hidden" : "visible";
    next.replaceChildren(current === steps.length - 1 ? (editing ? "Save & rebuild plan" : "Build my plan") : "Continue", icon(current === steps.length - 1 ? "sparkle" : "arrowRight"));
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function advance() {
    const problem = validate(current);
    if (problem) {
      errorSlot.replaceChildren(formError({ message: problem }));
      return;
    }
    if (current < steps.length - 1) return show(current + 1);
    for (let i = 0; i < steps.length; i++) {
      const pr = validate(i);
      if (pr) {
        show(i);
        errorSlot.replaceChildren(formError({ message: pr }));
        return;
      }
    }
    await busy(next, async () => {
      try {
        state.profile = await api("/profile", { method: "PUT", body: {
          displayName: model.displayName.trim() || null,
          heightCm: model.heightCm, weightKg: model.weightKg, age: model.age, sex: model.sex,
          experience: model.experience, primaryGoal: model.primaryGoal, secondaryGoal: model.secondaryGoal,
          split: model.split, timezone: model.timezone, equipment: [...model.equipment],
          schedule: Object.fromEntries(model.schedule),
          weightUnit: model.weightUnit,
        } });
        toast(editing ? "Saved — your plan has been rebuilt" : "Your plan is ready");
        go("/week");
      } catch (err) {
        errorSlot.replaceChildren(formError(err));
      }
    });
  }


  function aboutStep() {
    const sexChips = h("div", { class: "chips" }, [["MALE", "Male"], ["FEMALE", "Female"], ["OTHER", "Prefer not to say"]].map(([v, l]) =>
      h("button", { type: "button", class: "chip", "aria-pressed": String(model.sex === v), onclick: (e) => {
        model.sex = v;
        for (const c of sexChips.children) c.setAttribute("aria-pressed", String(c === e.currentTarget));
      } }, l)));
    const name = h("input", { class: "input", maxLength: 40, value: model.displayName, autocomplete: "given-name", oninput: () => { model.displayName = name.value; } });
    return h("div", { class: "stack", style: { "--gap": "28px" } },
      h("div", { class: "card stack", style: { "--gap": "18px" } },
        h("div", { class: "field" }, h("label", null, "What should we call you? ", h("span", { class: "faint" }, "(optional)")), name),
        h("div", { class: "form-grid" },
          numberField("Height", "cm", model.heightCm, 120, 230, 0.5, (v) => { model.heightCm = v; }),
          numberField("Weight", unitLabel(model.weightUnit), model.weightKg == null ? null : showWeight(model.weightKg, model.weightUnit),
            model.weightUnit === "KG" ? 35 : 77, model.weightUnit === "KG" ? 250 : 550, 0.1, (v) => { model.weightKg = toKg(v, model.weightUnit); }),
          h("div", { class: "field" }, h("label", null, "Units"),
            h("div", { class: "chips" }, ["LB", "KG"].map((u) => h("button", { type: "button", class: "chip", "aria-pressed": String(model.weightUnit === u),
              onclick: () => { model.weightUnit = u; show(0); } }, u === "LB" ? "Pounds" : "Kilograms")))),
          numberField("Age", "years", model.age, 14, 90, 1, (v) => { model.age = v; }),
          h("div", { class: "field" }, h("label", null, "Sex"), sexChips)),
        h("div", { class: "notice" }, icon("lock"), "Your body stats and name are encrypted before they're stored. They're only used to tailor your training.")),
      h("div", null,
        h("h3", { class: "h3", style: { marginBottom: "12px" } }, "Training experience"),
        choiceGrid(EXPERIENCE, () => model.experience, (v) => { model.experience = v; })));
  }

  function goalStep() {
    let secondary;
    const primary = choiceGrid(GOALS, () => model.primaryGoal, (v) => {
      model.primaryGoal = v;
      if (model.secondaryGoal === v) model.secondaryGoal = null;
      secondary.repaint();
    });
    secondary = choiceGrid([["", "No second goal", "Keep the plan focused on one thing."], ...GOALS],
      () => model.secondaryGoal || "", (v) => { model.secondaryGoal = v || null; },
      { secondary: true, disabledFn: (v) => v !== "" && v === model.primaryGoal });
    return h("div", { class: "stack", style: { "--gap": "32px" } },
      h("div", null, h("h3", { class: "h3" }, "Main goal"), h("p", { class: "muted small", style: { margin: "4px 0 14px" } }, "This sets how every exercise is programmed."), primary),
      h("div", null, h("h3", { class: "h3" }, "Second goal ", h("span", { class: "faint" }, "(optional)")),
        h("p", { class: "muted small", style: { margin: "4px 0 14px" } }, "Blends in on top — e.g. build muscle with a heavy first lift, or lose fat while staying strong."), secondary));
  }

  function scheduleStep() {
    const durations = h("div", { class: "durations" });
    const summary = h("div", { class: "muted small" });
    let splitGrid;
    const days = h("div", { class: "days-grid" });

    const paintDays = () => {
      const full = model.schedule.size >= 6;
      days.replaceChildren(...DAY_KEYS.map((k, i) => {
        const on = model.schedule.has(k);
        return h("button", { type: "button", class: "day-toggle", "aria-pressed": String(on), disabled: !on && full,
          title: !on && full ? "Keep at least one rest day" : "", onclick: () => {
            if (on) model.schedule.delete(k);
            else model.schedule.set(k, 60);
            paintDays();
          } }, h("b", null, SHORT_DAYS[i]), h("small", null, on ? fmtMinutes(model.schedule.get(k)) : "Rest"));
      }));
      const ordered = DAY_KEYS.filter((k) => model.schedule.has(k));
      durations.replaceChildren(...ordered.map((k) => {
        const out = h("output", null, fmtMinutes(model.schedule.get(k)));
        const range = h("input", { type: "range", min: 0, max: DURATIONS.length - 1, step: 1, value: DURATIONS.indexOf(model.schedule.get(k)),
          "aria-label": `${k} session length`, oninput: () => {
            model.schedule.set(k, DURATIONS[Number(range.value)]);
            out.textContent = fmtMinutes(model.schedule.get(k));
            days.querySelectorAll(".day-toggle")[DAY_KEYS.indexOf(k)].querySelector("small").textContent = out.textContent;
            paintSummary();
          } });
        return h("div", { class: "duration-row" }, h("b", { class: "small" }, k[0] + k.slice(1).toLowerCase()), range, out);
      }));
      if (!ordered.length) durations.append(h("p", { class: "muted small" }, "Pick at least two days above."));
      paintSummary();
      splitGrid?.repaint();
    };
    const paintSummary = () => {
      const total = [...model.schedule.values()].reduce((a, b) => a + b, 0);
      const rest = 7 - model.schedule.size;
      summary.textContent = `${model.schedule.size} training days · ${rest} rest day${rest === 1 ? "" : "s"} · ${fmtMinutes(total)} per week`;
    };
    splitGrid = choiceGrid(SPLITS, () => model.split, (v) => { model.split = v; },
      { disabledFn: (v) => (SPLITS.find((s) => s[0] === v)[3] > model.schedule.size) });
    paintDays();

    return h("div", { class: "stack", style: { "--gap": "28px" } },
      h("div", { class: "card stack", style: { "--gap": "18px" } },
        h("div", { class: "spread" }, h("h3", { class: "h3" }, "Which days will you train?"), summary),
        days,
        h("div", { class: "hint" }, "Up to 6 days — at least one day a week is always kept for rest and recovery.")),
      h("div", { class: "card stack", style: { "--gap": "14px" } },
        h("h3", { class: "h3" }, "How long is each session?"),
        h("p", { class: "muted small", style: { margin: 0 } }, "Includes warm-up and cool-down. Longer sessions get more sets, more exercises and extra cardio."),
        durations),
      h("div", null, h("h3", { class: "h3", style: { marginBottom: "12px" } }, "How should days be split?"), splitGrid));
  }

  function equipmentStep() {
    const count = h("span", { class: "pill dark num" });
    const groups = h("div");
    const paintCount = () => { count.textContent = `${model.equipment.size} selected`; };
    const byCat = new Map();
    for (const e of cat.equipment) {
      if (!byCat.has(e.category)) byCat.set(e.category, []);
      byCat.get(e.category).push(e);
    }
    const tiles = [];
    const paint = () => {
      for (const t of tiles) t.setAttribute("aria-pressed", String(model.equipment.has(t.dataset.id)));
      paintCount();
    };
    for (const [category, items] of byCat) {
      const all = h("button", { type: "button", class: "btn quiet sm", onclick: () => {
        const every = items.every((i) => model.equipment.has(i.id));
        for (const i of items) every ? model.equipment.delete(i.id) : model.equipment.add(i.id);
        paint();
      } }, "Toggle all");
      groups.append(h("div", { class: "eq-group" },
        h("h4", null, category, all),
        h("div", { class: "eq-grid" }, items.map((e) => {
          const tile = h("button", { type: "button", class: "eq", dataset: { id: e.id }, onclick: () => {
            model.equipment.has(e.id) ? model.equipment.delete(e.id) : model.equipment.add(e.id);
            paint();
          } }, h("img", { src: e.image, alt: "", loading: "lazy", decoding: "async", width: 420, height: 315 }), h("span", null, e.name));
          tiles.push(tile);
          return tile;
        }))));
    }
    paint();
    return h("div", null,
      h("div", { class: "eq-tools" },
        h("div", { class: "chips" }, Object.entries(PRESETS).map(([label, ids]) =>
          h("button", { type: "button", class: "chip", onclick: () => { model.equipment = new Set(ids ?? allEquipment); paint(); } }, label))),
        count),
      h("div", { class: "notice", style: { marginBottom: "22px" } }, icon("info"), "Tap everything your gym has. Bodyweight moves like push-ups and planks are always available, so even \u201cnone\u201d gives you a full plan."),
      groups);
  }

  show(0);
  return h("main", { class: "page" }, h("div", { class: "wrap wizard" },
    h("span", { class: "eyebrow" }, editing ? "Edit your plan" : "Let's build your plan"),
    h("h1", { class: "h1", style: { marginTop: "12px" } }, editing ? "Change anything, " : "A few questions, ", h("em", null, editing ? "we'll rebuild it." : "then you're set.")),
    progress, errorSlot, body,
    h("div", { class: "wizard-foot" }, back, next)));
}
