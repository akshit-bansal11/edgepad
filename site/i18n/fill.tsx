import { Children, type ReactNode } from "react";

/*
  The one pattern for a string with something inside it: a {name} placeholder. A link or
  bold text is its own element, handed to rich() by name, so translators move it where
  their sentence needs it and no string is ever parsed as HTML.
*/
const PLACEHOLDER = /\{(\w+)\}/;

/** Plain values into a plain string. */
export function fill(
  template: string,
  values: Record<string, string | number>,
): string {
  return template
    .split(PLACEHOLDER)
    .map((part, index) => (index % 2 ? String(values[part] ?? `{${part}}`) : part))
    .join("");
}

/** React nodes into a string's placeholders. toArray gives each part its key. */
export function rich(template: string, slots: Record<string, ReactNode>) {
  return Children.toArray(
    template
      .split(PLACEHOLDER)
      .map((part, index) => {
        if (index % 2 === 0) return part;
        // A slot may be empty on purpose (null), which is not the same as missing.
        return Object.hasOwn(slots, part) ? slots[part] : `{${part}}`;
      }),
  );
}
