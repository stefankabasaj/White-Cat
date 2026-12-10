import { describe, expect, it } from "vitest";
import { actionLabel, enumLabel, formatDate, formatMoney, formatPercent, formatRelative, initials, isOverdue, monthLabel } from "./format";

describe("format", () => {
  it("formats money with the organization currency", () => {
    expect(formatMoney(1500, "USD")).toBe("$1,500");
    expect(formatMoney(1500.5, "USD")).toBe("$1,500.50");
    expect(formatMoney(250, "USD", { exact: true })).toBe("$250.00");
    expect(formatMoney(299.99, "USD", { exact: true })).toBe("$299.99");
    expect(formatMoney(1_250_000, "USD", { compact: true })).toBe("$1.3M");
  });

  it("falls back for invalid currency codes instead of throwing", () => {
    expect(formatMoney(10, "??")).toContain("10");
  });

  it("formats ratios as whole percents and null as a dash", () => {
    expect(formatPercent(0.456)).toBe("46%");
    expect(formatPercent(null)).toBe("—");
  });

  it("does not shift date-only values across timezones", () => {
    expect(formatDate("2026-03-05")).toBe("Mar 5, 2026");
    expect(formatDate(null)).toBe("—");
    expect(formatDate("garbage")).toBe("—");
  });

  it("describes relative time", () => {
    const now = new Date("2026-06-01T12:00:00Z");
    expect(formatRelative("2026-06-01T11:59:50Z", now)).toBe("just now");
    expect(formatRelative("2026-06-01T11:30:00Z", now)).toBe("30m ago");
    expect(formatRelative("2026-06-01T07:00:00Z", now)).toBe("5h ago");
    expect(formatRelative("2026-05-29T12:00:00Z", now)).toBe("3d ago");
  });

  it("detects overdue close dates against the viewer's today", () => {
    const now = new Date(2026, 5, 10, 15, 0, 0);
    expect(isOverdue("2026-06-09", now)).toBe(true);
    expect(isOverdue("2026-06-10", now)).toBe(false);
    expect(isOverdue(null, now)).toBe(false);
  });

  it("builds initials and month labels", () => {
    expect(initials("Ada Lovelace")).toBe("AL");
    expect(initials("  cher ")).toBe("C");
    expect(initials("")).toBe("?");
    expect(monthLabel("2026-03")).toBe("Mar");
  });

  it("maps known audit actions and passes unknown ones through", () => {
    expect(actionLabel("deal.stage_changed")).toBe("Moved a deal");
    expect(actionLabel("something.new")).toBe("something.new");
  });

  it("handles invalid numbers and calendar dates without misleading output", () => {
    expect(formatMoney(Number.NaN, "USD")).toBe("—");
    expect(formatMoney(Infinity, "USD")).toBe("—");
    expect(formatPercent(Infinity)).toBe("—");
    expect(formatDate("2026-02-30")).toBe("—");
    expect(formatDate("2024-02-29")).toBe("Feb 29, 2024");
    expect(isOverdue("2026-02-30", new Date(2026, 5, 1))).toBe(false);
    expect(monthLabel("2026-13")).toBe("2026-13");
    expect(actionLabel("toString")).toBe("toString");
    expect(initials("😀 Smith")).toBe("😀S");
    expect(formatRelative("2026-06-03T12:00:00Z", new Date("2026-06-01T12:00:00Z"))).not.toBe("just now");
  });

  it("humanizes enum values", () => {
    expect(enumLabel("IN_PROGRESS")).toBe("In progress");
    expect(enumLabel("ON_HOLD")).toBe("On hold");
    expect(enumLabel("TODO")).toBe("To do");
    expect(enumLabel("HIGH")).toBe("High");
  });
});
