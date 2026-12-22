"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { Plus, Trash2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { FlowSteps } from "@/components/admin/FlowSteps";
import { toast } from "react-toastify";
import { Pagination } from "@/components/admin/Pagination";
import { useUnsavedWarning } from "@/components/ui/useUnsavedWarning";
import {
  cell,
  input,
  panel,
  primary,
  secondary,
  squareButton,
} from "@/components/ui/styles";
import {
  display,
  problem,
  profileApi,
  type Field,
  type FieldType,
} from "@/lib/api/profiles";
import {
  operators,
  segmentsApi,
  type Condition,
  type Draft,
  type Expression,
  type Operator,
  type Segment,
} from "@/lib/api/segments";
import {
  fieldInputNotes,
  normalizeFieldValue,
  toDateInputValue,
  toDateTimeLocalInputValue,
} from "@/lib/fieldValues";

const blank = (): Condition => ({ fieldId: 0, operator: "EQ", values: [""] });
const newDraft = (): Draft => ({
  name: "",
  expression: { mode: "ALL", conditions: [blank()] },
});
const basic: Operator[] = ["EQ", "NE", "IN", "EMPTY", "NOT_EMPTY"];
const range: Operator[] = ["GT", "GTE", "LT", "LTE"];
const isEmpty = (operator: Operator) =>
  operator === "EMPTY" || operator === "NOT_EMPTY";
const hints: Partial<Record<FieldType, string>> = {
  BOOLEAN: "true hoặc false",
  DECIMAL: "Ví dụ 125000.5",
};

function prepareExpression(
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

export function SegmentEditor({
  segment,
  initial,
}: {
  segment?: Segment;
  /** Nội dung điền sẵn khi nhân bản từ Segment khác. */
  initial?: Draft;
}) {
  const client = useQueryClient();
  const router = useRouter();
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const [step, setStep] = useState(0);
  const stepTarget = useRef<HTMLDivElement>(null);
  const [draft, setDraft] = useState<Draft>(
    () => segment ?? initial ?? newDraft(),
  );
  const [dirty, setDirty] = useState(false);
  useUnsavedWarning(dirty);
  const expression = prepareExpression(draft.expression, fields.data ?? []);
  const count = useQuery({
    queryKey: ["segment-count", expression],
    queryFn: () => segmentsApi.count(expression),
    enabled:
      step > 0 &&
      expression.conditions.every(
        ({ fieldId, operator, values }) =>
          fieldId > 0 && (isEmpty(operator) || values.every(Boolean)),
      ),
    retry: false,
  });
  const total = count.data
    ? `${count.data.total.toLocaleString("vi-VN")} hồ sơ khớp`
    : count.isFetching
      ? "Đang đếm…"
      : "Hoàn tất điều kiện để đếm hồ sơ khớp";
  const [cursors, setCursors] = useState<(string | null)[]>([null]);
  const preview = useMutation({
    mutationFn: (pages: (string | null)[]) =>
      segmentsApi.preview(
        prepareExpression(draft.expression, fields.data ?? []),
        pages.at(-1) ?? null,
      ),
    onSuccess: (_, pages) => setCursors(pages),
  });
  const save = useMutation({
    mutationFn: () =>
      segmentsApi.save(segment?.id ?? null, {
        ...draft,
        expression: prepareExpression(draft.expression, fields.data ?? []),
      }),
    onSuccess: (saved) => {
      client.setQueryData(["segment", saved.id], saved);
      void client.invalidateQueries({ queryKey: ["segments"] });
      setDirty(false);
      toast.success("Đã lưu Segment");
      router.push("/segments");
    },
    onError: (error) => {
      const issue = problem(error);
      if (!issue.field) toast.error(issue.message);
    },
  });

  function goTo(next: number) {
    setStep(next);
    stepTarget.current?.focus();
    if (next === 2) preview.mutate([null]);
  }

  function update(next: Draft) {
    setDraft(next);
    setDirty(true);
    setCursors([null]);
    preview.reset();
    save.reset();
  }

  function setConditions(conditions: Condition[]) {
    update({ ...draft, expression: { ...draft.expression, conditions } });
  }

  function changeCondition(index: number, value: Condition) {
    setConditions(
      draft.expression.conditions.map((condition, i) =>
        i === index ? value : condition,
      ),
    );
  }

  const busy = save.isPending || preview.isPending;
  const issues = [save.error, preview.error].filter(Boolean).map(problem);
  const errorAt = (field: string) =>
    issues.find((issue) => issue.field === field)?.message;
  const columns = [
    ...new Set(draft.expression.conditions.map(({ fieldId }) => fieldId)),
  ].flatMap((id) => (fields.data ?? []).filter((field) => field.id === id));

  return (
    <div ref={stepTarget} tabIndex={-1} className="space-y-4">
      <FlowSteps
        current={step}
        labels={["Thông tin", "Điều kiện lọc", "Xem trước và lưu"]}
      />
      <form
        className={`${panel} space-y-4 p-4 lg:p-6`}
        onSubmit={(event) => {
          event.preventDefault();
          if (step === 0 && draft.name.trim()) goTo(1);
          if (step === 2) save.mutate();
        }}
      >
        <fieldset disabled={busy} className="min-w-0 space-y-4">
          {step === 0 && (
            <div className="max-w-xl space-y-2">
              <h2 className="text-base font-semibold">Thông tin Segment</h2>
              <label className="block text-sm">
                Tên Segment
                <input
                  className={input}
                  maxLength={160}
                  value={draft.name}
                  onChange={(event) =>
                    update({ ...draft, name: event.target.value })
                  }
                />
              </label>
              {errorAt("name") && (
                <p role="alert" className="text-sm text-danger">
                  {errorAt("name")}
                </p>
              )}
            </div>
          )}
          {step === 1 && (
            <div className="space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-base font-semibold">Điều kiện lọc</h2>
                <p role="status" className="text-sm font-medium text-primary">
                  {total}
                </p>
              </div>
              <label className="block text-sm">
                Cách khớp
                <select
                  className={input}
                  value={draft.expression.mode}
                  onChange={(event) =>
                    update({
                      ...draft,
                      expression: {
                        ...draft.expression,
                        mode: event.target.value === "ANY" ? "ANY" : "ALL",
                      },
                    })
                  }
                >
                  <option value="ALL">Tất cả điều kiện</option>
                  <option value="ANY">Bất kỳ điều kiện</option>
                </select>
              </label>
              {fields.isPending && (
                <p className="text-sm text-muted">Đang tải thuộc tính…</p>
              )}
              {fields.error && (
                <p role="alert" className="text-sm text-danger">
                  {problem(fields.error).message}{" "}
                  <button
                    type="button"
                    className="underline"
                    onClick={() => void fields.refetch()}
                  >
                    Thử lại
                  </button>
                </p>
              )}
              {draft.expression.conditions.map((condition, index) => {
                const field = fields.data?.find(
                  ({ id }) => id === condition.fieldId,
                );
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
                            changeCondition(index, {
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
                          {fields.data?.map((item) => (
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
                            changeCondition(index, {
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
                              changeCondition(index, {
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
                              changeCondition(index, {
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
                              changeCondition(index, {
                                ...condition,
                                values: [event.target.value],
                              })
                            }
                          />
                        ) : field?.type === "DATETIME" ? (
                          <input
                            type="datetime-local"
                            className={input}
                            value={toDateTimeLocalInputValue(
                              condition.values[0] ?? "",
                            )}
                            onChange={(event) =>
                              changeCondition(index, {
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
                              changeCondition(index, {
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
                      disabled={draft.expression.conditions.length === 1}
                      onClick={() =>
                        setConditions(
                          draft.expression.conditions.filter(
                            (_, i) => i !== index,
                          ),
                        )
                      }
                    >
                      <Trash2 size={15} aria-hidden="true" />
                    </button>
                  </div>
                );
              })}
              {errorAt("expression") && (
                <p role="alert" className="text-sm text-danger">
                  {errorAt("expression")}
                </p>
              )}
              <button
                type="button"
                className={secondary}
                disabled={draft.expression.conditions.length >= 30}
                onClick={() =>
                  setConditions([...draft.expression.conditions, blank()])
                }
              >
                <Plus size={15} aria-hidden="true" />
                Thêm điều kiện
              </button>
            </div>
          )}
          {step === 2 && (
            <section className={panel} aria-live="polite">
              <h2 className="border-b border-line px-4 py-3 font-semibold">
                Hồ sơ khớp
              </h2>
              <p className="border-b border-line px-4 py-3 text-sm text-muted">
                <strong className="text-foreground">{draft.name.trim()}</strong>
                {" · "}
                {draft.expression.mode === "ALL"
                  ? "Khớp tất cả"
                  : "Khớp bất kỳ"}
                {" · "}
                {draft.expression.conditions.length} điều kiện
                {" · "}
                {total}
              </p>
              {preview.isPending && (
                <p className="p-4 text-sm text-muted">Đang truy vấn…</p>
              )}
              {preview.error && (
                <p role="alert" className="p-4 text-sm text-danger">
                  {problem(preview.error).message}{" "}
                  <button
                    type="button"
                    className="underline"
                    onClick={() => preview.mutate(preview.variables ?? cursors)}
                  >
                    Thử lại
                  </button>
                </p>
              )}
              {preview.isIdle && (
                <p className="p-4 text-sm text-muted">
                  Chưa có kết quả xem trước.
                </p>
              )}
              {preview.data && (
                <>
                  {preview.data.items.length === 0 ? (
                    <p className="p-4 text-sm text-muted">
                      Không có hồ sơ khớp.
                    </p>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full text-sm">
                        <thead className="bg-canvas">
                          <tr>
                            <th scope="col" className={cell}>
                              Mã hồ sơ
                            </th>
                            {columns.map((field) => (
                              <th key={field.id} scope="col" className={cell}>
                                {field.label}
                              </th>
                            ))}
                          </tr>
                        </thead>
                        <tbody>
                          {preview.data.items.map((profile) => (
                            <tr key={profile.id}>
                              <td className={cell}>{profile.externalId}</td>
                              {columns.map((field) => (
                                <td key={field.id} className={cell}>
                                  {display(profile.attributes[field.code])}
                                </td>
                              ))}
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                  <Pagination
                    page={cursors.length}
                    previous={
                      !busy && cursors.length > 1
                        ? () => preview.mutate(cursors.slice(0, -1))
                        : undefined
                    }
                    next={
                      !busy && preview.data.nextCursor
                        ? () =>
                            preview.mutate([
                              ...cursors,
                              preview.data.nextCursor,
                            ])
                        : undefined
                    }
                  />
                </>
              )}
            </section>
          )}
          {save.error && (
            <p role="alert" className="text-danger">
              {problem(save.error).message}
            </p>
          )}
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-line pt-4">
            {step > 0 ? (
              <button
                type="button"
                className={secondary}
                onClick={() => goTo(step - 1)}
              >
                Quay lại
              </button>
            ) : (
              <Link className={secondary} href="/segments">
                Về danh sách
              </Link>
            )}
            {step === 0 && (
              <button
                type="submit"
                className={primary}
                disabled={!draft.name.trim()}
              >
                Tiếp theo
              </button>
            )}
            {step === 1 && (
              <button
                type="button"
                className={primary}
                disabled={
                  !fields.data ||
                  draft.expression.conditions.some(
                    (condition) => !condition.fieldId,
                  )
                }
                onClick={() => goTo(2)}
              >
                Xem trước
              </button>
            )}
            {step === 2 && (
              <button type="submit" className={primary} disabled={!fields.data}>
                Lưu Segment
              </button>
            )}
          </div>
        </fieldset>
      </form>
    </div>
  );
}
