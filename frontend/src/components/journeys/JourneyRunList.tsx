"use client";

import {
  Archive,
  ArrowLeft,
  CalendarClock,
  CheckCircle2,
  Clock,
  Eye,
  Filter,
  RefreshCw,
  RotateCcw,
  SkipForward,
} from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AdminPage } from "@/components/admin/AdminPage";
import { Pagination } from "@/components/admin/Pagination";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeLabel,
  runtimeTime,
  type Page,
  type Run,
} from "@/lib/api/journeyRuntime";

function RunStateBadge({ state }: { state: string }) {
  const styles: Record<string, { cls: string; icon: typeof CheckCircle2 }> = {
    FINALIZED: { cls: "bg-success-soft text-success", icon: CheckCircle2 },
    EVALUATING: { cls: "bg-primary-soft text-primary", icon: Clock },
    RETRY_PENDING: { cls: "bg-warning-soft text-warning", icon: RotateCcw },
    SKIPPED: { cls: "bg-danger-soft text-danger", icon: SkipForward },
    CLOSED: { cls: "bg-neutral-soft text-neutral", icon: Archive },
  };
  const cfg = styles[state] ?? {
    cls: "bg-neutral-soft text-neutral",
    icon: Clock,
  };
  const Icon = cfg.icon;
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${cfg.cls}`}
    >
      <Icon size={13} aria-hidden="true" />
      {runtimeLabel(state)}
    </span>
  );
}

export function JourneyRunList({ id }: { id: string }) {
  const [state, setState] = useState("");
  const [offset, setOffset] = useState(0);
  const params = new URLSearchParams({ state, offset: String(offset) });
  const query = useQuery({
    queryKey: ["journey-runs", id, state, offset],
    queryFn: () =>
      apiRequest<Page<Run>>(`${journeyRuntimePath(id)}/runs?${params}`),
    refetchInterval: 5000,
  });

  const currentPage = Math.floor(offset / 20) + 1;

  return (
    <AdminPage
      title="Lịch sử kỳ chạy"
      actions={
        <div className="flex flex-wrap gap-2">
          <Link className={secondary} href={`/journeys/${id}`}>
            <ArrowLeft size={15} aria-hidden="true" />
            Về chi tiết Journey
          </Link>
          <Link className={secondary} href={`/journeys/${id}/published`}>
            <Eye size={15} aria-hidden="true" />
            Cấu hình đã phát hành
          </Link>
        </div>
      }
    >
      <section aria-label="Danh sách kỳ chạy" className={panel}>
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line p-4">
          <label className="flex items-center gap-2 text-sm font-medium">
            <Filter size={15} className="text-muted" aria-hidden="true" />
            Trạng thái
            <select
              className={`${input} w-auto`}
              value={state}
              onChange={(e) => {
                setState(e.target.value);
                setOffset(0);
              }}
            >
              <option value="">Tất cả</option>
              {[
                "EVALUATING",
                "RETRY_PENDING",
                "FINALIZED",
                "SKIPPED",
                "CLOSED",
              ].map((item) => (
                <option key={item} value={item}>
                  {runtimeLabel(item)}
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            className={secondary}
            disabled={query.isFetching}
            onClick={() => void query.refetch()}
          >
            <RefreshCw
              size={14}
              className={query.isFetching ? "animate-spin" : undefined}
              aria-hidden="true"
            />
            Làm mới
          </button>
        </div>

        {query.isPending ? (
          <p role="status" className="p-4 text-sm text-muted">
            Đang tải kỳ chạy…
          </p>
        ) : query.error ? (
          <div className="space-y-2 p-4">
            <Notice>{readJourneyProblem(query.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void query.refetch()}
            >
              <RefreshCw size={14} aria-hidden="true" />
              Thử lại
            </button>
          </div>
        ) : query.data?.items.length === 0 ? (
          <p className="p-6 text-center text-sm text-muted">
            Chưa có kỳ chạy trong bộ lọc này.
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr>
                  {[
                    "Mốc lịch",
                    "Trạng thái",
                    "Hồ sơ khớp",
                    "Ghi danh",
                    "Bỏ qua",
                    "Lý do",
                  ].map((head) => (
                    <th className={cell} scope="col" key={head}>
                      {head}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {query.data?.items.map((run) => (
                  <tr key={run.id}>
                    <td className={cell}>
                      <Link
                        className="inline-flex items-center gap-1.5 font-medium text-primary hover:underline"
                        href={`/journeys/${id}/runs/${run.id}`}
                      >
                        <CalendarClock size={15} aria-hidden="true" />
                        {runtimeTime(run.scheduledAt)}
                      </Link>
                      {run.startedAt && (
                        <p className="mt-0.5 text-xs text-muted">
                          Bắt đầu {runtimeTime(run.startedAt)}
                        </p>
                      )}
                    </td>
                    <td className={cell}>
                      <RunStateBadge state={run.state} />
                    </td>
                    <td className={`${cell} font-medium`}>{run.matched}</td>
                    <td
                      className={`${cell} font-medium ${run.enrolled > 0 ? "text-success" : "text-muted"}`}
                    >
                      {run.enrolled}
                    </td>
                    <td
                      className={`${cell} font-medium ${run.skipped > 0 ? "text-warning" : "text-muted"}`}
                    >
                      {run.skipped}
                    </td>
                    <td className={`${cell} text-muted`}>
                      {runtimeLabel(run.reason)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <Pagination
          page={currentPage}
          first={offset > 0 ? () => setOffset(0) : undefined}
          previous={
            offset > 0 ? () => setOffset(Math.max(0, offset - 20)) : undefined
          }
          next={
            query.data?.nextOffset != null
              ? () => setOffset(query.data!.nextOffset!)
              : undefined
          }
        />
      </section>
    </AdminPage>
  );
}
