"use client";

import { Plus, Trash2 } from "lucide-react";
import { input, secondary, squareButton } from "@/components/ui/styles";
import type { Field, FieldType } from "@/lib/api/profiles";
import {
  operators,
  type Condition,
  type Expression,
  type Operator,
} from "@/lib/api/segments";
import {
  fieldInputNotes,
  normalizeFieldValue,
  toDateInputValue,
  toDateTimeLocalInputValue,
} from "@/lib/fieldValues";

export const blank = (): Condition => ({
  fieldId: 0,
  operator: "EQ",
  values: [""],
});
const basic: Operator[] = ["EQ", "NE", "IN", "EMPTY", "NOT_EMPTY"];
const range: Operator[] = ["GT", "GTE", "LT", "LTE"];
const isEmpty = (operator: Operator) =>
  operator === "EMPTY" || operator === "NOT_EMPTY";
const hints: Partial<Record<FieldType, string>> = {
  BOOLEAN: "true hoặc false",
  DECIMAL: "Ví dụ 125000.5",
};

export function prepareExpression(
  expression: Expression,
  allFields: Field[],
): Expression {
  const byId = new Map(allFields.map((field) => [field.id, field]));
  return {
    ...expression,
    conditions: expression.conditions.map((condition) => {
      const field = byId.get(condition.fieldId);
      if (!field) return condition;
      return {
        ...condition,
        values: condition.values.map((value) =>
          normalizeFieldValue(field.type, value),
        ),
      };
    }),
  };
}

/** Đủ thuộc tính và giá trị để gửi truy vấn. */
export function isComplete({ conditions }: Expression) {
  return conditions.every(
    ({ fieldId, operator, values }) =>
      fieldId > 0 && (isEmpty(operator) || values.every(Boolean)),
  );
}

/** Danh sách điều kiện lọc theo thuộc tính, dùng cho Segment và trang Hồ sơ. */
export function ConditionList({
  conditions,
  fields,
  errorAt,
  onChange,
}: {
  conditions: Condition[];
  fields: Field[] | undefined;
  errorAt: (field: string) => string | undefined;
  onChange: (conditions: Condition[]) => void;
}) {
  const change = (index: number, value: Condition) =>
    onChange(
      conditions.map((condition, i) => (i === index ? value : condition)),
    );

  return (
    <div className="space-y-4">
      {conditions.map((condition, index) => {
        const field = fields?.find(({ id }) => id === condition.fieldId);
        const available =
          field && !["TEXT", "BOOLEAN"].includes(field.type)
            ? [...basic, ...range]
            : basic;
        return (
          <div
            key={index}
            className="space-y-2 rounded-control border border-line bg-surface-subtle p-3"
          >
            <div className="grid gap-2 sm:grid-cols-2">
              <label className="text-sm">
                Thuộc tính
                <select
                  className={input}
                  value={condition.fieldId}
                  onChange={(event) =>
                    change(index, {
                      ...blank(),
                      fieldId: Number(event.target.value),
                    })
                  }
                >
                  <option value={0}>Chọn thuộc tính</option>
                  {condition.fieldId !== 0 && !field && (
                    <option value={condition.fieldId}>
                      Thuộc tính #{condition.fieldId}
                    </option>
                  )}
                  {fields?.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.label}
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-sm">
                Toán tử
                <select
                  className={input}
                  value={condition.operator}
                  onChange={(event) => {
                    const operator = event.target.value as Operator;
                    change(index, {
                      ...condition,
                      operator,
                      values: isEmpty(operator) ? [] : [""],
                    });
                  }}
                >
                  {!available.includes(condition.operator) && (
                    <option value={condition.operator}>
                      {operators[condition.operator]}
                    </option>
                  )}
                  {available.map((operator) => (
                    <option key={operator} value={operator}>
                      {operators[operator]}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            {!isEmpty(condition.operator) && (
              <label className="block text-sm">
                {condition.operator === "IN"
                  ? "Giá trị (mỗi dòng một mục)"
                  : "Giá trị"}
                {condition.operator === "IN" ? (
                  <textarea
                    className={input}
                    rows={3}
                    value={condition.values.join("\n")}
                    onChange={(event) =>
                      change(index, {
                        ...condition,
                        values: event.target.value.split("\n"),
                      })
                    }
                  />
                ) : field?.type === "BOOLEAN" ? (
                  <select
                    className={input}
                    value={condition.values[0] ?? ""}
                    onChange={(event) =>
                      change(index, {
                        ...condition,
                        values: [event.target.value],
                      })
                    }
                  >
                    <option value="">Chọn giá trị</option>
                    <option value="true">Đúng</option>
                    <option value="false">Sai</option>
                  </select>
                ) : field?.type === "DATE" ? (
                  <input
                    type="date"
                    className={input}
                    value={toDateInputValue(condition.values[0] ?? "")}
                    onChange={(event) =>
                      change(index, {
                        ...condition,
                        values: [event.target.value],
                      })
                    }
                  />
                ) : field?.type === "DATETIME" ? (
                  <input
                    type="datetime-local"
                    className={input}
                    value={toDateTimeLocalInputValue(condition.values[0] ?? "")}
                    onChange={(event) =>
                      change(index, {
                        ...condition,
                        values: [event.target.value],
                      })
                    }
                  />
                ) : (
                  <input
                    className={input}
                    inputMode={
                      field?.type === "DECIMAL"
                        ? "decimal"
                        : field?.type === "INTEGER"
                          ? "numeric"
                          : undefined
                    }
                    placeholder={field ? hints[field.type] : undefined}
                    value={condition.values[0] ?? ""}
                    onChange={(event) =>
                      change(index, {
                        ...condition,
                        values: [event.target.value],
                      })
                    }
                  />
                )}
                {field && (
                  <span className="mt-1 block text-xs text-muted">
                    {condition.operator === "IN"
                      ? field.type === "BOOLEAN"
                        ? "Mỗi dòng nhập true hoặc false"
                        : `${fieldInputNotes[field.type]} (mỗi dòng một mục)`
                      : fieldInputNotes[field.type]}
                  </span>
                )}
              </label>
            )}
            {errorAt(`conditions.${index}`) && (
              <p role="alert" className="text-sm text-danger">
                {errorAt(`conditions.${index}`)}
              </p>
            )}
            <button
              type="button"
              className={`${squareButton} text-danger`}
              title="Bỏ điều kiện"
              aria-label={`Bỏ điều kiện ${index + 1}`}
              disabled={conditions.length === 1}
              onClick={() => onChange(conditions.filter((_, i) => i !== index))}
            >
              <Trash2 size={15} aria-hidden="true" />
            </button>
          </div>
        );
      })}
      <button
        type="button"
        className={secondary}
        disabled={conditions.length >= 30}
        onClick={() => onChange([...conditions, blank()])}
      >
        <Plus size={15} aria-hidden="true" />
        Thêm điều kiện
      </button>
    </div>
  );
}
