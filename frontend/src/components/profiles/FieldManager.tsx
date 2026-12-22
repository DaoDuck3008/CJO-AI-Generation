"use client";

import { ArrowUpDown, Filter, Pencil, RotateCcw } from "lucide-react";
import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "react-toastify";
import { Drawer } from "@/components/admin/Drawer";
import { DeleteButton } from "@/components/ui/DeleteButton";
import { Skeleton } from "@/components/ui/Skeleton";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import {
  cell,
  input,
  panel,
  primary,
  secondary,
  squareButton,
} from "@/components/ui/styles";
import {
  fieldLabels,
  problem,
  profileApi,
  type Field,
} from "@/lib/api/profiles";
import { FieldTypeBadge } from "./FieldTypeBadge";

const pageSize = 10;
const systemCodes = ["full_name", "email", "phone"];

export function FieldManager() {
  const [search, setSearch] = useState("");
  const [type, setType] = useState("");
  const [required, setRequired] = useState("");
  const [sort, setSort] = useState("name-asc");
  const [page, setPage] = useState(1);
  const [editing, setEditing] = useState<Field | null>(null);
  const cache = useQueryClient();
  const reload = () =>
    void cache.invalidateQueries({ queryKey: ["cdp-fields"] });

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
      {fields.isPending && <Skeleton label="Đang tải thuộc tính…" />}
      {fields.data && visible.length === 0 && (
        <p className="p-4 text-muted">Không có thuộc tính phù hợp.</p>
      )}
      {visible.length > 0 && (
        <div className="overflow-x-auto">
          <table>
            <thead>
              <tr>
                {["Mã", "Tên hiển thị", "Kiểu", "Bắt buộc", "Thao tác"].map(
                  (label) => (
                    <th key={label} scope="col" className={cell}>
                      {label}
                    </th>
                  ),
                )}
              </tr>
            </thead>
            <tbody>
              {visible.slice(start, start + pageSize).map((field) => (
                <tr key={field.id}>
                  <td className={cell}>
                    <span className="rounded bg-neutral-soft px-2 py-0.5 font-mono text-xs text-neutral">
                      {field.code}
                    </span>
                  </td>
                  <td className={`${cell} font-medium`}>{field.label}</td>
                  <td className={cell}>
                    <FieldTypeBadge type={field.type} />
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
                  <td className={cell}>
                    <div className="flex gap-2">
                      <button
                        type="button"
                        className={squareButton}
                        title="Sửa thuộc tính"
                        aria-label={`Sửa thuộc tính ${field.label}`}
                        onClick={() => setEditing(field)}
                      >
                        <Pencil size={15} aria-hidden="true" />
                      </button>
                      {!systemCodes.includes(field.code) && (
                        <DeleteButton
                          name={`thuộc tính “${field.label}”`}
                          remove={() => profileApi.removeField(field.id)}
                          onRemoved={reload}
                        />
                      )}
                    </div>
                  </td>
                </tr>
              ))}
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
      {editing && (
        <Drawer title="Sửa thuộc tính" onClose={() => setEditing(null)}>
          <FieldForm
            field={editing}
            onSaved={() => {
              setEditing(null);
              reload();
            }}
          />
        </Drawer>
      )}
    </section>
  );
}

function FieldForm({ field, onSaved }: { field: Field; onSaved: () => void }) {
  const [label, setLabel] = useState(field.label);
  const [required, setRequired] = useState(field.required);
  const save = useMutation({
    mutationFn: () => profileApi.updateField(field.id, { label, required }),
    onSuccess: () => {
      toast.success("Đã lưu thuộc tính.");
      onSaved();
    },
  });

  return (
    <form
      className="space-y-4"
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate();
      }}
    >
      <p className="text-sm text-muted">
        Mã <span className="font-mono text-foreground">{field.code}</span> ·
        Kiểu {fieldLabels[field.type]}
      </p>
      <label className="grid gap-1.5 text-sm">
        Tên hiển thị
        <input
          className={input}
          required
          maxLength={120}
          value={label}
          onChange={(event) => setLabel(event.target.value)}
        />
      </label>
      <label className="flex items-center gap-2 text-sm">
        <input
          type="checkbox"
          checked={required}
          disabled={field.code === "full_name"}
          onChange={(event) => setRequired(event.target.checked)}
        />
        Bắt buộc khi tạo hồ sơ
      </label>
      {save.isError && <Notice>{problem(save.error).message}</Notice>}
      <button className={primary} disabled={save.isPending}>
        {save.isPending ? "Đang lưu…" : "Lưu"}
      </button>
    </form>
  );
}
