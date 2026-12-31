"use client";

import * as TabsPrimitive from "@radix-ui/react-tabs";
import type { ComponentProps } from "react";
import { cn } from "@/lib/utils";

export function Tabs({
  className,
  ...props
}: ComponentProps<typeof TabsPrimitive.Root>) {
  return (
    <TabsPrimitive.Root
      data-slot="tabs"
      className={cn("flex flex-col gap-4", className)}
      {...props}
    />
  );
}

export function TabsList({
  className,
  ...props
}: ComponentProps<typeof TabsPrimitive.List>) {
  return (
    <TabsPrimitive.List
      data-slot="tabs-list"
      className={cn(
        "bg-faint flex w-fit max-w-full flex-wrap rounded-3xl p-1",
        className,
      )}
      {...props}
    />
  );
}

export function TabsTrigger({
  className,
  ...props
}: ComponentProps<typeof TabsPrimitive.Trigger>) {
  return (
    <TabsPrimitive.Trigger
      data-slot="tabs-trigger"
      className={cn(
        // A segmented control. Both states are ink: dim on faint does not pass 4.5:1.
        "press text-foreground min-h-11 rounded-full px-5 text-[0.9375rem] transition-colors",
        "data-[state=active]:bg-card data-[state=active]:shadow-card data-[state=active]:font-bold",
        className,
      )}
      {...props}
    >
      {/* DES-D29: a hidden bold copy in the same grid cell reserves the bold width, so
          selecting a tab does not shift the row. */}
      <span className="grid">
        <span className="col-start-1 row-start-1">{props.children}</span>
        <span aria-hidden className="invisible col-start-1 row-start-1 font-bold">
          {props.children}
        </span>
      </span>
    </TabsPrimitive.Trigger>
  );
}

export function TabsContent({
  className,
  ...props
}: ComponentProps<typeof TabsPrimitive.Content>) {
  return (
    // Every panel stays in the HTML, for search engines and the docs search.
    <TabsPrimitive.Content
      data-slot="tabs-content"
      forceMount
      className={cn("data-[state=inactive]:hidden", className)}
      {...props}
    />
  );
}
