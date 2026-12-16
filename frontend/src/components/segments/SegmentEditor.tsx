"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "react-toastify";
import { Pagination } from "@/components/admin/Pagination";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import {
  display,
  problem,
  profileApi,
  type FieldType,
} from "@/lib/api/profiles";
import {
  operators,
  segmentsApi,
  type Condition,
  type Draft,
  type Operator,
  type Segment,
} from "@/lib/api/segments";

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
  DATE: "YYYY-MM-DD",
  DATETIME: "2027-01-15T09:00:00+07:00",
  BOOLEAN: "true hoặc false",
  DECIMAL: "Ví dụ 125000.5",
};

export function SegmentEditor() {
  const client = useQueryClient();
  const list = useQuery({ queryKey: ["segments"], queryFn: segmentsApi.list });
  const fields = useQuery({
    queryKey: ["profile-fields"],
    queryFn: profileApi.fields,
  });
  const [selected, setSelected] = useState<number | null>(null);
  const [draft, setDraft] = useState(newDraft);
  const [cursors, setCursors] = useState<(string | null)[]>([null]);
  const preview = useMutation({
    mutationFn: (pages: (string | null)[]) =>
      segmentsApi.preview(draft.expression, pages.at(-1) ?? null),
    onSuccess: (_, pages) => setCursors(pages),
  });
  const save = useMutation({
    mutationFn: () => segmentsApi.save(selected, draft),
    onSuccess: (segment) => {
      setSelected(segment.id);
      setDraft({ name: segment.name, expression: segment.expression });
      void client.invalidateQueries({ queryKey: ["segments"] });
      toast.success("Đã lưu Segment");
    },
    onError: (error) => {
      const issue = problem(error);
      if (!issue.field) toast.error(issue.message);
    },
  });

  function select(segment?: Segment) {
    setSelected(segment?.id ?? null);
    setDraft(
      segment
        ? { name: segment.name, expression: segment.expression }
        : newDraft(),
    );
    setCursors([null]);
    preview.reset();
    save.reset();
  }

  function update(next: Draft) {
    setDraft(next);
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
    <div className="space-y-4">
      <section className={`${panel} p-4`} aria-label="Segment đã lưu">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            className={secondary}
            disabled={busy}
            onClick={() => select()}
          >
            Tạo Segment
          </button>
          {(list.data ?? []).map((segment) => (
            <button
              key={segment.id}
              type="button"
              className={selected === segment.id ? primary : secondary}
              aria-pressed={selected === segment.id}
              disabled={busy}
              onClick={() => select(segment)}
            >
              {segment.name}
            </button>
          ))}
        </div>
        {list.isPending && (
          <p className="mt-2 text-sm text-muted">Đang tải Segment…</p>
        )}
        {list.error && (
          <p role="alert" className="mt-2 text-sm text-red-700">
            {problem(list.error).message}{" "}
            <button className="underline" onClick={() => void list.refetch()}>
              Thử lại
            </button>
          </p>
        )}
      </section>
      <div className="grid gap-4 xl:grid-cols-2">
        <form
          className={`${panel} space-y-3 p-4`}
          onSubmit={(event) => {
            event.preventDefault();
            save.mutate();
          }}
        >
          <h2 className="font-semibold">
            {selected === null ? "Segment mới" : "Chỉnh sửa Segment"}
          </h2>
          <fieldset disabled={busy} className="space-y-3">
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
              <p role="alert" className="text-sm text-red-700">
                {errorAt("name")}
              </p>
            )}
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
              <p role="alert" className="text-sm text-red-700">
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
                  className="space-y-2 rounded-sm border border-line p-3"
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
                      ) : (
                        <input
                          className={input}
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
                    </label>
                  )}
                  {errorAt(`conditions.${index}`) && (
                    <p role="alert" className="text-sm text-red-700">
                      {errorAt(`conditions.${index}`)}
                    </p>
                  )}
                  <button
                    type="button"
                    className={secondary}
                    disabled={draft.expression.conditions.length === 1}
                    onClick={() =>
                      setConditions(
                        draft.expression.conditions.filter(
                          (_, i) => i !== index,
                        ),
                      )
                    }
                  >
                    Bỏ điều kiện
                  </button>
                </div>
              );
            })}
            {errorAt("expression") && (
              <p role="alert" className="text-sm text-red-700">
                {errorAt("expression")}
              </p>
            )}
            {save.error && !problem(save.error).field && (
              <p role="alert" className="text-sm text-red-700">
                {problem(save.error).message}
              </p>
            )}
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                className={secondary}
                disabled={draft.expression.conditions.length >= 30}
                onClick={() =>
                  setConditions([...draft.expression.conditions, blank()])
                }
              >
                Thêm điều kiện
              </button>
              <button
                type="button"
                className={secondary}
                disabled={!fields.data}
                onClick={() => preview.mutate([null])}
              >
                Xem kết quả
              </button>
              <button type="submit" className={primary} disabled={!fields.data}>
                Lưu Segment
              </button>
            </div>
          </fieldset>
        </form>
        <section className={panel} aria-live="polite">
          <h2 className="border-b border-line px-4 py-3 font-semibold">
            Hồ sơ khớp
          </h2>
          {preview.isPending && (
            <p className="p-4 text-sm text-muted">Đang truy vấn…</p>
          )}
          {preview.error && (
            <p role="alert" className="p-4 text-sm text-red-700">
              {problem(preview.error).message}{" "}
              <button
                className="underline"
                onClick={() => preview.mutate(preview.variables ?? cursors)}
              >
                Thử lại
              </button>
            </p>
          )}
          {preview.isIdle && (
            <p className="p-4 text-sm text-muted">
              Chọn Xem kết quả để truy vấn hồ sơ.
            </p>
          )}
          {preview.data && (
            <>
              {preview.data.items.length === 0 ? (
                <p className="p-4 text-sm text-muted">Không có hồ sơ khớp.</p>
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
                        preview.mutate([...cursors, preview.data.nextCursor])
                    : undefined
                }
              />
            </>
          )}
        </section>
      </div>
    </div>
  );
}
