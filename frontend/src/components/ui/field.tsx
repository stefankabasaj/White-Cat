"use client";

import {
  createContext,
  forwardRef,
  useContext,
  useId,
  type InputHTMLAttributes,
  type ReactNode,
  type SelectHTMLAttributes,
  type TextareaHTMLAttributes,
} from "react";
import { cn } from "@/lib/cn";

const FieldContext = createContext<{ invalid?: boolean; descriptionId?: string; required?: boolean }>({});

function useFieldProps(invalid?: boolean, describedBy?: string, required?: boolean) {
  const field = useContext(FieldContext);
  return {
    invalid: Boolean(invalid || field.invalid),
    describedBy: [describedBy, field.descriptionId].filter(Boolean).join(" ") || undefined,
    required: required || field.required || undefined,
  };
}

const control =
  "w-full rounded-md border bg-bg px-2.5 text-[13px] text-fg placeholder:text-fg-subtle transition-colors " +
  "hover:border-border-strong focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25 " +
  "disabled:cursor-not-allowed disabled:bg-surface-2 disabled:opacity-70";

function controlClass(invalid: boolean | undefined, extra?: string) {
  return cn(control, invalid ? "border-danger focus:border-danger focus:ring-danger/25" : "border-border-strong", extra);
}

/** Wraps a control in a <label> (implicit association) and shows hint / error text beneath it. */
export function Field({
  label,
  error,
  hint,
  required,
  children,
  className,
}: {
  label: string;
  error?: string;
  hint?: string;
  required?: boolean;
  children: ReactNode;
  className?: string;
}) {
  const descriptionId = useId();
  return (
    <div className={cn("grid gap-1.5", className)}>
      <label className="grid gap-1.5">
        <span className="text-xs font-medium text-fg-muted">
          {label}
          {required ? <span className="ml-0.5 text-fg-subtle"> *</span> : null}
        </span>
        <FieldContext.Provider value={{ invalid: Boolean(error), descriptionId: error || hint ? descriptionId : undefined, required }}>
          {children}
        </FieldContext.Provider>
      </label>
      {error ? (
        <p id={descriptionId} role="alert" className="text-xs text-danger">
          {error}
        </p>
      ) : hint ? (
        <p id={descriptionId} className="text-xs text-fg-subtle">{hint}</p>
      ) : null}
    </div>
  );
}

export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  invalid?: boolean;
}

export const Input = forwardRef<HTMLInputElement, InputProps>(function Input({ invalid, className, "aria-describedby": describedBy, "aria-required": required, ...rest }, ref) {
  const field = useFieldProps(invalid, describedBy, required === true || required === "true" || rest.required);
  return <input ref={ref} aria-invalid={field.invalid || undefined} aria-describedby={field.describedBy} aria-required={field.required} className={controlClass(field.invalid, cn("h-8", className))} {...rest} />;
});

export interface SelectProps extends SelectHTMLAttributes<HTMLSelectElement> {
  invalid?: boolean;
}

export const Select = forwardRef<HTMLSelectElement, SelectProps>(function Select({ invalid, className, children, "aria-describedby": describedBy, "aria-required": required, ...rest }, ref) {
  const field = useFieldProps(invalid, describedBy, required === true || required === "true" || rest.required);
  return (
    <select ref={ref} aria-invalid={field.invalid || undefined} aria-describedby={field.describedBy} aria-required={field.required} className={controlClass(field.invalid, cn("h-8 pr-7", className))} {...rest}>
      {children}
    </select>
  );
});

export interface TextareaProps extends TextareaHTMLAttributes<HTMLTextAreaElement> {
  invalid?: boolean;
}

export const Textarea = forwardRef<HTMLTextAreaElement, TextareaProps>(function Textarea({ invalid, className, "aria-describedby": describedBy, "aria-required": required, ...rest }, ref) {
  const field = useFieldProps(invalid, describedBy, required === true || required === "true" || rest.required);
  return <textarea ref={ref} aria-invalid={field.invalid || undefined} aria-describedby={field.describedBy} aria-required={field.required} className={controlClass(field.invalid, cn("min-h-20 py-2", className))} {...rest} />;
});
