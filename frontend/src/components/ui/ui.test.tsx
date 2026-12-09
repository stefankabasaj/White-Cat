import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { Button } from "./button";
import { DataTable, type Column } from "./data-table";
import { EmptyState } from "./empty-state";
import { Field, Input } from "./field";

interface Row {
  id: string;
  name: string;
}
const columns: Column<Row>[] = [{ key: "name", header: "Name", sortKey: "name", render: (r) => r.name }];

describe("DataTable", () => {
  it("shows skeleton rows while the first load is pending", () => {
    render(<DataTable columns={columns} rows={undefined} rowKey={(r) => r.id} loading empty={<p>empty</p>} />);
    expect(screen.queryByText("empty")).not.toBeInTheDocument();
    expect(document.querySelectorAll("tbody tr")).toHaveLength(6);
  });

  it("shows the empty state when there are no rows", () => {
    render(<DataTable columns={columns} rows={[]} rowKey={(r) => r.id} loading={false} empty={<EmptyState title="Nothing here" />} />);
    expect(screen.getByText("Nothing here")).toBeInTheDocument();
  });

  it("shows an error with a working retry", async () => {
    const onRetry = vi.fn();
    render(<DataTable columns={columns} rows={undefined} rowKey={(r) => r.id} loading={false} error={new Error("boom")} onRetry={onRetry} empty={null} />);
    expect(screen.getByRole("alert")).toHaveTextContent("boom");
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it("calls onSort for sortable headers and reports aria-sort", async () => {
    const onSort = vi.fn();
    render(
      <DataTable columns={columns} rows={[{ id: "1", name: "Acme" }]} rowKey={(r) => r.id} loading={false} sort={{ key: "name", dir: "asc" }} onSort={onSort} empty={null} />,
    );
    expect(screen.getByRole("columnheader", { name: "Name" })).toHaveAttribute("aria-sort", "ascending");
    await userEvent.click(screen.getByRole("button", { name: /name/i }));
    expect(onSort).toHaveBeenCalledWith("name");
  });

  it("paginates and disables out-of-range buttons", async () => {
    const onChange = vi.fn();
    render(
      <DataTable
        columns={columns}
        rows={[{ id: "1", name: "Acme" }]}
        rowKey={(r) => r.id}
        loading={false}
        empty={null}
        pagination={{ page: 0, size: 25, totalItems: 60, totalPages: 3, onChange }}
      />,
    );
    expect(screen.getByText("1–25 of 60")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Previous page" })).toBeDisabled();
    await userEvent.click(screen.getByRole("button", { name: "Next page" }));
    expect(onChange).toHaveBeenCalledWith(1);
  });
});

describe("form primitives", () => {
  it("associates the label with the input and shows errors", () => {
    render(
      <Field label="Email" error="Enter a valid email address">
        <Input invalid />
      </Field>,
    );
    expect(screen.getByLabelText("Email")).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByRole("alert")).toHaveTextContent("Enter a valid email address");
  });

  it("disables the button and marks it busy while loading", () => {
    render(<Button loading>Save</Button>);
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Save" })).toHaveAttribute("aria-busy", "true");
  });
});
