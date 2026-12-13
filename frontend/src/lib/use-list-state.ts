"use client";

import { useState } from "react";
import type { SortState } from "@/components/ui/data-table";

/** Server-side table state. Changing search, filter or sort resets pagination. */
export function useListState(defaultSort: SortState, defaultSize = 25) {
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState("");
  const [sort, setSort] = useState<SortState>(defaultSort);
  const [page, setPage] = useState(0);

  return {
    q: query,
    filter,
    sort,
    page,
    size: defaultSize,
    setQ: (value: string) => {
      setQuery(value);
      setPage(0);
    },
    setFilter: (value: string) => {
      setFilter(value);
      setPage(0);
    },
    toggleSort: (key: string) => {
      setSort((current) => {
        const dir = current.key === key && current.dir === "asc" ? "desc" : "asc";
        return { key, dir };
      });
      setPage(0);
    },
    setPage,
  };
}
