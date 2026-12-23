"use client";

import { useEffect } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  CalendarClock,
  CheckCircle2,
  ExternalLink,
  FastForward,
  LoaderCircle,
  Pause,
  Play,
  Square,
} from "lucide-react";
import Link from "next/link";
import { IconAction } from "@/components/journeys/JourneyWorkspace";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeMinute,
  runtimePost,
  type ManualExecution,
  type ManualExecutionView,
  type RuntimeAction,
  type RuntimeState,
} from "@/lib/api/journeyRuntime";

const actionMeta = {
  PAUSE: {
    label: "Tạm dừng",
    message:
      "Tạm ngừng ghi danh và xử lý các bước mới. Khách giữ nguyên tiến độ và hạn chờ để chạy tiếp khi bật lại.",
    color: "text-warning",
    icon: Pause,
  },
  RESUME: {
    label: "Bật lại",
    message: "Cho phép hệ thống ghi danh và xử lý các bước đã đến hạn.",
    color: "text-success",
    icon: Play,
  },
  STOP: {
    label: "Dừng hẳn",
    message:
      "Đóng ghi danh và kết thúc các lượt đang hoạt động. Các lượt đã dừng sẽ không chạy tiếp.",
    color: "text-danger",
    icon: Square,
  },
};

const failures: Record<string, string> = {
  ES_UNAVAILABLE: "Chưa đọc đủ danh sách hồ sơ. Bạn có thể thử lại.",
  JOURNEY_CHANGED: "Journey đã tạm dừng, dừng hẳn hoặc đổi cấu hình.",
  EXECUTION_INTERRUPTED:
    "Lần quét bị gián đoạn. Hãy xem lại tiến độ trước khi thử lại.",
  EXECUTION_FAILED: "Không thể hoàn tất lần quét. Hãy xem lại tiến độ của kỳ.",
};

function busy(state?: ManualExecution["state"]) {
  return state === "QUEUED" || state === "RUNNING";
}

/** Điều khiển Journey đang phát hành: các nút, trạng thái lần quét và lỗi cần hiện. */
export function useJourneyRuntime(id: string) {
  const client = useQueryClient();
  const confirm = useConfirm();
  const url = journeyRuntimePath(id);
  const runtimeKey = ["journey-runtime", id];
  const runtime = useQuery({
    queryKey: runtimeKey,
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
    onSettled: () => {
      void client.invalidateQueries({ queryKey: ["journey", id] });
      void client.invalidateQueries({ queryKey: ["campaign-journeys"] });
      return client.invalidateQueries({ queryKey: runtimeKey });
    },
  });

  // Backend chỉ nhận lần quét thủ công khi bộ thực thi đang bật.
  const enabled = Boolean(runtime.data?.simulation);
  const viewKey = ["journey-manual-execution", id];
  const executions = `${url}/executions` as const;
  const view = useQuery({
    queryKey: viewKey,
    enabled,
    queryFn: () => apiRequest<ManualExecutionView>(executions),
    refetchInterval: 3000,
  });
  const start = useMutation({
    mutationFn: (current: ManualExecutionView) =>
      runtimePost<ManualExecution>(executions, {
        action: current.action,
        scheduledAt: current.scheduledAt,
      }),
    onSuccess: (execution) => {
      if (execution)
        client.setQueryData<ManualExecutionView>(viewKey, (current) =>
          current
            ? { ...current, action: "CONTINUE", available: false, execution }
            : current,
        );
    },
    onSettled: () => client.invalidateQueries({ queryKey: viewKey }),
  });
  const observed = view.data?.execution ?? start.data;
  const poll = useQuery({
    queryKey: ["journey-manual-execution", id, observed?.id],
    enabled: enabled && Boolean(observed?.id) && busy(observed?.state),
    queryFn: () => apiRequest<ManualExecution>(`${executions}/${observed!.id}`),
    refetchInterval: (query) =>
      busy(query.state.data?.state ?? observed?.state) ? 1000 : false,
  });
  // Khi view báo xong trước, poll bị tắt và giữ mãi trạng thái RUNNING đã lưu.
  const execution = busy(observed?.state) ? (poll.data ?? observed) : observed;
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

  const current = view.data;
  const running = busy(execution?.state) || start.isPending;
  const continuing = running || current?.action === "CONTINUE";
  const label = continuing ? "Cho khách qua chờ" : "Bắt đầu ngay";
  const ManualIcon = running ? LoaderCircle : continuing ? FastForward : Play;

  async function runNow() {
    if (!current?.available || !current.scheduledAt) return;
    if (
      await confirm({
        title: `${label}?`,
        message:
          current.action === "START"
            ? `Mở kỳ ${runtimeMinute(current.scheduledAt)} ngay bây giờ. Tin ở trước bước chờ đầu tiên được gửi luôn, sau đó khách dừng ở bước chờ.`
            : `Cho ${current.waiting} khách đang chờ qua bước chờ hiện tại. Hệ thống có thể gửi tin ngay, rồi khách dừng ở bước chờ kế tiếp nếu có.`,
        status: "alert",
        confirmLabel: label,
      })
    )
      start.mutate(current);
  }

  async function apply(action: RuntimeAction) {
    const state = runtime.data;
    const meta = actionMeta[action];
    if (
      state &&
      (await confirm({
        title: `${meta.label}?`,
        message: meta.message,
        status: action === "STOP" ? "error" : "alert",
        confirmLabel: meta.label,
      }))
    )
      change.mutate({ action, state });
  }

  const actions = (
    <>
      {runtime.data?.availableActions.map((action) => {
        const meta = actionMeta[action];
        return (
          <IconAction
            key={action}
            icon={meta.icon}
            label={meta.label}
            color={meta.color}
            disabled={change.isPending}
            onClick={() => void apply(action)}
          />
        );
      })}
      {enabled && (
        <button
          type="button"
          className={secondary}
          disabled={running || !current?.available}
          onClick={() => void runNow()}
        >
          <ManualIcon
            size={15}
            className={running ? "motion-safe:animate-spin" : "text-success"}
            aria-hidden="true"
          />
          {label}
        </button>
      )}
    </>
  );

  const status = enabled && (
    <>
      <span role="status" className="inline-flex items-center gap-1.5">
        {running ? (
          <>
            <LoaderCircle
              size={13}
              className="text-primary motion-safe:animate-spin"
              aria-hidden="true"
            />
            {execution?.state === "RUNNING"
              ? "Đang quét Journey…"
              : "Đang chờ hệ thống nhận yêu cầu…"}
          </>
        ) : execution?.state === "COMPLETED" ? (
          <>
            <CheckCircle2
              size={13}
              className="text-success"
              aria-hidden="true"
            />
            Lần quét gần nhất đã xong
          </>
        ) : null}
      </span>
      {!running && current?.available && current.scheduledAt && (
        <span
          title={continuing ? "Kỳ đang có khách chờ" : "Kỳ sẽ mở"}
          className="inline-flex items-center gap-1.5"
        >
          <CalendarClock size={13} aria-hidden="true" />
          Kỳ {runtimeMinute(current.scheduledAt)}
        </span>
      )}
      {!running && current && !current.available && (
        <span>
          {current.action === "START"
            ? "Không còn kỳ nào để mở. Đặt giờ bắt đầu mới rồi phát hành lại."
            : current.waiting === 0 && "Không có khách đang chờ"}
        </span>
      )}
      {execution?.runId && (
        <Link
          href={`/journeys/${id}/runs/${execution.runId}`}
          className="inline-flex items-center gap-1.5 font-medium text-primary hover:underline"
        >
          <ExternalLink size={13} aria-hidden="true" />
          Xem kỳ
        </Link>
      )}
    </>
  );

  const failure =
    runtime.error ?? change.error ?? start.error ?? view.error ?? poll.error;
  const problems = [
    failure && readJourneyProblem(failure).message,
    execution?.state === "FAILED" &&
      (failures[execution.errorCode ?? ""] ?? failures.EXECUTION_FAILED),
  ].filter((text): text is string => Boolean(text));

  return { state: runtime.data, actions, status, problems };
}
