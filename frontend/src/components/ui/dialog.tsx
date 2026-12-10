"use client";

import { X } from "lucide-react";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Button } from "./button";
import { describeError } from "@/lib/api";

/** Opens/closes a native <dialog> from React state. showModal() gives a focus trap, Esc and inert page. */
function useDialog(open: boolean, onClose: () => void, dismissible = true) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    if (!open && dialog.open) dialog.close();
  }, [open]);
  return {
    ref,
    props: {
      onCancel: (event: React.SyntheticEvent<HTMLDialogElement>) => {
        event.preventDefault();
        if (dismissible) onClose();
      },
      onClick: (event: React.MouseEvent<HTMLDialogElement>) => {
        // a click on the backdrop targets the <dialog> element itself
        if (dismissible && event.target === ref.current) onClose();
      },
    },
  };
}

/** Right-hand slide-over used for create/edit forms. Children stay mounted; reset forms with `key`. */
export function Sheet({
  open,
  onClose,
  title,
  description,
  children,
  footer,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  description?: string;
  children: ReactNode;
  footer?: ReactNode;
}) {
  const { ref, props } = useDialog(open, onClose);
  return (
    <dialog ref={ref} className="sheet" aria-label={title} {...props}>
      <div className="flex h-full flex-col">
        <div className="flex items-start justify-between gap-4 border-b border-border px-5 py-4">
          <div className="min-w-0">
            <h2 className="text-sm font-semibold text-fg">{title}</h2>
            {description ? <p className="mt-0.5 text-xs text-fg-subtle">{description}</p> : null}
          </div>
          <Button variant="ghost" size="sm" onClick={onClose} aria-label="Close" className="-mr-2 px-1.5">
            <X className="size-4" />
          </Button>
        </div>
        <div className="min-h-0 flex-1 overflow-y-auto px-5 py-5">{children}</div>
        {footer ? <div className="border-t border-border bg-surface px-5 py-3">{footer}</div> : null}
      </div>
    </dialog>
  );
}

export function ConfirmDialog({
  open,
  onClose,
  title,
  description,
  confirmLabel = "Confirm",
  destructive = false,
  onConfirm,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  description: string;
  confirmLabel?: string;
  destructive?: boolean;
  onConfirm: () => Promise<void> | void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const pending = useRef(false);

  function dismiss() {
    if (pending.current) return;
    setError(null);
    onClose();
  }

  const { ref, props } = useDialog(open, dismiss, !busy);

  async function confirm() {
    if (pending.current) return;
    pending.current = true;
    setBusy(true);
    setError(null);
    try {
      await onConfirm();
      onClose();
    } catch (cause) {
      setError(describeError(cause));
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }

  return (
    <dialog ref={ref} className="modal" aria-label={title} {...props}>
      <div className="p-5">
        <h2 className="text-sm font-semibold text-fg">{title}</h2>
        <p className="mt-1.5 text-[13px] text-fg-muted">{description}</p>
        {error ? <p role="alert" className="mt-3 text-xs text-danger">{error}</p> : null}
        <div className="mt-5 flex justify-end gap-2">
          <Button onClick={dismiss} disabled={busy}>
            Cancel
          </Button>
          <Button variant={destructive ? "danger" : "primary"} onClick={confirm} loading={busy}>
            {confirmLabel}
          </Button>
        </div>
      </div>
    </dialog>
  );
}
