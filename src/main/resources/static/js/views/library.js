import { state } from "../app.js";
import { mediaImg, myCatalog } from "../custom.js";
import { h, icon, titleCase } from "../ui.js";
import { showExercise } from "./session.js";

const MUSCLES = ["ALL", "CHEST", "BACK", "SHOULDERS", "BICEPS", "TRICEPS", "QUADS", "HAMSTRINGS", "GLUTES", "CALVES", "CORE", "CARDIO"];

export async function libraryView() {
  let cat = await myCatalog();
  const mine = new Set(state.profile?.equipment || []);
  const hasProfile = !!state.profile?.onboarded;
  let muscle = "ALL";
  let query = "";
  let onlyMine = hasProfile;
  let onlyEdited = false;

  const grid = h("div", { class: "lib-grid" });
  const count = h("span", { class: "small muted" });
  const available = (ex) => ex.requires.some((set) => set.every((id) => mine.has(id)));

  async function refresh() {
    cat = await myCatalog();
    paint();
  }

  function paint() {
    const q = query.trim().toLowerCase();
    const list = cat.exercises.filter((ex) =>
      (muscle === "ALL" || ex.primary.includes(muscle) || ex.secondary.includes(muscle))
      && (!q || ex.name.toLowerCase().includes(q) || ex.base.name.toLowerCase().includes(q))
      && (!onlyMine || available(ex))
      && (!onlyEdited || ex.edited));
    count.textContent = `${list.length} exercise${list.length === 1 ? "" : "s"}`;
    grid.replaceChildren(...list.map((ex) => h("button", { class: `ex-card ${hasProfile && !available(ex) ? "unavailable" : ""}`,
      onclick: () => showExercise(ex, refresh) },
    h("div", { class: "flip" },
      mediaImg(ex.media[0], { alt: "", loading: "lazy", decoding: "async", width: 560, height: 420 }),
      ex.media[1] ? mediaImg(ex.media[1], { alt: "", loading: "lazy", decoding: "async", width: 560, height: 420 }) : null,
      ex.edited ? h("span", { class: "pill accent ex-badge" }, icon("edit"), "Yours") : null),
    h("div", { class: "b" },
      h("div", { class: "n" }, ex.name),
      h("div", { class: "m" }, ex.primary.map(titleCase).join(", "), hasProfile && !available(ex) ? " · needs other equipment" : "")))));
    if (!list.length) {
      grid.append(h("p", { class: "muted" }, onlyEdited
        ? "You haven't edited any exercises yet. Open one and press Edit."
        : "Nothing matches. Try another muscle or clear the search."));
    }
  }

  const search = h("input", { class: "input", type: "search", placeholder: "Search exercises", "aria-label": "Search exercises",
    oninput: () => { query = search.value; paint(); } });
  const muscleSel = h("select", { class: "input", style: { maxWidth: "200px" }, "aria-label": "Muscle", onchange: () => { muscle = muscleSel.value; paint(); } },
    MUSCLES.map((m) => h("option", { value: m }, m === "ALL" ? "All muscles" : titleCase(m))));
  const toggle = hasProfile ? h("button", { class: "chip", "aria-pressed": String(onlyMine), onclick: () => {
    onlyMine = !onlyMine;
    toggle.setAttribute("aria-pressed", String(onlyMine));
    paint();
  } }, "Only my equipment") : null;
  const editedToggle = h("button", { class: "chip", "aria-pressed": "false", onclick: () => {
    onlyEdited = !onlyEdited;
    editedToggle.setAttribute("aria-pressed", String(onlyEdited));
    paint();
  } }, "Edited by me");

  paint();
  return h("main", { class: "page" }, h("div", { class: "wrap" },
    h("span", { class: "eyebrow" }, "Exercise library"),
    h("h1", { class: "h1", style: { margin: "12px 0 8px" } }, "Every move, ", h("em", null, "explained.")),
    h("p", { class: "muted", style: { margin: "0 0 28px" } }, "Start and finish photos, step-by-step instructions, do's and don'ts. Open any exercise and press Edit to rename it, rewrite the instructions, add your own photos, notes and numbers."),
    h("div", { class: "lib-tools" }, h("div", { style: { position: "relative", flex: "1", maxWidth: "320px" } }, search), muscleSel, toggle, editedToggle, h("span", { style: { flex: 1 } }), count),
    grid,
    h("p", { class: "tiny faint", style: { marginTop: "32px" } }, "Photos and base instructions from the public-domain free-exercise-db project; cues and mistakes written for GymGuide. Your edits and photos are private and encrypted.")));
}
