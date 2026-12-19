"use client";

import { useConfirm } from "@/components/ui/ConfirmDialog";
import { JourneyRuntimeActions } from "@/components/journeys/JourneyRuntimeActions";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMutation, useQuery } from "@tanstack/react-query";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { AdminPage } from "@/components/admin/AdminPage";
import { primary, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import type { JourneyDraft } from "@/lib/api/journeys";
import { readJourneyProblem } from "@/lib/api/journeys";
import type { JourneyGraph } from "@/lib/api/journeyGraph";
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

export function JourneyPublication({
  draft,
  disabled,
}: {
  draft: JourneyDraft;
  disabled: boolean;
}) {
  const router = useRouter();
  const confirm = useConfirm();
  const base = `/api/v1/journeys/${draft.journeyId}` as const;
  const publish = useMutation({
    mutationFn: () =>
      post<Published>(`${base}/publish`, { revision: draft.revision }),
    onSuccess: () => router.push(`/journeys/${draft.journeyId}/published`),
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
  const publication = useQuery({
    queryKey: ["journey-publication", id],
    queryFn: async () =>
      (await apiRequest<Published>(`/api/v1/journeys/${id}/published`)) ?? null,
  });
  return (
    <AdminPage title="Cấu hình đã phát hành">
      <Link className={secondary} href={`/journeys/${id}`}>
        Về chi tiết Journey
      </Link>
      {publication.isPending && <p>Đang tải cấu hình…</p>}
      {publication.error && (
        <p role="alert">{readJourneyProblem(publication.error).message}</p>
      )}
      {publication.data && (
        <section className="space-y-3 rounded-lg border border-line bg-surface p-4">
          <p>
            {formatInstantInTimeZone(
              publication.data.publishedAt,
              publication.data.graph.metadata.timeZone,
            )}
          </p>
          <p>Múi giờ: {publication.data.graph.metadata.timeZone}</p>
          <JourneyRuntimeActions id={id} />
          <JourneyCanvas
            readOnly
            graph={{
              ...publication.data.graph,
              ...publication.data.graph.metadata,
            }}
          />
          <ul>
            {publication.data.graph.nodes.map((node) => (
              <li key={node.id}>
                {node.label} · {node.type}
              </li>
            ))}
          </ul>
          <ul>
            {publication.data.graph.edges.map((edge) => (
              <li key={JSON.stringify([edge.sourceNodeId, edge.branchKey])}>
                {
                  publication.data?.graph.nodes.find(
                    (node) => node.id === edge.sourceNodeId,
                  )?.label
                }{" "}
                → {edge.branchKey} →{" "}
                {edge.terminal
                  ? "Kết thúc"
                  : publication.data?.graph.nodes.find(
                      (node) => node.id === edge.targetNodeId,
                    )?.label}
              </li>
            ))}
          </ul>
        </section>
      )}
    </AdminPage>
  );
}
