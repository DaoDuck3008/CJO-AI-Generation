"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { fieldLabels, problem, profileApi } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";

import { Pagination } from "@/components/admin/Pagination";

const pageSize = 10;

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
  const current = Math.min(
    page,
    Math.max(1, Math.ceil(visible.length / pageSize)),
  );
  const start = (current - 1) * pageSize;
  return (
    <section aria-label="Danh sách thuộc tính" className={panel}>
      <div className="flex flex-wrap items-end gap-3 border-b border-line p-4">
        <label className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm">
          Tìm thuộc tính
          <input
            type="search"
            className={input}
            value={search}
            placeholder="Tên hoặc mã thuộc tính"
            onChange={(event) => {
              setSearch(event.target.value);
              setPage(1);
            }}
          />
        </label>
        <label className="grid gap-1 text-sm">
          Kiểu dữ liệu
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
          Sắp xếp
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
              {visible.slice(start, start + pageSize).map((field) => (
                <tr key={field.id}>
                  <td className={cell + " font-mono text-xs"}>{field.code}</td>
                  <td className={cell}>{field.label}</td>
                  <td className={cell}>{fieldLabels[field.type]}</td>
                  <td className={cell}>{field.required ? "Có" : "Không"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pagination
        page={current}
        previous={current > 1 ? () => setPage(current - 1) : undefined}
        next={
          start + pageSize < visible.length
            ? () => setPage(current + 1)
            : undefined
        }
      />
    </section>
  );
}
