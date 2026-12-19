"use client";
import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { X } from "lucide-react";
import { secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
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
  running,
  simulation,
  nodeLabels,
}: {
  id: string;
  runId: string;
  enrollmentId: string;
  close: () => void;
  running: boolean;
  simulation: boolean;
  nodeLabels: Record<string, string>;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [type, setType] = useState("EMAIL_CLICKED");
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
  const skip = useMutation({
    mutationFn: (taskId: string) => runtimePost(`${url}/skip-wait`, { taskId }),
    onSettled: invalidate,
  });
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
  const waitTask =
    person?.taskId &&
    running &&
    simulation &&
    person.taskState === "PENDING" &&
    person.waitStartedAt &&
    person.dueAt &&
    Date.parse(person.dueAt) > Date.now() &&
    person.nodeType?.startsWith("WAIT_")
      ? person.taskId
      : null;
  const operationId = operation || timeline?.sends[0]?.id;
  return (
    <dialog
      ref={dialog}
      onCancel={close}
      aria-labelledby="journey-customer-title"
      className="fixed inset-y-0 right-0 left-auto m-0 h-full max-h-none w-full max-w-xl overflow-y-auto border-l border-line bg-surface p-0 text-inherit shadow-xl backdrop:bg-black/30"
    >
      <header className="sticky top-0 z-10 flex items-center justify-between border-b border-line bg-surface p-4">
        <h2 id="journey-customer-title" className="text-lg font-semibold">
          Tiến độ khách
        </h2>
        <button
          className={secondary}
          type="button"
          aria-label="Đóng tiến độ khách"
          onClick={close}
        >
          <X size={16} />
        </button>
      </header>
      <div className="space-y-4 p-4 text-sm">
        {query.isPending && <p>Đang đọc tiến độ…</p>}
        {query.error && (
          <p role="alert">
            {readJourneyProblem(query.error).message}{" "}
            <button className={secondary} onClick={() => void query.refetch()}>
              Thử lại
            </button>
          </p>
        )}
        {person && (
          <p className="break-all font-medium">
            {person.profileId} · {runtimeLabel(person.state)}
          </p>
        )}
        {waitTask && (
          <button
            className={secondary}
            type="button"
            disabled={skip.isPending}
            onClick={() => skip.mutate(waitTask)}
          >
            Bỏ qua thời gian chờ
          </button>
        )}
        {(skip.error || event.error) && (
          <p role="alert">
            {readJourneyProblem(skip.error || event.error).message}
          </p>
        )}
        {timeline && (
          <>
            <section aria-labelledby="runtime-steps">
              <h3 className="font-semibold" id="runtime-steps">
                Các bước
              </h3>
              <ol className="mt-2 space-y-2">
                {timeline.tasks.map((task) => (
                  <li className="rounded border border-line p-3" key={task.id}>
                    <p className="font-medium">
                      {nodeLabels[task.nodeId] || task.nodeType} ·{" "}
                      {runtimeLabel(task.outcome || task.state)}
                    </p>
                    <p>
                      {runtimeTime(task.decidedAt || task.dueAt)}
                      {task.reason && ` · ${runtimeLabel(task.reason)}`}
                      {task.branchKey &&
                        ` · Nhánh ${runtimeLabel(task.branchKey)}`}
                    </p>
                    {task.eventId && (
                      <p className="break-all">Sự kiện {task.eventId}</p>
                    )}
                  </li>
                ))}
              </ol>
            </section>
            <section aria-labelledby="runtime-sends">
              <h3 className="font-semibold" id="runtime-sends">
                Yêu cầu gửi giả lập
              </h3>
              {!timeline.sends.length && <p>Chưa có yêu cầu gửi.</p>}
              {timeline.sends.map((send) => (
                <div
                  className="mt-2 rounded border border-line p-3"
                  key={send.id}
                >
                  <p>
                    {nodeLabels[
                      timeline.tasks.find((task) => task.id === send.taskId)
                        ?.nodeId ?? ""
                    ] ?? "Yêu cầu gửi"}{" "}
                    · {runtimeLabel(send.state)}
                  </p>
                  {timeline.attempts
                    .filter((attempt) => attempt.operationId === send.id)
                    .map((attempt) => (
                      <p key={attempt.id}>
                        Lần {attempt.attemptNo} · {runtimeLabel(attempt.state)}
                      </p>
                    ))}
                </div>
              ))}
            </section>
            <section aria-labelledby="runtime-events">
              <h3 className="font-semibold" id="runtime-events">
                Sự kiện
              </h3>
              {!timeline.events.length && <p>Chưa ghi nhận sự kiện.</p>}
              {timeline.events.map((item) => (
                <p key={item.id}>
                  {runtimeTime(item.occurredAt)} ·{" "}
                  {runtimeLabel(item.eventType)}
                </p>
              ))}
            </section>
            {simulation && operationId && (
              <form
                className="space-y-2 rounded border border-line p-3"
                onSubmit={(e) => {
                  e.preventDefault();
                  event.mutate(operationId);
                }}
              >
                <label className="block">
                  Yêu cầu gửi
                  <select
                    className="block max-w-full rounded border border-line bg-surface p-1"
                    value={operationId}
                    onChange={(e) => setOperation(e.target.value)}
                  >
                    {timeline.sends.map((item) => (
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
                <label className="block">
                  Loại sự kiện
                  <select
                    className="block rounded border border-line bg-surface p-1"
                    value={type}
                    onChange={(e) => setType(e.target.value)}
                  >
                    {[
                      "EMAIL_CLICKED",
                      "BUSINESS_CONFIRMED",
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
                  Ghi sự kiện thử
                </button>
              </form>
            )}
          </>
        )}
      </div>
    </dialog>
  );
}
