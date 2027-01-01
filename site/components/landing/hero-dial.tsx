"use client";

import { useEffect, useRef } from "react";

/*
  The hero's 3D object: a knob inside a ruler, projected by hand onto a 2D canvas, so
  the page ships no 3D library. About 300 primitives a frame. It stops when off screen
  or in a hidden tab, and drops to half rate and 1x pixels on a machine that cannot
  keep up. Under reduced motion it is drawn once, and again only when dragged.
*/

const TILT = 0.98; // radians away from looking straight down
const SIN = Math.sin(TILT);
const COS = Math.cos(TILT);
const FACETS = 72;
const TICKS = 101;
const SWEEP = Math.PI * 1.5;
const FROM = Math.PI * 0.75; // bottom left, clockwise to bottom right

export function HeroDial({ label }: { label: string }) {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = ref.current;
    const ctx = canvas?.getContext("2d");
    if (!canvas || !ctx) return;

    const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    let width = 0;
    let height = 0;
    let ratio = Math.min(window.devicePixelRatio || 1, 2);
    let colour = { card: "", ink: "", blue: "", dim: "" };
    let value = 0.62;
    let shown = still ? value : 0;
    let lean = 0;
    let leanTo = 0;
    let dragX: number | null = null;
    let grip = 1;
    let touched = false;
    let visible = true;
    let frame = 0;
    let previous = 0;
    let slow = 0;

    const readColours = () => {
      const css = getComputedStyle(document.documentElement);
      const read = (name: string) => css.getPropertyValue(name).trim();
      colour = {
        card: read("--card"),
        ink: read("--ink"),
        blue: read("--blue"),
        dim: read("--dim"),
      };
    };

    const resize = () => {
      const box = canvas.getBoundingClientRect();
      width = box.width;
      height = box.height;
      canvas.width = Math.round(width * ratio);
      canvas.height = Math.round(height * ratio);
    };

    const draw = () => {
      const size = Math.min(width / 3.5, height / 2.35);
      const cx = width / 2;
      const cy = height / 2 + size * 0.1;
      const spin = lean * 0.35;
      const sinS = Math.sin(spin);
      const cosS = Math.cos(spin);
      const project = (angle: number, radius: number, z: number) => {
        const x = Math.cos(angle) * radius;
        const y = Math.sin(angle) * radius;
        const xr = x * cosS - y * sinS;
        const yr = x * sinS + y * cosS;
        const depth = yr * SIN + z * COS;
        const k = (size * 7) / (7 - depth);
        return [cx + xr * k, cy + (yr * COS - z * SIN) * k, depth] as const;
      };
      const disc = (radius: number, z: number) => {
        ctx.beginPath();
        for (let i = 0; i <= FACETS; i++) {
          const [x, y] = project((i / FACETS) * Math.PI * 2, radius, z);
          if (i === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        }
        ctx.closePath();
      };

      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
      ctx.clearRect(0, 0, width, height);
      ctx.lineCap = "round";

      // The floor it sits on.
      ctx.fillStyle = colour.ink;
      ctx.globalAlpha = 0.07;
      disc(1.22, -0.14);
      ctx.fill();

      const ticks = (front: boolean) => {
        for (let i = 0; i < TICKS; i++) {
          const t = i / (TICKS - 1);
          const a = FROM + t * SWEEP;
          if (Math.sin(a + spin) >= 0 !== front) continue;
          const major = i % 5 === 0;
          const lit = t <= shown;
          const near = Math.max(0, 1 - Math.abs(t - shown) * 12);
          const [x1, y1, d] = project(a, 1.34, near * 0.16);
          const [x2, y2] = project(a, major ? 1.6 : 1.4, near * 0.16);
          ctx.globalAlpha = lit ? 1 : major ? 0.55 : 0.28;
          ctx.strokeStyle = lit ? colour.blue : colour.ink;
          ctx.lineWidth = (major ? 0.04 : 0.024) * size * (1 + d * 0.12);
          ctx.beginPath();
          ctx.moveTo(x1, y1);
          ctx.lineTo(x2, y2);
          ctx.stroke();
        }
      };
      ticks(false);

      // The knurled side: only the facets that face the camera.
      const turn = shown * SWEEP;
      for (let i = 0; i < FACETS; i++) {
        const a = (i / FACETS) * Math.PI * 2 + turn;
        const b = ((i + 1) / FACETS) * Math.PI * 2 + turn;
        const normal = (a + b) / 2 + spin;
        if (Math.sin(normal) <= 0) continue;
        const points = [
          project(a, 1, 0),
          project(b, 1, 0),
          project(b, 1, 0.42),
          project(a, 1, 0.42),
        ];
        ctx.beginPath();
        points.forEach(([x, y], n) => {
          if (n === 0) ctx.moveTo(x, y);
          else ctx.lineTo(x, y);
        });
        ctx.closePath();
        ctx.globalAlpha = 1;
        ctx.fillStyle = colour.card;
        ctx.fill();
        const light = 0.5 - Math.cos(normal - 0.7) * 0.5;
        ctx.globalAlpha = 0.08 + light * 0.22 + (i % 2) * 0.09;
        ctx.fillStyle = colour.ink;
        ctx.fill();
      }

      ctx.globalAlpha = 1;
      ctx.fillStyle = colour.card;
      disc(1, 0.42);
      ctx.fill();
      ctx.strokeStyle = colour.ink;
      ctx.globalAlpha = 0.18;
      ctx.lineWidth = 1.5;
      ctx.stroke();
      ctx.globalAlpha = 0.1;
      disc(0.76, 0.42);
      ctx.stroke();

      // The needle turns with the knob.
      const needle = FROM + turn;
      const [nx1, ny1] = project(needle, 0.6, 0.43);
      const [nx2, ny2] = project(needle, 0.88, 0.43);
      ctx.globalAlpha = 1;
      ctx.strokeStyle = colour.blue;
      ctx.lineWidth = size * 0.085;
      ctx.beginPath();
      ctx.moveTo(nx1, ny1);
      ctx.lineTo(nx2, ny2);
      ctx.stroke();

      // The number, laid flat on the top face.
      const [tx, ty] = project(0, 0, 0.43);
      ctx.save();
      ctx.translate(tx, ty);
      ctx.scale(1, Math.max(COS, 0.6));
      ctx.fillStyle = colour.ink;
      ctx.textAlign = "center";
      ctx.textBaseline = "middle";
      ctx.font = `900 ${size * 0.46}px ${getComputedStyle(canvas).fontFamily}`;
      ctx.fillText(String(Math.round(shown * 100)), 0, -size * 0.04);
      ctx.fillStyle = colour.dim;
      ctx.font = `700 ${size * 0.12}px ${getComputedStyle(canvas).fontFamily}`;
      ctx.fillText(label, 0, size * 0.28);
      ctx.restore();

      ticks(true);
    };

    const loop = (now: number) => {
      frame = 0;
      const delta = previous ? now - previous : 16;
      previous = now;
      // Thirty frames running over 34 ms each: half the pixels, once.
      slow = delta > 34 ? slow + 1 : 0;
      if (slow === 30 && ratio > 1) {
        ratio = 1;
        resize();
      }
      if (!touched) value = 0.55 + Math.sin(now / 1600) * 0.28;
      const ease = 1 - 0.86 ** (delta / 16);
      shown += (value - shown) * ease;
      lean += (leanTo - lean) * ease * 0.5;
      draw();
      const moving =
        !still || Math.abs(value - shown) > 0.002 || Math.abs(leanTo - lean) > 0.002;
      if (moving && visible && !document.hidden) frame = requestAnimationFrame(loop);
    };
    const wake = () => {
      if (frame || !visible || document.hidden) return;
      previous = 0;
      frame = requestAnimationFrame(loop);
    };

    const down = (event: PointerEvent) => {
      canvas.setPointerCapture(event.pointerId);
      dragX = event.clientX;
      // The far rim and the near side of a knob move opposite ways as it turns, so
      // which one was taken hold of decides: either way it follows the pointer.
      const box = canvas.getBoundingClientRect();
      grip = event.clientY - box.top < box.height / 2 ? 1 : -1;
      touched = true;
    };
    const move = (event: PointerEvent) => {
      if (!still) leanTo = event.clientX / window.innerWidth - 0.5;
      if (dragX !== null) {
        const turned = (grip * (event.clientX - dragX)) / 320;
        value = Math.max(0, Math.min(1, value + turned));
        dragX = event.clientX;
        if (still) shown = value;
      }
      wake();
    };
    const up = () => {
      dragX = null;
    };

    readColours();
    resize();
    draw();
    const sized = new ResizeObserver(() => {
      resize();
      draw();
    });
    sized.observe(canvas);
    const onScreen = new IntersectionObserver(([entry]) => {
      visible = entry?.isIntersecting ?? true;
      wake();
    });
    onScreen.observe(canvas);
    const themed = new MutationObserver(() => {
      readColours();
      draw();
    });
    themed.observe(document.documentElement, { attributeFilter: ["class"] });
    canvas.addEventListener("pointerdown", down);
    window.addEventListener("pointermove", move, { passive: true });
    window.addEventListener("pointerup", up);
    window.addEventListener("pointercancel", up);
    document.addEventListener("visibilitychange", wake);
    document.fonts.ready.then(draw);
    wake();

    return () => {
      cancelAnimationFrame(frame);
      sized.disconnect();
      onScreen.disconnect();
      themed.disconnect();
      canvas.removeEventListener("pointerdown", down);
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", up);
      window.removeEventListener("pointercancel", up);
      document.removeEventListener("visibilitychange", wake);
    };
  }, [label]);

  return <canvas ref={ref} data-hero-dial />;
}
