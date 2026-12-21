"use client";

import { X } from "lucide-react";
import { input, secondary } from "@/components/ui/styles";
import type { Field } from "@/lib/api/profiles";
import { fieldInputNotes } from "@/lib/fieldValues";
import { FieldTypeBadge } from "./FieldTypeBadge";

export type AttributeRow = { id: string; code: string; value: string };

export function ProfileAttributeRow({
  row,
  field,
  options,
  error,
  onChange,
  onRemove,
}: {
  row: AttributeRow;
  field?: Field;
  options: Field[];
  error?: string;
  onChange: (row: AttributeRow) => void;
  onRemove: () => void;
}) {
  const valueLabel = field ? `Giá trị ${field.label}` : "Giá trị";
  const hintId = `${row.id}-hint`;
  const errorId = `${row.id}-error`;
  const valueProps = {
    className: input,
    value: row.value,
    "aria-label": valueLabel,
    "aria-invalid": !!error,
    "aria-describedby": error ? `${hintId} ${errorId}` : hintId,
    required: field?.required,
  };

  return (
    <div className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-3 rounded-control border border-line p-3 lg:grid-cols-[minmax(0,1fr)_8rem_minmax(0,1.3fr)_auto]">
      <select
        className={input}
        aria-label="Chọn thuộc tính"
        value={row.code}
        disabled={field?.required}
        required
        onChange={(event) =>
          onChange({ ...row, code: event.target.value, value: "" })
        }
      >
        <option value="">Chọn thuộc tính</option>
        {options.map((option) => (
          <option key={option.id} value={option.code}>
            {option.label}
            {option.required ? " *" : ""}
          </option>
        ))}
      </select>
      <div className="col-start-1 row-start-2 flex min-h-9 items-center text-sm text-muted lg:col-auto lg:row-auto">
        {field ? <FieldTypeBadge type={field.type} /> : "—"}
      </div>
      <div className="col-span-full grid min-w-0 gap-1.5 lg:col-span-1">
        {field?.type === "BOOLEAN" ? (
          <select
            {...valueProps}
            onChange={(event) =>
              onChange({ ...row, value: event.target.value })
            }
          >
            <option value="">Chọn giá trị</option>
            <option value="true">Đúng</option>
            <option value="false">Sai</option>
          </select>
        ) : (
          <input
            {...valueProps}
            disabled={!field}
            placeholder="Nhập giá trị"
            type={
              field?.type === "DATE"
                ? "date"
                : field?.type === "DATETIME"
                  ? "datetime-local"
                  : "text"
            }
            step={field?.type === "DATETIME" ? "1" : undefined}
            inputMode={
              field?.type === "DECIMAL"
                ? "decimal"
                : field?.type === "INTEGER"
                  ? "numeric"
                  : undefined
            }
            onChange={(event) =>
              onChange({ ...row, value: event.target.value })
            }
          />
        )}
        {field && (
          <span id={hintId} className="text-xs text-muted">
            {fieldInputNotes[field.type]}
          </span>
        )}
        {error && (
          <span id={errorId} role="alert" className="text-sm text-danger">
            {error}
          </span>
        )}
      </div>
      <button
        type="button"
        className={`${secondary} col-start-2 row-start-1 self-start border-danger/30 bg-danger-soft text-danger lg:col-auto lg:row-auto`}
        aria-label={
          field ? `Bỏ thuộc tính ${field.label}` : "Bỏ dòng thuộc tính"
        }
        title="Bỏ thuộc tính"
        disabled={field?.required}
        onClick={onRemove}
      >
        <X size={15} aria-hidden="true" />
      </button>
    </div>
  );
}
