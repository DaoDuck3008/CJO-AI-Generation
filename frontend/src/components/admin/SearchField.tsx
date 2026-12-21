"use client";

import { Search, X } from "lucide-react";
import { input } from "@/components/ui/styles";

export function SearchField({
  value,
  onChange,
  onClear,
  placeholder,
  ariaLabel,
  maxLength,
  className = "",
}: {
  value: string;
  onChange: (value: string) => void;
  onClear?: () => void;
  placeholder?: string;
  ariaLabel?: string;
  maxLength?: number;
  className?: string;
}) {
  return (
    <span className={`relative block ${className}`}>
      <Search
        size={15}
        aria-hidden="true"
        className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted"
      />
      <input
        type="search"
        aria-label={ariaLabel}
        maxLength={maxLength}
        placeholder={placeholder}
        className={`${input} pl-9 ${value ? "pr-8" : ""}`}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      {value && (
        <button
          type="button"
          aria-label="Xóa từ khóa"
          onClick={() => {
            onChange("");
            onClear?.();
          }}
          className="absolute top-1/2 right-2 -translate-y-1/2 rounded p-0.5 text-muted hover:bg-neutral-soft hover:text-foreground"
        >
          <X size={14} aria-hidden="true" />
        </button>
      )}
    </span>
  );
}
