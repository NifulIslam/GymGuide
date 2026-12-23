import { api, clearUserCaches, session, setUnauthorizedHandler } from "./api.js";
import { startAmbient } from "./ambient.js";
import { h, icon } from "./ui.js";
import { landingView } from "./views/landing.js";
import { loginView, signupView, recoverView } from "./views/auth.js";
import { setupView } from "./views/setup.js";
import { weekView } from "./views/week.js";
import { sessionView } from "./views/session.js";
import { libraryView } from "./views/library.js";
import { settingsView } from "./views/settings.js";

/** Shared app state. `profile` is loaded lazily after sign-in. */
export const state = { profile: null };

const routes = [
  { path: /^\/$/, view: landingView, public: true, bare: true },
  { path: /^\/login$/, view: loginView, public: true, guestOnly: true },
  { path: /^\/signup$/, view: signupView, public: true, guestOnly: true },
  { path: /^\/recover$/, view: recoverView, public: true, guestOnly: true },
  { path: /^\/setup$/, view: setupView },
  { path: /^\/week$/, view: weekView, onboarded: true, nav: "week" },
  { path: /^\/day\/(\d)$/, view: sessionView, onboarded: true, nav: "week" },
  { path: /^\/library$/, view: libraryView, nav: "library" },
  { path: /^\/settings$/, view: settingsView, nav: "settings" },
];

export function go(path) {
  if (location.hash === `#${path}`) render();
  else location.hash = path;
}

export async function loadProfile(force = false) {
  if (!session.token) return null;
  if (!state.profile || force) state.profile = await api("/profile");
  return state.profile;
}

export function signOut() {
  session.clear();
  clearUserCaches();
  state.profile = null;
  go("/");
}

function brand() {
  const mark = h("span", { class: "brand-mark" }, icon("dumbbell"));
  return h("a", { href: session.token ? "#/week" : "#/", class: "brand" }, mark, "GymGuide");
}

function navBar(active) {
  const authed = !!session.token;
  const links = authed && state.profile?.onboarded
    ? h("nav", { class: "nav-links", "aria-label": "Main" },
      [["week", "This week", "#/week"], ["library", "Library", "#/library"], ["settings", "Settings", "#/settings"]]
        .map(([key, label, href]) => h("a", { href, class: active === key ? "active" : "" }, label)))
    : null;
  const right = authed
    ? h("a", { class: "avatar", href: "#/settings", title: "Settings", "aria-label": "Settings" },
      (state.profile?.displayName || state.profile?.username || "?").slice(0, 1))
    : h("div", { class: "row" },
      h("a", { class: "btn quiet sm", href: "#/login" }, "Sign in"),
      h("a", { class: "btn sm", href: "#/signup" }, "Get started"));
  return h("header", { class: "nav" }, h("div", { class: "wrap" }, brand(), links, right));
}

let renderToken = 0;
let currentNav;

/** Re-renders the top bar in place, e.g. right after signing in. */
export function refreshNav() {
  document.querySelector(".nav")?.replaceWith(navBar(currentNav));
}

async function render() {
  const token = ++renderToken;
  const path = (location.hash.replace(/^#/, "") || "/").split("?")[0];
  const route = routes.find((r) => r.path.test(path));
  const app = document.getElementById("app");
  if (!route) return go(session.token ? "/week" : "/");

  const authed = !!session.token;
  if (!route.public && !authed) return go("/login");
  if (route.guestOnly && authed) return go("/week");

  try {
    if (authed) await loadProfile();
  } catch {
    if (!session.token) return go("/login");
  }
  if (authed && route.onboarded && !state.profile?.onboarded) return go("/setup");

  const params = path.match(route.path).slice(1);
  let content;
  try {
    content = await route.view(...params);
  } catch (e) {
    content = h("main", { class: "page" }, h("div", { class: "wrap" },
      h("div", { class: "card center", style: { maxWidth: "520px", margin: "60px auto" } },
        h("h2", { class: "h2" }, "Something went sideways"),
        h("p", { class: "muted" }, e?.message || "Please try again."),
        h("button", { class: "btn", onclick: () => render() }, "Retry"))));
  }
  if (token !== renderToken) return;
  currentNav = route.nav;
  app.replaceChildren(...[navBar(route.nav), content, route.bare ? footer() : null].filter(Boolean));
  window.scrollTo({ top: 0 });
  document.title = route.nav === "library" ? "Exercise library · GymGuide"
    : route.nav === "settings" ? "Settings · GymGuide" : "GymGuide";
}

function footer() {
  return h("footer", { class: "footer" }, h("div", { class: "wrap" },
    h("div", null, "© ", new Date().getFullYear(), " GymGuide · General fitness guidance, not medical advice."),
    h("div", null, "Exercise photos: ", h("a", { href: "https://github.com/yuhonas/free-exercise-db", target: "_blank", rel: "noopener" }, "free-exercise-db"), " (public domain).")));
}

setUnauthorizedHandler(() => {
  clearUserCaches();
  state.profile = null;
  go("/login");
});

window.addEventListener("hashchange", render);
window.addEventListener("scroll", () => {
  document.querySelector(".nav")?.classList.toggle("scrolled", window.scrollY > 8);
}, { passive: true });

startAmbient(document.getElementById("ambient"));
render();
