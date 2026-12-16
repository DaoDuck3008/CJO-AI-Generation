"use client";

import { toast } from "react-toastify";

import Link from "next/link";
import { ArrowLeft, Plus } from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  fieldLabels,
  problem,
  profileApi,
  type FieldType,
} from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary } from "@/components/ui/styles";

export function FieldManager() {
  const client = useQueryClient();

  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const add = useMutation({
    mutationFn: profileApi.addField,
    onSuccess: () => {
      toast.success("Đã thêm thuộc tính.");
      return client.invalidateQueries({ queryKey: ["cdp-fields"] });
    },
    onError: (error) => toast.error(problem(error).message),
  });

  function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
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
  }

  return (
    <div className="space-y-3">
      <Link
        href="/profiles"
        className="inline-flex items-center gap-1.5 text-sm text-primary hover:underline"
      >
        <ArrowLeft size={15} aria-hidden="true" />
        Về Hồ sơ
      </Link>
      <section aria-labelledby="new-field-title" className={panel}>
        <h2
          id="new-field-title"
          className="border-b border-line px-4 py-3 text-sm font-semibold"
        >
          Thêm thuộc tính
        </h2>
        <form
          className="grid gap-3 p-4 sm:grid-cols-2 xl:grid-cols-4"
          onSubmit={handleSubmit}
        >
          <label className="grid gap-1.5 text-sm">
            Mã thuộc tính
            <input
              name="code"
              className={input}
              required
              pattern="[a-z][a-z0-9_]{0,63}"
            />
          </label>
          <label className="grid gap-1.5 text-sm">
            Tên hiển thị
            <input name="label" className={input} required maxLength={120} />
          </label>
          <label className="grid gap-1.5 text-sm">
            Kiểu
            <select name="type" className={input}>
              {Object.entries(fieldLabels).map(([type, label]) => (
                <option key={type} value={type}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <label className="flex items-center gap-2 self-end py-2 text-sm">
            <input name="required" type="checkbox" />
            Bắt buộc khi tạo hồ sơ
          </label>
          <div className="sm:col-span-2 xl:col-span-4">
            <button className={primary} disabled={add.isPending}>
              <Plus size={16} aria-hidden="true" />
              {add.isPending ? "Đang lưu…" : "Thêm thuộc tính"}
            </button>
          </div>
          {add.isError && (
            <div className="sm:col-span-2 xl:col-span-4">
              <Notice>{problem(add.error).message}</Notice>
            </div>
          )}
        </form>
      </section>
      <section aria-label="Danh sách thuộc tính" className={panel}>
        {fields.isError && (
          <div className="p-4">
            <Notice>{problem(fields.error).message}</Notice>
          </div>
        )}
        {fields.isPending && (
          <p role="status" className="p-4 text-muted">
            Đang tải thuộc tính…
          </p>
        )}
        {fields.data && (
          <div className="overflow-x-auto">
            <table>
              <thead>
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
                    <td className={cell + " font-mono text-xs"}>
                      {field.code}
                    </td>
                    <td className={cell}>{field.label}</td>
                    <td className={cell}>{fieldLabels[field.type]}</td>
                    <td className={cell}>{field.required ? "Có" : "Không"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
