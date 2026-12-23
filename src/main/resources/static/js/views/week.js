import { api } from "../api.js";
import { go, state } from "../app.js";
import { mediaImg, myCatalog } from "../custom.js";
import { busy, confirmDialog, fmtDate, fmtWeight, greeting, h, icon, parseDate, plural, titleCase, toast, weightUnit } from "../ui.js";

const STATUS_PILL = {
  DONE: ["good", "Done"],
  IN_PROGRESS: ["accent", "In progress"],
  TODAY: ["accent", "Today"],
  MISSED: ["missed", "Missed"],
  UPCOMING: [null, null],
  REST: [null, null],
};

function dayCard(d, todayIso) {
  const [pillCls, pillText] = STATUS_PILL[d.status];
  const date = parseDate(d.date);
  const isToday = d.date === todayIso;
  const sub = d.rest ? "Recover" : d.status === "MISSED" ? "Tap to catch up"
    : `${d.minutes} min · ${plural(d.exercises.length, "move")}`;
  const content = [
    h("span", { class: "dow" }, d.dayOfWeek.slice(0, 3)),
    h("span", { class: "date num" }, date.getDate()),
    pillText ? h("span", { class: `pill ${pillCls}` }, d.status === "DONE" ? icon("check") : null, pillText) : null,
    h("span", { class: "title" }, d.rest ? "Rest day" : d.title),
    h("span", { class: "sub" }, sub),
  ];
  if (d.rest) return h("div", { class: `day-card REST ${isToday ? "is-today" : ""}` }, content);
  return h("a", { class: `day-card ${d.status} ${isToday ? "is-today" : ""}`, href: `#/day/${d.index}` }, content);
}

function focusDay(week) {
  const days = week.days.filter((d) => !d.rest);
  return days.find((d) => d.status === "IN_PROGRESS")
    || days.find((d) => d.status === "TODAY")
    || days.find((d) => d.status === "MISSED")
    || days.find((d) => d.status === "UPCOMING")
    || null;
}

function todayCard(day, cat) {
  if (!day) {
    return h("div", { class: "card dark today-card" }, h("div", { class: "today-top" },
      h("div", null,
        h("span", { class: "pill good" }, icon("check"), "Week complete"),
        h("h2", { class: "h1", style: { marginTop: "16px" } }, "Every session done."),
        h("p", { class: "muted", style: { margin: "10px 0 0" } }, "Rest up. Next week's plan appears on Monday."))));
  }
  const total = day.exercises.filter((e) => !e.plan.optional).length;
  const done = day.exercises.filter((e) => !e.plan.optional && e.state !== "PENDING").length;
  const pct = total ? Math.round((done / total) * 100) : 0;
  const label = day.status === "IN_PROGRESS" ? "Continue session"
    : day.status === "MISSED" ? "Catch up now"
      : day.status === "UPCOMING" ? "Preview session" : "Start session";
  const kicker = day.status === "MISSED" ? `Missed on ${fmtDate(day.date, { weekday: "long" })}`
    : day.status === "UPCOMING" ? `Next up · ${fmtDate(day.date, { weekday: "long", day: "numeric", month: "short" })}`
      : day.status === "IN_PROGRESS" ? "In progress" : "Today's session";

  return h("div", { class: "card dark today-card" },
    h("div", { class: "today-top" },
      h("div", null,
        h("span", { class: `pill ${day.status === "MISSED" ? "missed" : "accent"}` }, kicker),
        h("h2", { class: "h1", style: { marginTop: "16px" } }, day.title),
        h("p", { class: "muted", style: { margin: "8px 0 22px" } }, `${day.subtitle} · about ${day.estimatedMinutes} of ${day.minutes} min`),
        h("a", { class: "btn accent lg", href: `#/day/${day.index}` }, icon("play"), label)),
      h("div", { class: "ring", style: { "--p": pct } }, h("span", null, `${pct}%`))),
    h("div", { class: "today-list" }, day.exercises.map((e) => {
      const ex = cat.byId[e.plan.exerciseId];
      const meta = e.plan.role === "CARDIO" ? `${e.plan.cardioMinutes} min${e.plan.optional ? " · optional" : ""}`
        : `${e.plan.sets} × ${e.plan.repsLabel}${e.suggestedKg != null ? ` · ${fmtWeight(e.suggestedKg, weightUnit(state.profile))}` : ""}`;
      return h("div", { class: `today-item ${e.state !== "PENDING" ? "done" : ""}` },
        mediaImg(ex?.media[0], { alt: "", loading: "lazy", width: 52, height: 40 }),
        h("div", null, h("div", { class: "n" }, e.plan.name), h("div", { class: "m" }, meta)),
        e.state === "DONE" ? h("span", { class: "pill good" }, icon("check")) : e.state === "SKIPPED" ? h("span", { class: "pill" }, "Skipped") : null);
    })));
}

function volumeLabel(kg) {
  const unit = weightUnit(state.profile);
  const v = unit === "KG" ? kg : kg * 2.2046226218;
  return v >= 10000 ? `${(v / 1000).toFixed(1)}k` : String(Math.round(v));
}

function catchUpCard(week, cat) {
  const items = (week.catchUp || []).filter((c) => c.state === "PENDING");
  if (!items.length) return null;
  return h("div", { class: "card" },
    h("div", { class: "card-title" }, h("h3", { class: "h3" }, "Missed last week"), h("span", { class: "pill missed" }, `${items.length} left`)),
    h("p", { class: "small muted", style: { margin: "0 0 12px" } }, "These were skipped or not finished. Do them any day this week — they stay optional."),
    items.map((c) => {
      const ex = cat.byId[c.exercise.plan.exerciseId];
      const meta = `${c.exercise.plan.sets} × ${c.exercise.plan.repsLabel}`;
      return h("div", { class: "today-item" },
        mediaImg(ex?.media?.[0], { alt: "", loading: "lazy", width: 52, height: 40 }),
        h("div", null, h("div", { class: "n" }, c.exercise.plan.name), h("div", { class: "m" }, `${meta} · from ${fmtDate(c.fromDate, { weekday: "short", month: "short", day: "numeric" })}`)),
        h("div", { class: "row", style: { gap: "6px" } },
          h("button", { class: "btn sm", onclick: (ev) => logCatch(c.id, "DONE", ev.currentTarget) }, "Done"),
          h("button", { class: "btn ghost sm", onclick: (ev) => logCatch(c.id, "SKIP", ev.currentTarget) }, "Skip")));
    }));
}

async function logCatch(id, action, button) {
  await busy(button, async () => {
    try {
      await api(`/plan/catch-up/${id}`, { method: "POST", body: { action } });
      go("/week");
    } catch (e) { toast(e.message, "error"); }
  });
}

function statsCard(week) {
  const s = week.stats;
  const max = Math.max(1, ...s.history.map((w) => w.completed), week.trainingDays);
  return h("div", { class: "card" },
    h("div", { class: "card-title" }, h("h3", { class: "h3" }, "Progress"), s.streakWeeks ? h("span", { class: "pill accent" }, icon("flame"), `${s.streakWeeks}-week streak`) : null),
    h("div", { class: "stats" },
      h("div", { class: "stat" }, h("b", null, `${s.completedThisWeek}/${s.plannedThisWeek}`), h("span", null, "sessions this week")),
      h("div", { class: "stat" }, h("b", null, s.setsThisWeek), h("span", null, "sets logged")),
      h("div", { class: "stat" }, h("b", null, volumeLabel(s.volumeKgThisWeek)), h("span", null, `${weightUnit(state.profile) === "KG" ? "kg" : "lb"} lifted`)),
      h("div", { class: "stat" }, h("b", null, week.cardioMinutes), h("span", null, "cardio min planned"))),
    h("div", { class: "bars", "aria-label": "Sessions completed per week" }, s.history.map((w, i) =>
      h("div", { class: i === s.history.length - 1 ? "cur" : "" },
        h("i", { style: { height: `${Math.max(4, (w.completed / max) * 80)}px` }, title: `${w.completed} sessions` }),
        h("small", null, parseDate(w.weekStart).toLocaleDateString(undefined, { day: "numeric", month: "short" }))))));
}

function volumeCard(week) {
  const maxVal = Math.max(...week.volume.map((v) => Math.max(v.sets, v.targetMax))) * 1.08;
  return h("div", { class: "card" },
    h("div", { class: "card-title" }, h("h3", { class: "h3" }, "Weekly sets per muscle"), h("span", { class: "tiny muted" }, "Shaded = target")),
    week.volume.map((v) => h("div", { class: `volume-row ${v.status}` },
      h("span", null, titleCase(v.muscle)),
      h("div", { class: "volume-track", title: `${v.sets} sets · target ${v.targetMin}–${v.targetMax}` },
        h("div", { class: "volume-band", style: { left: `${(v.targetMin / maxVal) * 100}%`, width: `${((v.targetMax - v.targetMin) / maxVal) * 100}%` } }),
        h("div", { class: "volume-fill", style: { width: `calc(${(v.sets / maxVal) * 100}% - 2px)` } })),
      h("span", { class: "num small muted", style: { textAlign: "right" } }, v.sets))));
}

function zonesCard(week) {
  return h("div", { class: "card" },
    h("div", { class: "card-title" }, h("h3", { class: "h3" }, "Your heart-rate zones"), h("span", { class: "pill" }, icon("heart"), `Max ≈ ${week.hrMax}`)),
    h("div", { class: "zones" },
      h("div", { class: "zone" }, h("span", null, "Zone 2 · steady, can still talk"), h("b", null, `${week.zone2[0]}–${week.zone2[1]} bpm`)),
      h("div", { class: "zone" }, h("span", null, "Intervals · hard efforts"), h("b", null, `${week.intervals[0]}–${week.intervals[1]} bpm`))),
    h("p", { class: "tiny muted", style: { margin: "12px 0 0" } }, "Estimated with Tanaka's formula (208 − 0.7 × age). Go by feel if you don't have a monitor."));
}

export async function weekView() {
  const [week, cat] = await Promise.all([api("/plan/current"), myCatalog()]);
  const name = state.profile?.displayName || state.profile?.username;
  const focus = focusDay(week);
  const missed = week.days.filter((d) => d.status === "MISSED").length;

  const shuffle = h("button", { class: "btn ghost sm", onclick: async () => {
    const ok = await confirmDialog("Shuffle exercises?", "You'll get a fresh selection of exercises for this week. Progress already logged is kept.", { confirm: "Shuffle" });
    if (!ok) return;
    await busy(shuffle, async () => {
      try {
        await api("/plan/regenerate", { method: "POST" });
        toast("New exercise selection ready");
        go("/week");
      } catch (e) {
        toast(e.message, "error");
      }
    });
  } }, icon("refresh"), "Shuffle");

  return h("main", { class: "page" }, h("div", { class: "wrap" },
    h("div", { class: "dash-head" },
      h("div", null,
        h("span", { class: "eyebrow" }, fmtDate(week.today)),
        h("h1", { class: "h1" }, `${greeting()}${name ? `, ${name}` : ""}.`),
        h("p", { class: "muted", style: { margin: "10px 0 0" } }, week.splitLabel, " · ", plural(week.trainingDays, "training day"),
          missed ? h("span", null, " · ", h("b", { style: { color: "var(--ink)" } }, `${missed} to catch up`)) : null)),
      h("div", { class: "row" }, shuffle, h("a", { class: "btn ghost sm", href: "#/setup" }, icon("edit"), "Edit plan"))),
    h("div", { class: "week-strip" }, week.days.map((d) => dayCard(d, week.today))),
    h("div", { class: "dash-grid" },
      h("div", { class: "stack", style: { "--gap": "20px" } },
        todayCard(focus, cat),
        catchUpCard(week, cat),
        h("div", { class: "card" },
          h("div", { class: "card-title" }, h("h3", { class: "h3" }, "Why your plan looks like this"), h("span", { class: "pill" }, icon("book"), "Evidence-based")),
          h("ol", { class: "notes" }, week.notes.map((n) => h("li", null, n))))),
      h("div", { class: "stack", style: { "--gap": "20px" } },
        statsCard(week), volumeCard(week), zonesCard(week)))));
}
