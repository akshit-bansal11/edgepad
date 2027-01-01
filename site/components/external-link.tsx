import type { ReactNode } from "react";
import common from "@/i18n/en/common";

/** A link out of the site, in running text. Opens a new tab, and tells the new page nothing. */
export function ExternalLink({
  href,
  newTab = common["link.newTab"],
  children,
}: {
  href: string;
  /** The screen-reader warning, where the page is not in English. */
  newTab?: string;
  children: ReactNode;
}) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noreferrer noopener"
      className="text-primary decoration-primary/40 hover:decoration-primary rounded-sm font-bold underline underline-offset-4"
    >
      {children}
      <span className="sr-only"> {newTab}</span>
    </a>
  );
}
