"use client";

import {
  CalendarClock,
  Eye,
  FileEdit,
  Filter,
  History,
  LoaderCircle,
  RefreshCw,
  UserCheck,
  Users,
  UserX,
} from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Pagination } from "@/components/admin/Pagination";
import {
  IconAction,
  MetaPill,
  WorkspaceBar,
} from "@/components/journeys/JourneyWorkspace";
import {
  JourneyStatusBadge,
  RunProgress,
  RuntimeBadge,
} from "@/components/journeys/runtimeDisplay";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { journeysApi, readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeLabel,
  runtimeMinute,
  type Page,
  type Run,
} from "@/lib/api/journeyRuntime";

const states = [
  "EVALUATING",
  "RETRY_PENDING",
  "FINALIZED",
  "SKIPPED",
  "CLOSED",
];

export function JourneyRunList({ id }: { id: string }) {
  const [state, setState] = useState("");
  const [offset, setOffset] = useState(0);
  const params = new URLSearchParams({ state, offset: String(offset) });
  const journey = useQuery({
    queryKey: ["journey", id],
    queryFn: () => journeysApi.get(id),
  });
  const query = useQuery({
    queryKey: ["journey-runs", id, state, offset],
    queryFn: () =>
      apiRequest<Page<Run>>(`${journeyRuntimePath(id)}/runs?${params}`),
    refetchInterval: 5000,
  });
  const nextOffset = query.data?.nextOffset;

  return (
    <div className="space-y-4">
      <WorkspaceBar
        tone="published"
        tag="Lịch sử kỳ chạy"
        icon={History}
        title={journey.data?.name ?? "Journey"}
        badges={
          journey.data?.hasPublished && (
            <JourneyStatusBadge status={journey.data.status} />
          )
        }
        actions={
          <>
            <IconAction
              icon={RefreshCw}
              spinning={query.isFetching}
              label="Làm mới"
              onClick={() => void query.refetch()}
            />
            {journey.data?.hasDraft && (
              <IconAction
                icon={FileEdit}
                label="Mở bản nháp"
                href={`/journeys/${id}`}
              />
            )}
            <IconAction
              icon={Eye}
              label="Cấu hình đã phát hành"
              href={`/journeys/${id}/published`}
            />
          </>
        }
        pills={
          journey.data?.publishedAt && (
            <MetaPill icon={CalendarClock} label="Phát hành lúc">
              {runtimeMinute(journey.data.publishedAt)}
            </MetaPill>
          )
        }
        aside={
          <label className="inline-flex items-center gap-2" title="Trạng thái">
            <Filter size={14} className="text-muted" aria-hidden="true" />
            <select
              aria-label="Lọc theo trạng thái kỳ"
              className={`${input} max-w-48`}
              value={state}
              onChange={(event) => {
                setState(event.target.value);
                setOffset(0);
              }}
            >
              <option value="">Mọi trạng thái</option>
              {states.map((item) => (
                <option key={item} value={item}>
                  {runtimeLabel(item)}
                </option>
              ))}
            </select>
          </label>
        }
      />
      <section aria-label="Danh sách kỳ chạy" className={panel}>
        {query.isPending ? (
          <p
            role="status"
            className="flex items-center gap-2 p-4 text-sm text-muted"
          >
            <LoaderCircle
              size={15}
              className="motion-safe:animate-spin"
              aria-hidden="true"
            />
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
              <RefreshCw size={14} aria-hidden="true" /> Thử lại
            </button>
          </div>
        ) : query.data?.items.length === 0 ? (
          <p className="p-8 text-center text-sm text-muted">
            {state
              ? "Không có kỳ nào ở trạng thái này."
              : "Chưa có kỳ nào. Kỳ đầu tiên xuất hiện khi đến lịch chạy hoặc khi bạn bấm Bắt đầu ngay."}
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr>
                  {[
                    "Kỳ theo lịch",
                    "Trạng thái",
                    "Khách",
                    "Kết quả",
                    "Ghi chú",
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
                        {runtimeMinute(run.scheduledAt)}
                      </Link>
                      {run.startedAt && (
                        <p className="mt-0.5 text-xs text-muted">
                          Bắt đầu {runtimeMinute(run.startedAt)}
                        </p>
                      )}
                    </td>
                    <td className={cell}>
                      <RuntimeBadge state={run.state} />
                    </td>
                    <td className={cell}>
                      <div className="flex gap-4 font-medium">
                        <Count
                          icon={Users}
                          label="Khớp Segment"
                          value={run.matched}
                        />
                        <Count
                          icon={UserCheck}
                          label="Ghi danh"
                          value={run.enrolled}
                          color="text-success"
                        />
                        <Count
                          icon={UserX}
                          label="Bỏ qua vì đang ở kỳ trước"
                          value={run.skipped}
                          color="text-warning"
                        />
                      </div>
                    </td>
                    <td className={`${cell} min-w-48`}>
                      <RunProgress run={run} />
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
          page={Math.floor(offset / 20) + 1}
          first={offset > 0 ? () => setOffset(0) : undefined}
          previous={
            offset > 0 ? () => setOffset(Math.max(0, offset - 20)) : undefined
          }
          next={nextOffset != null ? () => setOffset(nextOffset) : undefined}
        />
      </section>
    </div>
  );
}

function Count({
  icon: Icon,
  label,
  value,
  color = "text-foreground",
}: {
  icon: typeof Users;
  label: string;
  value: number;
  color?: string;
}) {
  return (
    <span
      title={label}
      className={`inline-flex items-center gap-1.5 ${value ? color : "text-muted"}`}
    >
      <Icon size={14} aria-hidden="true" />
      <span className="sr-only">{label}: </span>
      {value}
    </span>
  );
}
