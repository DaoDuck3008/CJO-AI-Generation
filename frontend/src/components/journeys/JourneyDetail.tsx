"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { toast } from "react-toastify";
import { AdminPage } from "@/components/admin/AdminPage";
import {
  defaultScheduleValue,
  JourneyScheduleFields,
  resolveScheduleConfiguration,
  starterNodeToScheduleValue,
  type JourneyScheduleValue,
} from "@/components/journeys/JourneyScheduleFields";
import { Notice } from "@/components/ui/Notice";
import { panel, primary, secondary } from "@/components/ui/styles";
import type { JourneyGraph } from "@/lib/api/journeyGraph";
import {
  journeysApi,
  readJourneyProblem,
  type JourneyDraft,
} from "@/lib/api/journeys";
import { segmentsApi } from "@/lib/api/segments";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

export function JourneyDetail({ journeyId }: { journeyId: string }) {
  const client = useQueryClient();

  const journey = useQuery({
    queryKey: ["journey", journeyId],
    queryFn: () => journeysApi.get(journeyId),
  });

  const draft = useQuery({
    queryKey: ["journey-draft", journeyId],
    queryFn: () => journeysApi.getDraft(journeyId),
    enabled: Boolean(journey.data?.hasDraft),
  });

  const segments = useQuery({
    queryKey: ["segments"],
    queryFn: segmentsApi.list,
  });

  const [localGraph, setLocalGraph] = useState<JourneyGraph | null>(null);
  const [localRevision, setLocalRevision] = useState<number>(1);
  const [schedule, setSchedule] = useState<JourneyScheduleValue>(() =>
    defaultScheduleValue(),
  );
  const [scheduleErrors, setScheduleErrors] = useState<Record<string, string>>(
    {},
  );
  const [offsetOptions, setOffsetOptions] = useState<Record<string, string[]>>(
    {},
  );
  const [conflictState, setConflictState] = useState<{
    message: string;
    currentRevision?: number;
    latestDraft?: JourneyDraft;
  } | null>(null);

  useEffect(() => {
    if (!draft.data) return;
    // Chỉ nạp từ server lần đầu hoặc khi chưa có dữ liệu local
    if (!localGraph) {
      setLocalGraph(draft.data.graph);
      setLocalRevision(draft.data.revision);
      const starter = draft.data.graph.nodes.find(
        (n) => n.type === "SCHEDULED" || n.type === "RECURRING",
      );
      setSchedule(
        starterNodeToScheduleValue(starter, draft.data.graph.timeZone),
      );
    }
  }, [draft.data, localGraph]);

  const openDraft = useMutation({
    mutationFn: () => journeysApi.openDraft(journeyId),
    onSuccess: (opened) => {
      client.setQueryData(["journey-draft", journeyId], opened);
      void client.invalidateQueries({ queryKey: ["journey", journeyId] });
      setLocalGraph(opened.graph);
      setLocalRevision(opened.revision);
      const starter = opened.graph.nodes.find(
        (n) => n.type === "SCHEDULED" || n.type === "RECURRING",
      );
      setSchedule(starterNodeToScheduleValue(starter, opened.graph.timeZone));
      setConflictState(null);
      toast.success("Đã mở bản nháp Journey");
    },
    onError: (error) => {
      toast.error(readJourneyProblem(error).message);
    },
  });

  const saveDraft = useMutation({
    mutationFn: (payload: { revision: number; graph: JourneyGraph }) =>
      journeysApi.saveDraft(journeyId, payload),
    onSuccess: (saved) => {
      const updatedDraft: JourneyDraft = {
        journeyId: saved.journeyId,
        revision: saved.revision,
        graph: saved.graph,
        updatedAt: saved.updatedAt,
      };
      client.setQueryData(["journey-draft", journeyId], updatedDraft);
      void client.invalidateQueries({ queryKey: ["journey", journeyId] });
      setLocalGraph(saved.graph);
      setLocalRevision(saved.revision);
      setConflictState(null);
      toast.success(
        saved.issues.length > 0
          ? `Đã lưu bản nháp (v${saved.revision}, có ${saved.issues.length} cảnh báo)`
          : `Đã lưu bản nháp (v${saved.revision})`,
      );
    },
    onError: async (error) => {
      const detail = readJourneyProblem(error);
      if (detail.code === "DRAFT_REVISION_CONFLICT") {
        // Giữ nguyên graph và dữ liệu đang gõ ở local; không tự ghi đè revision.
        setConflictState({
          message: detail.message,
          currentRevision: detail.currentRevision,
        });
        toast.error(detail.message);
        return;
      }
      toast.error(detail.message);
    },
  });

  const loadLatestForCompare = useMutation({
    mutationFn: () => journeysApi.getDraft(journeyId),
    onSuccess: (latest) => {
      setConflictState((prev) =>
        prev
          ? { ...prev, latestDraft: latest }
          : {
              message: "Bản nháp trên server đã thay đổi.",
              currentRevision: latest.revision,
              latestDraft: latest,
            },
      );
    },
    onError: (error) => {
      toast.error(readJourneyProblem(error).message);
    },
  });

  const selectedSegments = useMemo(() => {
    const ids = new Set(localGraph?.segmentIds ?? []);
    return (segments.data ?? []).filter((s) => ids.has(s.id));
  }, [segments.data, localGraph?.segmentIds]);

  async function handleSaveStarterChanges() {
    if (!localGraph) return;
    setScheduleErrors({});
    setOffsetOptions({});
    const resolved = await resolveScheduleConfiguration(schedule);
    if (!resolved.ok) {
      const nextErrors: Record<string, string> = {};
      const nextOffsets: Record<string, string[]> = {};
      for (const err of resolved.errors) {
        nextErrors[err.field] = err.message;
        if (err.availableOffsets) {
          nextOffsets[err.field] = err.availableOffsets;
        }
      }
      setScheduleErrors(nextErrors);
      setOffsetOptions(nextOffsets);
      return;
    }

    // Giữ nguyên ID, vị trí và cạnh NEXT của Starter khi đổi kiểu lịch.
    const existingStarter = localGraph.nodes.find(
      (n) => n.type === "SCHEDULED" || n.type === "RECURRING",
    );
    const updatedStarter =
      resolved.configuration.type === "SCHEDULED"
        ? {
            id: existingStarter?.id ?? crypto.randomUUID(),
            type: "SCHEDULED" as const,
            label: existingStarter?.label ?? "Bắt đầu theo lịch",
            position: existingStarter?.position ?? { x: 160, y: 120 },
            configuration: resolved.configuration.configuration,
          }
        : {
            id: existingStarter?.id ?? crypto.randomUUID(),
            type: "RECURRING" as const,
            label: existingStarter?.label ?? "Bắt đầu định kỳ",
            position: existingStarter?.position ?? { x: 160, y: 120 },
            configuration: resolved.configuration.configuration,
          };

    const nextNodes = existingStarter
      ? localGraph.nodes.map((node) =>
          node.id === existingStarter.id ? updatedStarter : node,
        )
      : [updatedStarter, ...localGraph.nodes];

    const nextGraph: JourneyGraph = {
      ...localGraph,
      timeZone: schedule.timeZone,
      nodes: nextNodes,
    };
    setLocalGraph(nextGraph);
    saveDraft.mutate({ revision: localRevision, graph: nextGraph });
  }

  function handleConfirmDiscardLocal() {
    if (!conflictState?.latestDraft) return;
    const confirmed = window.confirm(
      "Xác nhận bỏ các thay đổi đang chỉnh ở trình duyệt và nạp bản nháp mới nhất từ server?",
    );
    if (!confirmed) return;
    const latest = conflictState.latestDraft;
    client.setQueryData(["journey-draft", journeyId], latest);
    setLocalGraph(latest.graph);
    setLocalRevision(latest.revision);
    const starter = latest.graph.nodes.find(
      (n) => n.type === "SCHEDULED" || n.type === "RECURRING",
    );
    setSchedule(starterNodeToScheduleValue(starter, latest.graph.timeZone));
    setConflictState(null);
    toast.success(`Đã nạp bản nháp v${latest.revision}`);
  }

  if (journey.isPending) {
    return (
      <AdminPage title="Journey">
        <p role="status" className="text-sm text-muted">
          Đang tải thông tin Journey…
        </p>
      </AdminPage>
    );
  }

  if (journey.error || !journey.data) {
    return (
      <AdminPage
        title="Journey"
        actions={
          <Link href="/campaigns" className={secondary}>
            Về danh sách Campaign
          </Link>
        }
      >
        <Notice>
          {journey.error
            ? readJourneyProblem(journey.error).message
            : "Không tìm thấy Journey."}
        </Notice>
      </AdminPage>
    );
  }

  return (
    <AdminPage
      title={journey.data.name}
      actions={
        <div className="flex flex-wrap gap-2">
          <Link
            href={`/campaigns/${journey.data.campaignId}`}
            className={secondary}
          >
            Về Campaign
          </Link>
          {!journey.data.hasDraft && (
            <button
              type="button"
              className={primary}
              disabled={openDraft.isPending}
              onClick={() => openDraft.mutate()}
            >
              {openDraft.isPending ? "Đang mở bản nháp…" : "Mở bản nháp"}
            </button>
          )}
        </div>
      }
    >
      <div className={`${panel} flex flex-wrap items-center gap-3 p-4 text-sm`}>
        <span
          className={`rounded-pill px-2.5 py-0.5 text-xs font-medium ${
            journey.data.hasPublished
              ? "bg-success-soft text-success"
              : "bg-neutral-soft text-neutral"
          }`}
        >
          {journey.data.hasPublished ? "Đã phát hành" : "Chưa phát hành"}
        </span>
        {journey.data.hasDraft && (
          <span className="rounded-pill bg-warning-soft px-2.5 py-0.5 text-xs font-medium text-warning">
            Bản nháp v{localRevision}
          </span>
        )}
        <span className="text-muted">
          Cập nhật lần cuối:{" "}
          {formatInstantInTimeZone(
            draft.data?.updatedAt ?? journey.data.updatedAt,
            localGraph?.timeZone ?? "Asia/Ho_Chi_Minh",
          )}
        </span>
      </div>

      {conflictState && (
        <section
          role="alert"
          className="space-y-3 rounded-panel border border-danger bg-danger-soft p-4 text-sm"
        >
          <p className="font-semibold text-danger">
            Xung đột phiên bản bản nháp
            {conflictState.currentRevision !== undefined
              ? ` (trên server là v${conflictState.currentRevision}, bạn đang sửa từ v${localRevision})`
              : ""}
          </p>
          <p className="text-foreground">
            {conflictState.message} Dữ liệu bạn đang chỉnh được giữ nguyên ở
            trình duyệt.
          </p>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              className={secondary}
              disabled={loadLatestForCompare.isPending}
              onClick={() => loadLatestForCompare.mutate()}
            >
              {loadLatestForCompare.isPending
                ? "Đang tải bản mới…"
                : "Tải bản mới để đối chiếu"}
            </button>
            {conflictState.latestDraft && (
              <button
                type="button"
                className={primary}
                onClick={handleConfirmDiscardLocal}
              >
                Bỏ thay đổi local và dùng bản v
                {conflictState.latestDraft.revision}
              </button>
            )}
          </div>
          {conflictState.latestDraft && (
            <div className="rounded-panel border border-line bg-surface p-3 text-xs">
              <p className="font-semibold">
                Bản nháp mới nhất trên server (v
                {conflictState.latestDraft.revision})
              </p>
              <p className="mt-1 text-muted">
                Múi giờ: {conflictState.latestDraft.graph.timeZone} · Số
                Segment: {conflictState.latestDraft.graph.segmentIds.length} ·
                Số node: {conflictState.latestDraft.graph.nodes.length} · Cập
                nhật:{" "}
                {formatInstantInTimeZone(
                  conflictState.latestDraft.updatedAt,
                  conflictState.latestDraft.graph.timeZone,
                )}
              </p>
            </div>
          )}
        </section>
      )}

      {journey.data.hasDraft && draft.isPending && (
        <p role="status" className="text-sm text-muted">
          Đang tải bản nháp Journey…
        </p>
      )}

      {journey.data.hasDraft && draft.error && (
        <Notice>{readJourneyProblem(draft.error).message}</Notice>
      )}

      {localGraph && (
        <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_360px] lg:items-start">
          <section className={`${panel} space-y-4 p-4 lg:p-6`}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-semibold">
                  Cấu hình Starter và lịch (bản nháp v{localRevision})
                </h2>
                <p className="text-sm text-muted">
                  Canvas kéo thả đầy đủ cho 8 loại node sẽ được gắn vào màn này
                  ở Bước 3.
                </p>
              </div>
              <button
                type="button"
                className={primary}
                disabled={saveDraft.isPending}
                onClick={() => void handleSaveStarterChanges()}
              >
                {saveDraft.isPending ? "Đang lưu…" : "Lưu bản nháp"}
              </button>
            </div>

            <JourneyScheduleFields
              value={schedule}
              onChange={setSchedule}
              errors={scheduleErrors}
              offsetOptions={offsetOptions}
              disabled={saveDraft.isPending}
            />
          </section>

          <aside className={`${panel} space-y-3 p-4 text-sm`}>
            <h3 className="font-semibold">Tóm tắt graph bản nháp</h3>
            <div className="space-y-2 text-xs">
              <div>
                <p className="text-muted">Múi giờ</p>
                <p className="font-medium">{localGraph.timeZone}</p>
              </div>
              <div>
                <p className="text-muted">
                  Segment ({localGraph.segmentIds.length})
                </p>
                {selectedSegments.length > 0 ? (
                  <ul className="mt-1 space-y-1">
                    {selectedSegments.map((seg) => (
                      <li key={seg.id} className="rounded bg-canvas px-2 py-1">
                        {seg.name}
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-muted">
                    ID: {localGraph.segmentIds.join(", ") || "—"}
                  </p>
                )}
              </div>
              <div>
                <p className="text-muted">
                  Node ({localGraph.nodes.length}) · Cạnh (
                  {localGraph.edges.length})
                </p>
                <ul className="mt-1 space-y-1">
                  {localGraph.nodes.map((node) => (
                    <li
                      key={node.id}
                      className="flex items-center justify-between rounded bg-canvas px-2 py-1"
                    >
                      <span className="font-medium">{node.label}</span>
                      <span className="text-muted">{node.type}</span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          </aside>
        </div>
      )}
    </AdminPage>
  );
}
