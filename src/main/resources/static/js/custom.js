// The signed-in user's own version of each exercise: name, steps, do's, don'ts, notes, photos and numbers.
import { api, catalog, customizations, forgetPhoto, photoUrl, storeCustomization } from "./api.js";
import { busy, confirmDialog, field, h, icon, modal, toast } from "./ui.js";

const LIMITS = { name: 80, steps: 15, step: 300, cues: 12, cue: 200, notes: 1000, photos: 6 };

/** Catalog exercise merged with the user's edits. `media` items are URLs or { photo: id }. */
export function personalize(ex, mine) {
  const photos = (mine?.photos || []).map((id) => ({ photo: id }));
  return {
    ...ex,
    base: ex,
    mine: mine || null,
    name: mine?.name || ex.name,
    steps: mine?.steps ?? ex.steps,
    cues: mine?.cues ?? ex.cues,
    mistakes: mine?.mistakes ?? ex.mistakes,
    notes: mine?.notes || "",
    media: mine?.hideDefaultImages && photos.length ? photos : [...photos, ...ex.images],
    edited: !!mine,
  };
}

/** Catalog where every exercise already includes the user's edits. */
export async function myCatalog() {
  const [cat, mine] = await Promise.all([catalog(), customizations()]);
  const exercises = cat.exercises.map((ex) => personalize(ex, mine.get(ex.id)));
  return { ...cat, exercises, byId: Object.fromEntries(exercises.map((e) => [e.id, e])) };
}

/** <img> for a catalog URL or a private photo (loaded with the session token). */
export function mediaImg(item, props = {}) {
  if (!item) return h("img", { ...props, alt: props.alt ?? "" });
  if (typeof item === "string") return h("img", { ...props, src: item });
  const img = h("img", { ...props, class: `${props.class || ""} own`.trim() });
  photoUrl(item.photo).then((u) => { img.src = u; }).catch(() => img.classList.add("broken"));
  return img;
}


/** Shrinks and re-encodes in the browser: applies EXIF rotation, strips metadata, keeps uploads small. */
async function prepare(file) {
  const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
  const scale = Math.min(1, 1600 / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "#fff";
  ctx.fillRect(0, 0, canvas.width, canvas.height);
  ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close?.();
  return new Promise((resolve, reject) => canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("encode"))), "image/jpeg", 0.85));
}


function autosize(t) {
  t.style.height = "auto";
  t.style.height = `${t.scrollHeight + 2}px`;
}

function listEditor({ title, hint, items, base, max, maxLen, placeholder, numbered, tone }) {
  let rows = [...items];
  const list = h("div", { class: `list-edit ${tone || ""}` });
  const restore = h("button", { class: "link small", type: "button", onclick: () => { rows = [...base]; paint(); } }, "Restore original");
  const add = h("button", { class: "btn ghost sm", type: "button", onclick: () => {
    rows.push("");
    paint();
    list.querySelectorAll("textarea")[rows.length - 1]?.focus();
  } }, icon("plus"), "Add");

  function paint() {
    list.replaceChildren(...rows.map((text, i) => {
      const t = h("textarea", { class: "input", rows: 1, maxLength: maxLen, placeholder,
        "aria-label": `${title} ${i + 1}`, oninput: () => { rows[i] = t.value; autosize(t); } });
      t.value = text;
      requestAnimationFrame(() => autosize(t));
      const move = (d) => {
        const j = i + d;
        if (j < 0 || j >= rows.length) return;
        [rows[i], rows[j]] = [rows[j], rows[i]];
        paint();
      };
      return h("div", { class: "list-row" },
        h("span", { class: "list-mark" }, numbered ? String(i + 1) : icon(tone === "bad" ? "x" : "check")),
        t,
        h("div", { class: "list-tools" },
          h("button", { class: "btn quiet sm icon", type: "button", "aria-label": "Move up", disabled: i === 0, onclick: () => move(-1) }, icon("up")),
          h("button", { class: "btn quiet sm icon", type: "button", "aria-label": "Move down", disabled: i === rows.length - 1, onclick: () => move(1) }, icon("down")),
          h("button", { class: "btn quiet sm icon", type: "button", "aria-label": "Remove", onclick: () => { rows.splice(i, 1); paint(); } }, icon("trash"))));
    }));
    if (!rows.length) list.append(h("p", { class: "small muted", style: { margin: "4px 0" } }, "Empty. Add your own, or restore the original."));
    add.disabled = rows.length >= max;
    restore.hidden = same(clean(rows), base);
  }
  paint();

  const section = h("section", { class: "edit-section" },
    h("div", { class: "edit-head" }, h("div", null, h("h4", null, title), hint ? h("p", { class: "hint" }, hint) : null), restore),
    list,
    h("div", { style: { marginTop: "10px" } }, add));
  section.value = () => clean(rows);
  return section;
}

const clean = (rows) => rows.map((r) => r.trim()).filter(Boolean);
const same = (a, b) => a.length === b.length && a.every((x, i) => x === b[i]);

function numberInput(label, value, { min, max, placeholder, unit }) {
  const id = `n-${Math.random().toString(36).slice(2, 9)}`;
  const input = h("input", { id, class: "input", type: "number", inputMode: "numeric", min, max, step: 1, value: value ?? "", placeholder });
  const f = h("div", { class: "field" }, h("label", { for: id }, label),
    unit ? h("div", { class: "input-unit" }, input, h("span", null, unit)) : input);
  f.value = () => (input.value === "" ? null : Number(input.value));
  return f;
}


/**
 * Opens the editor for one exercise. `ex` is a personalized exercise (see personalize()).
 * onChange runs after anything is saved, uploaded, deleted or reset.
 */
export function openEditor(ex, { onChange } = {}) {
  const base = ex.base || ex;
  const mine = ex.mine || {};
  const cardio = base.load === "CARDIO";
  let photos = [...(mine.photos || [])];
  let hideDefaults = !!mine.hideDefaultImages;
  let changedPhotos = false;

  const name = h("input", { class: "input", maxLength: LIMITS.name, value: mine.name || "", placeholder: base.name });
  const nameField = field("Name", name, { hint: "Leave empty to keep the original name." });

  // photos
  const photoGrid = h("div", { class: "photo-grid" });
  const fileInput = h("input", { type: "file", accept: "image/*", multiple: true, hidden: true, onchange: () => upload([...fileInput.files]) });
  const onlyMine = h("button", { class: "chip", type: "button", "aria-pressed": String(hideDefaults), onclick: () => {
    hideDefaults = !hideDefaults;
    onlyMine.setAttribute("aria-pressed", String(hideDefaults));
  } }, "Show only my photos");

  function paintPhotos() {
    const tiles = photos.map((id) => h("div", { class: "photo-tile" },
      mediaImg({ photo: id }, { alt: "Your photo", width: 160, height: 120 }),
      h("button", { class: "btn sm icon photo-del", type: "button", "aria-label": "Delete photo", onclick: (e) => removePhoto(id, e.currentTarget) }, icon("trash"))));
    const addTile = photos.length < LIMITS.photos
      ? h("button", { class: "photo-tile add", type: "button", onclick: () => fileInput.click() }, icon("image"), h("span", null, "Add photo"))
      : null;
    const defaults = base.images.map((src) => h("div", { class: `photo-tile default ${hideDefaults && photos.length ? "dim" : ""}` },
      h("img", { src, alt: "", width: 160, height: 120, loading: "lazy" }), h("span", { class: "tag" }, "Original")));
    photoGrid.replaceChildren(...tiles, addTile, ...defaults);
    onlyMine.disabled = !photos.length;
  }

  async function upload(files) {
    fileInput.value = "";
    for (const file of files.slice(0, LIMITS.photos - photos.length)) {
      const placeholder = h("div", { class: "photo-tile loading" }, h("span", { class: "spinner" }));
      photoGrid.prepend(placeholder);
      try {
        const blob = await prepare(file);
        const form = new FormData();
        form.append("file", blob, "photo.jpg");
        const view = await api(`/custom/${base.id}/photos`, { method: "POST", body: form });
        photos = view.photos;
        changedPhotos = true;
        await storeCustomization(view);
      } catch (e) {
        toast(e?.status ? e.message : "Couldn't read that image. Try a JPEG or PNG photo.", "error");
      } finally {
        placeholder.remove();
      }
      paintPhotos();
    }
  }

  async function removePhoto(id, button) {
    await busy(button, async () => {
      try {
        const view = await api(`/custom/photos/${id}`, { method: "DELETE" });
        forgetPhoto(id);
        photos = view.photos;
        if (!photos.length) {
          hideDefaults = false;
          onlyMine.setAttribute("aria-pressed", "false");
        }
        changedPhotos = true;
        await storeCustomization(view);
        paintPhotos();
      } catch (e) { toast(e.message, "error"); }
    });
  }
  paintPhotos();

  const steps = listEditor({ title: "How to do it", items: ex.steps, base: base.steps, max: LIMITS.steps, maxLen: LIMITS.step,
    placeholder: "Describe this step", numbered: true });
  const cues = listEditor({ title: "Do's", hint: "What good form feels like.", items: ex.cues, base: base.cues, max: LIMITS.cues,
    maxLen: LIMITS.cue, placeholder: "e.g. Keep your chest up", tone: "good" });
  const mistakes = listEditor({ title: "Don'ts", hint: "Mistakes to watch out for.", items: ex.mistakes, base: base.mistakes,
    max: LIMITS.cues, maxLen: LIMITS.cue, placeholder: "e.g. Don't bounce at the bottom", tone: "bad" });

  const sets = numberInput("Sets", mine.sets, { min: 1, max: 10, placeholder: "Plan" });
  const repsMin = numberInput(base.load === "TIME" ? "Seconds from" : "Reps from", mine.repsMin, { min: 1, max: 100, placeholder: "Plan" });
  const repsMax = numberInput("to", mine.repsMax, { min: 1, max: 100, placeholder: "Plan" });
  const rest = numberInput("Rest", mine.restSec, { min: 0, max: 600, placeholder: "Plan", unit: "sec" });
  const numbers = cardio ? null : h("section", { class: "edit-section" },
    h("div", { class: "edit-head" }, h("div", null, h("h4", null, "My numbers"),
      h("p", { class: "hint" }, "Used every time this exercise shows up in your plan. Leave empty to let the plan decide."))),
    h("div", { class: "num-grid" }, sets, repsMin, repsMax, rest));

  const notes = h("textarea", { class: "input", rows: 3, maxLength: LIMITS.notes,
    placeholder: "Seat height, grip width, machine number, how it felt…" });
  notes.value = mine.notes || "";
  const notesField = field("My notes", notes, { hint: "Shown above the instructions during your workout." });

  const errorBox = h("div");
  const save = h("button", { class: "btn accent", type: "button", onclick: () => submit() }, icon("check"), "Save changes");
  const reset = ex.edited ? h("button", { class: "btn quiet sm danger-text", type: "button", onclick: () => resetAll() }, icon("refresh"), "Reset to original") : null;

  const body = h("div", { class: "editor" },
    h("p", { class: "muted", style: { margin: "0 0 4px" } }, "Make this exercise yours. Only you can see these changes."),
    nameField,
    h("section", { class: "edit-section" },
      h("div", { class: "edit-head" }, h("div", null, h("h4", null, "Photos"),
        h("p", { class: "hint" }, `Your own photos come first. Up to ${LIMITS.photos}, saved right away and stored encrypted.`)), onlyMine),
      photoGrid, fileInput),
    steps, cues, mistakes, numbers, notesField, errorBox,
    h("div", { class: "editor-actions" }, reset, h("span", { style: { flex: 1 } }),
      h("button", { class: "btn ghost", type: "button", onclick: () => close() }, "Cancel"), save));

  const close = modal(`Edit · ${base.name}`, body, { wide: true });
  const finish = () => {
    changedPhotos = false;
    close();
    onChange?.();
  };

  async function submit() {
    const nameValue = name.value.trim();
    const pick = (value, original) => (same(value, original) ? null : value);
    const payload = {
      name: nameValue && nameValue !== base.name ? nameValue : null,
      steps: pick(steps.value(), base.steps),
      cues: pick(cues.value(), base.cues),
      mistakes: pick(mistakes.value(), base.mistakes),
      notes: notes.value.trim() || null,
      hideDefaultImages: hideDefaults && photos.length > 0,
      sets: cardio ? null : sets.value(),
      repsMin: cardio ? null : repsMin.value(),
      repsMax: cardio ? null : repsMax.value(),
      restSec: cardio ? null : rest.value(),
    };
    if (!cardio && (payload.repsMin == null) !== (payload.repsMax == null)) {
      errorBox.replaceChildren(h("div", { class: "form-error" }, icon("alert"), "Fill in both rep numbers, or leave both empty."));
      return;
    }
    await busy(save, async () => {
      try {
        await storeCustomization(await api(`/custom/${base.id}`, { method: "PUT", body: payload }));
        toast("Saved. Only you see these changes.");
        finish();
      } catch (e) {
        errorBox.replaceChildren(h("div", { class: "form-error" }, icon("alert"), e.message));
      }
    });
  }

  async function resetAll() {
    if (!await confirmDialog("Reset to original?", "Your name, instructions, notes, numbers and photos for this exercise will be removed.", { confirm: "Reset", danger: true })) return;
    try {
      await api(`/custom/${base.id}`, { method: "DELETE" });
      photos.forEach(forgetPhoto);
      await storeCustomization({ exerciseId: base.id, photos: [] });
      toast("Back to the original.");
      finish();
    } catch (e) { toast(e.message, "error"); }
  }

  // Photos save immediately, so closing without saving still refreshes the view.
  const observer = new MutationObserver(() => {
    if (!body.isConnected) {
      observer.disconnect();
      if (changedPhotos) onChange?.();
    }
  });
  observer.observe(document.body, { childList: true });
}
