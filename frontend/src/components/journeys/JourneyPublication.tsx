"use client";

import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Clock,
  FileEdit,
  GitBranch,
  Globe,
  History,
  Layers3,
  Mail,
  MessageSquare,
  Play,
  Repeat,
  Rocket,
} from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AdminPage } from "@/components/admin/AdminPage";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { JourneyRuntimeActions } from "@/components/journeys/JourneyRuntimeActions";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { Notice } from "@/components/ui/Notice";
import { panel, primary, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import type { JourneyGraph, NodeType } from "@/lib/api/journeyGraph";
import {
  journeysApi,
  readJourneyProblem,
  type JourneyDraft,
  type JourneySummary,
} from "@/lib/api/journeys";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

type Published = {
  publicationId: string;
  publishedAt: string;
  graph: Omit<JourneyGraph, "timeZone" | "segmentIds"> & {
    metadata: { timeZone: string; segmentIds: number[] };
  };
};

function post<T>(path: `/api/${string}`, body: object) {
  return apiRequest<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

function nodeBadgeStyle(type: NodeType) {
  switch (type) {
    case "SCHEDULED":
      return { cls: "bg-success-soft text-success", icon: Play };
    case "RECURRING":
      return { cls: "bg-success-soft text-success", icon: Repeat };
    case "WAIT_DURATION":
    case "WAIT_UNTIL_TIME":
      return { cls: "bg-warning-soft text-warning", icon: Clock };
    case "CHECK_CONDITION":
    case "CHECK_INTERACTION":
      return { cls: "bg-check-soft text-check", icon: GitBranch };
    case "EMAIL":
      return { cls: "bg-primary-soft text-primary", icon: Mail };
    case "ZNS":
      return { cls: "bg-primary-soft text-primary", icon: MessageSquare };
  }
}

export function JourneyPublication({
  draft,
  disabled,
}: {
  draft: JourneyDraft;
  disabled: boolean;
}) {
  const router = useRouter();
  const client = useQueryClient();
  const confirm = useConfirm();
  const base = `/api/v1/journeys/${draft.journeyId}` as const;
  const publish = useMutation({
    mutationFn: () =>
      post<Published>(`${base}/publish`, { revision: draft.revision }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["journey", draft.journeyId] });
      void client.invalidateQueries({ queryKey: ["campaign-journeys"] });
      router.push(`/journeys/${draft.journeyId}/published`);
    },
  });

  return (
    <>
      <button
        type="button"
        className={primary}
        disabled={disabled || publish.isPending}
        title={disabled ? "Lưu bản nháp trước khi phát hành" : undefined}
        onClick={async () => {
          if (
            await confirm({
              status: "success",
              title: "Phát hành Journey?",
              message: `Hệ thống sẽ kiểm tra và phát hành cấu hình từ bản nháp v${draft.revision} đã lưu.`,
              confirmLabel: "Phát hành",
            })
          )
            publish.mutate();
        }}
      >
        <Rocket size={15} aria-hidden="true" />
        {publish.isPending ? "Đang phát hành…" : "Phát hành"}
      </button>
      {publish.error && (
        <div
          role="alert"
          className="order-first max-h-24 w-full overflow-auto text-sm text-danger"
        >
          <p>{readJourneyProblem(publish.error).message}</p>
          <ul>
            {readJourneyProblem(publish.error).issues.map((issue, index) => (
              <li key={index}>{issue.message}</li>
            ))}
          </ul>
        </div>
      )}
    </>
  );
}

export function JourneyPublishedView({ id }: { id: string }) {
  const router = useRouter();
  const client = useQueryClient();
  const journeyKey = ["journey", id];
  const journey = useQuery({
    queryKey: journeyKey,
    queryFn: () => journeysApi.get(id),
  });
  const openDraft = useMutation({
    mutationFn: () => journeysApi.openDraft(id),
    onSuccess: (draft) => {
      client.setQueryData(["journey-draft", id], draft);
      client.setQueryData<JourneySummary>(
        journeyKey,
        (current) =>
          current && {
            ...current,
            hasDraft: true,
            draftRevision: draft.revision,
            updatedAt: draft.updatedAt,
          },
      );
      void client.invalidateQueries({ queryKey: ["campaign-journeys"] });
      router.push(`/journeys/${id}`);
    },
  });
  const publication = useQuery({
    queryKey: ["journey-publication", id],
    queryFn: async () =>
      (await apiRequest<Published>(`/api/v1/journeys/${id}/published`)) ?? null,
  });

  return (
    <AdminPage
      title="Cấu hình đã phát hành"
      actions={
        <div className="flex flex-wrap gap-2">
          <Link
            className={secondary}
            href={
              journey.data
                ? `/campaigns/${journey.data.campaignId}`
                : "/campaigns"
            }
          >
            <ArrowLeft size={15} aria-hidden="true" />
            Về Campaign
          </Link>
          <button
            type="button"
            className={primary}
            disabled={!publication.data || openDraft.isPending}
            onClick={() => openDraft.mutate()}
          >
            <FileEdit size={15} aria-hidden="true" />
            {openDraft.isPending ? "Đang mở bản nháp…" : "Sửa bản nháp"}
          </button>
          <Link className={secondary} href={`/journeys/${id}/runs`}>
            <History size={15} aria-hidden="true" />
            Lịch sử kỳ chạy
          </Link>
        </div>
      }
    >
      {publication.isPending && (
        <p role="status" className="text-sm text-muted">
          Đang tải cấu hình…
        </p>
      )}
      {publication.error && (
        <Notice>{readJourneyProblem(publication.error).message}</Notice>
      )}
      {openDraft.error && (
        <Notice>{readJourneyProblem(openDraft.error).message}</Notice>
      )}
      {publication.data && (
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-3">
            <div className={`${panel} flex items-center gap-3 p-4`}>
              <span className="grid size-10 shrink-0 place-items-center rounded-control bg-success-soft text-success">
                <CheckCircle2 size={18} aria-hidden="true" />
              </span>
              <div className="min-w-0">
                <p className="text-xs text-muted">Thời điểm phát hành</p>
                <p className="truncate text-sm font-semibold text-foreground">
                  {formatInstantInTimeZone(
                    publication.data.publishedAt,
                    publication.data.graph.metadata.timeZone,
                  )}
                </p>
              </div>
            </div>

            <div className={`${panel} flex items-center gap-3 p-4`}>
              <span className="grid size-10 shrink-0 place-items-center rounded-control bg-primary-soft text-primary">
                <Globe size={18} aria-hidden="true" />
              </span>
              <div className="min-w-0">
                <p className="text-xs text-muted">Múi giờ Journey</p>
                <p className="truncate text-sm font-semibold text-foreground">
                  {publication.data.graph.metadata.timeZone}
                </p>
              </div>
            </div>

            <div className={`${panel} flex items-center gap-3 p-4`}>
              <span className="grid size-10 shrink-0 place-items-center rounded-control bg-check-soft text-check">
                <Layers3 size={18} aria-hidden="true" />
              </span>
              <div className="min-w-0">
                <p className="text-xs text-muted">Quy mô cấu hình</p>
                <p className="truncate text-sm font-semibold text-foreground">
                  {publication.data.graph.nodes.length} bước ·{" "}
                  {publication.data.graph.edges.length} nhánh nối ·{" "}
                  {publication.data.graph.metadata.segmentIds.length} Segment
                </p>
              </div>
            </div>
          </div>

          <section className={`${panel} p-4`}>
            <JourneyRuntimeActions id={id} />
          </section>

          <section className={`${panel} space-y-3 p-4`}>
            <h2 className="flex items-center gap-2 text-base font-semibold">
              <GitBranch
                size={17}
                className="text-primary"
                aria-hidden="true"
              />
              Sơ đồ cấu hình đang chạy
            </h2>
            <JourneyCanvas
              readOnly
              graph={{
                ...publication.data.graph,
                ...publication.data.graph.metadata,
              }}
            />
          </section>

          <div className="grid gap-4 lg:grid-cols-2">
            <section className={`${panel} space-y-3 p-4`}>
              <h3 className="flex items-center gap-2 text-sm font-semibold">
                <Layers3
                  size={15}
                  className="text-primary"
                  aria-hidden="true"
                />
                Danh sách bước ({publication.data.graph.nodes.length})
              </h3>
              <ul className="space-y-2 text-sm">
                {publication.data.graph.nodes.map((node) => {
                  const badge = nodeBadgeStyle(node.type);
                  const Icon = badge.icon;
                  return (
                    <li
                      key={node.id}
                      className="flex items-center justify-between gap-2 rounded-control border border-line bg-surface-subtle px-3 py-2"
                    >
                      <span className="font-medium text-foreground">
                        {node.label}
                      </span>
                      <span
                        className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium ${badge.cls}`}
                      >
                        <Icon size={12} aria-hidden="true" />
                        {node.type}
                      </span>
                    </li>
                  );
                })}
              </ul>
            </section>

            <section className={`${panel} space-y-3 p-4`}>
              <h3 className="flex items-center gap-2 text-sm font-semibold">
                <GitBranch
                  size={15}
                  className="text-check"
                  aria-hidden="true"
                />
                Luồng kết nối ({publication.data.graph.edges.length})
              </h3>
              {publication.data.graph.edges.length === 0 ? (
                <p className="text-sm text-muted">Chưa có cạnh kết nối.</p>
              ) : (
                <ul className="space-y-2 text-xs">
                  {publication.data.graph.edges.map((edge) => {
                    const sourceLabel =
                      publication.data?.graph.nodes.find(
                        (node) => node.id === edge.sourceNodeId,
                      )?.label ?? edge.sourceNodeId;
                    const targetLabel = edge.terminal
                      ? "Kết thúc"
                      : (publication.data?.graph.nodes.find(
                          (node) => node.id === edge.targetNodeId,
                        )?.label ?? edge.targetNodeId);
                    return (
                      <li
                        key={JSON.stringify([
                          edge.sourceNodeId,
                          edge.branchKey,
                        ])}
                        className="flex flex-wrap items-center gap-2 rounded-control border border-line bg-surface-subtle px-3 py-2"
                      >
                        <span className="font-medium text-foreground">
                          {sourceLabel}
                        </span>
                        <ArrowRight
                          size={13}
                          className="text-muted"
                          aria-hidden="true"
                        />
                        <span className="rounded bg-neutral-soft px-2 py-0.5 font-mono text-neutral">
                          {edge.branchKey}
                        </span>
                        <ArrowRight
                          size={13}
                          className="text-muted"
                          aria-hidden="true"
                        />
                        <span
                          className={
                            edge.terminal
                              ? "rounded-full bg-danger-soft px-2 py-0.5 font-medium text-danger"
                              : "font-medium text-primary"
                          }
                        >
                          {targetLabel}
                        </span>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          </div>
        </div>
      )}
    </AdminPage>
  );
}
