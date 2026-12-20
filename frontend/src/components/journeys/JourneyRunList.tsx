"use client";
import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AdminPage } from "@/components/admin/AdminPage";
import { secondary, panel } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeLabel,
  runtimeTime,
  type Page,
  type Run,
} from "@/lib/api/journeyRuntime";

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
  return (
    <AdminPage title="Lịch sử kỳ chạy">
      <div className={panel}>
        <div className="mb-4 flex flex-wrap items-center gap-3">
          <Link className={secondary} href={`/journeys/${id}/published`}>
            Cấu hình đã phát hành
          </Link>
          <label className="flex items-center gap-2">
            Trạng thái
            <select
              className="rounded border border-line bg-surface px-2 py-1"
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
        </div>
        {query.isPending && <p>Đang tải kỳ chạy…</p>}
        {query.error && (
          <p role="alert">
            {readJourneyProblem(query.error).message}{" "}
            <button className={secondary} onClick={() => void query.refetch()}>
              Thử lại
            </button>
          </p>
        )}
        {query.data?.items.length === 0 && (
          <p>Chưa có kỳ chạy trong bộ lọc này.</p>
        )}
        {Boolean(query.data?.items.length) && (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr className="border-b border-line">
                  {[
                    "Mốc lịch",
                    "Trạng thái",
                    "Hồ sơ khớp",
                    "Ghi danh",
                    "Bỏ qua",
                    "Lý do",
                  ].map((head) => (
                    <th className="px-3 py-2" key={head}>
                      {head}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {query.data?.items.map((run) => (
                  <tr key={run.id} className="border-b border-line">
                    <td className="px-3 py-2">
                      <Link
                        className="font-semibold underline"
                        href={`/journeys/${id}/runs/${run.id}`}
                      >
                        {runtimeTime(run.scheduledAt)}
                      </Link>
                      {run.startedAt && (
                        <p className="text-xs">
                          Bắt đầu {runtimeTime(run.startedAt)}
                        </p>
                      )}
                    </td>
                    <td className="px-3 py-2">{runtimeLabel(run.state)}</td>
                    <td className="px-3 py-2">{run.matched}</td>
                    <td className="px-3 py-2">{run.enrolled}</td>
                    <td className="px-3 py-2">{run.skipped}</td>
                    <td className="px-3 py-2">{runtimeLabel(run.reason)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="mt-3 flex gap-2">
          <button
            className={secondary}
            disabled={!offset}
            onClick={() => setOffset(Math.max(0, offset - 20))}
          >
            Trang trước
          </button>
          <button
            className={secondary}
            disabled={query.data?.nextOffset == null}
            onClick={() => setOffset(query.data?.nextOffset ?? offset)}
          >
            Trang sau
          </button>
        </div>
      </div>
    </AdminPage>
  );
}
