"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { fieldLabels, problem, profileApi, type FieldType } from "./api";
import { cell, input, Notice, primary } from "./controls";

export function FieldManager() {
  const client = useQueryClient();
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const add = useMutation({
    mutationFn: profileApi.addField,
    onSuccess: () => client.invalidateQueries({ queryKey: ["cdp-fields"] }),
  });

  return (
    <div className="space-y-6">
      <Link
        href="/profiles"
        className="text-sm font-semibold text-teal hover:underline"
      >
        Về Hồ sơ
      </Link>
      <form
        className="grid gap-3 rounded-lg border border-line p-4 sm:grid-cols-2"
        onSubmit={(event) => {
          event.preventDefault();
          const form = event.currentTarget;
          const data = new FormData(form);
          add.mutate(
            {
              code: String(data.get("code")),
              label: String(data.get("label")),
              type: data.get("type") as FieldType,
              required: data.has("required"),
            },
            { onSuccess: () => form.reset() },
          );
        }}
      >
        <label className="grid gap-1 text-sm">
          Mã thuộc tính
          <input
            name="code"
            className={input}
            required
            pattern="[a-z][a-z0-9_]{0,63}"
          />
        </label>
        <label className="grid gap-1 text-sm">
          Tên hiển thị
          <input name="label" className={input} required maxLength={120} />
        </label>
        <label className="grid gap-1 text-sm">
          Kiểu
          <select name="type" className={input}>
            {Object.entries(fieldLabels).map(([type, label]) => (
              <option key={type} value={type}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm">
          <input name="required" type="checkbox" /> Bắt buộc khi tạo hồ sơ
        </label>
        <div>
          <button className={primary} disabled={add.isPending}>
            Thêm thuộc tính
          </button>
        </div>
      </form>
      {add.isError && <Notice>{problem(add.error).message}</Notice>}
      {fields.isError && <Notice>{problem(fields.error).message}</Notice>}
      {fields.isPending && <p role="status">Đang tải thuộc tính…</p>}
      {fields.data && (
        <div className="overflow-x-auto rounded-lg border border-line">
          <table className="w-full text-sm">
            <thead className="bg-canvas">
              <tr>
                {["Mã", "Tên hiển thị", "Kiểu", "Bắt buộc"].map((label) => (
                  <th key={label} scope="col" className={cell}>
                    {label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {fields.data.map((field) => (
                <tr key={field.id}>
                  <td className={cell}>{field.code}</td>
                  <td className={cell}>{field.label}</td>
                  <td className={cell}>{fieldLabels[field.type]}</td>
                  <td className={cell}>{field.required ? "Có" : "Không"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
