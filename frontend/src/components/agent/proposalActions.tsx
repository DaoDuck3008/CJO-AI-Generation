"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Bot, CheckCircle2, CircleX, Clock, History } from "lucide-react";
import { toast } from "react-toastify";
import { MetaPill, StatusBadge } from "@/components/journeys/JourneyWorkspace";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import {
  agentApi,
  proposalStatusLabel,
  type ProposalStatus,
} from "@/lib/api/agent";
import { readJourneyProblem } from "@/lib/api/journeys";

export const proposalStatusIcon = {
  PENDING: Clock,
  APPLIED: CheckCircle2,
  REJECTED: CircleX,
};
const colors = {
  PENDING: "bg-warning-soft text-warning",
  APPLIED: "bg-success-soft text-success",
  REJECTED: "bg-neutral-soft text-neutral",
};

export function ProposalStatusBadge({
  status,
  stale = false,
}: {
  status: ProposalStatus;
  /** Bản nháp đã đổi nên không áp dụng được nữa. */
  stale?: boolean;
}) {
  if (stale && status === "PENDING")
    return (
      <span title="Bản nháp đã thay đổi sau khi tạo đề xuất nên không áp dụng được">
        <StatusBadge icon={History} color="bg-danger-soft text-danger">
          Đã cũ
        </StatusBadge>
      </span>
    );
  return (
    <StatusBadge icon={proposalStatusIcon[status]} color={colors[status]}>
      {proposalStatusLabel[status]}
    </StatusBadge>
  );
}

/** Từ chối đề xuất sau khi người dùng xác nhận. */
export function useRejectProposal() {
  const client = useQueryClient();
  const confirm = useConfirm();
  const mutation = useMutation({
    mutationFn: (id: string) => agentApi.reject(id),
    onSuccess: () => toast.success("Đã từ chối đề xuất"),
    onError: (error) => toast.error(readJourneyProblem(error).message),
    // Lỗi thường do đề xuất vừa đổi trạng thái ở nơi khác, tải lại để thấy bản mới.
    onSettled: () => client.invalidateQueries({ queryKey: ["agent"] }),
  });
  return {
    pending: mutation.isPending,
    async reject(id: string, name: string) {
      if (
        await confirm({
          status: "error",
          title: "Từ chối đề xuất?",
          message: `“${name}” sẽ không áp dụng được nữa. Nội dung vẫn được giữ để xem lại, bản nháp và Journey không thay đổi.`,
          confirmLabel: "Từ chối",
        })
      )
        mutation.mutate(id);
    },
  };
}

/** Số đề xuất AI đang chờ của một Journey, chỉ hiện khi có. */
export function PendingProposalsPill({ journeyId }: { journeyId: string }) {
  const query = useQuery({
    queryKey: ["agent", "inbox", "pending", journeyId],
    queryFn: () =>
      agentApi.search({ journeyId, status: "PENDING", pageSize: 1 }),
  });
  const count = query.data?.page.totalItems;
  if (!count) return null;
  return (
    <MetaPill
      icon={Bot}
      label="Đề xuất AI đang chờ áp dụng"
      href={`/agent/proposals?journeyId=${journeyId}`}
    >
      <span className="font-medium text-ai">{count} đề xuất chờ</span>
    </MetaPill>
  );
}
