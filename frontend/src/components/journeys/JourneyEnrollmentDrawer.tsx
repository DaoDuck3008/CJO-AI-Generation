"use client";
import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import {
  AlertCircle,
  Ban,
  Check,
  CheckCheck,
  Clock,
  ExternalLink,
  Eye,
  FlaskConical,
  LoaderCircle,
  MousePointerClick,
  RefreshCw,
  User,
  X,
  type LucideIcon,
} from "lucide-react";
import { visuals } from "@/components/journeys/JourneyCanvas";
import { RuntimeBadge } from "@/components/journeys/runtimeDisplay";
import { Notice } from "@/components/ui/Notice";
import { iconButton, input, panel, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  reasonDetail,
  runtimeLabel,
  runtimePost,
  runtimeTime,
  type Timeline,
} from "@/lib/api/journeyRuntime";

export function JourneyEnrollmentDrawer({
  id,
  runId,
  enrollmentId,
  close,
  simulation,
  nodeLabels,
}: {
  id: string;
  runId: string;
  enrollmentId: string;
  close: () => void;
  simulation: boolean;
  nodeLabels: Record<string, string>;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [type, setType] = useState("CLICKED");
  const [operation, setOperation] = useState("");
  const client = useQueryClient();
  const base = `${journeyRuntimePath(id)}/runs/${runId}` as const;
  const url = `${base}/enrollments/${enrollmentId}` as const;
  const key = ["journey-run-timeline", id, runId, enrollmentId];
  const query = useQuery({
    queryKey: key,
    queryFn: () => apiRequest<Timeline>(url),
    refetchInterval: 2500,
  });
  const invalidate = () =>
    Promise.all([
      client.invalidateQueries({ queryKey: key }),
      client.invalidateQueries({ queryKey: ["journey-run-detail", id, runId] }),
      client.invalidateQueries({
        queryKey: ["journey-run-enrollments", id, runId],
      }),
    ]);
  const event = useMutation({
    mutationFn: (operationId: string) =>
      runtimePost(`${base}/test-events`, {
        enrollmentId,
        operationId,
        eventType: type,
        sourceEventId: crypto.randomUUID(),
      }),
    onSettled: invalidate,
  });
  useEffect(() => {
    dialog.current?.showModal();
  }, []);
  const timeline = query.data;
  const person = timeline?.enrollment;
  const simulatedSends =
    timeline?.sends.filter((item) => item.sendMode === "SIMULATED") ?? [];
  const operationId =
    simulatedSends.find((item) => item.id === operation)?.id ??
    simulatedSends[0]?.id;
  return (
    <dialog
      ref={dialog}
      onCancel={close}
      aria-labelledby="journey-customer-title"
      className="fixed inset-y-0 right-0 left-auto m-0 h-full max-h-none w-full max-w-lg overflow-y-auto border-l border-line bg-surface p-0 text-inherit shadow-xl backdrop:bg-black/30"
    >
      <header className="sticky top-0 z-10 flex items-start gap-3 border-b border-line bg-surface p-4">
        <span
          aria-hidden="true"
          className="flex size-10 shrink-0 items-center justify-center rounded-full bg-primary-soft text-primary"
        >
          <User size={19} />
        </span>
        <div className="min-w-0 flex-1">
          <p className="text-xs text-muted">Tiến độ khách</p>
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <h2
              id="journey-customer-title"
              className="break-words text-base leading-6 font-semibold"
            >
              {person
                ? (person.fullName ?? "Không đọc được hồ sơ")
                : "Đang tải…"}
            </h2>
            {person && <RuntimeBadge state={person.state} />}
          </div>
          {person && (
            <p className="mt-0.5 text-sm break-all text-muted">
              {person.email ?? person.profileId}
            </p>
          )}
        </div>
        {person && (
          <Link
            className={iconButton}
            href={`/profiles/${encodeURIComponent(person.profileId)}`}
            aria-label="Mở hồ sơ khách"
            title="Mở hồ sơ khách"
          >
            <ExternalLink size={16} aria-hidden="true" />
          </Link>
        )}
        <button
          className={iconButton}
          type="button"
          aria-label="Đóng tiến độ khách"
          title="Đóng"
          onClick={close}
        >
          <X size={18} aria-hidden="true" />
        </button>
      </header>
      <div className="space-y-5 p-4 text-sm">
        {query.isPending && (
          <p role="status" className="flex items-center gap-2 text-muted">
            <LoaderCircle
              size={15}
              className="motion-safe:animate-spin"
              aria-hidden="true"
            />
            Đang đọc tiến độ…
          </p>
        )}
        {query.error && (
          <div className="space-y-2">
            <Notice>{readJourneyProblem(query.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void query.refetch()}
            >
              <RefreshCw size={14} aria-hidden="true" /> Thử lại
            </button>
          </div>
        )}
        {event.error && (
          <Notice>{readJourneyProblem(event.error).message}</Notice>
        )}
        {timeline && (
          <>
            <ol aria-label="Các bước đã đi qua">
              {timeline.tasks.map((task, index) => (
                <Step
                  key={task.id}
                  task={task}
                  label={nodeLabels[task.nodeId] || task.nodeType}
                  last={index === timeline.tasks.length - 1}
                  timeline={timeline}
                />
              ))}
            </ol>
            {simulation && operationId && (
              <form
                className={`${panel} space-y-3 bg-surface-subtle p-4`}
                onSubmit={(e) => {
                  e.preventDefault();
                  event.mutate(operationId);
                }}
              >
                <div>
                  <h3 className="flex items-center gap-2 font-semibold">
                    <FlaskConical
                      size={15}
                      className="text-muted"
                      aria-hidden="true"
                    />
                    Ghi sự kiện thử
                  </h3>
                  <p className="text-xs text-muted">
                    Chỉ dùng cho lần gửi giả lập, không gửi gì ra ngoài.
                  </p>
                </div>
                <label className="grid gap-1.5">
                  Lần gửi
                  <select
                    className={input}
                    value={operationId}
                    onChange={(e) => setOperation(e.target.value)}
                  >
                    {simulatedSends.map((item) => (
                      <option key={item.id} value={item.id}>
                        {nodeLabels[
                          timeline.tasks.find((task) => task.id === item.taskId)
                            ?.nodeId ?? ""
                        ] ?? item.id}{" "}
                        · {runtimeLabel(item.state)}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="grid gap-1.5">
                  Loại sự kiện
                  <select
                    className={input}
                    value={type}
                    onChange={(e) => setType(e.target.value)}
                  >
                    {[
                      "VIEWED",
                      "CLICKED",
                      "DELIVERED",
                      "SIMULATED_ACCEPTED",
                      "SIMULATED_RETRY",
                    ].map((item) => (
                      <option value={item} key={item}>
                        {runtimeLabel(item)}
                      </option>
                    ))}
                  </select>
                </label>
                <button
                  className={secondary}
                  type="submit"
                  disabled={event.isPending}
                >
                  Ghi sự kiện
                </button>
              </form>
            )}
          </>
        )}
      </div>
    </dialog>
  );
}

type Task = Timeline["tasks"][number];

/** Bước chưa xử lý hiện hạn, bước đã xử lý hiện giờ chốt. */
const stepStates: Record<
  string,
  { icon: LucideIcon; label: string; color: string }
> = {
  SENT: { icon: Check, label: "Đã xong", color: "text-success" },
  NOT_SENT: { icon: Clock, label: "Đang chờ", color: "text-primary" },
  FAILED: { icon: AlertCircle, label: "Lỗi", color: "text-danger" },
  CANCELLED: { icon: Ban, label: "Đã hủy", color: "text-muted" },
};

const eventLooks: Record<string, { icon: LucideIcon; color: string }> = {
  VIEWED: { icon: Eye, color: "text-primary" },
  CLICKED: { icon: MousePointerClick, color: "text-success" },
  DELIVERED: { icon: CheckCheck, color: "text-success" },
  DELIVERY_DELAYED: { icon: Clock, color: "text-warning" },
  BOUNCED: { icon: AlertCircle, color: "text-danger" },
  COMPLAINED: { icon: AlertCircle, color: "text-danger" },
  SUPPRESSED: { icon: AlertCircle, color: "text-danger" },
  SEND_FAILED: { icon: AlertCircle, color: "text-danger" },
};

/** Một bước trên dòng thời gian, kèm lần gửi và phản hồi của chính bước đó. */
function Step({
  task,
  label,
  last,
  timeline,
}: {
  task: Task;
  label: string;
  last: boolean;
  timeline: Timeline;
}) {
  const look = visuals[task.nodeType as keyof typeof visuals];
  const Icon = look?.icon ?? Clock;
  const state = stepStates[task.outcome || task.state] ?? {
    icon: Clock,
    label: runtimeLabel(task.outcome || task.state),
    color: "text-muted",
  };
  const failed = task.state === "FAILED";
  const send = timeline.sends.find((item) => item.taskId === task.id);
  const detail = reasonDetail(task.reason, task.reasonDetail);
  return (
    <li className="relative flex gap-3 pb-5 last:pb-0">
      {!last && (
        <span
          aria-hidden="true"
          className="absolute top-9 bottom-1 left-4 w-px bg-line"
        />
      )}
      <span
        aria-hidden="true"
        className={`flex size-8 shrink-0 items-center justify-center rounded-control border ${look?.color ?? "border-line bg-neutral-soft text-neutral"}`}
      >
        <Icon size={16} />
      </span>
      <div className="min-w-0 flex-1 space-y-2">
        <div>
          <div className="flex items-start justify-between gap-3">
            <h3 className="min-w-0 break-words font-medium">{label}</h3>
            <span
              className={`inline-flex shrink-0 items-center gap-1 text-xs leading-5 font-medium ${state.color}`}
            >
              <state.icon size={13} aria-hidden="true" />
              {state.label}
            </span>
          </div>
          <p className="text-xs text-muted">
            {task.state === "NOT_SENT"
              ? `Đến hạn ${runtimeTime(task.dueAt)}`
              : runtimeTime(task.decidedAt || task.dueAt)}
            {!failed && task.reason && ` · ${runtimeLabel(task.reason)}`}
          </p>
        </div>
        {(task.branchKey === "TRUE" || task.branchKey === "FALSE") && (
          <p>
            Đi nhánh{" "}
            <span
              className={`rounded-full px-2 py-0.5 text-xs font-medium ${task.branchKey === "TRUE" ? "bg-success-soft text-success" : "bg-danger-soft text-danger"}`}
            >
              {runtimeLabel(task.branchKey)}
            </span>
          </p>
        )}
        {failed && (
          <div className="rounded-control bg-danger-soft px-3 py-2 text-danger">
            <p className="font-medium">{runtimeLabel(task.reason)}</p>
            {detail && <p className="break-words">{detail}.</p>}
          </div>
        )}
        {send && <SendDetail send={send} timeline={timeline} />}
      </div>
    </li>
  );
}

function SendDetail({
  send,
  timeline,
}: {
  send: Timeline["sends"][number];
  timeline: Timeline;
}) {
  const attempts = timeline.attempts.filter(
    (item) => item.operationId === send.id,
  );
  const events = timeline.events.filter((item) => item.operationId === send.id);
  return (
    <div className="divide-y divide-line rounded-control border border-line">
      <div className="px-3 py-2">
        <p className="break-all">
          <span className="text-muted">Gửi tới</span> {send.recipient}
        </p>
        <p className="text-xs text-muted">
          {runtimeLabel(send.state)}
          {send.sendMode === "SIMULATED" && " · Giả lập, không gửi ra ngoài"}
        </p>
      </div>
      {attempts.length > 0 && (
        <ul aria-label="Các lần gọi gửi" className="space-y-1.5 px-3 py-2">
          {attempts.map((attempt) => (
            <li key={attempt.id} className="text-xs">
              <span className="font-medium">Lần {attempt.attemptNo}</span>
              {" · "}
              {runtimeLabel(attempt.resultCode ?? attempt.state)}
              <span className="text-muted">
                {" · "}
                {runtimeTime(attempt.finishedAt ?? attempt.startedAt)}
              </span>
              {attempt.providerRequestId && (
                <span className="block break-all text-muted">
                  Mã nhà cung cấp{" "}
                  <span className="font-mono">{attempt.providerRequestId}</span>
                </span>
              )}
            </li>
          ))}
        </ul>
      )}
      {events.length > 0 ? (
        <ul aria-label="Phản hồi" className="space-y-2 px-3 py-2">
          {events.map((item) => {
            const look = eventLooks[item.eventType] ?? {
              icon: Clock,
              color: "text-muted",
            };
            return (
              <li key={item.id} className="flex items-start gap-2">
                <look.icon
                  size={15}
                  aria-hidden="true"
                  className={`mt-0.5 shrink-0 ${look.color}`}
                />
                <span className="min-w-0">
                  {runtimeLabel(item.eventType)}
                  <span className="block text-xs text-muted">
                    {runtimeTime(item.occurredAt)} · {runtimeLabel(item.source)}
                  </span>
                </span>
              </li>
            );
          })}
        </ul>
      ) : (
        <p className="px-3 py-2 text-xs text-muted">Chưa có phản hồi.</p>
      )}
    </div>
  );
}
