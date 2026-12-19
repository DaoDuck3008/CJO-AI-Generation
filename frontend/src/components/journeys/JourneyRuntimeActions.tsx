"use client";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useConfirm } from "@/components/ui/ConfirmDialog";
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

const labels: Record<RuntimeAction, [string, string]> = {
  CLOSE_ENROLLMENT: [
    "Ngừng ghi danh",
    "Đóng các kỳ chưa chốt. Khách đã ghi danh tiếp tục chạy.",
  ],
  PAUSE: [
    "Tạm dừng",
    "Tạm ngừng ghi danh và xử lý bước mới. Hạn chờ của khách được giữ nguyên.",
  ],
  RESUME: ["Tiếp tục", "Cho phép worker xử lý các bước đã đến hạn."],
  STOP: [
    "Dừng hẳn",
    "Đóng ghi danh, kết thúc các lượt hoạt động và thu hồi quyền xử lý bước.",
  ],
};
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
    <div className="space-y-2 border-b border-line pb-3">
      <div className="flex flex-wrap items-center gap-2">
        <Link href={`/journeys/${id}/runs`} className={secondary}>
          Lịch sử kỳ chạy
        </Link>
        {status.data && (
          <p className="text-sm">
            Thực thi · {runtimeLabel(status.data.executionState)} · Ghi danh{" "}
            {runtimeLabel(status.data.enrollmentState).toLowerCase()}
          </p>
        )}
      </div>
      <div className="flex flex-wrap gap-2">
        {status.data?.availableActions.map((action) => (
          <button
            key={action}
            type="button"
            className={secondary}
            disabled={change.isPending}
            onClick={async () => {
              const state = status.data;
              if (
                state &&
                (await confirm({
                  title: labels[action][0],
                  message: labels[action][1],
                  status: action === "STOP" ? "error" : "alert",
                  confirmLabel: labels[action][0],
                }))
              )
                change.mutate({ action, state });
            }}
          >
            {labels[action][0]}
          </button>
        ))}
      </div>
      {status.isPending && <p>Đang tải trạng thái thực thi…</p>}
      {(status.error || change.error) && (
        <p role="alert">
          {readJourneyProblem(status.error || change.error).message}
        </p>
      )}
    </div>
  );
}
