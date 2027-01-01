"use client";

import { useEffect } from "react";

/**
 * The page's one scroll observer. A `[data-reveal]` block below the fold is hidden and
 * then brought in; one already on screen is never touched, so nothing flashes and
 * without JavaScript everything is simply there. `[data-live]` marks what is on screen,
 * which is when its looping art may run. `[data-count]` numbers count up once.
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
      { rootMargin: "0px 0px -8% 0px" },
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
    return () => seen.disconnect();
  }, []);

  return null;
}
