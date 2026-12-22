"use client";

import {
  CheckCircle2,
  Clock,
  FileEdit,
  History,
  LoaderCircle,
  RefreshCw,
} from "lucide-react";
import { useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import {
  IconAction,
  JourneyPills,
  JourneyWorkspace,
  MetaPill,
  WorkspaceBanner,
  WorkspaceBar,
} from "@/components/journeys/JourneyWorkspace";
import { JourneyStatusBadge } from "@/components/journeys/runtimeDisplay";
import { useJourneyRuntime } from "@/components/journeys/useJourneyRuntime";
import { PendingProposalsPill } from "@/components/agent/proposalActions";
import { Notice } from "@/components/ui/Notice";
import { primary, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import {
  journeysApi,
  readJourneyProblem,
  type JourneySummary,
} from "@/lib/api/journeys";
import type { RunGraph } from "@/lib/api/journeyRuntime";
import { describeSchedule } from "@/lib/journeyDiff";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

type Published = {
  publicationId: string;
  publishedAt: string;
  graph: RunGraph;
};

export function JourneyPublishedView({ id }: { id: string }) {
  const router = useRouter();
  const client = useQueryClient();
  const runtime = useJourneyRuntime(id);
  const journey = useQuery({
    queryKey: ["journey", id],
    queryFn: () => journeysApi.get(id),
  });
  const publication = useQuery({
    queryKey: ["journey-publication", id],
    queryFn: async () =>
      (await apiRequest<Published>(`/api/v1/journeys/${id}/published`)) ?? null,
  });
  const openDraft = useMutation({
    mutationFn: () => journeysApi.openDraft(id),
    onSuccess: (draft) => {
      client.setQueryData(["journey-draft", id], draft);
      client.setQueryData<JourneySummary>(
        ["journey", id],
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

  if (!journey.data || !publication.data) {
    const error = journey.error ?? publication.error;
    return (
      <div className="space-y-2 p-4 lg:p-6">
        {error ? (
          <>
            <Notice>{readJourneyProblem(error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() =>
                void (journey.error ? journey.refetch() : publication.refetch())
              }
            >
              <RefreshCw size={15} aria-hidden="true" /> Thử lại
            </button>
          </>
        ) : publication.data === null ? (
          <Notice>Journey chưa được phát hành.</Notice>
        ) : (
          <p
            role="status"
            className="flex items-center gap-2 text-sm text-muted"
          >
            <LoaderCircle
              size={15}
              className="motion-safe:animate-spin"
              aria-hidden="true"
            />
            Đang tải cấu hình…
          </p>
        )}
      </div>
    );
  }

  const graph = {
    ...publication.data.graph,
    ...publication.data.graph.metadata,
  };
  const problems = [
    ...runtime.problems,
    ...(openDraft.error ? [readJourneyProblem(openDraft.error).message] : []),
  ];

  return (
    <JourneyWorkspace
      canvas={(insets) => (
        <JourneyCanvas
          graph={graph}
          readOnly
          inspectReadOnly
          insets={insets}
          starterFields={
            <div className="space-y-1">
              {describeSchedule(graph).map((line) => (
                <p key={line}>{line}</p>
              ))}
            </div>
          }
        />
      )}
      bar={
        <WorkspaceBar
          tone="published"
          tag="Đã phát hành"
          icon={CheckCircle2}
          title={journey.data.name}
          badges={
            runtime.state && (
              <JourneyStatusBadge status={runtime.state.status} />
            )
          }
          actions={
            <>
              {runtime.actions}
              <span className="h-6 w-px bg-success/20" aria-hidden="true" />
              <IconAction
                icon={History}
                label="Lịch sử kỳ chạy"
                href={`/journeys/${id}/runs`}
              />
              <button
                type="button"
                className={primary}
                disabled={openDraft.isPending}
                onClick={() => openDraft.mutate()}
              >
                <FileEdit size={15} aria-hidden="true" />
                {openDraft.isPending
                  ? "Đang mở…"
                  : journey.data.hasDraft
                    ? `Mở bản nháp v${journey.data.draftRevision}`
                    : "Tạo bản nháp để sửa"}
              </button>
            </>
          }
          pills={
            <>
              <JourneyPills
                graph={graph}
                campaignId={journey.data.campaignId}
              />
              <PendingProposalsPill journeyId={id} />
              <MetaPill icon={Clock} label="Phát hành lúc">
                {formatInstantInTimeZone(
                  publication.data.publishedAt,
                  graph.timeZone,
                )}
              </MetaPill>
            </>
          }
          aside={runtime.status}
        >
          {problems.map((text) => (
            <WorkspaceBanner key={text} tone="danger">
              {text}
            </WorkspaceBanner>
          ))}
        </WorkspaceBar>
      }
    />
  );
}
