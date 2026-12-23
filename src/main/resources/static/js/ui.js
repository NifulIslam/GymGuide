// Tiny DOM toolkit. Text is always inserted as text nodes, never parsed as HTML.

export function h(tag, props, ...children) {
  const el = document.createElement(tag);
  if (props) {
    for (const [k, v] of Object.entries(props)) {
      if (v == null || v === false) continue;
      if (k === "class") el.className = v;
      else if (k === "style" && typeof v === "object") Object.assign(el.style, v);
      else if (k === "dataset") Object.assign(el.dataset, v);
      else if (k.startsWith("on") && typeof v === "function") el.addEventListener(k.slice(2).toLowerCase(), v);
      else if (k === "ref") v(el);
      else if (k in el && typeof v !== "string") el[k] = v;
      else el.setAttribute(k, v === true ? "" : v);
    }
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children) {
    if (c == null || c === false) continue;
    if (Array.isArray(c)) append(el, c);
    else el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export const $ = (sel, root = document) => root.querySelector(sel);

const ICONS = {
  check: "M5 12.5l4.5 4.5L19 7.5",
  x: "M6 6l12 12M18 6L6 18",
  arrowRight: "M5 12h14M13 6l6 6-6 6",
  arrowLeft: "M19 12H5M11 6l-6 6 6 6",
  clock: "M12 7v5l3 2M21 12a9 9 0 11-18 0 9 9 0 0118 0z",
  flame: "M12 3c1 3.5 5 5.5 5 10a5 5 0 01-10 0c0-2 1-3.5 2-4.5.3 1.6 1.2 2.5 2 2.5 0-3 .5-5.5 1-8z",
  dumbbell: "M6 8v8M3 10v4M18 8v8M21 10v4M6 12h12",
  swap: "M7 7h11l-3-3M17 17H6l3 3",
  skip: "M6 6l8 6-8 6V6zM18 6v12",
  play: "M8 5.5v13l10.5-6.5L8 5.5z",
  pause: "M9 5v14M15 5v14",
  info: "M12 11v5M12 8h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z",
  alert: "M12 9v4M12 16.5h.01M10.3 4.2L2.6 18a2 2 0 001.7 3h15.4a2 2 0 001.7-3L13.7 4.2a2 2 0 00-3.4 0z",
  lock: "M7 11V8a5 5 0 0110 0v3M5 11h14v10H5z",
  user: "M20 21a8 8 0 00-16 0M12 13a5 5 0 100-10 5 5 0 000 10z",
  logout: "M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10",
  sparkle: "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3zM19 16l.8 2.2L22 19l-2.2.8L19 22l-.8-2.2L16 19l2.2-.8L19 16z",
  calendar: "M4 6h16v15H4zM4 10h16M8 3v4M16 3v4",
  heart: "M12 20s-7-4.4-7-10a4 4 0 017-2.6A4 4 0 0119 10c0 5.6-7 10-7 10z",
  copy: "M9 9h11v11H9zM5 15V4h11",
  search: "M11 18a7 7 0 100-14 7 7 0 000 14zM20 20l-4-4",
  settings: "M12 15a3 3 0 100-6 3 3 0 000 6zM19.4 15a1.7 1.7 0 00.3 1.8l.1.1a2 2 0 11-2.8 2.8l-.1-.1a1.7 1.7 0 00-1.8-.3 1.7 1.7 0 00-1 1.5V21a2 2 0 11-4 0v-.1a1.7 1.7 0 00-1.1-1.5 1.7 1.7 0 00-1.8.3l-.1.1a2 2 0 11-2.8-2.8l.1-.1a1.7 1.7 0 00.3-1.8 1.7 1.7 0 00-1.5-1H3a2 2 0 110-4h.1a1.7 1.7 0 001.5-1.1 1.7 1.7 0 00-.3-1.8l-.1-.1a2 2 0 112.8-2.8l.1.1a1.7 1.7 0 001.8.3H9a1.7 1.7 0 001-1.5V3a2 2 0 114 0v.1a1.7 1.7 0 001 1.5 1.7 1.7 0 001.8-.3l.1-.1a2 2 0 112.8 2.8l-.1.1a1.7 1.7 0 00-.3 1.8V9a1.7 1.7 0 001.5 1H21a2 2 0 110 4h-.1a1.7 1.7 0 00-1.5 1z",
  refresh: "M20 11a8 8 0 00-14.9-3M4 4v4h4M4 13a8 8 0 0014.9 3M20 20v-4h-4",
  target: "M12 21a9 9 0 100-18 9 9 0 000 18zM12 16a4 4 0 100-8 4 4 0 000 8zM12 12h.01",
  layers: "M12 3l9 5-9 5-9-5 9-5zM3 13l9 5 9-5",
  shield: "M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6l8-3z",
  timer: "M12 8v5l2 2M9 2h6M12 22a8 8 0 100-16 8 8 0 000 16z",
  chart: "M4 20V10M10 20V4M16 20v-7M22 20H2",
  edit: "M4 20h4L19 9l-4-4L4 16v4zM14 6l4 4",
  trash: "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3",
  eye: "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 15a3 3 0 100-6 3 3 0 000 6z",
  key: "M15 7a4 4 0 11-3.9 5H8v3H5v-3H3v-3h8.1A4 4 0 0115 7z",
  book: "M4 4h6a3 3 0 013 3v13a2 2 0 00-2-2H4zM20 4h-6a3 3 0 00-3 3v13a2 2 0 012-2h7z",
  home: "M3 11l9-7 9 7v9a1 1 0 01-1 1h-5v-6h-6v6H4a1 1 0 01-1-1z",
  plus: "M12 5v14M5 12h14",
  up: "M6 15l6-6 6 6",
  down: "M6 9l6 6 6-6",
  image: "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 9.5h.01",
  note: "M5 4h14v16H5zM9 9h6M9 13h6M9 17h3",
};

export function icon(name, cls) {
  const NS = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(NS, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("fill", "none");
  svg.setAttribute("stroke", "currentColor");
  svg.setAttribute("stroke-width", "1.8");
  svg.setAttribute("stroke-linecap", "round");
  svg.setAttribute("stroke-linejoin", "round");
  svg.setAttribute("aria-hidden", "true");
  if (cls) svg.setAttribute("class", cls);
  const p = document.createElementNS(NS, "path");
  p.setAttribute("d", ICONS[name] || ICONS.info);
  svg.append(p);
  return svg;
}

export function toast(message, kind = "ok") {
  const box = document.getElementById("toasts");
  const el = h("div", { class: `toast ${kind === "error" ? "error" : ""}` }, icon(kind === "error" ? "alert" : "check"), message);
  box.append(el);
  setTimeout(() => {
    el.classList.add("leaving");
    setTimeout(() => el.remove(), 320);
  }, kind === "error" ? 4200 : 2600);
}

export function modal(title, body, { wide = false } = {}) {
  let close;
  const onKey = (e) => e.key === "Escape" && close();
  const backdrop = h("div", { class: "modal-backdrop", onclick: (e) => e.target === backdrop && close() },
    h("div", { class: `modal ${wide ? "wide" : ""}`, role: "dialog", "aria-modal": "true", "aria-label": typeof title === "string" ? title : "Dialog" },
      h("div", { class: "modal-head" },
        typeof title === "string" ? h("h3", { class: "h2" }, title) : title,
        h("button", { class: "btn quiet icon", "aria-label": "Close", onclick: () => close() }, icon("x"))),
      h("div", { class: "modal-body" }, body)));
  close = () => {
    document.removeEventListener("keydown", onKey);
    backdrop.remove();
    document.body.style.overflow = "";
  };
  document.addEventListener("keydown", onKey);
  document.body.append(backdrop);
  document.body.style.overflow = "hidden";
  backdrop.querySelector(".modal-head .btn").focus();
  return close;
}

export function confirmDialog(title, message, { confirm = "Confirm", danger = false } = {}) {
  return new Promise((resolve) => {
    let done = false;
    const finish = (v) => { if (!done) { done = true; close(); resolve(v); } };
    const close = modal(title, h("div", { class: "stack" },
      h("p", { class: "muted", style: { margin: 0 } }, message),
      h("div", { class: "row", style: { justifyContent: "flex-end", marginTop: "22px" } },
        h("button", { class: "btn ghost", onclick: () => finish(false) }, "Cancel"),
        h("button", { class: `btn ${danger ? "danger" : ""}`, onclick: () => finish(true) }, confirm))));
  });
}

/** Wraps an async click handler with a spinner + disabled state. */
export async function busy(button, fn) {
  if (button.disabled) return;
  const original = [...button.childNodes];
  button.disabled = true;
  button.replaceChildren(h("span", { class: "spinner" }));
  try {
    return await fn();
  } finally {
    button.disabled = false;
    if (button.isConnected) button.replaceChildren(...original);
  }
}

export function formError(err) {
  return h("div", { class: "form-error", role: "alert" }, icon("alert"), err?.message || "Something went wrong. Please try again.");
}

export function field(label, control, { hint, id } = {}) {
  const fid = id || `f-${Math.random().toString(36).slice(2, 9)}`;
  control.id = control.id || fid;
  return h("div", { class: "field" },
    h("label", { for: control.id }, label),
    control,
    hint ? h("div", { class: "hint" }, hint) : null);
}

export function fmtKg(kg) {
  if (kg == null) return "—";
  return Number.isInteger(kg) ? String(kg) : kg.toFixed(1).replace(/\.0$/, "");
}

const LB_PER_KG = 2.2046226218;

export function weightUnit(profile) {
  return profile?.weightUnit === "KG" ? "KG" : "LB";
}

export function unitLabel(unit) {
  return unit === "KG" ? "kg" : "lb";
}

/** Stored kilograms → the number shown in the user's unit. */
export function showWeight(kg, unit) {
  if (kg == null) return null;
  const v = unit === "KG" ? kg : kg * LB_PER_KG;
  return Math.round(v * 10) / 10;
}

/** A number the user typed → kilograms for the API. */
export function toKg(value, unit) {
  if (value == null || value === "") return null;
  const n = Number(value);
  return unit === "KG" ? n : Math.round((n / LB_PER_KG) * 100) / 100;
}

export function fmtWeight(kg, unit) {
  const v = showWeight(kg, unit);
  return v == null ? "—" : `${fmtKg(v)} ${unitLabel(unit)}`;
}

export function plural(n, word, many) {
  return `${n} ${n === 1 ? word : many || word + "s"}`;
}

export function titleCase(s) {
  return s.toLowerCase().replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}

export function greeting(date = new Date()) {
  const hr = date.getHours();
  return hr < 5 ? "Late night" : hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening";
}

export const SHORT_DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
export const DAY_KEYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];

export function parseDate(iso) {
  const [y, m, d] = iso.split("-").map(Number);
  return new Date(y, m - 1, d);
}

export function fmtDate(iso, opts = { weekday: "long", day: "numeric", month: "long" }) {
  return parseDate(iso).toLocaleDateString(undefined, opts);
}
