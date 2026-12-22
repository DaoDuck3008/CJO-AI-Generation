"use client";

import { useEffect, useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import {
  AlertTriangle,
  Bot,
  Eye,
  FilePen,
  FilePlus2,
  Filter,
  GitCompareArrows,
  Inbox,
  LoaderCircle,
  Megaphone,
  MessageSquare,
  RefreshCw,
  Route,
  X,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { AdminPage } from "@/components/admin/AdminPage";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { IconAction } from "@/components/journeys/JourneyWorkspace";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import {
  agentApi,
  proposalPath,
  proposalStatusLabel,
  type ProposalEntry,
  type ProposalStatus,
} from "@/lib/api/agent";
import {
  campaignsApi,
  journeysApi,
  readJourneyProblem,
} from "@/lib/api/journeys";
import { runtimeMinute } from "@/lib/api/journeyRuntime";
import { agentOpenEvent } from "./AgentPanel";
import {
  ProposalStatusBadge,
  proposalStatusIcon,
  useRejectProposal,
} from "./proposalActions";

const pageSize = 20;
const statuses = ["PENDING", "APPLIED", "REJECTED"] as const;
type Tab = ProposalStatus | "ALL";

function openConversation(id: string) {
  window.dispatchEvent(new CustomEvent(agentOpenEvent, { detail: id }));
}

/** Quản lý đề xuất AI của mọi hội thoại. Bộ lọc nằm trên URL để chia sẻ và quay lại được. */
export function ProposalInbox() {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const { reject, pending } = useRejectProposal();
  const q = params.get("q") ?? "";
  const tab = ([...statuses, "ALL"].find(
    (item) => item === params.get("status"),
  ) ?? "PENDING") as Tab;
  const kind = ["CREATE", "UPDATE"].find((item) => item === params.get("kind"));
  const campaignId = params.get("campaignId") ?? "";
  const journeyId = params.get("journeyId") ?? "";
  const page = Math.max(1, Number(params.get("page")) || 1);
  const [text, setText] = useState(q);

  function setParams(next: Record<string, string>) {
    const updated = new URLSearchParams(params.toString());
    updated.delete("page");
    for (const [key, value] of Object.entries(next))
      if (value) updated.set(key, value);
      else updated.delete(key);
    router.replace(`${pathname}?${updated}`, { scroll: false });
  }

  useEffect(() => {
    if (text.trim() === q) return;
    const timer = window.setTimeout(() => setParams({ q: text.trim() }), 300);
    return () => window.clearTimeout(timer);
  });

  const list = useQuery({
    queryKey: ["agent", "inbox", { q, tab, kind, campaignId, journeyId, page }],
    queryFn: () =>
      agentApi.search({
        q,
        status: tab === "ALL" ? undefined : tab,
        kind,
        campaignId,
        journeyId,
        page,
        pageSize,
      }),
    placeholderData: keepPreviousData,
  });
  const campaigns = useQuery({
    queryKey: ["campaigns", "options"],
    queryFn: () => campaignsApi.list({ pageSize: 100 }),
  });
  const journey = useQuery({
    queryKey: ["journey", journeyId],
    queryFn: () => journeysApi.get(journeyId),
    enabled: Boolean(journeyId),
  });
  const counts = list.data?.counts;
  const total = list.data?.page.totalItems ?? 0;
  const items = list.data?.page.items ?? [];
  const filtered = Boolean(q || kind || campaignId || journeyId);

  return (
    <AdminPage
      title="Đề xuất AI"
      actions={
        <button
          type="button"
          className={primary}
          onClick={() => openConversation("")}
        >
          <Bot size={16} aria-hidden="true" /> Nhờ trợ lý tạo
        </button>
      }
    >
      <section aria-label="Danh sách đề xuất" className={panel}>
        <div
          role="group"
          aria-label="Trạng thái đề xuất"
          className="flex overflow-x-auto border-b border-line px-2"
        >
          {statuses.map((status) => (
            <TabButton
              key={status}
              icon={proposalStatusIcon[status]}
              label={proposalStatusLabel[status]}
              count={counts?.[status]}
              active={tab === status}
              onClick={() => setParams({ status })}
            />
          ))}
          <TabButton
            icon={Inbox}
            label="Tất cả"
            count={counts && counts.PENDING + counts.APPLIED + counts.REJECTED}
            active={tab === "ALL"}
            onClick={() => setParams({ status: "ALL" })}
          />
        </div>
        <div className="flex flex-wrap items-center gap-3 border-b border-line p-4">
          <SearchField
            ariaLabel="Tìm theo tên Journey"
            placeholder="Tên Journey"
            className="min-w-56 flex-1"
            value={text}
            onChange={setText}
          />
          <Filter size={15} className="text-muted" aria-hidden="true" />
          <select
            aria-label="Lọc theo Campaign"
            className={`${input} max-w-60`}
            value={campaignId}
            onChange={(event) => setParams({ campaignId: event.target.value })}
          >
            <option value="">Mọi Campaign</option>
            {campaigns.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
              </option>
            ))}
          </select>
          <select
            aria-label="Lọc theo loại đề xuất"
            className={`${input} max-w-44`}
            value={kind ?? ""}
            onChange={(event) => setParams({ kind: event.target.value })}
          >
            <option value="">Mọi loại</option>
            <option value="CREATE">Tạo mới</option>
            <option value="UPDATE">Chỉnh sửa</option>
          </select>
          {journeyId && (
            <button
              type="button"
              title="Bỏ lọc theo Journey"
              onClick={() => setParams({ journeyId: "" })}
              className="inline-flex h-9 max-w-64 items-center gap-1.5 rounded-full border border-ai/40 bg-ai-soft px-3 text-sm text-ai"
            >
              <Route size={14} className="shrink-0" aria-hidden="true" />
              <span className="truncate">
                {journey.data?.name ?? "Journey đã chọn"}
              </span>
              <X size={14} className="shrink-0" aria-hidden="true" />
            </button>
          )}
        </div>

        {list.isPending ? (
          <p
            role="status"
            className="flex items-center gap-2 p-4 text-sm text-muted"
          >
            <LoaderCircle
              size={15}
              className="motion-safe:animate-spin"
              aria-hidden="true"
            />
            Đang tải đề xuất…
          </p>
        ) : list.error ? (
          <div className="space-y-2 p-4">
            <Notice>{readJourneyProblem(list.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void list.refetch()}
            >
              <RefreshCw size={15} aria-hidden="true" /> Thử lại
            </button>
          </div>
        ) : items.length === 0 ? (
          <div className="grid justify-items-center gap-2 p-10 text-center text-sm text-muted">
            <Inbox size={28} aria-hidden="true" />
            <p>
              {filtered
                ? "Không có đề xuất phù hợp bộ lọc."
                : tab === "PENDING"
                  ? "Không có đề xuất nào đang chờ. Mô tả Journey bạn cần, trợ lý sẽ soạn đề xuất để bạn duyệt."
                  : "Chưa có đề xuất nào ở mục này."}
            </p>
          </div>
        ) : (
          <div
            className={`relative overflow-x-auto ${list.isPlaceholderData ? "opacity-60" : ""}`}
          >
            <table>
              <thead>
                <tr>
                  {["Journey", "Campaign", "Tạo lúc", "Trạng thái"].map(
                    (head) => (
                      <th key={head} scope="col" className={cell}>
                        {head}
                      </th>
                    ),
                  )}
                  <th scope="col" className={cell}>
                    <span className="sr-only">Thao tác</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <Row
                    key={item.id}
                    item={item}
                    busy={pending}
                    reject={() =>
                      void reject(item.id, item.name ?? "Đề xuất Journey")
                    }
                  />
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination
          page={page}
          totalPages={Math.max(1, Math.ceil(total / pageSize))}
          totalItems={total}
          pageSize={pageSize}
          onPageChange={(next) => setParams({ page: String(next) })}
        />
      </section>
    </AdminPage>
  );
}

function Row({
  item,
  busy,
  reject,
}: {
  item: ProposalEntry;
  busy: boolean;
  reject: () => void;
}) {
  const update = item.kind === "UPDATE";
  const Icon = update ? FilePen : FilePlus2;
  const path = proposalPath(item.id);
  // Đề xuất sửa cần xem khác biệt trước, đề xuất tạo mới chỉ có một sơ đồ.
  const main = update ? `${path}/compare` : path;
  return (
    <tr>
      <td className={`${cell} min-w-64`}>
        <Link
          href={main}
          className="flex items-start gap-3 font-medium hover:text-primary"
        >
          <Icon
            size={17}
            className="mt-0.5 shrink-0 text-ai"
            aria-hidden="true"
          />
          <span className="min-w-0 wrap-anywhere">
            {item.name || "Đề xuất Journey"}
            <span className="mt-0.5 flex flex-wrap items-center gap-x-3 text-xs font-normal text-muted">
              {update ? `Sửa từ bản nháp v${item.baseRevision}` : "Journey mới"}
              {item.warningCount > 0 && item.status === "PENDING" && (
                <span className="inline-flex items-center gap-1 text-warning">
                  <AlertTriangle size={12} aria-hidden="true" />
                  {item.warningCount} cảnh báo
                </span>
              )}
            </span>
          </span>
        </Link>
      </td>
      <td className={cell}>
        <Link
          href={`/campaigns/${item.campaignId}`}
          className="inline-flex min-w-36 items-center gap-1.5 text-muted hover:text-primary"
        >
          <Megaphone size={14} className="shrink-0" aria-hidden="true" />
          {item.campaignName}
        </Link>
      </td>
      <td className={`${cell} whitespace-nowrap text-muted`}>
        {runtimeMinute(item.createdAt)}
      </td>
      <td className={cell}>
        <ProposalStatusBadge status={item.status} stale={item.stale} />
        {item.appliedAt && (
          <p className="mt-1 text-xs whitespace-nowrap text-muted">
            {runtimeMinute(item.appliedAt)}
          </p>
        )}
      </td>
      <td className={cell}>
        <div className="flex justify-end gap-2">
          {item.conversationId && (
            <IconAction
              icon={MessageSquare}
              label="Mở hội thoại"
              onClick={() => openConversation(item.conversationId!)}
            />
          )}
          <IconAction
            icon={update ? GitCompareArrows : Eye}
            label={update ? "So sánh" : "Xem đề xuất"}
            href={main}
          />
          {item.status === "PENDING" && (
            <IconAction
              icon={X}
              label="Từ chối"
              color="text-danger"
              disabled={busy}
              onClick={reject}
            />
          )}
        </div>
      </td>
    </tr>
  );
}

function TabButton({
  icon: Icon,
  label,
  count,
  active,
  onClick,
}: {
  icon: LucideIcon;
  label: string;
  count?: number;
  active: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      aria-pressed={active}
      onClick={onClick}
      className={`-mb-px inline-flex h-11 shrink-0 items-center gap-2 border-b-2 px-3 text-sm focus-visible:-outline-offset-2 ${active ? "border-ai font-medium text-ai" : "border-transparent text-muted hover:text-foreground"}`}
    >
      <Icon size={15} aria-hidden="true" />
      {label}
      {count !== undefined && (
        <span
          className={`rounded-full px-1.5 text-xs leading-5 ${active ? "bg-ai-soft" : "bg-neutral-soft"}`}
        >
          {count}
        </span>
      )}
    </button>
  );
}
