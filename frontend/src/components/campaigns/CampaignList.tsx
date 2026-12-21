"use client";

import {
  ArrowUpDown,
  Megaphone,
  Plus,
  RotateCcw,
  Route,
  Save,
  Search,
  X,
} from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useState } from "react";
import { toast } from "react-toastify";
import { AdminPage } from "@/components/admin/AdminPage";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import { campaignsApi, readJourneyProblem } from "@/lib/api/journeys";

const pageSize = 20;

export function CampaignList() {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const client = useQueryClient();

  const q = searchParams.get("q") ?? "";
  const sort =
    searchParams.get("sort") === "name_desc" ? "name_desc" : "name_asc";
  const page = Math.max(1, Number(searchParams.get("page") ?? "1") || 1);

  const [searchInput, setSearchInput] = useState(q);
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState("");
  const [createError, setCreateError] = useState<string | null>(null);

  function setParams(next: { q?: string; sort?: string; page?: number }) {
    const sp = new URLSearchParams(searchParams.toString());
    if (next.q !== undefined) {
      if (next.q) sp.set("q", next.q);
      else sp.delete("q");
    }
    if (next.sort !== undefined) {
      if (next.sort !== "name_asc") sp.set("sort", next.sort);
      else sp.delete("sort");
    }
    if (next.page !== undefined) {
      if (next.page > 1) sp.set("page", String(next.page));
      else sp.delete("page");
    }
    const qs = sp.toString();
    router.replace(qs ? `${pathname}?${qs}` : pathname);
  }

  const list = useQuery({
    queryKey: ["campaigns", { q, sort, page, pageSize }],
    queryFn: () =>
      campaignsApi.list({
        q: q.trim() || undefined,
        sort,
        page,
        pageSize,
      }),
  });

  const create = useMutation({
    mutationFn: (name: string) => campaignsApi.create(name),
    onSuccess: (created) => {
      void client.invalidateQueries({ queryKey: ["campaigns"] });
      toast.success("Đã tạo Campaign");
      setNewName("");
      setCreateError(null);
      setCreating(false);
      router.push(`/campaigns/${created.id}`);
    },
    onError: (error) => {
      setCreateError(readJourneyProblem(error).message);
    },
  });

  const totalPages = Math.max(
    1,
    Math.ceil((list.data?.totalItems ?? 0) / pageSize),
  );

  return (
    <AdminPage
      title="Campaign"
      actions={
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className={secondary}
            onClick={() => {
              setCreating((v) => !v);
              setCreateError(null);
            }}
          >
            {creating ? (
              <X size={15} aria-hidden="true" />
            ) : (
              <Plus size={15} aria-hidden="true" />
            )}
            {creating ? "Đóng form" : "Tạo Campaign"}
          </button>
          <Link href="/journeys/new" className={primary}>
            <Route size={15} aria-hidden="true" />
            Tạo Journey mới
          </Link>
        </div>
      }
    >
      {creating && (
        <form
          className={`${panel} flex flex-wrap items-end gap-3 p-4`}
          onSubmit={(event) => {
            event.preventDefault();
            const trimmed = newName.trim();
            if (!trimmed) {
              setCreateError("Nhập tên Campaign.");
              return;
            }
            setCreateError(null);
            create.mutate(trimmed);
          }}
        >
          <label className="grid min-w-64 flex-1 gap-1 text-sm font-medium">
            Tên Campaign mới *
            <input
              className={input}
              maxLength={160}
              placeholder="VD: Chăm sóc khách hàng 2027"
              value={newName}
              onChange={(event) => setNewName(event.target.value)}
            />
          </label>
          <button type="submit" className={primary} disabled={create.isPending}>
            <Save size={15} aria-hidden="true" />
            {create.isPending ? "Đang tạo…" : "Lưu Campaign"}
          </button>
          {createError && (
            <p role="alert" className="w-full text-sm text-danger">
              {createError}
            </p>
          )}
        </form>
      )}

      <section aria-label="Danh sách Campaign" className={panel}>
        <form
          className="flex flex-wrap items-end gap-3 border-b border-line p-4"
          onSubmit={(event) => {
            event.preventDefault();
            setParams({ q: searchInput.trim(), page: 1 });
          }}
        >
          <label className="grid min-w-60 flex-1 gap-1 text-sm">
            Tìm Campaign
            <SearchField
              value={searchInput}
              placeholder="Tên Campaign"
              onChange={setSearchInput}
              onClear={() => setParams({ q: "", page: 1 })}
            />
          </label>
          <label className="grid gap-1 text-sm">
            <span className="inline-flex items-center gap-1">
              <ArrowUpDown
                size={13}
                className="text-muted"
                aria-hidden="true"
              />
              Sắp xếp
            </span>
            <select
              className={input}
              value={sort}
              onChange={(event) =>
                setParams({ sort: event.target.value, page: 1 })
              }
            >
              <option value="name_asc">Tên A–Z</option>
              <option value="name_desc">Tên Z–A</option>
            </select>
          </label>
          <button type="submit" className={secondary}>
            <Search size={15} aria-hidden="true" />
            Tìm
          </button>
          {(q || sort !== "name_asc") && (
            <button
              type="button"
              className={secondary}
              onClick={() => {
                setSearchInput("");
                setParams({ q: "", sort: "name_asc", page: 1 });
              }}
            >
              <RotateCcw size={14} aria-hidden="true" />
              Đặt lại
            </button>
          )}
        </form>

        {list.isPending ? (
          <p role="status" className="p-4 text-sm text-muted">
            Đang tải Campaign…
          </p>
        ) : list.error ? (
          <div className="space-y-2 p-4">
            <Notice>{readJourneyProblem(list.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void list.refetch()}
            >
              Thử lại
            </button>
          </div>
        ) : list.data.items.length === 0 ? (
          <p className="p-4 text-sm text-muted">
            {q.trim()
              ? "Không tìm thấy Campaign phù hợp."
              : "Chưa có Campaign nào."}
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-canvas">
                <tr>
                  <th scope="col" className={cell}>
                    Tên Campaign
                  </th>
                  <th scope="col" className={cell}>
                    Mã Campaign
                  </th>
                  <th scope="col" className={cell}>
                    Thao tác
                  </th>
                </tr>
              </thead>
              <tbody>
                {list.data.items.map((campaign) => (
                  <tr key={campaign.id}>
                    <td className={cell}>
                      <Link
                        href={`/campaigns/${campaign.id}`}
                        className="inline-flex items-center gap-2 font-medium text-primary hover:underline"
                      >
                        <Megaphone size={15} aria-hidden="true" />
                        {campaign.name}
                      </Link>
                    </td>
                    <td className={cell}>
                      <span className="rounded bg-neutral-soft px-2 py-0.5 font-mono text-xs text-neutral">
                        {campaign.id}
                      </span>
                    </td>
                    <td className={cell}>
                      <Link
                        href={`/journeys/new?campaignId=${campaign.id}`}
                        className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline"
                      >
                        <Plus size={14} aria-hidden="true" />
                        Tạo Journey
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <Pagination
          page={page}
          totalPages={totalPages}
          totalItems={list.data?.totalItems}
          pageSize={pageSize}
          onPageChange={(nextPage) => setParams({ page: nextPage })}
        />
      </section>
    </AdminPage>
  );
}
