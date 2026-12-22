"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  ArrowLeft,
  Check,
  GitCompareArrows,
  MessageSquare,
} from "lucide-react";
import Link from "next/link";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { panel, primary, secondary } from "@/components/ui/styles";
import {
  agentApi,
  proposalPath,
  proposalStatusLabel,
  type ProposalChange,
} from "@/lib/api/agent";
import { ApiError } from "@/lib/api/client";
import type { JourneyGraph } from "@/lib/api/journeyGraph";
import {
  campaignsApi,
  journeysApi,
  readJourneyProblem,
} from "@/lib/api/journeys";
import { segmentsApi } from "@/lib/api/segments";
import { getOutputPorts } from "@/lib/journeyGraph";
import { agentOpenEvent } from "./AgentPanel";

export function ProposalReview({
  id,
  compare = false,
}: {
  id: string;
  compare?: boolean;
}) {
  const confirm = useConfirm();
  const client = useQueryClient();
  const [mobileGraph, setMobileGraph] = useState<"before" | "after">("after");
  const proposal = useQuery({
    queryKey: ["agent", "proposal", id],
    queryFn: () => agentApi.proposal(id),
  });
  const diff = useQuery({
    queryKey: ["agent", "proposal", id, "diff"],
    queryFn: () => agentApi.diff(id),
  });
  const item = proposal.data?.proposal;
  const segments = useQuery({
    queryKey: ["segments"],
    queryFn: segmentsApi.list,
  });
  const campaign = useQuery({
    queryKey: ["campaign", item?.campaignId],
    queryFn: () => campaignsApi.get(item!.campaignId),
    enabled: Boolean(item),
  });
  const journey = useQuery({
    queryKey: ["journey", item?.journeyId],
    queryFn: () => journeysApi.get(item!.journeyId!),
    enabled: Boolean(item?.journeyId),
  });
  const apply = useMutation({
    mutationFn: () => agentApi.apply(id),
    onSuccess: (result) => {
      void client.invalidateQueries({ queryKey: ["agent"] });
      void client.invalidateQueries({
        queryKey: ["journey", result.journeyId],
      });
      void client.invalidateQueries({ queryKey: ["journeys"] });
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409)
        void diff.refetch();
    },
  });
  const error = proposal.error ?? (compare ? diff.error : null);
  if (error) {
    return (
      <section className={`${panel} space-y-3 p-4`} role="alert">
        <p className="text-danger">{readJourneyProblem(error).message}</p>
        <button
          type="button"
          className={secondary}
          onClick={() =>
            void (proposal.isError ? proposal.refetch() : diff.refetch())
          }
        >
          Thử lại
        </button>
      </section>
    );
  }
  if (!item || (compare && !diff.data))
    return (
      <p role="status" className="text-muted">
        Đang tải đề xuất…
      </p>
    );

  const validation = proposal.data!.validation;
  const appliedId = apply.data?.journeyId ?? item.appliedJourneyId;
  const stale =
    !appliedId &&
    (diff.data?.stale ||
      (apply.error instanceof ApiError && apply.error.status === 409));
  const path = proposalPath(id);
  const namedSegments = (graph: JourneyGraph) =>
    graph.segmentIds.map(
      (segmentId) =>
        segments.data?.find((segment) => segment.id === segmentId)?.name ??
        `Segment #${segmentId}`,
    );
  const summary = diff.data;
  const proposalGraph = summary?.after ?? item.payload.graph;
  const applyProblem =
    apply.error instanceof ApiError
      ? (apply.error.problem as { requestId?: unknown } | null)
      : null;

  async function applyDraft() {
    if (
      await confirm({
        status: "success",
        title: "Áp dụng đề xuất?",
        message: "CJO sẽ ghi cấu hình AI đề xuất vào bản nháp Journey.",
        confirmLabel: "Áp dụng",
      })
    )
      apply.mutate();
  }

  return (
    <div className="mx-auto max-w-[1600px] space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0 space-y-1">
          <p className="text-sm text-muted">
            {compare ? "So sánh đề xuất" : "Đề xuất AI"}
          </p>
          <h1 className="text-2xl font-semibold wrap-anywhere">
            {item.payload.name || journey.data?.name || "Đề xuất Journey"}
          </h1>
          <p className="text-sm text-muted">
            {campaign.data?.name ?? "Campaign"} ·{" "}
            {item.kind === "CREATE"
              ? "Tạo mới"
              : `Chỉnh sửa · revision ${item.baseRevision}`}{" "}
            · {appliedId ? "Đã áp dụng" : proposalStatusLabel[item.status]}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {item.conversationId && (
            <button
              type="button"
              className={secondary}
              onClick={() =>
                window.dispatchEvent(
                  new CustomEvent(agentOpenEvent, {
                    detail: item.conversationId,
                  }),
                )
              }
            >
              <MessageSquare size={16} aria-hidden="true" /> Mở hội thoại
            </button>
          )}
          <Link className={secondary} href={compare ? path : `${path}/compare`}>
            {compare ? (
              <ArrowLeft size={16} aria-hidden="true" />
            ) : (
              <GitCompareArrows size={16} aria-hidden="true" />
            )}
            {compare ? "Xem đề xuất" : "So sánh"}
          </Link>
          {appliedId ? (
            <Link className={primary} href={`/journeys/${appliedId}`}>
              Mở bản nháp
            </Link>
          ) : (
            item.status === "PENDING" && (
              <button
                type="button"
                className={primary}
                onClick={() => void applyDraft()}
                disabled={
                  Boolean(stale) ||
                  diff.isPending ||
                  diff.isError ||
                  apply.isPending ||
                  !validation.valid
                }
              >
                <Check size={16} aria-hidden="true" />{" "}
                {apply.isPending ? "Đang áp dụng…" : "Áp dụng vào bản nháp"}
              </button>
            )
          )}
        </div>
      </div>

      {stale && (
        <p
          role="alert"
          className="rounded-panel bg-warning-soft px-4 py-3 text-sm text-warning"
        >
          Bản nháp đã thay đổi sau khi tạo đề xuất. Hãy yêu cầu AI tạo đề xuất
          mới từ bản nháp hiện tại.
        </p>
      )}
      {!compare && diff.isError && (
        <div
          role="alert"
          className="flex flex-wrap items-center gap-3 rounded-panel bg-danger-soft p-3 text-sm text-danger"
        >
          {readJourneyProblem(diff.error).message}
          <button
            type="button"
            className={secondary}
            onClick={() => void diff.refetch()}
          >
            Thử lại
          </button>
        </div>
      )}
      {apply.isError && (
        <p
          role="alert"
          className="rounded-panel bg-danger-soft px-4 py-3 text-sm text-danger"
        >
          {readJourneyProblem(apply.error).message}
          {typeof applyProblem?.requestId === "string" &&
            ` · Mã yêu cầu ${applyProblem.requestId}`}
        </p>
      )}
      {appliedId && (
        <p
          role="status"
          className="rounded-panel bg-success-soft px-4 py-3 text-sm text-success"
        >
          Đã lưu đề xuất vào bản nháp Journey.
        </p>
      )}

      {compare && summary?.before && (
        <div
          className="flex gap-2 xl:hidden"
          role="group"
          aria-label="Chọn bản để xem"
        >
          <button
            type="button"
            className={mobileGraph === "before" ? primary : secondary}
            aria-pressed={mobileGraph === "before"}
            onClick={() => setMobileGraph("before")}
          >
            Bản nháp gốc
          </button>
          <button
            type="button"
            className={mobileGraph === "after" ? primary : secondary}
            aria-pressed={mobileGraph === "after"}
            onClick={() => setMobileGraph("after")}
          >
            Bản AI tạo
          </button>
        </div>
      )}
      {compare && item.kind === "CREATE" && (
        <p className="text-sm text-muted">
          Áp dụng đề xuất sẽ tạo một Journey mới trong Campaign đã chọn.
        </p>
      )}
      <div
        className={
          compare && summary?.before
            ? "grid gap-4 xl:grid-cols-2"
            : "grid gap-4"
        }
      >
        {compare && summary?.before && (
          <div
            className={
              mobileGraph === "before" ? "min-w-0" : "hidden min-w-0 xl:block"
            }
          >
            <GraphPanel
              title={`Bản nháp gốc · revision ${item.baseRevision}`}
              graph={summary.before}
              segments={namedSegments(summary.before)}
            />
          </div>
        )}
        <div
          className={
            compare && summary?.before && mobileGraph === "before"
              ? "hidden min-w-0 xl:block"
              : "min-w-0"
          }
        >
          <GraphPanel
            title="Bản AI tạo"
            graph={proposalGraph}
            segments={namedSegments(proposalGraph)}
          />
        </div>
      </div>
      {compare && summary && (
        <section className={`${panel} space-y-4 p-4`}>
          <h2 className="font-semibold">Thay đổi</h2>
          {summary.metadataChanged && summary.before && (
            <p className="text-sm text-muted">
              Cấu hình Journey thay đổi. Đối chiếu Segment và múi giờ ở hai bản
              phía trên.
            </p>
          )}
          {!summary.metadataChanged &&
            !summary.nodes.length &&
            !summary.edges.length && (
              <p className="text-sm text-muted">Hai bản có cùng cấu hình.</p>
            )}
          <ChangeList
            title="Bước"
            changes={summary.nodes}
            label={(value) => String(value?.label ?? value?.type ?? "Bước")}
          />
          <ChangeList
            title="Nhánh và đường nối"
            changes={summary.edges}
            label={(value, side) =>
              edgeLabel(
                value,
                side === "before" ? summary.before : summary.after,
              )
            }
          />
        </section>
      )}
      {validation.issues.length > 0 && (
        <section className={`${panel} space-y-2 p-4`}>
          <h2 className="font-semibold">Kết quả kiểm tra</h2>
          <ul className="space-y-2 text-sm">
            {validation.issues.map((issue, index) => {
              const node = proposalGraph.nodes.find(
                (node) => node.id === issue.nodeId,
              );
              const branch =
                node &&
                getOutputPorts(node).find(
                  (port) => port.branchKey === issue.branchKey,
                )?.label;
              return (
                <li
                  key={`${issue.code}-${index}`}
                  className={
                    issue.severity === "ERROR" ? "text-danger" : "text-warning"
                  }
                >
                  {[node?.label, branch, issue.message]
                    .filter(Boolean)
                    .join(" · ")}
                </li>
              );
            })}
          </ul>
        </section>
      )}
    </div>
  );
}

function GraphPanel({
  title,
  graph,
  segments,
}: {
  title: string;
  graph: JourneyGraph;
  segments: string[];
}) {
  const date = (value?: string | null) =>
    value
      ? new Intl.DateTimeFormat("vi-VN", {
          dateStyle: "short",
          timeStyle: "short",
          timeZone: graph.timeZone,
        }).format(new Date(value))
      : "Chưa chọn";
  const schedule = graph.nodes.flatMap((node) => {
    if (node.type === "SCHEDULED") {
      return [`Bắt đầu · ${date(node.configuration.startAt)}`];
    }
    if (node.type !== "RECURRING") return [];
    const entries = (node.configuration.schedules ?? []).map(
      (entry) =>
        `${date(entry.startAt)} · ${frequencies[entry.frequency] ?? "Chưa chọn chu kỳ"}`,
    );
    if (node.configuration.endAt)
      entries.push(`Kết thúc · ${date(node.configuration.endAt)}`);
    return entries;
  });
  const scheduleLines = schedule.map((entry, index) => (
    <p key={index}>{entry}</p>
  ));
  return (
    <section className={`${panel} space-y-3 p-3 sm:p-4`}>
      <h2 className="font-semibold">{title}</h2>
      <dl className="grid gap-2 text-sm sm:grid-cols-2">
        <div>
          <dt className="text-muted">Segment</dt>
          <dd className="wrap-anywhere">
            {segments.join(", ") || "Chưa chọn"}
          </dd>
        </div>
        <div>
          <dt className="text-muted">Múi giờ</dt>
          <dd>{graph.timeZone}</dd>
        </div>
        <div className="sm:col-span-2">
          <dt className="text-muted">Lịch</dt>
          <dd>{schedule.length ? scheduleLines : "Chưa chọn"}</dd>
        </div>
      </dl>
      {graph.nodes.length > 0 ? (
        <JourneyCanvas
          graph={graph}
          readOnly
          inspectReadOnly
          starterFields={<div className="space-y-1">{scheduleLines}</div>}
        />
      ) : (
        <p className="rounded-panel bg-canvas p-6 text-center text-sm text-muted">
          Sơ đồ chưa có bước.
        </p>
      )}
    </section>
  );
}

const frequencies = {
  DAILY: "Hằng ngày",
  WEEKLY: "Hằng tuần",
  MONTHLY: "Hằng tháng",
};

function edgeLabel(
  value: ProposalChange["before"],
  graph: JourneyGraph | null | undefined,
) {
  if (!value || !graph) return "—";
  const source = graph.nodes.find((node) => node.id === value.sourceNodeId);
  const branch =
    source &&
    getOutputPorts(source).find((port) => port.branchKey === value.branchKey)
      ?.label;
  const target = graph.nodes.find((node) => node.id === value.targetNodeId);
  return `${source?.label ?? "Bước nguồn"} · ${branch ?? "Nhánh"} → ${value.terminal ? "Kết thúc" : (target?.label ?? "Chưa nối")}`;
}

function ChangeList({
  title,
  changes,
  label,
}: {
  title: string;
  changes: ProposalChange[];
  label: (value: ProposalChange["before"], side: "before" | "after") => string;
}) {
  if (!changes.length) return null;
  return (
    <div className="space-y-2">
      <h3 className="text-sm font-medium">{title}</h3>
      <ul className="divide-y divide-line rounded-control border border-line">
        {changes.map((change) => (
          <li
            key={change.key}
            className="grid gap-2 px-3 py-2 text-sm sm:grid-cols-[5rem_minmax(0,1fr)_minmax(0,1fr)]"
          >
            <span className="font-medium">
              {change.before && change.after
                ? "Đã sửa"
                : change.before
                  ? "Đã xóa"
                  : "Đã thêm"}
            </span>
            <span className="wrap-anywhere">
              <span className="text-muted">Trước · </span>
              {change.before ? label(change.before, "before") : "—"}
            </span>
            <span className="wrap-anywhere">
              <span className="text-muted">Sau · </span>
              {change.after ? label(change.after, "after") : "—"}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
