"use client";

import type { ComponentProps } from "react";

/** A native <details> that Escape closes, with focus back on its button. */
export function EscapeDetails(props: ComponentProps<"details">) {
  return (
    <details
      {...props}
      onKeyDown={(event) => {
        const menu = event.currentTarget;
        if (event.key !== "Escape" || !menu.open) return;
        menu.open = false;
        menu.querySelector("summary")?.focus();
      }}
    />
  );
}
