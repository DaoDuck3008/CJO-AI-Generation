"use client";

import {
  ArrowUpDown,
  Calendar,
  Clock,
  Filter,
  Hash,
  Percent,
  RotateCcw,
  ToggleLeft,
  Type,
} from "lucide-react";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import {
  fieldLabels,
  problem,
  profileApi,
  type FieldType,
} from "@/lib/api/profiles";

const pageSize = 10;

const typeStyle: Record<FieldType, { cls: string; icon: typeof Type }> = {
  TEXT: { cls: "bg-neutral-soft text-neutral", icon: Type },
  INTEGER: { cls: "bg-primary-soft text-primary", icon: Hash },
  DECIMAL: { cls: "bg-primary-soft text-primary", icon: Percent },
  BOOLEAN: { cls: "bg-check-soft text-check", icon: ToggleLeft },
  DATE: { cls: "bg-success-soft text-success", icon: Calendar },
  DATETIME: { cls: "bg-warning-soft text-warning", icon: Clock },
};

export function FieldManager() {
  const [search, setSearch] = useState("");
  const [type, setType] = useState("");
  const [required, setRequired] = useState("");
  const [sort, setSort] = useState("name-asc");
  const [page, setPage] = useState(1);

  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const needle = search.trim().toLocaleLowerCase("vi");
  const visible = (fields.data ?? [])
    .filter(
      (field) =>
        (!type || field.type === type) &&
        (!required || field.required === (required === "yes")) &&
        [field.label, field.code].some((value) =>
          value.toLocaleLowerCase("vi").includes(needle),
        ),
    )
    .sort((a, b) => {
      const byCode = sort.startsWith("code");
      const order = byCode
        ? a.code.localeCompare(b.code, "vi")
        : a.label.localeCompare(b.label, "vi");
      return (sort.endsWith("desc") ? -order : order) || a.id - b.id;
    });
  const totalPages = Math.max(1, Math.ceil(visible.length / pageSize));
  const current = Math.min(page, totalPages);
  const start = (current - 1) * pageSize;

  return (
    <section aria-label="Danh sách thuộc tính" className={panel}>
      <div className="flex flex-wrap items-end gap-3 border-b border-line p-4">
        <label className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm">
          Tìm thuộc tính
          <SearchField
            value={search}
            placeholder="Tên hoặc mã thuộc tính"
            onChange={(value) => {
              setSearch(value);
              setPage(1);
            }}
          />
        </label>
        <label className="grid gap-1 text-sm">
          <span className="inline-flex items-center gap-1">
            <Filter size={13} className="text-muted" aria-hidden="true" />
            Kiểu dữ liệu
          </span>
          <select
            className={input}
            value={type}
            onChange={(event) => {
              setType(event.target.value);
              setPage(1);
            }}
          >
            <option value="">Tất cả</option>
            {Object.entries(fieldLabels).map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label className="grid gap-1 text-sm">
          Bắt buộc
          <select
            className={input}
            value={required}
            onChange={(event) => {
              setRequired(event.target.value);
              setPage(1);
            }}
          >
            <option value="">Tất cả</option>
            <option value="yes">Bắt buộc</option>
            <option value="no">Tùy chọn</option>
          </select>
        </label>
        <label className="grid gap-1 text-sm">
          <span className="inline-flex items-center gap-1">
            <ArrowUpDown size={13} className="text-muted" aria-hidden="true" />
            Sắp xếp
          </span>
          <select
            className={input}
            value={sort}
            onChange={(event) => {
              setSort(event.target.value);
              setPage(1);
            }}
          >
            <option value="name-asc">Tên A–Z</option>
            <option value="name-desc">Tên Z–A</option>
            <option value="code-asc">Mã A–Z</option>
            <option value="code-desc">Mã Z–A</option>
          </select>
        </label>
        {(search || type || required || sort !== "name-asc") && (
          <button
            type="button"
            className={secondary}
            onClick={() => {
              setSearch("");
              setType("");
              setRequired("");
              setSort("name-asc");
              setPage(1);
            }}
          >
            <RotateCcw size={14} aria-hidden="true" />
            Đặt lại
          </button>
        )}
      </div>
      {fields.isError && (
        <div className="space-y-2 p-4">
          <Notice>{problem(fields.error).message}</Notice>
          <button className={secondary} onClick={() => void fields.refetch()}>
            Thử lại
          </button>
        </div>
      )}
      {fields.isPending && (
        <p role="status" className="p-4 text-muted">
          Đang tải thuộc tính…
        </p>
      )}
      {fields.data && visible.length === 0 && (
        <p className="p-4 text-muted">Không có thuộc tính phù hợp.</p>
      )}
      {visible.length > 0 && (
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
              {visible.slice(start, start + pageSize).map((field) => {
                const style = typeStyle[field.type];
                const Icon = style.icon;
                return (
                  <tr key={field.id}>
                    <td className={cell}>
                      <span className="rounded bg-neutral-soft px-2 py-0.5 font-mono text-xs text-neutral">
                        {field.code}
                      </span>
                    </td>
                    <td className={`${cell} font-medium`}>{field.label}</td>
                    <td className={cell}>
                      <span
                        className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${style.cls}`}
                      >
                        <Icon size={12} aria-hidden="true" />
                        {fieldLabels[field.type]}
                      </span>
                    </td>
                    <td className={cell}>
                      <span
                        className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                          field.required
                            ? "bg-warning-soft text-warning"
                            : "bg-neutral-soft text-neutral"
                        }`}
                      >
                        {field.required ? "Bắt buộc" : "Tùy chọn"}
                      </span>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      <Pagination
        page={current}
        totalPages={totalPages}
        totalItems={visible.length}
        pageSize={pageSize}
        onPageChange={setPage}
      />
    </section>
  );
}
