import type { ComponentProps } from "react";
import shell from "@/i18n/en/docs/shell";
import { cn } from "@/lib/utils";

/**
 * A table is the one thing allowed to be wider than the page, so each one carries its
 * own horizontal scroll container rather than letting the body scroll sideways.
 */
export function Table({
  className,
  label = shell["docs.shell.tableScroll"],
  ...props
}: ComponentProps<"table"> & {
  /** The name of the region that scrolls; English where the page is English only. */
  label?: string;
}) {
  return (
    // A named section is a region; focusable so a keyboard can scroll it. biome.json
    // allows the tabIndex for this file only. The card surface sits on the wrapper so
    // the edge fade (DES-D26) masks the scrolling content, not the card.
    <div className="bg-card shadow-card w-full overflow-hidden rounded-[var(--radius-card)]">
      <section
        tabIndex={0}
        aria-label={label}
        className="scroll-fade-x w-full overflow-x-auto"
      >
        <table
          data-slot="table"
          className={cn("w-full caption-bottom text-sm", className)}
          {...props}
        />
      </section>
    </div>
  );
}

export function TableHeader({ className, ...props }: ComponentProps<"thead">) {
  return <thead className={cn("[&_tr]:border-b", className)} {...props} />;
}

export function TableBody({ className, ...props }: ComponentProps<"tbody">) {
  return <tbody className={cn("[&_tr:last-child]:border-0", className)} {...props} />;
}

export function TableRow({ className, ...props }: ComponentProps<"tr">) {
  return <tr className={cn("border-line border-b", className)} {...props} />;
}

export function TableHead({ className, ...props }: ComponentProps<"th">) {
  return (
    <th
      className={cn(
        "text-dim h-11 px-4 text-start align-middle text-[0.8125rem] font-bold whitespace-nowrap",
        className,
      )}
      {...props}
    />
  );
}

export function TableCell({ className, ...props }: ComponentProps<"td">) {
  return <td className={cn("px-4 py-3 align-top", className)} {...props} />;
}

export function TableCaption({ className, ...props }: ComponentProps<"caption">) {
  return (
    <caption className={cn("text-dim px-4 pt-1 pb-4 text-sm", className)} {...props} />
  );
}
