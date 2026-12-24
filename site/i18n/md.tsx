import { Children, type ReactNode } from "react";
import { C } from "@/components/section";

/*
  The markup a docs sentence may carry, so that it stays one whole string for translators:
  **bold**, *emphasis*, `code`, [link text](name) and {name}. The name in a link or a
  placeholder is a slot the page fills. Everything becomes a React element; nothing is
  ever parsed as HTML.
*/
const TOKEN = /(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*|\[[^\]]+\]\(\w+\)|\{\w+\})/;

export type Slots = Record<string, ReactNode | ((text: ReactNode) => ReactNode)>;

/** "plain" leaves bold text in the colour around it. */
type Bold = "strong" | "plain";

/** One marked-up piece of a sentence as its element. */
function element(part: string, slots: Slots, bold: Bold): ReactNode {
  if (part.startsWith("**")) {
    const inner = md(part.slice(2, -2), slots, bold);
    const className = bold === "plain" ? undefined : "text-foreground";
    return <strong className={className}>{inner}</strong>;
  }
  if (part.startsWith("`")) return <C>{part.slice(1, -1)}</C>;
  if (part.startsWith("*")) return <em>{md(part.slice(1, -1), slots, bold)}</em>;
  const link = /^\[([^\]]+)\]\((\w+)\)$/.exec(part);
  const name = link?.[2] ?? part.slice(1, -1);
  // A slot may be empty on purpose (null), which is not the same as missing.
  if (!Object.hasOwn(slots, name)) return part;
  const slot = slots[name];
  return typeof slot === "function" ? slot(md(link?.[1] ?? "", slots, bold)) : slot;
}

/** toArray gives each element its key. */
export function md(
  template: string,
  slots: Slots = {},
  bold: Bold = "strong",
): ReactNode {
  return Children.toArray(
    template
      .split(TOKEN)
      .map((part, i) => (i % 2 ? element(part, slots, bold) : part)),
  );
}
