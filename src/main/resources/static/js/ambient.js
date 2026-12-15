// Slow, soft light drifting across a warm room — rendered at low resolution so it costs almost nothing.

const LIGHTS = [
  { c: [255, 196, 158], a: 0.55, r: 0.55, x: 0.82, y: 0.08, ax: 0.08, ay: 0.06, s: 0.021, p: 0.0 },
  { c: [255, 230, 196], a: 0.65, r: 0.62, x: 0.18, y: 0.2, ax: 0.1, ay: 0.08, s: 0.017, p: 1.7 },
  { c: [198, 218, 205], a: 0.42, r: 0.5, x: 0.6, y: 0.85, ax: 0.12, ay: 0.05, s: 0.014, p: 3.1 },
  { c: [226, 214, 240], a: 0.3, r: 0.45, x: 0.08, y: 0.9, ax: 0.07, ay: 0.07, s: 0.019, p: 4.4 },
];
const SCALE = 0.18;
const FRAME_MS = 1000 / 24;

export function startAmbient(canvas) {
  const ctx = canvas.getContext("2d", { alpha: false });
  if (!ctx) return;
  const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  let w = 0, hgt = 0, raf = 0, last = 0;
  const t0 = performance.now();

  function resize() {
    w = Math.max(32, Math.round(window.innerWidth * SCALE));
    hgt = Math.max(32, Math.round(window.innerHeight * SCALE));
    canvas.width = w;
    canvas.height = hgt;
    draw(performance.now());
  }

  function draw(now) {
    const t = (now - t0) / 1000;
    ctx.fillStyle = "#f5f2ec";
    ctx.fillRect(0, 0, w, hgt);
    const base = Math.max(w, hgt);
    for (const l of LIGHTS) {
      const x = (l.x + Math.sin(t * l.s * 2 * Math.PI * 0.5 + l.p) * l.ax) * w;
      const y = (l.y + Math.cos(t * l.s * 2 * Math.PI * 0.37 + l.p) * l.ay) * hgt;
      const breathe = 1 + Math.sin(t * l.s * 3 + l.p) * 0.06;
      const r = l.r * base * breathe;
      const g = ctx.createRadialGradient(x, y, 0, x, y, r);
      const [cr, cg, cb] = l.c;
      g.addColorStop(0, `rgba(${cr},${cg},${cb},${l.a})`);
      g.addColorStop(0.55, `rgba(${cr},${cg},${cb},${l.a * 0.35})`);
      g.addColorStop(1, `rgba(${cr},${cg},${cb},0)`);
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, w, hgt);
    }
  }

  function loop(now) {
    raf = requestAnimationFrame(loop);
    if (now - last < FRAME_MS) return;
    last = now;
    draw(now);
  }

  resize();
  canvas.classList.add("ready");
  window.addEventListener("resize", resize, { passive: true });
  if (still) return;
  raf = requestAnimationFrame(loop);
  document.addEventListener("visibilitychange", () => {
    cancelAnimationFrame(raf);
    if (!document.hidden) raf = requestAnimationFrame(loop);
  });
}
