"use client";

import Link from "next/link";
import { useEffect } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { primary, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeTime,
  runtimePost,
  type ManualExecution,
  type ManualExecutionView,
} from "@/lib/api/journeyRuntime";

function busy(state?: ManualExecution["state"]) {
  return state === "QUEUED" || state === "RUNNING";
}

const failures: Record<string, string> = {
  ES_UNAVAILABLE: "Chưa đọc đủ danh sách hồ sơ. Bạn có thể thử lại.",
  JOURNEY_CHANGED: "Journey đã tạm dừng, dừng hẳn hoặc đổi cấu hình.",
  EXECUTION_INTERRUPTED:
    "Lần quét bị gián đoạn. Hãy xem lại tiến độ trước khi thử lại.",
  EXECUTION_FAILED: "Không thể hoàn tất lần quét. Hãy xem lại tiến độ của kỳ.",
};

export function JourneyManualExecution({
  id,
  enabled,
}: {
  id: string;
  enabled: boolean;
}) {
  const client = useQueryClient();
  const confirm = useConfirm();
  const url = `${journeyRuntimePath(id)}/executions` as const;
  const viewKey = ["journey-manual-execution", id];
  const view = useQuery({
    queryKey: viewKey,
    enabled,
    queryFn: () => apiRequest<ManualExecutionView>(url),
    refetchInterval: 3000,
  });
  const start = useMutation({
    mutationFn: (current: ManualExecutionView) =>
      runtimePost<ManualExecution>(url, {
        action: current.action,
        scheduledAt: current.scheduledAt,
      }),
    onSuccess: (execution) => {
      if (execution) {
        client.setQueryData<ManualExecutionView>(viewKey, (current) =>
          current
            ? { ...current, action: "CONTINUE", available: false, execution }
            : current,
        );
      }
    },
    onSettled: () => client.invalidateQueries({ queryKey: viewKey }),
  });
  const observed = view.data?.execution ?? start.data;
  const executionId = observed?.id;
  const poll = useQuery({
    queryKey: ["journey-manual-execution", id, executionId],
    enabled: enabled && Boolean(executionId) && busy(observed?.state),
    queryFn: () => apiRequest<ManualExecution>(`${url}/${executionId}`),
    refetchInterval: (query) =>
      busy(query.state.data?.state ?? observed?.state) ? 1000 : false,
  });
  const execution = poll.data ?? observed;
  const finished = execution?.finishedAt;
  useEffect(() => {
    if (!finished) return;
    void client.invalidateQueries({
      queryKey: ["journey-manual-execution", id],
      exact: true,
    });
    void client.invalidateQueries({ queryKey: ["journey-runs", id] });
    void client.invalidateQueries({ queryKey: ["journey-run-detail", id] });
  }, [client, finished, id]);

  if (!enabled) return null;
  const current = view.data;
  const running = busy(execution?.state) || start.isPending;
  const label =
    running || current?.action === "CONTINUE" ? "Tiếp tục" : "Bắt đầu ngay";
  const error = start.error || view.error || poll.error;
  return (
    <div className="space-y-2 border-b border-line pb-3">
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          className={primary}
          disabled={running || !current?.available}
          onClick={async () => {
            if (!current?.available || !current.scheduledAt) return;
            const message =
              current.action === "START"
                ? `Mở kỳ ${runtimeTime(current.scheduledAt)} và chạy qua các bước chờ. Việc gửi tin có thể diễn ra ngay.`
                : `Cho ${current.waiting} khách đang chờ tiếp tục. Worker chạy qua các bước chờ và có thể gửi tin ngay.`;
            if (
              await confirm({
                title: label,
                message,
                status: "alert",
                confirmLabel: label,
              })
            )
              start.mutate(current);
          }}
        >
          {label}
        </button>
        {!running && current?.scheduledAt && (
          <span className="text-sm">Kỳ {runtimeTime(current.scheduledAt)}</span>
        )}
        {execution?.runId && (
          <Link
            className={secondary}
            href={`/journeys/${id}/runs/${execution.runId}`}
          >
            Xem kỳ chạy
          </Link>
        )}
      </div>
      <div role="status" className="text-sm">
        {view.isPending && "Đang kiểm tra kỳ chạy…"}
        {execution?.state === "QUEUED" &&
          "Đã nhận yêu cầu, đang chờ bộ thực thi."}
        {execution?.state === "RUNNING" && "Đang quét Journey…"}
        {execution?.state === "COMPLETED" && "Đã quét xong."}
      </div>
      {error && <p role="alert">{readJourneyProblem(error).message}</p>}
      {execution?.state === "FAILED" && (
        <p role="alert">
          {failures[execution.errorCode ?? ""] ?? failures.EXECUTION_FAILED}
        </p>
      )}
    </div>
  );
}
