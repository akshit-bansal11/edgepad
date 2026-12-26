"use client";

import { Monitor, Moon, Sun } from "lucide-react";
import { useTheme } from "next-themes";
import { useSyncExternalStore } from "react";
import { flushSync } from "react-dom";
import { fill } from "@/i18n/fill";

/** The cycle order: follow the device, then light, then dark, then round again. */
const CYCLE = [
  { value: "system", Icon: Monitor },
  { value: "light", Icon: Sun },
  { value: "dark", Icon: Moon },
] as const;

/** Never notifies: the value flips once, when hydration swaps the snapshot. */
const subscribe = () => () => {};

/** The running theme change, so that one it replaced does not clean up after it. */
let latest: ViewTransition | undefined;

/**
 * Runs [change] as a circle growing from [button]'s centre to the farthest corner
 * (app/globals.css, data-theme-flip). Instant where the browser has no View Transitions
 * or motion is reduced. A second press skips the running circle and starts its own.
 */
function flip(button: HTMLElement, change: () => void) {
  if (
    typeof document.startViewTransition !== "function" ||
    window.matchMedia("(prefers-reduced-motion: reduce)").matches
  ) {
    change();
    return;
  }
  const box = button.getBoundingClientRect();
  const x = box.left + box.width / 2;
  const y = box.top + box.height / 2;
  const far = Math.hypot(
    Math.max(x, window.innerWidth - x),
    Math.max(y, window.innerHeight - y),
  );
  const root = document.documentElement;
  root.style.setProperty("--flip-x", `${x}px`);
  root.style.setProperty("--flip-y", `${y}px`);
  root.style.setProperty("--flip-r", `${far}px`);
  root.dataset.themeFlip = "";
  // flushSync also runs next-themes' effect, so the class is set when the browser
  // takes the new picture. scripts/browser-check.mjs holds that.
  const transition = document.startViewTransition(() => flushSync(change));
  latest = transition;
  // A skipped transition rejects `ready`; the theme still changes.
  transition.ready.catch(() => {});
  void transition.finished.finally(() => {
    if (latest === transition) delete root.dataset.themeFlip;
  });
}

/**
 * One button that steps through the three themes. Its name states the current theme
 * and what a press does, so a screen reader hears both without a group to explore.
 */
export function ThemeToggle({
  text,
}: {
  text: Record<"system" | "light" | "dark" | "title" | "label", string>;
}) {
  const { theme, resolvedTheme, systemTheme, setTheme } = useTheme();

  // The server cannot know the chosen theme, so the real one is only shown after
  // hydration. useSyncExternalStore is the hydration-safe way to ask "am I on the
  // client yet": the server snapshot during SSR, the client one after.
  const mounted = useSyncExternalStore(
    subscribe,
    () => true,
    () => false,
  );

  const index = Math.max(
    0,
    CYCLE.findIndex((option) => mounted && option.value === theme),
  );
  const current = CYCLE[index] ?? CYCLE[0];
  const next = CYCLE[(index + 1) % CYCLE.length] ?? CYCLE[0];
  const Icon = current.Icon;

  return (
    <button
      type="button"
      // The browser check reads this: the label is in the page's language.
      data-theme-choice={current.value}
      onClick={(event) => {
        const change = () => setTheme(next.value);
        const seen = next.value === "system" ? systemTheme : next.value;
        // Nothing to reveal when the page looks the same after the press.
        if (seen === resolvedTheme) change();
        else flip(event.currentTarget, change);
      }}
      aria-label={fill(text.label, {
        current: text[current.value],
        next: text[next.value],
      })}
      title={fill(text.title, { current: text[current.value] })}
      className="press bg-faint text-foreground hover:text-primary grid size-11 place-items-center rounded-full transition-colors"
    >
      <Icon aria-hidden className="size-4" />
    </button>
  );
}
