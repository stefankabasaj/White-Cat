"use client";

import { useState } from "react";
import type { SortState } from "@/components/ui/data-table";

/** Search / filter / sort / page state for server-paginated tables. Any change except paging resets to page 0. */
export function useListState(defaultSort: SortState, defaultSize = 25) {
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState("");
  const [sort, setSort] = useState<SortState>(defaultSort);
  const [page, setPage] = useState(0);

  return {
    q,
    filter,
    sort,
    page,
    size: defaultSize,
    setQ: (value: string) => {
      setQ(value);
      setPage(0);
    },
    setFilter: (value: string) => {
      setFilter(value);
      setPage(0);
    },
    toggleSort: (key: string) => {
      setSort((current) => (current.key === key ? { key, dir: current.dir === "asc" ? "desc" : "asc" } : { key, dir: "asc" }));
      setPage(0);
    },
    setPage,
  };
}
