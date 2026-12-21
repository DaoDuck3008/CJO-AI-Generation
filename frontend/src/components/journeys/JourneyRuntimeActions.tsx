"use client";

import { Activity, History, Pause, Play, Square } from "lucide-react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { JourneyManualExecution } from "./JourneyManualExecution";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { Notice } from "@/components/ui/Notice";
import { secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeLabel,
  runtimePost,
  type RuntimeAction,
  type RuntimeState,
} from "@/lib/api/journeyRuntime";

const actionMeta: Record<
  RuntimeAction,
  {
    label: string;
    message: string;
    cls: string;
    icon: typeof Play;
  }
> = {
  PAUSE: {
    label: "Tạm dừng",
    message:
      "Tạm ngừng ghi danh và xử lý các bước mới. Khách giữ nguyên tiến độ và hạn chờ để chạy tiếp khi bật lại.",
    cls: "inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-warning/30 bg-warning-soft px-3 text-sm font-medium text-warning hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-50",
    icon: Pause,
  },
  RESUME: {
    label: "Tiếp tục",
    message: "Cho phép worker xử lý các bước đã đến hạn.",
    cls: "inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-success/30 bg-success-soft px-3 text-sm font-medium text-success hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-50",
    icon: Play,
  },
  STOP: {
    label: "Dừng hẳn",
    message:
      "Đóng ghi danh và kết thúc các lượt đang hoạt động. Các lượt đã dừng sẽ không chạy tiếp.",
    cls: "inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-danger/30 bg-danger-soft px-3 text-sm font-medium text-danger hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-50",
    icon: Square,
  },
};

function runtimeBadgeClass(status: string) {
  switch (status) {
    case "RUNNING":
    case "OPEN":
      return "bg-success-soft text-success";
    case "PAUSED":
      return "bg-warning-soft text-warning";
    case "STOPPED":
    case "CLOSED":
      return "bg-danger-soft text-danger";
    default:
      return "bg-neutral-soft text-neutral";
  }
}

export function JourneyRuntimeActions({ id }: { id: string }) {
  const client = useQueryClient();
  const confirm = useConfirm();
  const key = ["journey-runtime", id];
  const url = journeyRuntimePath(id);
  const status = useQuery({
    queryKey: key,
    queryFn: () => apiRequest<RuntimeState>(`${url}/runtime`),
  });
  const change = useMutation({
    mutationFn: ({
      action,
      state,
    }: {
      action: RuntimeAction;
      state: RuntimeState;
    }) =>
      runtimePost<RuntimeState>(`${url}/runtime/actions`, {
        action,
        publicationId: state.publicationId,
        expectedRuntimeRevision: state.runtimeRevision,
      }),
    onSettled: () => client.invalidateQueries({ queryKey: key }),
  });

  return (
    <div className="space-y-4">
      <JourneyManualExecution
        id={id}
        enabled={Boolean(status.data?.simulation)}
      />

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          {status.data && (
            <span
              className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ${runtimeBadgeClass(status.data.status)}`}
            >
              <Activity size={13} aria-hidden="true" />
              Trạng thái: {runtimeLabel(status.data.status)}
            </span>
          )}
          <Link href={`/journeys/${id}/runs`} className={secondary}>
            <History size={15} aria-hidden="true" />
            Lịch sử kỳ chạy
          </Link>
        </div>

        <div className="flex flex-wrap gap-2">
          {status.data?.availableActions.map((action) => {
            const meta = actionMeta[action];
            const Icon = meta.icon;
            const tooltipId =
              action !== "RESUME" ? `journey-${id}-${action}-hint` : undefined;
            return (
              <span key={action} className="group relative inline-flex">
                <button
                  aria-describedby={tooltipId}
                  type="button"
                  className={meta.cls}
                  disabled={change.isPending}
                  onClick={async () => {
                    const state = status.data;
                    if (
                      state &&
                      (await confirm({
                        title: meta.label,
                        message: meta.message,
                        status: action === "STOP" ? "error" : "alert",
                        confirmLabel: meta.label,
                      }))
                    )
                      change.mutate({ action, state });
                  }}
                >
                  <Icon size={14} aria-hidden="true" />
                  {meta.label}
                </button>
                {tooltipId && (
                  <span
                    id={tooltipId}
                    role="tooltip"
                    className="pointer-events-none absolute bottom-full right-0 z-20 mb-2 hidden w-56 rounded-control bg-slate-900 px-3 py-2 text-xs leading-relaxed text-white shadow-sm group-hover:block group-focus-within:block"
                  >
                    {meta.message}
                  </span>
                )}
              </span>
            );
          })}
        </div>
      </div>

      {status.isPending && (
        <p role="status" className="text-sm text-muted">
          Đang tải trạng thái thực thi…
        </p>
      )}
      {(status.error || change.error) && (
        <Notice>
          {readJourneyProblem(status.error || change.error).message}
        </Notice>
      )}
    </div>
  );
}
