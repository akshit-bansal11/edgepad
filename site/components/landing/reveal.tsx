"use client";

import { useEffect } from "react";

const clamp = (value: number) => Math.max(0, Math.min(1, value));

/**
 * The page's one scroll and pointer driver.
 *
 * `[data-reveal]` blocks below the fold are hidden and brought in once; one already on
 * screen is never touched, so without JavaScript everything is simply there.
 * `[data-watch]` and revealed blocks get `data-live` while on screen.
 * `[data-scroll]` gets `--p`, 0 to 1: "enter" as it comes up the screen, "pin" as a
 * tall section scrolls past its stuck child. A `[data-rail]` inside it travels sideways
 * by that share. `[data-tilt]` leans towards a mouse. Reduced motion gets none of it.
 */
export function RevealObserver() {
  useEffect(() => {
    const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    const count = (el: HTMLElement) => {
      const end = Number(el.dataset.count);
      const final = el.textContent ?? "";
      if (!Number.isFinite(end)) return;
      let start = 0;
      const step = (now: number) => {
        start ||= now;
        const t = Math.min(1, (now - start) / 900);
        el.textContent = final.replace(
          String(end),
          String(Math.round(end * (1 - (1 - t) ** 3))),
        );
        if (t < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    };

    const seen = new IntersectionObserver(
      (entries) => {
        for (const { target, isIntersecting } of entries) {
          const el = target as HTMLElement;
          el.toggleAttribute("data-live", isIntersecting);
          if (isIntersecting && el.dataset.reveal === "wait") {
            el.dataset.reveal = "done";
            for (const number of el.querySelectorAll<HTMLElement>("[data-count]")) {
              count(number);
            }
          }
        }
      },
      { rootMargin: "0px 0px -6% 0px" },
    );

    for (const el of document.querySelectorAll<HTMLElement>(
      "[data-reveal], [data-watch]",
    )) {
      if (
        !still &&
        el.dataset.reveal === "" &&
        el.getBoundingClientRect().top > window.innerHeight
      ) {
        el.dataset.reveal = "wait";
      }
      seen.observe(el);
    }
    if (still) return () => seen.disconnect();

    // Bending what is behind a pane is Chromium only, and not for a small machine.
    if ("userAgentData" in navigator && navigator.hardwareConcurrency > 4) {
      document.documentElement.dataset.refract = "";
    }

    const scenes = [...document.querySelectorAll<HTMLElement>("[data-scroll]")];
    let frame = 0;
    const measure = () => {
      for (const el of scenes) {
        const rail = el.querySelector<HTMLElement>("[data-rail]");
        if (!rail) continue;
        // Pinned only if heading and cards fit the window whole; else it swipes.
        const hold = rail.parentElement;
        // The decoration hangs outside the flow and takes no room.
        const need = [
          ...(hold?.querySelectorAll(":scope > :not([aria-hidden])") ?? []),
        ].reduce((sum, child) => sum + (child as HTMLElement).offsetHeight, 0);
        const pin = need + 16 <= window.innerHeight - 64;
        el.toggleAttribute("data-pinned", pin);
        if (pin) {
          const width = rail.scrollWidth - document.documentElement.clientWidth;
          el.style.setProperty("--travel", `${Math.max(0, width)}px`);
        }
      }
    };
    const draw = () => {
      frame = 0;
      const height = window.innerHeight;
      for (const el of scenes) {
        const box = el.getBoundingClientRect();
        if (box.bottom < -height || box.top > height * 2) continue;
        const p =
          el.dataset.scroll === "pin"
            ? clamp(-box.top / Math.max(1, box.height - height))
            : clamp((height - box.top) / (height * 0.75));
        el.style.setProperty("--p", p.toFixed(4));
      }
    };
    const queue = () => {
      frame ||= requestAnimationFrame(draw);
    };
    const resize = () => {
      measure();
      queue();
    };

    const tilt = (event: PointerEvent) => {
      if (event.pointerType !== "mouse") return;
      const el = (event.target as Element).closest<HTMLElement>("[data-tilt]");
      if (!el) return;
      const box = el.getBoundingClientRect();
      el.style.setProperty(
        "--mx",
        ((event.clientX - box.left) / box.width - 0.5).toFixed(3),
      );
      el.style.setProperty(
        "--my",
        ((event.clientY - box.top) / box.height - 0.5).toFixed(3),
      );
    };
    const level = (event: PointerEvent) => {
      const el = (event.target as Element).closest?.<HTMLElement>("[data-tilt]");
      if (!el || el.contains(event.relatedTarget as Node | null)) return;
      el.style.removeProperty("--mx");
      el.style.removeProperty("--my");
    };

    resize();
    document.fonts.ready.then(resize);
    window.addEventListener("scroll", queue, { passive: true });
    window.addEventListener("resize", resize);
    document.addEventListener("pointermove", tilt, { passive: true });
    document.addEventListener("pointerout", level);
    return () => {
      seen.disconnect();
      cancelAnimationFrame(frame);
      window.removeEventListener("scroll", queue);
      window.removeEventListener("resize", resize);
      document.removeEventListener("pointermove", tilt);
      document.removeEventListener("pointerout", level);
    };
  }, []);

  return null;
}
