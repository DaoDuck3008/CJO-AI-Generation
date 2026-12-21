"use client";

import {
  ArrowLeft,
  ArrowUpDown,
  CheckCircle2,
  CircleDashed,
  FileEdit,
  Filter,
  Pencil,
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
import { useEffect, useState } from "react";
import { toast } from "react-toastify";
import { AdminPage } from "@/components/admin/AdminPage";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import { campaignsApi, readJourneyProblem } from "@/lib/api/journeys";

const pageSize = 20;

export function CampaignDetail({ campaignId }: { campaignId: string }) {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const client = useQueryClient();

  const q = searchParams.get("q") ?? "";
  const published =
    searchParams.get("published") === "published"
      ? "published"
      : searchParams.get("published") === "unpublished"
        ? "unpublished"
        : "all";
  const sort =
    searchParams.get("sort") === "name_asc"
      ? "name_asc"
      : searchParams.get("sort") === "name_desc"
        ? "name_desc"
        : "updated_desc";
  const page = Math.max(1, Number(searchParams.get("page") ?? "1") || 1);

  const [searchInput, setSearchInput] = useState(q);
  const [editingName, setEditingName] = useState(false);
  const [nameInput, setNameInput] = useState("");
  const [renameError, setRenameError] = useState<string | null>(null);

  const campaign = useQuery({
    queryKey: ["campaign", campaignId],
    queryFn: () => campaignsApi.get(campaignId),
  });

  useEffect(() => {
    if (campaign.data) {
      setNameInput(campaign.data.name);
    }
  }, [campaign.data]);

  const journeys = useQuery({
    queryKey: ["campaign-journeys", campaignId, { q, published, sort, page }],
    queryFn: () =>
      campaignsApi.listJourneys(campaignId, {
        q: q.trim() || undefined,
        published,
        sort,
        page,
        pageSize,
      }),
  });

  const rename = useMutation({
    mutationFn: (name: string) => campaignsApi.update(campaignId, name),
    onSuccess: (updated) => {
      client.setQueryData(["campaign", campaignId], updated);
      void client.invalidateQueries({ queryKey: ["campaigns"] });
      toast.success("Đã cập nhật tên Campaign");
      setEditingName(false);
      setRenameError(null);
    },
    onError: (error) => {
      setRenameError(readJourneyProblem(error).message);
    },
  });

  function setParams(next: {
    q?: string;
    published?: string;
    sort?: string;
    page?: number;
  }) {
    const sp = new URLSearchParams(searchParams.toString());
    if (next.q !== undefined) {
      if (next.q) sp.set("q", next.q);
      else sp.delete("q");
    }
    if (next.published !== undefined) {
      if (next.published !== "all") sp.set("published", next.published);
      else sp.delete("published");
    }
    if (next.sort !== undefined) {
      if (next.sort !== "updated_desc") sp.set("sort", next.sort);
      else sp.delete("sort");
    }
    if (next.page !== undefined) {
      if (next.page > 1) sp.set("page", String(next.page));
      else sp.delete("page");
    }
    const qs = sp.toString();
    router.replace(qs ? `${pathname}?${qs}` : pathname);
  }

  if (campaign.isPending) {
    return (
      <AdminPage title="Chi tiết Campaign">
        <p role="status" className="text-sm text-muted">
          Đang tải Campaign…
        </p>
      </AdminPage>
    );
  }

  if (campaign.error || !campaign.data) {
    return (
      <AdminPage
        title="Chi tiết Campaign"
        actions={
          <Link href="/campaigns" className={secondary}>
            Về danh sách Campaign
          </Link>
        }
      >
        <Notice>
          {campaign.error
            ? readJourneyProblem(campaign.error).message
            : "Không tìm thấy Campaign."}
        </Notice>
      </AdminPage>
    );
  }

  const totalPages = Math.max(
    1,
    Math.ceil((journeys.data?.totalItems ?? 0) / pageSize),
  );

  return (
    <AdminPage
      title={campaign.data.name}
      actions={
        <div className="flex flex-wrap gap-2">
          <Link href="/campaigns" className={secondary}>
            <ArrowLeft size={15} aria-hidden="true" />
            Về Campaign
          </Link>
          <button
            type="button"
            className={secondary}
            onClick={() => {
              setNameInput(campaign.data.name);
              setRenameError(null);
              setEditingName((v) => !v);
            }}
          >
            {editingName ? (
              <X size={15} aria-hidden="true" />
            ) : (
              <Pencil size={14} aria-hidden="true" />
            )}
            {editingName ? "Hủy đổi tên" : "Đổi tên Campaign"}
          </button>
          <Link
            href={`/journeys/new?campaignId=${campaign.data.id}`}
            className={primary}
          >
            <Plus size={15} aria-hidden="true" />
            Tạo Journey mới
          </Link>
        </div>
      }
    >
      {editingName && (
        <form
          className={`${panel} flex flex-wrap items-end gap-3 p-4`}
          onSubmit={(event) => {
            event.preventDefault();
            const trimmed = nameInput.trim();
            if (!trimmed) {
              setRenameError("Nhập tên Campaign.");
              return;
            }
            rename.mutate(trimmed);
          }}
        >
          <label className="grid min-w-64 flex-1 gap-1 text-sm font-medium">
            Tên Campaign *
            <input
              className={input}
              maxLength={160}
              value={nameInput}
              onChange={(event) => setNameInput(event.target.value)}
            />
          </label>
          <button type="submit" className={primary} disabled={rename.isPending}>
            <Save size={15} aria-hidden="true" />
            {rename.isPending ? "Đang lưu…" : "Lưu tên"}
          </button>
          {renameError && (
            <p role="alert" className="w-full text-sm text-danger">
              {renameError}
            </p>
          )}
        </form>
      )}

      <section aria-label="Danh sách Journey" className={panel}>
        <form
          className="flex flex-wrap items-end gap-3 border-b border-line p-4"
          onSubmit={(event) => {
            event.preventDefault();
            setParams({ q: searchInput.trim(), page: 1 });
          }}
        >
          <label className="grid min-w-56 flex-1 gap-1 text-sm">
            Tìm Journey
            <SearchField
              value={searchInput}
              placeholder="Tên Journey"
              onChange={setSearchInput}
              onClear={() => setParams({ q: "", page: 1 })}
            />
          </label>
          <label className="grid gap-1 text-sm">
            <span className="inline-flex items-center gap-1">
              <Filter size={13} className="text-muted" aria-hidden="true" />
              Trạng thái phát hành
            </span>
            <select
              className={input}
              value={published}
              onChange={(event) =>
                setParams({ published: event.target.value, page: 1 })
              }
            >
              <option value="all">Tất cả</option>
              <option value="unpublished">Chưa phát hành</option>
              <option value="published">Đã phát hành</option>
            </select>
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
              <option value="updated_desc">Cập nhật gần nhất</option>
              <option value="name_asc">Tên A–Z</option>
              <option value="name_desc">Tên Z–A</option>
            </select>
          </label>
          <button type="submit" className={secondary}>
            <Search size={15} aria-hidden="true" />
            Tìm
          </button>
          {(q || published !== "all" || sort !== "updated_desc") && (
            <button
              type="button"
              className={secondary}
              onClick={() => {
                setSearchInput("");
                setParams({
                  q: "",
                  published: "all",
                  sort: "updated_desc",
                  page: 1,
                });
              }}
            >
              <RotateCcw size={14} aria-hidden="true" />
              Đặt lại
            </button>
          )}
        </form>

        {journeys.isPending ? (
          <p role="status" className="p-4 text-sm text-muted">
            Đang tải danh sách Journey…
          </p>
        ) : journeys.error ? (
          <div className="space-y-2 p-4">
            <Notice>{readJourneyProblem(journeys.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void journeys.refetch()}
            >
              Thử lại
            </button>
          </div>
        ) : journeys.data.items.length === 0 ? (
          <p className="p-4 text-sm text-muted">
            {q.trim() || published !== "all"
              ? "Không có Journey phù hợp bộ lọc."
              : "Campaign này chưa có Journey nào."}
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-canvas">
                <tr>
                  <th scope="col" className={cell}>
                    Tên Journey
                  </th>
                  <th scope="col" className={cell}>
                    Trạng thái
                  </th>
                  <th scope="col" className={cell}>
                    Revision nháp
                  </th>
                  <th scope="col" className={cell}>
                    Cập nhật
                  </th>
                </tr>
              </thead>
              <tbody>
                {journeys.data.items.map((journey) => (
                  <tr key={journey.id}>
                    <td className={cell}>
                      <Link
                        href={
                          journey.hasPublished && !journey.hasDraft
                            ? `/journeys/${journey.id}/published`
                            : `/journeys/${journey.id}`
                        }
                        className="inline-flex items-center gap-2 font-medium text-primary hover:underline"
                      >
                        <Route size={15} aria-hidden="true" />
                        {journey.name}
                      </Link>
                    </td>
                    <td className={cell}>
                      <div className="flex flex-wrap gap-1.5">
                        <span
                          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium ${
                            journey.hasPublished
                              ? "bg-success-soft text-success"
                              : "bg-neutral-soft text-neutral"
                          }`}
                        >
                          {journey.hasPublished ? (
                            <CheckCircle2 size={12} aria-hidden="true" />
                          ) : (
                            <CircleDashed size={12} aria-hidden="true" />
                          )}
                          {journey.hasPublished
                            ? "Đã phát hành"
                            : "Chưa phát hành"}
                        </span>
                        {journey.hasDraft && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-warning-soft px-2.5 py-0.5 text-xs font-medium text-warning">
                            <FileEdit size={12} aria-hidden="true" />
                            Có bản nháp
                          </span>
                        )}
                      </div>
                    </td>
                    <td className={cell}>
                      <span className="rounded bg-neutral-soft px-2 py-0.5 text-xs font-medium text-neutral">
                        v{journey.draftRevision}
                      </span>
                    </td>
                    <td className={`${cell} text-muted`}>
                      {new Date(journey.updatedAt).toLocaleString("vi-VN")}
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
          totalItems={journeys.data?.totalItems}
          pageSize={pageSize}
          onPageChange={(nextPage) => setParams({ page: nextPage })}
        />
      </section>
    </AdminPage>
  );
}
