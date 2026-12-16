"use client";

import Link from "next/link";
import { ContactRound, Plus, SlidersHorizontal, Upload } from "lucide-react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { display, problem, profileApi } from "@/lib/api/profiles";
import { AdminPage } from "@/components/admin/AdminPage";
import { Drawer } from "@/components/admin/Drawer";
import { Pagination } from "@/components/admin/Pagination";
import { Notice } from "@/components/ui/Notice";
import { cell, panel, primary, secondary } from "@/components/ui/styles";
import { ProfileForm } from "./ProfileForm";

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

  function handleCreated(id: string) {
    setCreating(false);
    setSelection(id);
    setCursors([]);
    void cache.invalidateQueries({ queryKey: ["profiles"] });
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
          <button
            type="button"
            className={primary}
            onClick={() => setCreating(true)}
          >
            <Plus size={16} aria-hidden="true" />
            Thêm hồ sơ
          </button>
        </div>
      }
    >
      <section aria-label="Danh sách hồ sơ" className={panel}>
        <div className="flex items-center gap-2 border-b border-line px-4 py-3">
          <ContactRound size={16} aria-hidden="true" className="text-muted" />
          <h2 className="text-sm font-semibold">Danh sách hồ sơ</h2>
        </div>
        {page.isPending && (
          <p role="status" className="p-4 text-muted">
            Đang tải hồ sơ…
          </p>
        )}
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
            Kho hồ sơ đang trống. Hãy tạo hồ sơ hoặc nhập dữ liệu mẫu.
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
                </tr>
              </thead>
              <tbody>
                {page.data.items.map((profile) => (
                  <tr key={profile.id}>
                    <td className={cell}>
                      <button
                        type="button"
                        onClick={() => setSelection(profile.id)}
                        className="break-all text-left font-medium text-primary hover:underline"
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
            page={cursors.length + 1}
            previous={
              cursors.length
                ? () => setCursors(cursors.slice(0, -1))
                : undefined
            }
            next={
              page.data?.nextCursor
                ? () => setCursors([...cursors, page.data!.nextCursor!])
                : undefined
            }
          />
        )}
      </section>
      {creating && (
        <Drawer title="Thêm hồ sơ" onClose={() => setCreating(false)}>
          {fields.isError && <Notice>{problem(fields.error).message}</Notice>}
          {fields.isPending && <p role="status">Đang tải thuộc tính…</p>}
          {fields.data && (
            <ProfileForm fields={fields.data} onCreated={handleCreated} />
          )}
        </Drawer>
      )}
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
                  <dd className="break-words">{display(value)}</dd>
                </div>
              ))}
            </dl>
          )}
        </Drawer>
      )}
    </AdminPage>
  );
}
