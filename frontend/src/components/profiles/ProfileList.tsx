"use client";

import Link from "next/link";
import {
  Columns3,
  Filter,
  Pencil,
  Plus,
  RotateCcw,
  Search,
  SlidersHorizontal,
  Trash2,
  Upload,
  User,
} from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState, useSyncExternalStore } from "react";
import { toast } from "react-toastify";
import {
  display,
  problem,
  profileApi,
  type FieldType,
  type Profile,
  type ProfileSearch,
  type Field,
  type Value,
} from "@/lib/api/profiles";
import { AdminPage } from "@/components/admin/AdminPage";
import { Drawer } from "@/components/admin/Drawer";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { Skeleton } from "@/components/ui/Skeleton";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import {
  blank,
  ConditionList,
  isComplete,
  prepareExpression,
} from "@/components/segments/ConditionList";
import type { Expression } from "@/lib/api/segments";
import { ProfileJourneys } from "./ProfileJourneys";

export function ProfileList() {
  const cache = useQueryClient();
  const confirm = useConfirm();
  const [cursors, setCursors] = useState<string[]>([]);
  const [selection, setSelection] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [filters, setFilters] = useState<ProfileSearch>({
    q: "",
    contact: "ALL",
    sort: "EXTERNAL_ASC",
  });

  const [draft, setDraft] = useState<Expression | null>(null);
  const [expression, setExpression] = useState<Expression | null>(null);
  const [checked, setChecked] = useState<string[]>([]);
  const columns = useColumns();

  function reset() {
    setCursors([]);
    setChecked([]);
  }

  function apply(patch: Partial<ProfileSearch>) {
    setFilters((current) => ({ ...current, ...patch }));
    reset();
  }

  const page = useQuery({
    queryKey: ["profiles", filters, expression, cursors.at(-1)],
    queryFn: () =>
      profileApi.search({
        ...filters,
        expression,
        after: cursors.at(-1) ?? null,
      }),
  });
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const detail = useQuery({
    queryKey: ["profile", selection],
    queryFn: () => profileApi.detail(selection!),
    enabled: selection !== null,
  });

  const nextCursor = page.data?.nextCursor;
  const removal = useMutation({
    mutationFn: profileApi.remove,
    onSuccess: (_, id) => {
      setSelection((current) => (current === id ? null : current));
      cache.removeQueries({ queryKey: ["profile", id], exact: true });
      if (page.data?.items.length === 1 && page.data.items[0].id === id) {
        setCursors((current) => current.slice(0, -1));
      }
      void cache.invalidateQueries({ queryKey: ["profiles"] });
      toast.success("Đã xóa hồ sơ.");
    },
    onError: (error) => toast.error(problem(error).message),
  });

  const bulk = useMutation({
    mutationFn: profileApi.removeMany,
    onSuccess: ({ deleted }) => {
      reset();
      void cache.invalidateQueries({ queryKey: ["profiles"] });
      toast.success(`Đã xóa ${deleted} hồ sơ.`);
    },
    onError: (error) => toast.error(problem(error).message),
  });
  const pageIds = page.data?.items.map(({ id }) => id) ?? [];
  const shown = columns.codes.flatMap(
    (code) => fields.data?.find((field) => field.code === code) ?? [],
  );

  async function removeChecked() {
    const accepted = await confirm({
      title: `Xóa vĩnh viễn ${checked.length} hồ sơ?`,
      message: "Các hồ sơ đã chọn sẽ bị xóa khỏi kho. Bạn không thể hoàn tác.",
      status: "error",
      confirmLabel: "Xóa hồ sơ",
    });
    if (accepted) bulk.mutate(checked);
  }

  async function removeProfile(profile: Profile) {
    const accepted = await confirm({
      title: "Xóa vĩnh viễn hồ sơ?",
      message: `Hồ sơ “${profile.externalId}” sẽ bị xóa khỏi kho hồ sơ. Bạn không thể hoàn tác thao tác này.`,
      status: "error",
      confirmLabel: "Xóa hồ sơ",
    });
    if (accepted) removal.mutate(profile.id);
  }

  return (
    <AdminPage
      title="Hồ sơ"
      actions={
        <div className="flex flex-wrap gap-2">
          <Link href="/profiles/fields" className={secondary}>
            <SlidersHorizontal size={15} aria-hidden="true" />
            Thuộc tính
          </Link>
          <Link href="/profiles/imports" className={secondary}>
            <Upload size={15} aria-hidden="true" />
            Nhập CSV
          </Link>
          <Link href="/profiles/new" className={primary}>
            <Plus size={16} aria-hidden="true" />
            Thêm hồ sơ
          </Link>
        </div>
      }
    >
      <section aria-label="Danh sách hồ sơ" className={panel}>
        <form
          className="flex flex-wrap items-end gap-3 border-b border-line p-4"
          onSubmit={(event) => {
            event.preventDefault();
            apply({ q: search.trim() });
          }}
        >
          <label className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm">
            Tìm hồ sơ
            <SearchField
              maxLength={255}
              value={search}
              placeholder="Mã, họ tên, email hoặc điện thoại"
              onChange={(value) => {
                setSearch(value);
                if (!value) apply({ q: "" });
              }}
              onClear={() => apply({ q: "" })}
            />
          </label>
          <button type="submit" className={secondary}>
            <Search size={16} aria-hidden="true" />
            Tìm kiếm
          </button>
          <label className="grid gap-1 text-sm">
            Thông tin liên hệ
            <select
              className={input}
              value={filters.contact}
              onChange={(event) =>
                apply({
                  contact: event.target.value as ProfileSearch["contact"],
                })
              }
            >
              <option value="ALL">Tất cả hồ sơ</option>
              <option value="HAS_EMAIL">Có email</option>
              <option value="HAS_PHONE">Có điện thoại</option>
              <option value="NO_CONTACT">Thiếu cả email và điện thoại</option>
            </select>
          </label>
          <label className="grid gap-1 text-sm">
            Sắp xếp
            <select
              className={input}
              value={filters.sort}
              onChange={(event) =>
                apply({ sort: event.target.value as ProfileSearch["sort"] })
              }
            >
              <option value="EXTERNAL_ASC">Mã hồ sơ A–Z</option>
              <option value="EXTERNAL_DESC">Mã hồ sơ Z–A</option>
            </select>
          </label>
          {(filters.q ||
            filters.contact !== "ALL" ||
            filters.sort !== "EXTERNAL_ASC") && (
            <button
              type="button"
              className={secondary}
              onClick={() => {
                setSearch("");
                setFilters({ q: "", contact: "ALL", sort: "EXTERNAL_ASC" });
                reset();
              }}
            >
              <RotateCcw size={14} aria-hidden="true" />
              Đặt lại
            </button>
          )}
        </form>
        <div className="flex flex-wrap items-center gap-3 border-b border-line px-4 py-2.5">
          <button
            type="button"
            className={secondary}
            aria-expanded={draft !== null}
            onClick={() =>
              setDraft(draft ? null : (expression ?? newExpression()))
            }
          >
            <Filter size={15} aria-hidden="true" />
            Lọc theo thuộc tính
            {expression ? ` (${expression.conditions.length})` : ""}
          </button>
          <details className="relative">
            <summary className={`${secondary} cursor-pointer list-none`}>
              <Columns3 size={15} aria-hidden="true" />
              Cột hiển thị
            </summary>
            <div className="absolute z-10 mt-1 max-h-72 w-56 space-y-1 overflow-y-auto rounded-panel border border-line bg-surface p-3 shadow-lg">
              {fields.data?.map((field) => (
                <label
                  key={field.id}
                  className="flex items-center gap-2 text-sm"
                >
                  <input
                    type="checkbox"
                    checked={columns.codes.includes(field.code)}
                    onChange={() => columns.toggle(field.code)}
                  />
                  {field.label}
                </label>
              ))}
            </div>
          </details>
          <p role="status" className="text-sm text-muted">
            {page.data
              ? `${page.data.total.toLocaleString("vi-VN")} hồ sơ`
              : ""}
          </p>
          {checked.length > 0 && (
            <button
              type="button"
              className={`${secondary} ml-auto border-danger/30 bg-danger-soft text-danger`}
              disabled={bulk.isPending}
              onClick={() => void removeChecked()}
            >
              <Trash2 size={15} aria-hidden="true" />
              Xóa {checked.length} hồ sơ đã chọn
            </button>
          )}
        </div>
        {draft && (
          <AttributeFilter
            draft={draft}
            fields={fields.data}
            onChange={setDraft}
            onApply={(next) => {
              setExpression(next);
              reset();
              if (!next) setDraft(null);
            }}
          />
        )}
        {page.isPending && <Skeleton label="Đang tải hồ sơ…" />}
        {page.isError && (
          <div className="space-y-3 p-4">
            <Notice>{problem(page.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => page.refetch()}
            >
              Tải lại
            </button>
          </div>
        )}
        {page.data?.items.length === 0 && (
          <p className="px-4 py-10 text-center text-muted">
            {filters.q || filters.contact !== "ALL" || expression
              ? "Không có hồ sơ phù hợp."
              : "Kho hồ sơ đang trống. Hãy tạo hồ sơ hoặc nhập dữ liệu mẫu."}
          </p>
        )}
        {!!page.data?.items.length && (
          <div className="overflow-x-auto">
            <table>
              <thead>
                <tr>
                  <th scope="col" className={cell}>
                    <input
                      type="checkbox"
                      aria-label="Chọn cả trang"
                      checked={pageIds.every((id) => checked.includes(id))}
                      onChange={(event) =>
                        setChecked(event.target.checked ? pageIds : [])
                      }
                    />
                  </th>
                  {["Mã hồ sơ", ...shown.map((field) => field.label)].map(
                    (label) => (
                      <th key={label} scope="col" className={cell}>
                        {label}
                      </th>
                    ),
                  )}
                  <th scope="col" className={cell}>
                    Thao tác
                  </th>
                </tr>
              </thead>
              <tbody>
                {page.data.items.map((profile) => (
                  <tr key={profile.id}>
                    <td className={cell}>
                      <input
                        type="checkbox"
                        aria-label={`Chọn hồ sơ ${profile.externalId}`}
                        checked={checked.includes(profile.id)}
                        onChange={(event) =>
                          setChecked((current) =>
                            event.target.checked
                              ? [...current, profile.id]
                              : current.filter((id) => id !== profile.id),
                          )
                        }
                      />
                    </td>
                    <td className={cell}>
                      <button
                        type="button"
                        onClick={() => setSelection(profile.id)}
                        className="inline-flex items-center gap-1.5 break-all text-left font-medium text-primary hover:underline"
                      >
                        <User
                          size={14}
                          className="shrink-0"
                          aria-hidden="true"
                        />
                        {profile.externalId}
                      </button>
                    </td>
                    {shown.map((field) => (
                      <td key={field.id} className={cell}>
                        {formatted(field.type, profile.attributes[field.code])}
                      </td>
                    ))}
                    <td className={cell}>
                      <div className="flex items-center gap-2">
                        <Link
                          className={secondary}
                          href={`/profiles/${profile.id}`}
                          title="Chỉnh sửa hồ sơ"
                          aria-label={`Chỉnh sửa hồ sơ ${profile.externalId}`}
                        >
                          <Pencil size={15} aria-hidden="true" />
                        </Link>
                        <button
                          type="button"
                          className={`${secondary} border-danger/30 bg-danger-soft text-danger`}
                          title="Xóa hồ sơ"
                          aria-label={`Xóa hồ sơ ${profile.externalId}`}
                          disabled={removal.isPending}
                          onClick={() => void removeProfile(profile)}
                        >
                          <Trash2 size={15} aria-hidden="true" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination
          page={cursors.length + 1}
          first={cursors.length ? reset : undefined}
          previous={
            cursors.length
              ? () => {
                  setChecked([]);
                  setCursors(cursors.slice(0, -1));
                }
              : undefined
          }
          next={
            nextCursor
              ? () => {
                  setChecked([]);
                  setCursors([...cursors, nextCursor]);
                }
              : undefined
          }
        />
      </section>
      {selection && (
        <Drawer title="Chi tiết hồ sơ" onClose={() => setSelection(null)}>
          {detail.isPending && <p role="status">Đang tải chi tiết…</p>}
          {detail.isError && <Notice>{problem(detail.error).message}</Notice>}
          {selection && <ProfileJourneys id={selection} />}
          {detail.data && (
            <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,1fr)] gap-x-4 gap-y-3 text-sm">
              <dt className="text-muted">Mã hồ sơ</dt>
              <dd className="break-all font-medium">
                {detail.data.externalId}
              </dd>
              {Object.entries(detail.data.attributes).map(([code, value]) => (
                <div key={code} className="contents">
                  <dt className="text-muted">
                    {fields.data?.find((field) => field.code === code)?.label ??
                      code}
                  </dt>
                  <dd className="break-words">
                    {formatted(
                      fields.data?.find((field) => field.code === code)?.type,
                      value,
                    )}
                  </dd>
                </div>
              ))}
            </dl>
          )}
        </Drawer>
      )}
    </AdminPage>
  );
}

function formatted(type: FieldType | undefined, value: Value | undefined) {
  if (typeof value === "string" && value) {
    if (type === "DATETIME") return new Date(value).toLocaleString("vi-VN");
    if (type === "DATE") return value.split("-").reverse().join("/");
  }
  return display(value);
}

const newExpression = (): Expression => ({
  mode: "ALL",
  conditions: [blank()],
});

function AttributeFilter({
  draft,
  fields,
  onChange,
  onApply,
}: {
  draft: Expression;
  fields: Field[] | undefined;
  onChange: (draft: Expression) => void;
  onApply: (expression: Expression | null) => void;
}) {
  return (
    <form
      className="space-y-3 border-b border-line p-4"
      onSubmit={(event) => {
        event.preventDefault();
        onApply(prepareExpression(draft, fields ?? []));
      }}
    >
      <label className="block max-w-xs text-sm">
        Cách khớp
        <select
          className={input}
          value={draft.mode}
          onChange={(event) =>
            onChange({
              ...draft,
              mode: event.target.value === "ANY" ? "ANY" : "ALL",
            })
          }
        >
          <option value="ALL">Tất cả điều kiện</option>
          <option value="ANY">Bất kỳ điều kiện</option>
        </select>
      </label>
      <ConditionList
        conditions={draft.conditions}
        fields={fields}
        errorAt={() => undefined}
        onChange={(conditions) => onChange({ ...draft, conditions })}
      />
      <div className="flex gap-2">
        <button type="submit" className={primary} disabled={!isComplete(draft)}>
          Áp dụng
        </button>
        <button
          type="button"
          className={secondary}
          onClick={() => onApply(null)}
        >
          Bỏ lọc thuộc tính
        </button>
      </div>
    </form>
  );
}

const columnKey = "cjo.profiles.columns";
const defaultColumns = '["full_name","email","phone"]';
const listeners = new Set<() => void>();

/** Ghi nhớ cột đã chọn trên trình duyệt này. */
function useColumns() {
  const stored = useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    () => localStorage.getItem(columnKey) ?? defaultColumns,
    () => defaultColumns,
  );
  const codes = JSON.parse(stored) as string[];
  return {
    codes,
    toggle(code: string) {
      const next = codes.includes(code)
        ? codes.filter((item) => item !== code)
        : [...codes, code];
      localStorage.setItem(columnKey, JSON.stringify(next));
      listeners.forEach((listener) => listener());
    },
  };
}
