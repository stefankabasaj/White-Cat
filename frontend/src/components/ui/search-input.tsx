"use client";

import { Search } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { cn } from "@/lib/cn";

/** Debounced search box. The parent owns the committed value; reset it from outside by changing `key`. */
export function SearchInput({
  value,
  onChange,
  placeholder = "Search…",
  className,
}: {
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  className?: string;
}) {
  const [draft, setDraft] = useState(value);
  const latestOnChange = useRef(onChange);
  const committed = useRef(value);

  useEffect(() => {
    latestOnChange.current = onChange;
    committed.current = value;
  });

  useEffect(() => {
    const timer = window.setTimeout(() => {
      if (draft !== committed.current) latestOnChange.current(draft);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [draft]);

  return (
    <div className={cn("relative", className)}>
      <Search className="pointer-events-none absolute top-1/2 left-2.5 size-3.5 -translate-y-1/2 text-fg-subtle" aria-hidden />
      <input
        type="search"
        value={draft}
        onChange={(event) => setDraft(event.target.value)}
        placeholder={placeholder}
        aria-label={placeholder}
        className="h-8 w-full rounded-md border border-border-strong bg-bg pr-2.5 pl-8 text-[13px] text-fg placeholder:text-fg-subtle hover:border-border-strong focus:border-accent focus:ring-2 focus:ring-accent/25 focus:outline-none"
      />
    </div>
  );
}
