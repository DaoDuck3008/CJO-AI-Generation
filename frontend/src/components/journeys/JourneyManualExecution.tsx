"use client";

import {
  CalendarClock,
  CheckCircle2,
  ExternalLink,
  FastForward,
  Loader2,
  Play,
} from "lucide-react";
import Link from "next/link";
import { useEffect } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { Notice } from "@/components/ui/Notice";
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
  const isContinue = running || current?.action === "CONTINUE";
  const label = isContinue ? "Tiếp tục" : "Bắt đầu ngay";
  const ActionIcon = running ? Loader2 : isContinue ? FastForward : Play;
  const error = start.error || view.error || poll.error;

  return (
    <div className="space-y-2 border-b border-line pb-4">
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
          <ActionIcon
            size={15}
            className={running ? "animate-spin" : undefined}
            aria-hidden="true"
          />
          {label}
        </button>
        {!running && current?.scheduledAt && (
          <span className="inline-flex items-center gap-1.5 rounded-full bg-primary-soft px-3 py-1 text-xs font-medium text-primary">
            <CalendarClock size={13} aria-hidden="true" />
            Kỳ {runtimeTime(current.scheduledAt)}
          </span>
        )}
        {execution?.runId && (
          <Link
            className={secondary}
            href={`/journeys/${id}/runs/${execution.runId}`}
          >
            <ExternalLink size={14} aria-hidden="true" />
            Xem kỳ chạy
          </Link>
        )}
      </div>

      <div role="status" className="text-xs text-muted">
        {view.isPending && "Đang kiểm tra kỳ chạy…"}
        {execution?.state === "QUEUED" && (
          <span className="inline-flex items-center gap-1.5 text-warning">
            <Loader2 size={13} className="animate-spin" aria-hidden="true" />
            Đã nhận yêu cầu, đang chờ bộ thực thi.
          </span>
        )}
        {execution?.state === "RUNNING" && (
          <span className="inline-flex items-center gap-1.5 text-primary">
            <Loader2 size={13} className="animate-spin" aria-hidden="true" />
            Đang quét Journey…
          </span>
        )}
        {execution?.state === "COMPLETED" && (
          <span className="inline-flex items-center gap-1.5 text-success">
            <CheckCircle2 size={13} aria-hidden="true" />
            Đã quét xong.
          </span>
        )}
      </div>

      {error && <Notice>{readJourneyProblem(error).message}</Notice>}
      {execution?.state === "FAILED" && (
        <Notice>
          {failures[execution.errorCode ?? ""] ?? failures.EXECUTION_FAILED}
        </Notice>
      )}
    </div>
  );
}
