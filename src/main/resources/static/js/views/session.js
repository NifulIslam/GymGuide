import { api } from "../api.js";
import { go } from "../app.js";
import { mediaImg, myCatalog, openEditor } from "../custom.js";
import { state } from "../app.js";
import { busy, confirmDialog, fmtDate, fmtWeight, h, icon, modal, plural, showWeight, titleCase, toKg, unitLabel, weightUnit, fmtKg } from "../ui.js";

const ROLE_LABEL = { MAIN: "Main lift", COMPOUND: "Compound", ISOLATION: "Isolation", CORE: "Core", CARDIO: "Cardio" };

function fmtRest(sec) {
  if (!sec) return "—";
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return `${m}:${String(s).padStart(2, "0")}`;
}

function flip(ex, media = ex.media, { controls = true } = {}) {
  const own = typeof media[0] === "object";
  const box = h("div", { class: "flip" },
    mediaImg(media[0], { alt: `${ex.name} — ${own ? "your photo" : "start position"}`, width: 560, height: 350, decoding: "async" }),
    media[1] ? mediaImg(media[1], { alt: `${ex.name} — ${typeof media[1] === "object" ? "your photo" : "end position"}`, width: 560, height: 350, decoding: "async" }) : null,
    h("div", { class: "flip-label" }, h("span", { class: "pill" }, own ? "Your photos" : media[1] ? "Start ⇄ finish" : "Photo")));
  if (controls && media[1]) {
    const btn = h("button", { class: "btn sm ghost icon", "aria-label": "Pause animation", onclick: () => {
      box.classList.toggle("paused");
      btn.replaceChildren(icon(box.classList.contains("paused") ? "play" : "pause"));
    } }, icon("pause"));
    box.append(h("div", { class: "flip-ctrl" }, btn));
  }
  return box;
}

/** Flip view plus a thumbnail strip when there are more photos than fit in one flip. */
function gallery(ex) {
  const media = ex.media;
  let box = flip(ex);
  if (media.length <= 2) return box;
  const thumbs = h("div", { class: "thumbs" }, media.map((m, i) =>
    h("button", { class: "thumb", type: "button", "aria-label": `Show photo ${i + 1}`, onclick: (e) => {
      for (const t of thumbs.children) t.classList.toggle("active", t === e.currentTarget);
      const next = flip(ex, [m], { controls: false });
      box.replaceWith(next);
      box = next;
    } }, mediaImg(m, { alt: "", width: 72, height: 54, loading: "lazy" }))));
  return h("div", { class: "gallery" }, box, thumbs);
}

function notesBlock(ex) {
  return ex.notes ? h("div", { class: "notice mine" }, icon("note"), h("div", null, h("b", null, "My notes"), h("span", { class: "pre" }, ex.notes))) : null;
}

function guideTabs(ex) {
  const empty = (what) => h("p", { class: "small muted" }, `No ${what} yet. Use Edit to add your own.`);
  const panels = {
    how: ex.steps.length ? h("ol", { class: "howto" }, ex.steps.map((s) => h("li", null, s))) : empty("steps"),
    cues: ex.cues.length ? h("ul", { class: "bullets good" }, ex.cues.map((c) => h("li", null, icon("check"), c))) : empty("do's"),
    avoid: ex.mistakes.length ? h("ul", { class: "bullets bad" }, ex.mistakes.map((m) => h("li", null, icon("x"), m))) : empty("don'ts"),
  };
  const holder = h("div", null, panels.how);
  const tabs = h("div", { class: "tabs", role: "tablist" }, [["how", "How to do it"], ["cues", "Do's"], ["avoid", "Don'ts"]].map(([k, l]) =>
    h("button", { role: "tab", "aria-selected": String(k === "how"), onclick: (e) => {
      for (const b of tabs.children) b.setAttribute("aria-selected", String(b === e.currentTarget));
      holder.replaceChildren(panels[k]);
    } }, l)));
  return [tabs, holder];
}

function editButton(onclick) {
  return h("button", { class: "btn ghost sm", type: "button", onclick }, icon("edit"), "Edit");
}

/** Read-only exercise guide. Pass onEdit to show an Edit button. */
export function exerciseDetail(ex, { onEdit } = {}) {
  return h("div", { class: "stack", style: { "--gap": "14px" } },
    h("div", { style: { borderRadius: "16px", overflow: "hidden" } }, gallery(ex)),
    h("div", { class: "row wrapable" },
      ex.primary.map((m) => h("span", { class: "pill dark" }, titleCase(m))),
      ex.secondary.map((m) => h("span", { class: "pill" }, titleCase(m))),
      h("span", { class: "pill" }, titleCase(ex.level)),
      ex.edited ? h("span", { class: "pill accent" }, icon("edit"), "Edited by you") : null,
      onEdit ? h("span", { style: { flex: 1 } }) : null,
      onEdit ? editButton(onEdit) : null),
    notesBlock(ex),
    ...guideTabs(ex));
}

/** Opens the guide in a modal; Edit swaps it for the editor. */
export function showExercise(ex, onChange) {
  const close = modal(ex.name, exerciseDetail(ex, { onEdit: () => {
    close();
    openEditor(ex, { onChange });
  } }), { wide: true });
}


const timer = (() => {
  let el, raf, end, total, audio;
  const R = 19, C = 2 * Math.PI * R;
  function beep() {
    try {
      audio = audio || new AudioContext();
      const o = audio.createOscillator();
      const g = audio.createGain();
      o.frequency.value = 880;
      g.gain.setValueAtTime(0.0001, audio.currentTime);
      g.gain.exponentialRampToValueAtTime(0.2, audio.currentTime + 0.02);
      g.gain.exponentialRampToValueAtTime(0.0001, audio.currentTime + 0.5);
      o.connect(g).connect(audio.destination);
      o.start();
      o.stop(audio.currentTime + 0.55);
    } catch { /* audio is optional */ }
    navigator.vibrate?.([120, 80, 120]);
  }
  function ensure() {
    if (el && el.isConnected) return el;
    const NS = "http://www.w3.org/2000/svg";
    const svg = document.createElementNS(NS, "svg");
    svg.setAttribute("class", "dial");
    svg.setAttribute("viewBox", "0 0 44 44");
    for (const [stroke, cls] of [["rgba(255,255,255,.14)", "bgc"], ["#ff5b24", "fg"]]) {
      const c = document.createElementNS(NS, "circle");
      c.setAttribute("cx", "22"); c.setAttribute("cy", "22"); c.setAttribute("r", String(R));
      c.setAttribute("stroke", stroke); c.setAttribute("class", cls);
      c.setAttribute("stroke-dasharray", String(C)); c.setAttribute("stroke-linecap", "round");
      svg.append(c);
    }
    el = h("div", { class: "timer", role: "timer", "aria-live": "off" }, svg,
      h("div", null, h("div", { class: "tiny", style: { opacity: 0.6 } }, "Rest"), h("div", { class: "t" }, "0:00")),
      h("button", { class: "btn sm", onclick: () => { end += 15000; total += 15000; } }, "+15s"),
      h("button", { class: "btn sm", onclick: () => stop() }, "Skip"));
    document.body.append(el);
    return el;
  }
  function tick() {
    const left = Math.max(0, end - Date.now());
    el.querySelector(".t").textContent = fmtRest(Math.ceil(left / 1000));
    el.querySelector(".fg").setAttribute("stroke-dashoffset", String(C * (1 - left / total)));
    if (left <= 0) {
      beep();
      el.querySelector(".t").textContent = "Go!";
      setTimeout(stop, 1400);
      return;
    }
    raf = requestAnimationFrame(tick);
  }
  function start(seconds) {
    if (!seconds) return;
    ensure();
    cancelAnimationFrame(raf);
    total = seconds * 1000;
    end = Date.now() + total;
    requestAnimationFrame(() => el.classList.add("show"));
    tick();
  }
  function stop() {
    cancelAnimationFrame(raf);
    el?.classList.remove("show");
  }
  window.addEventListener("hashchange", stop);
  return { start, stop };
})();


export async function sessionView(indexStr) {
  const index = Number(indexStr);
  let cat = await myCatalog();
  let week = await api("/plan/current");
  let day = week.days[index];
  if (!day || day.rest) {
    go("/week");
    return h("div");
  }

  const draftKey = `gymguide.draft.${day.date}`;
  const drafts = (() => {
    try { return JSON.parse(sessionStorage.getItem(draftKey)) || {}; } catch { return {}; }
  })();
  const saveDrafts = () => sessionStorage.setItem(draftKey, JSON.stringify(drafts));

  let slot = firstPending();
  const main = h("div");
  const queue = h("div", { class: "card queue" });
  const track = h("div", { class: "track" }, h("i"));
  const headStatus = h("div", { class: "row" });
  const root = h("main", { class: "page" }, h("div", { class: "wrap" },
    h("div", { class: "session-top" },
      h("div", null,
        h("a", { class: "btn quiet sm", href: "#/week", style: { marginLeft: "-12px" } }, icon("arrowLeft"), "This week"),
        h("h1", { class: "h1", style: { marginTop: "8px" } }, day.title),
        h("p", { class: "muted", style: { margin: "6px 0 0" } }, `${fmtDate(day.date)} · ${day.subtitle}`)),
      headStatus),
    track,
    h("div", { class: "session" }, main, queue)));

  function firstPending() {
    const i = day.exercises.findIndex((e) => e.state === "PENDING" && !e.plan.optional);
    if (i >= 0) return i;
    const j = day.exercises.findIndex((e) => e.state === "PENDING");
    return j >= 0 ? j : 0;
  }

  function apply(newWeek) {
    week = newWeek;
    day = week.days[index];
  }

  async function refresh() {
    try {
      [cat, week] = await Promise.all([myCatalog(), api("/plan/current")]);
      day = week.days[index];
      paint();
    } catch (e) { toast(e.message, "error"); }
  }

  function paint() {
    const required = day.exercises.filter((e) => !e.plan.optional);
    const resolved = required.filter((e) => e.state !== "PENDING").length;
    track.firstChild.style.width = `${required.length ? (resolved / required.length) * 100 : 0}%`;
    const pill = {
      DONE: h("span", { class: "pill good" }, icon("check"), "Completed"),
      IN_PROGRESS: h("span", { class: "pill accent" }, `${resolved} of ${required.length} done`),
      TODAY: h("span", { class: "pill accent" }, "Today"),
      MISSED: h("span", { class: "pill missed" }, "Missed — catch up anytime this week"),
      UPCOMING: h("span", { class: "pill" }, icon("calendar"), `Opens ${fmtDate(day.date, { weekday: "long" })}`),
    }[day.status];
    headStatus.replaceChildren(pill || "");
    paintQueue();
    if (day.status === "DONE") main.replaceChildren(completeView());
    else main.replaceChildren(player(day.exercises[slot]));
  }

  function paintQueue() {
    const items = [];
    items.push(h("div", { class: "queue-sep" }, "Warm-up"));
    items.push(h("p", { class: "small muted", style: { margin: "0 10px 6px" } }, day.warmup));
    items.push(h("div", { class: "queue-sep" }, plural(day.exercises.length, "exercise")));
    let shownNext = false;
    day.exercises.forEach((e, i) => {
      const ex = cat.byId[e.plan.exerciseId];
      if (!shownNext && i > slot && e.state === "PENDING" && day.status !== "DONE") {
        shownNext = true;
        items.push(h("div", { class: "queue-sep" }, "Up next"));
      }
      const meta = e.plan.role === "CARDIO" ? `${e.plan.cardioMinutes} min${e.plan.optional ? " · optional" : ""}` : `${e.plan.sets} × ${e.plan.repsLabel}`;
      items.push(h("button", { class: `queue-item ${e.state} ${i === slot && day.status !== "DONE" ? "current" : ""}`, onclick: () => {
        if (day.status === "DONE") return showExercise(ex, refresh);
        slot = i;
        paint();
        window.scrollTo({ top: 0, behavior: "smooth" });
      } },
      mediaImg(ex.media[0], { alt: "", loading: "lazy", width: 44, height: 44 }),
      h("div", null, h("div", { class: "n" }, e.plan.name), h("div", { class: "m" }, meta)),
      h("span", { class: "queue-state" }, e.state === "DONE" ? icon("check") : e.state === "SKIPPED" ? icon("skip") : null)));
    });
    items.push(h("div", { class: "queue-sep" }, "Cool-down"));
    items.push(h("p", { class: "small muted", style: { margin: "0 10px 6px" } }, day.cooldown));
    if (day.playable && day.status !== "DONE" && day.exercises.some((e) => e.state !== "PENDING")) {
      const finish = h("button", { class: "btn ghost block sm", style: { marginTop: "12px" }, onclick: async () => {
        if (!await confirmDialog("Finish this session?", "Anything you haven't done will be marked as skipped.", { confirm: "Finish session" })) return;
        await busy(finish, async () => {
          try {
            apply(await api(`/plan/days/${index}/complete`, { method: "POST" }));
            paint();
          } catch (e) { toast(e.message, "error"); }
        });
      } }, "Finish session early");
      items.push(finish);
    }
    queue.replaceChildren(...items);
  }


  function player(e) {
    const p = e.plan;
    const ex = cat.byId[p.exerciseId];
    const cardio = p.role === "CARDIO";
    const order = day.exercises.indexOf(e) + 1;
    const locked = !day.playable;
    const doneAlready = e.state !== "PENDING";

    const head = h("div", { class: "spread", style: { alignItems: "flex-start" } },
      h("div", null,
        h("div", { class: "tiny muted", style: { fontWeight: 600, letterSpacing: ".08em", textTransform: "uppercase" } }, `Exercise ${order} of ${day.exercises.length}`),
        h("h2", { class: "h2", style: { marginTop: "6px" } }, p.name),
        h("div", { class: "row wrapable", style: { marginTop: "10px", gap: "6px" } },
          h("span", { class: `pill ${p.role === "MAIN" ? "accent" : ""}` }, ROLE_LABEL[p.role]),
          ex.primary.filter((m) => m !== "CARDIO").map((m) => h("span", { class: "pill dark" }, titleCase(m))),
          ex.secondary.map((m) => h("span", { class: "pill" }, titleCase(m))),
          p.optional ? h("span", { class: "pill" }, "Optional") : null,
          ex.edited ? h("span", { class: "pill accent" }, icon("edit"), "Yours") : null)),
      h("div", { class: "row", style: { gap: "8px", flex: "none" } },
        doneAlready ? h("span", { class: `pill ${e.state === "DONE" ? "good" : ""}` }, e.state === "DONE" ? icon("check") : icon("skip"), e.state === "DONE" ? "Done" : "Skipped") : null,
        editButton(() => openEditor(ex, { onChange: refresh }))));

    const rx = cardio
      ? h("div", { class: "rx" },
        h("div", null, h("b", null, p.cardioMinutes), h("span", null, "minutes")),
        h("div", null, h("b", null, p.hrLow ? `${p.hrLow}–${p.hrHigh}` : "Easy"), h("span", null, "target bpm")),
        h("div", null, h("b", null, p.hrLow && p.hrHigh > week.zone2[1] ? "Hard" : "Steady"), h("span", null, "effort")),
        h("div", null, h("b", null, ex.impact === "HIGH" ? "High" : "Low"), h("span", null, "impact")))
      : h("div", { class: "rx" },
        h("div", null, h("b", null, p.sets), h("span", null, "sets")),
        h("div", null, h("b", null, p.repsLabel.replace(/ reps.*| s hold/, "")), h("span", null, /hold/.test(p.repsLabel) ? "sec hold" : /each side/.test(p.repsLabel) ? "reps each side" : "reps")),
        h("div", null, h("b", null, e.suggestedKg != null ? fmtKg(showWeight(e.suggestedKg, weightUnit(state.profile))) : "BW"), h("span", null, e.suggestedKg != null ? unitLabel(weightUnit(state.profile)) : "bodyweight")),
        h("div", null, h("b", null, fmtRest(p.restSec)), h("span", null, "rest")));

    const coachText = cardio ? p.cardioProtocol : e.progression;
    const coach = coachText ? h("div", { class: "coach" }, icon("sparkle"),
      h("div", null, coachText,
        !cardio ? h("span", { class: "last" }, `Effort: ${p.intensity}. Stop with ${p.rir} rep${p.rir === 1 ? "" : "s"} in reserve.`) : null,
        e.last ? h("span", { class: "last" }, e.last) : null)) : null;

    const warm = order === 1 && day.exercises.every((x) => x.state === "PENDING") && !locked
      ? h("div", { class: "notice", style: { marginBottom: "16px" } }, icon("flame"), h("div", null, h("b", null, "Warm up first. "), day.warmup)) : null;

    const lockedNote = locked ? h("div", { class: "notice", style: { marginBottom: "16px" } }, icon("calendar"),
      `This is a preview. You can start this session on ${fmtDate(day.date, { weekday: "long", day: "numeric", month: "short" })}.`) : null;

    const logger = cardio ? cardioBox(p) : setLogger(e, locked || doneAlready);

    const actions = locked ? null : doneAlready
      ? h("div", { class: "player-actions" }, nextPendingButton())
      : h("div", { class: "player-actions" },
        actionButton("DONE", e, logger),
        h("button", { class: "btn ghost", onclick: (ev) => submit("SKIP", e, null, ev.currentTarget) }, icon("skip"), "Skip"),
        h("button", { class: "btn ghost", onclick: () => openSwap(e) }, icon("swap"), "Swap"));

    return h("div", { class: "card solid player" },
      gallery(ex),
      h("div", { class: "player-body" },
        lockedNote, warm, head, rx, coach, logger, actions,
        ex.notes ? h("div", { style: { marginTop: "22px" } }, notesBlock(ex)) : null,
        ...guideTabs(ex)));
  }

  function nextPendingButton() {
    const next = day.exercises.findIndex((x, i) => x.state === "PENDING" && i !== slot);
    if (next < 0) return null;
    return h("button", { class: "btn accent", onclick: () => { slot = next; paint(); } }, "Go to next exercise", icon("arrowRight"));
  }

  function actionButton(action, e, logger) {
    const last = day.exercises.filter((x) => x.state === "PENDING" && !x.plan.optional).length <= 1 && !e.plan.optional;
    return h("button", { class: "btn accent lg", onclick: (ev) => submit(action, e, logger, ev.currentTarget) },
      icon("check"), last ? "Done — finish session" : "Done — next exercise");
  }

  function setLogger(e, disabled) {
    const p = e.plan;
    const timed = /hold/.test(p.repsLabel);
    const unit = weightUnit(state.profile);
    const label = unitLabel(unit);
    const shown = e.suggestedKg == null ? null : showWeight(e.suggestedKg, unit);
    const hasLoad = e.suggestedKg != null || p.loadUnit;
    const key = `${e.plan.slot}.${unit}`;
    const rows = drafts[key] ||= Array.from({ length: p.sets }, () => ({ kg: shown, reps: p.repsMax, logged: false }));
    while (rows.length < p.sets) rows.push({ kg: shown, reps: p.repsMax, logged: false });

    const list = h("div", { class: "sets" });
    const head = h("div", { class: "sets-head" }, h("span", null, "Set"), h("span", null, hasLoad ? label : `Extra ${label}`), h("span", null, timed ? "Seconds" : "Reps"), h("span", null, ""));
    rows.slice(0, p.sets).forEach((r, i) => {
      const kg = h("input", { class: "input", type: "number", inputMode: "decimal", min: 0, max: unit === "KG" ? 1000 : 2200, step: unit === "KG" ? 0.5 : 1, value: r.kg ?? "", placeholder: hasLoad ? label : "0", disabled,
        "aria-label": `Set ${i + 1} weight`, oninput: () => { r.kg = kg.value === "" ? null : Number(kg.value); saveDrafts(); } });
      const reps = h("input", { class: "input", type: "number", inputMode: "numeric", min: 0, max: 600, step: 1, value: r.reps ?? "", disabled,
        "aria-label": `Set ${i + 1} ${timed ? "seconds" : "reps"}`, oninput: () => { r.reps = reps.value === "" ? null : Number(reps.value); saveDrafts(); } });
      const row = h("div", { class: `set-row ${r.logged ? "logged" : ""}` },
        h("span", { class: "idx" }, i + 1), kg, reps,
        h("button", { class: "tick", type: "button", disabled, "aria-label": `Mark set ${i + 1} done`, onclick: () => {
          r.logged = !r.logged;
          row.classList.toggle("logged", r.logged);
          saveDrafts();
          if (r.logged && i < p.sets - 1) timer.start(p.restSec);
        } }, icon("check")));
      list.append(row);
    });
    const wrap = h("div", null, head, list);
    wrap.collect = () => {
      const chosen = rows.slice(0, p.sets);
      const ticked = chosen.filter((r) => r.logged);
      return (ticked.length ? ticked : chosen)
        .filter((r) => r.reps != null)
        .map((r) => ({ weightKg: toKg(r.kg, unit), reps: r.reps }));
    };
    return wrap;
  }

  function cardioBox(p) {
    let started = 0, elapsed = 0, raf = 0;
    const out = h("div", { class: "stopwatch" }, "0:00");
    const btn = h("button", { class: "btn", onclick: () => {
      if (started) {
        elapsed += Date.now() - started;
        started = 0;
        cancelAnimationFrame(raf);
        btn.replaceChildren(icon("play"), "Resume");
      } else {
        started = Date.now();
        btn.replaceChildren(icon("pause"), "Pause");
        const loop = () => {
          const ms = elapsed + (started ? Date.now() - started : 0);
          out.textContent = fmtRest(Math.floor(ms / 1000));
          if (ms >= p.cardioMinutes * 60000 && !out.dataset.done) {
            out.dataset.done = "1";
            out.style.color = "var(--good)";
            navigator.vibrate?.([150, 80, 150]);
          }
          if (out.isConnected && started) raf = requestAnimationFrame(loop);
        };
        loop();
      }
    } }, icon("play"), "Start timer");
    return h("div", { class: "cardio-box" }, out, h("div", null,
      h("div", { class: "small muted" }, `Target ${p.cardioMinutes} min`),
      h("div", { style: { marginTop: "8px" } }, btn)));
  }

  async function submit(action, e, logger, button) {
    await busy(button, async () => {
      try {
        const body = { action };
        if (action === "DONE" && logger?.collect) body.sets = logger.collect();
        apply(await api(`/plan/days/${index}/exercises/${e.plan.slot}`, { method: "POST", body }));
        timer.stop();
        delete drafts[String(e.plan.slot)];
        saveDrafts();
        if (day.status === "DONE") sessionStorage.removeItem(draftKey);
        slot = nextAfter(e.plan.slot);
        paint();
        window.scrollTo({ top: 0, behavior: "smooth" });
      } catch (err) {
        toast(err.message, "error");
      }
    });
  }

  function nextAfter(from) {
    const n = day.exercises.length;
    for (let k = 1; k <= n; k++) {
      const i = (from + k) % n;
      if (day.exercises[i].state === "PENDING" && !day.exercises[i].plan.optional) return i;
    }
    const opt = day.exercises.findIndex((x) => x.state === "PENDING");
    return opt >= 0 ? opt : from;
  }

  async function openSwap(e) {
    const list = h("div", { class: "alt-list" }, h("div", { class: "skel", style: { height: "68px" } }), h("div", { class: "skel", style: { height: "68px" } }));
    const close = modal("Swap exercise", h("div", { class: "stack" },
      h("p", { class: "muted", style: { margin: 0 } }, `Alternatives for ${e.plan.name} that train the same movement with your equipment.`), list));
    try {
      const alts = await api(`/plan/days/${index}/exercises/${e.plan.slot}/alternatives`);
      if (!alts.length) {
        list.replaceChildren(h("p", { class: "muted" }, "No alternatives with your current equipment. You can add more equipment from Edit plan."));
        return;
      }
      list.replaceChildren(...alts.map((a) => h("button", { class: "alt", onclick: async (ev) => {
        await busy(ev.currentTarget, async () => {
          try {
            apply(await api(`/plan/days/${index}/exercises/${e.plan.slot}/swap`, { method: "POST", body: { exerciseId: a.id } }));
            delete drafts[String(e.plan.slot)];
            saveDrafts();
            close();
            toast(`Swapped to ${a.name}`);
            paint();
          } catch (err) { toast(err.message, "error"); }
        });
      } },
      mediaImg(cat.byId[a.id]?.media[0] || a.image, { alt: "", loading: "lazy", width: 64, height: 48 }),
      h("div", null, h("div", { style: { fontWeight: 600 } }, a.name), h("div", { class: "small muted" }, cat.byId[a.id]?.primary.map(titleCase).join(", "))),
      icon("arrowRight"))));
    } catch (err) {
      list.replaceChildren(h("p", { class: "error-text" }, err.message));
    }
  }

  function completeView() {
    const done = day.exercises.filter((e) => e.state === "DONE").length;
    const skipped = day.exercises.filter((e) => e.state === "SKIPPED" && !e.plan.optional).length;
    const reset = h("button", { class: "btn ghost", onclick: async () => {
      if (!await confirmDialog("Redo this session?", "This clears the checkmarks for this day so you can do it again. Logged sets stay in your history.", { confirm: "Reset day" })) return;
      await busy(reset, async () => {
        try {
          apply(await api(`/plan/days/${index}/reset`, { method: "POST" }));
          slot = firstPending();
          paint();
        } catch (e) { toast(e.message, "error"); }
      });
    } }, icon("refresh"), "Redo session");
    return h("div", { class: "card solid complete-hero" },
      h("div", { class: "badge" }, icon("check")),
      h("span", { class: "eyebrow" }, "Session complete"),
      h("h2", { class: "h1", style: { margin: "14px 0 10px" } }, "Nicely done."),
      h("p", { class: "muted", style: { margin: "0 auto 8px", maxWidth: "44ch" } },
        `${plural(done, "exercise")} completed${skipped ? `, ${skipped} skipped` : ""}. `, day.cooldown),
      h("p", { class: "small muted", style: { margin: "0 auto 26px", maxWidth: "44ch" } }, "Next time, any lift where you hit the top of the rep range on every set will suggest a heavier weight."),
      h("div", { class: "row", style: { justifyContent: "center" } }, h("a", { class: "btn accent", href: "#/week" }, "Back to my week"), reset));
  }

  paint();
  return root;
}
