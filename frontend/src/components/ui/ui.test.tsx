import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { Button } from "./button";
import { DataTable, type Column } from "./data-table";
import { EmptyState } from "./empty-state";
import { ConfirmDialog } from "./dialog";
import { Field, Input } from "./field";
import { Menu, MenuItem } from "./menu";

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

  it("keeps existing rows visible and shows a retry when a refresh fails", async () => {
    const retry = vi.fn();
    render(<DataTable columns={columns} rows={[{ id: "1", name: "Acme" }]} rowKey={(r) => r.id} loading={false}
      error={new Error("Refresh failed")} onRetry={retry} empty={null} />);
    expect(screen.getByText("Acme")).toBeInTheDocument();
    expect(screen.getByRole("alert")).toHaveTextContent("Refresh failed");
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(retry).toHaveBeenCalledOnce();
  });

  it("does not open a row when its own action button is clicked", async () => {
    const onRowClick = vi.fn();
    const action = vi.fn();
    const actionColumns: Column<Row>[] = [{ key: "name", header: "Name", render: (r) => <button onClick={action}>{r.name}</button> }];
    render(<DataTable columns={actionColumns} rows={[{ id: "1", name: "Acme" }]} rowKey={(r) => r.id}
      loading={false} onRowClick={onRowClick} empty={null} />);
    await userEvent.click(screen.getByRole("button", { name: "Acme" }));
    expect(action).toHaveBeenCalledOnce();
    expect(onRowClick).not.toHaveBeenCalled();
  });

  it("recovers from a page that disappeared after deleting records", async () => {
    const onChange = vi.fn();
    render(<DataTable columns={columns} rows={[]} rowKey={(r) => r.id} loading={false} empty={<p>empty</p>}
      pagination={{ page: 4, size: 25, totalItems: 26, totalPages: 2, onChange }} />);
    expect(screen.getByText("0 of 26")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Previous page" }));
    expect(onChange).toHaveBeenCalledWith(1);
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

describe("Menu", () => {
  it("moves focus with arrow keys and restores it on Escape", async () => {
    const select = vi.fn();
    render(<Menu trigger={({ open, toggle }) =>
      <button aria-haspopup="menu" aria-expanded={open} onClick={toggle}>Actions</button>}>
      <MenuItem onSelect={select}>Edit</MenuItem>
      <MenuItem onSelect={select}>Delete</MenuItem>
    </Menu>);
    const trigger = screen.getByRole("button", { name: "Actions" });
    await userEvent.click(trigger);
    const edit = screen.getByRole("menuitem", { name: "Edit" });
    const remove = screen.getByRole("menuitem", { name: "Delete" });
    expect(edit).toHaveFocus();
    await userEvent.keyboard("{ArrowDown}");
    expect(remove).toHaveFocus();
    await userEvent.keyboard("{Home}");
    expect(edit).toHaveFocus();
    await userEvent.keyboard("{Escape}");
    expect(screen.queryByRole("menu")).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
    expect(select).not.toHaveBeenCalled();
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

  it("associates hints and server errors with their controls", () => {
    const { rerender } = render(<Field label="Name" required hint="Use your full name"><Input /></Field>);
    const input = screen.getByRole("textbox");
    expect(input).toHaveAccessibleDescription("Use your full name");
    expect(input).toHaveAttribute("aria-required", "true");
    rerender(<Field label="Name" error="Name is required"><Input /></Field>);
    expect(screen.getByRole("textbox")).toHaveAccessibleDescription("Name is required");
    expect(screen.getByRole("textbox")).toHaveAttribute("aria-invalid", "true");
  });

  it("disables the button and marks it busy while loading", () => {
    render(<Button loading>Save</Button>);
    expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Save" })).toHaveAttribute("aria-busy", "true");
  });
});

describe("ConfirmDialog", () => {
  it("keeps the dialog open after a failed operation and allows retry", async () => {
    const onClose = vi.fn();
    const onConfirm = vi.fn().mockRejectedValueOnce(new Error("Delete failed")).mockResolvedValueOnce(undefined);
    const previous = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, "showModal");
    Object.defineProperty(HTMLDialogElement.prototype, "showModal", {
      configurable: true,
      value(this: HTMLDialogElement) { this.setAttribute("open", ""); },
    });
    try {
      render(<ConfirmDialog open onClose={onClose} title="Delete?" description="This cannot be undone" onConfirm={onConfirm} />);
      await userEvent.click(screen.getByRole("button", { name: "Confirm" }));
      expect(await screen.findByRole("alert")).toHaveTextContent("Delete failed");
      expect(onClose).not.toHaveBeenCalled();
      await userEvent.click(screen.getByRole("button", { name: "Confirm" }));
      await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    } finally {
      if (previous) Object.defineProperty(HTMLDialogElement.prototype, "showModal", previous);
      else Reflect.deleteProperty(HTMLDialogElement.prototype, "showModal");
    }
  });

  it("does not dismiss a pending confirmation on Escape", async () => {
    const onClose = vi.fn();
    let finish!: () => void;
    const onConfirm = () => new Promise<void>((resolve) => { finish = resolve; });
    const previous = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, "showModal");
    Object.defineProperty(HTMLDialogElement.prototype, "showModal", {
      configurable: true,
      value(this: HTMLDialogElement) { this.setAttribute("open", ""); },
    });
    try {
      render(<ConfirmDialog open onClose={onClose} title="Delete?" description="This cannot be undone" onConfirm={onConfirm} />);
      await userEvent.click(screen.getByRole("button", { name: "Confirm" }));
      fireEvent(screen.getByRole("dialog"), new Event("cancel", { cancelable: true }));
      expect(onClose).not.toHaveBeenCalled();
      finish();
      await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    } finally {
      if (previous) Object.defineProperty(HTMLDialogElement.prototype, "showModal", previous);
      else Reflect.deleteProperty(HTMLDialogElement.prototype, "showModal");
    }
  });
});
