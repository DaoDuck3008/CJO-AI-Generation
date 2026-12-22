"use client";

import Link from "next/link";
import {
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
import { useState } from "react";
import { toast } from "react-toastify";
import {
  display,
  problem,
  profileApi,
  type FieldType,
  type Profile,
  type ProfileSearch,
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

  function apply(patch: Partial<ProfileSearch>) {
    setFilters((current) => ({ ...current, ...patch }));
    setCursors([]);
  }

  const page = useQuery({
    queryKey: ["profiles", filters, cursors.at(-1)],
    queryFn: () => profileApi.list(cursors.at(-1) ?? null, filters),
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
                setCursors([]);
              }}
            >
              <RotateCcw size={14} aria-hidden="true" />
              Đặt lại
            </button>
          )}
        </form>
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
            {filters.q || filters.contact !== "ALL"
              ? "Không có hồ sơ phù hợp."
              : "Kho hồ sơ đang trống. Hãy tạo hồ sơ hoặc nhập dữ liệu mẫu."}
          </p>
        )}
        {!!page.data?.items.length && (
          <div className="overflow-x-auto">
            <table>
              <thead>
                <tr>
                  {["Mã hồ sơ", "Họ tên", "Email", "Điện thoại"].map(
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
                    {["full_name", "email", "phone"].map((code) => (
                      <td key={code} className={cell}>
                        {display(profile.attributes[code])}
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
          first={cursors.length ? () => setCursors([]) : undefined}
          previous={
            cursors.length ? () => setCursors(cursors.slice(0, -1)) : undefined
          }
          next={
            nextCursor ? () => setCursors([...cursors, nextCursor]) : undefined
          }
        />
      </section>
      {selection && (
        <Drawer title="Chi tiết hồ sơ" onClose={() => setSelection(null)}>
          {detail.isPending && <p role="status">Đang tải chi tiết…</p>}
          {detail.isError && <Notice>{problem(detail.error).message}</Notice>}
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

function formatted(type: FieldType | undefined, value: Value) {
  if (typeof value === "string" && value) {
    if (type === "DATETIME") return new Date(value).toLocaleString("vi-VN");
    if (type === "DATE") return value.split("-").reverse().join("/");
  }
  return display(value);
}
