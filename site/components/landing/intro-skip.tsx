"use client";

import { useEffect } from "react";

const end = () => {
  document.documentElement.dataset.intro = "seen";
};

/** The way out of the introduction: this button, Escape, or a press anywhere. */
export function IntroSkip({ label }: { label: string }) {
  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") end();
    };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, []);

  return (
    <button type="button" className="intro-skip press" onClick={end}>
      {label}
    </button>
  );
}
