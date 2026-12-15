"use client";

import Link from "next/link";
import { Upload, Plus, SlidersHorizontal } from "lucide-react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { display, problem, profileApi } from "./api";
import {
  cell,
  Drawer,
  Notice,
  Pagination,
  primary,
  secondary,
} from "./controls";
import { ProfileForm } from "./profile-form";

export function ProfileList() {
  const cache = useQueryClient();
  const [cursors, setCursors] = useState<string[]>([]);
  const [selection, setSelection] = useState<string | null>(null);
  const [creating, setCreating] = useState(false);
  const page = useQuery({
    queryKey: ["profiles", cursors.at(-1)],
    queryFn: () => profileApi.list(cursors.at(-1) ?? null),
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

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap gap-3">
        <button
          type="button"
          className={primary}
          onClick={() => setCreating(true)}
        >
          <Plus size={18} aria-hidden="true" /> Thêm hồ sơ
        </button>
        <Link href="/profiles/imports" className={secondary}>
          <Upload size={17} aria-hidden="true" /> Nhập CSV
        </Link>
        <Link href="/profiles/fields" className={secondary}>
          <SlidersHorizontal size={17} aria-hidden="true" /> Thuộc tính
        </Link>
      </div>
      {page.isPending && (
        <p role="status" className="text-muted">
          Đang tải hồ sơ…
        </p>
      )}
      {page.isError && (
        <div className="space-y-3">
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
        <p className="rounded-lg bg-canvas p-4 text-muted">
          Kho hồ sơ đang trống. Hãy tạo hồ sơ hoặc nhập dữ liệu mẫu.
        </p>
      )}
      {!!page.data?.items.length && (
        <div className="overflow-x-auto rounded-lg border border-line">
          <table className="w-full text-sm">
            <thead className="bg-canvas">
              <tr>
                {["Mã hồ sơ", "Họ tên", "Email", "Điện thoại"].map((label) => (
                  <th key={label} scope="col" className={cell}>
                    {label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {page.data.items.map((profile) => (
                <tr key={profile.id} className="hover:bg-canvas">
                  <td className={cell}>
                    <button
                      type="button"
                      onClick={() => setSelection(profile.id)}
                      className="break-all text-left font-semibold text-teal hover:underline"
                    >
                      {profile.externalId}
                    </button>
                  </td>
                  {["full_name", "email", "phone"].map((code) => (
                    <td key={code} className={cell}>
                      {display(profile.attributes[code])}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {(cursors.length > 0 || page.data?.nextCursor) && (
        <Pagination
          previous={
            cursors.length ? () => setCursors(cursors.slice(0, -1)) : undefined
          }
          next={
            page.data?.nextCursor
              ? () => setCursors([...cursors, page.data!.nextCursor!])
              : undefined
          }
        />
      )}
      {creating && (
        <Drawer title="Thêm hồ sơ" onClose={() => setCreating(false)}>
          {fields.isError && <Notice>{problem(fields.error).message}</Notice>}
          {fields.isPending && <p role="status">Đang tải thuộc tính…</p>}
          {fields.data && (
            <ProfileForm
              fields={fields.data}
              onCreated={(id) => {
                setCreating(false);
                setSelection(id);
                setCursors([]);
                cache.invalidateQueries({ queryKey: ["profiles"] });
              }}
            />
          )}
        </Drawer>
      )}
      {selection && (
        <Drawer title="Chi tiết hồ sơ" onClose={() => setSelection(null)}>
          {detail.isPending && <p role="status">Đang tải chi tiết…</p>}
          {detail.isError && <Notice>{problem(detail.error).message}</Notice>}
          {detail.data && (
            <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,1fr)] gap-x-4 gap-y-3 text-sm">
              <dt className="font-medium">Mã hồ sơ</dt>
              <dd className="break-all">{detail.data.externalId}</dd>
              {Object.entries(detail.data.attributes).map(([code, value]) => (
                <div key={code} className="contents">
                  <dt className="font-medium">
                    {fields.data?.find((field) => field.code === code)?.label ??
                      code}
                  </dt>
                  <dd className="break-words">{display(value)}</dd>
                </div>
              ))}
            </dl>
          )}
        </Drawer>
      )}
    </div>
  );
}
