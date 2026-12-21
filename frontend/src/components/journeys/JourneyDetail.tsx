"use client";

import {
  AlertTriangle,
  ArrowLeft,
  Calendar,
  Check,
  CheckCircle2,
  CircleDashed,
  Clock,
  Eye,
  FileEdit,
  History,
  RefreshCw,
  Save,
} from "lucide-react";
import { useConfirm } from "@/components/ui/ConfirmDialog";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { JourneyPublication } from "@/components/journeys/JourneyPublication";
import { useEffect, useState } from "react";
import { toast } from "react-toastify";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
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
import { apiRequest } from "@/lib/api/client";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

export function JourneyDetail({ journeyId }: { journeyId: string }) {
  const client = useQueryClient();
  const confirm = useConfirm();

  const journey = useQuery({
    queryKey: ["journey", journeyId],
    queryFn: () => journeysApi.get(journeyId),
  });

  const draft = useQuery({
    queryKey: ["journey-draft", journeyId],
    queryFn: () => journeysApi.getDraft(journeyId),
    enabled: Boolean(journey.data?.hasDraft),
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
      setSchedule(
        starterNodeToScheduleValue(
          saved.graph.nodes.find(
            (node) => node.type === "SCHEDULED" || node.type === "RECURRING",
          ),
          saved.graph.timeZone,
        ),
      );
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

  const schedulePreview = useMutation({
    mutationFn: async () => {
      const resolved = await resolveScheduleConfiguration(schedule);
      if (!resolved.ok) {
        throw new Error(
          resolved.errors.map((issue) => issue.message).join(" "),
        );
      }
      return apiRequest<{ utcIso: string; offset: string }[]>(
        "/api/v1/journey-graphs/schedule-preview",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            timeZone: schedule.timeZone,
            starter: resolved.configuration,
          }),
        },
      );
    },
  });

  const starter = localGraph?.nodes.find(
    (node) => node.type === "SCHEDULED" || node.type === "RECURRING",
  );
  const scheduleChanged =
    localGraph !== null &&
    JSON.stringify(schedule) !==
      JSON.stringify(starterNodeToScheduleValue(starter, localGraph.timeZone));

  async function handleSave(applyOnly = false) {
    if (!localGraph || saveDraft.isPending) return;
    if (!scheduleChanged) {
      saveDraft.mutate({ revision: localRevision, graph: localGraph });
      return;
    }
    setScheduleErrors({});
    setOffsetOptions({});
    const resolved = await resolveScheduleConfiguration(schedule);
    if (!resolved.ok) {
      if (!applyOnly)
        toast.error("Kiểm tra lại cấu hình lịch trong bước STARTER.");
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
    setSchedule(starterNodeToScheduleValue(updatedStarter, nextGraph.timeZone));
    if (!applyOnly)
      saveDraft.mutate({ revision: localRevision, graph: nextGraph });
  }

  async function handleConfirmDiscardLocal() {
    if (!conflictState?.latestDraft) return;
    const latest = conflictState.latestDraft;
    if (
      !(await confirm({
        status: "alert",
        title: "Bỏ thay đổi trên trình duyệt?",
        message: `Các thay đổi chưa lưu sẽ bị bỏ và bản nháp v${latest.revision} từ máy chủ sẽ được mở.`,
        confirmLabel: "Dùng bản mới",
      }))
    )
      return;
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

  const status = (
    <div className="mr-auto flex flex-wrap items-center gap-2 text-sm">
      <span
        className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${
          journey.data.hasPublished
            ? "bg-success-soft text-success"
            : "bg-neutral-soft text-neutral"
        }`}
      >
        {journey.data.hasPublished ? (
          <CheckCircle2 size={13} aria-hidden="true" />
        ) : (
          <CircleDashed size={13} aria-hidden="true" />
        )}
        {journey.data.hasPublished ? "Đã phát hành" : "Chưa phát hành"}
      </span>
      {journey.data.hasDraft && (
        <span className="inline-flex items-center gap-1.5 rounded-full bg-warning-soft px-2.5 py-0.5 text-xs font-medium text-warning">
          <FileEdit size={13} aria-hidden="true" />
          Bản nháp v{localRevision}
        </span>
      )}
      <span className="inline-flex items-center gap-1 text-xs text-muted">
        <Clock size={13} aria-hidden="true" />
        Cập nhật:{" "}
        {formatInstantInTimeZone(
          draft.data?.updatedAt ?? journey.data.updatedAt,
          localGraph?.timeZone ?? "Asia/Ho_Chi_Minh",
        )}
      </span>
    </div>
  );
  const conflict = conflictState && (
    <section
      role="alert"
      className="order-first max-h-48 w-full space-y-3 overflow-auto rounded-panel border border-danger border-l-4 bg-danger-soft p-4 text-sm"
    >
      <p className="flex items-center gap-2 font-semibold text-danger">
        <AlertTriangle size={16} aria-hidden="true" />
        Xung đột phiên bản bản nháp
        {conflictState.currentRevision !== undefined
          ? ` (trên server là v${conflictState.currentRevision}, bạn đang sửa từ v${localRevision})`
          : ""}
      </p>
      <p className="text-foreground">
        {conflictState.message} Dữ liệu bạn đang chỉnh được giữ nguyên ở trình
        duyệt.
      </p>
      <div className="flex flex-wrap gap-2">
        <button
          type="button"
          className={secondary}
          disabled={loadLatestForCompare.isPending}
          onClick={() => loadLatestForCompare.mutate()}
        >
          <RefreshCw size={14} aria-hidden="true" />
          {loadLatestForCompare.isPending
            ? "Đang tải bản mới…"
            : "Tải bản mới để đối chiếu"}
        </button>
        {conflictState.latestDraft && (
          <button
            type="button"
            className="inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-danger bg-danger px-3 text-sm font-medium text-white hover:opacity-90"
            onClick={handleConfirmDiscardLocal}
          >
            Bỏ thay đổi local và dùng bản v{conflictState.latestDraft.revision}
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
            Múi giờ: {conflictState.latestDraft.graph.timeZone} · Số Segment:{" "}
            {conflictState.latestDraft.graph.segmentIds.length} · Số node:{" "}
            {conflictState.latestDraft.graph.nodes.length} · Cập nhật:{" "}
            {formatInstantInTimeZone(
              conflictState.latestDraft.updatedAt,
              conflictState.latestDraft.graph.timeZone,
            )}
          </p>
        </div>
      )}
    </section>
  );
  const back = (
    <Link href={`/campaigns/${journey.data.campaignId}`} className={secondary}>
      <ArrowLeft size={15} aria-hidden="true" />
      Về Campaign
    </Link>
  );
  const publishedLink = journey.data.hasPublished && (
    <>
      <Link className={secondary} href={`/journeys/${journeyId}/published`}>
        <Eye size={15} aria-hidden="true" />
        Cấu hình đã phát hành
      </Link>
      <Link className={secondary} href={`/journeys/${journeyId}/runs`}>
        <History size={15} aria-hidden="true" />
        Lịch sử kỳ chạy
      </Link>
    </>
  );

  if (journey.data.hasDraft && draft.data && localGraph) {
    const save = (
      <button
        type="button"
        className={secondary}
        disabled={saveDraft.isPending}
        onClick={() => void handleSave()}
      >
        <Save size={15} aria-hidden="true" />
        {saveDraft.isPending ? "Đang lưu…" : "Lưu nháp"}
      </button>
    );
    const hasUnsavedChanges =
      scheduleChanged ||
      JSON.stringify(localGraph) !== JSON.stringify(draft.data.graph);

    return (
      <JourneyCanvas
        graph={localGraph}
        validationBlocked={scheduleChanged}
        onChange={(graph) => {
          if (!starter) {
            const addedStarter = graph.nodes.find(
              (item) => item.type === "SCHEDULED" || item.type === "RECURRING",
            );
            if (addedStarter)
              setSchedule(
                starterNodeToScheduleValue(addedStarter, graph.timeZone),
              );
          }
          setLocalGraph(graph);
        }}
        toolbar={
          <>
            {status}
            {back}
            {publishedLink}
            {save}
          </>
        }
        footer={
          <>
            {conflict}
            {save}
            <JourneyPublication
              key={draft.data.revision}
              draft={draft.data}
              disabled={
                hasUnsavedChanges ||
                saveDraft.isPending ||
                Boolean(conflictState)
              }
            />
          </>
        }
        starterFields={
          <>
            <JourneyScheduleFields
              value={schedule}
              onChange={(value) => {
                setSchedule(value);
                schedulePreview.reset();
              }}
              errors={scheduleErrors}
              offsetOptions={offsetOptions}
              disabled={saveDraft.isPending}
            />

            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                className={secondary}
                disabled={schedulePreview.isPending}
                onClick={() => schedulePreview.mutate()}
              >
                <Calendar size={15} aria-hidden="true" />
                {schedulePreview.isPending
                  ? "Đang tính lịch…"
                  : "Xem các kỳ sắp tới"}
              </button>
              <button
                type="button"
                className={primary}
                disabled={!scheduleChanged || saveDraft.isPending}
                onClick={() => void handleSave(true)}
              >
                <Check size={15} aria-hidden="true" />
                Áp dụng lịch vào sơ đồ
              </button>
            </div>

            {schedulePreview.error && (
              <Notice>
                {readJourneyProblem(schedulePreview.error).message}
              </Notice>
            )}
            {schedulePreview.data && (
              <ul
                className="space-y-1.5 rounded-panel border border-line bg-surface-subtle p-3 text-xs"
                aria-label="Các kỳ sắp tới"
              >
                {schedulePreview.data.length === 0 && (
                  <li className="text-muted">Không còn kỳ sắp tới.</li>
                )}
                {schedulePreview.data.map((occurrence) => (
                  <li
                    key={occurrence.utcIso}
                    className="flex items-center justify-between gap-2"
                  >
                    <span className="inline-flex items-center gap-1.5 font-medium">
                      <Calendar
                        size={13}
                        className="text-primary"
                        aria-hidden="true"
                      />
                      {formatInstantInTimeZone(
                        occurrence.utcIso,
                        schedule.timeZone,
                      )}
                    </span>
                    <span className="rounded bg-neutral-soft px-1.5 py-0.5 text-neutral">
                      {occurrence.offset}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </>
        }
      />
    );
  }

  return (
    <div className="p-4 lg:p-6">
      <AdminPage
        title={journey.data.name}
        actions={
          <div className="flex flex-wrap gap-2">
            {back}
            {!journey.data.hasDraft && (
              <button
                type="button"
                className={primary}
                disabled={openDraft.isPending}
                onClick={() => openDraft.mutate()}
              >
                <FileEdit size={15} aria-hidden="true" />
                {openDraft.isPending ? "Đang mở bản nháp…" : "Mở bản nháp"}
              </button>
            )}
          </div>
        }
      >
        <div
          className={`${panel} flex flex-wrap items-center justify-between gap-3 p-4`}
        >
          {status}
          <div className="flex flex-wrap gap-2">{publishedLink}</div>
        </div>
        {journey.data.hasDraft ? (
          draft.error ? (
            <Notice>{readJourneyProblem(draft.error).message}</Notice>
          ) : (
            <p role="status" className="text-sm text-muted">
              Đang tải bản nháp Journey…
            </p>
          )
        ) : (
          <div className={`${panel} space-y-2 p-5 text-sm`}>
            <p className="font-semibold text-foreground">
              Journey hiện đang chạy theo cấu hình đã phát hành
            </p>
            <p className="text-muted">
              Chưa có bản nháp chỉnh sửa. Bấm <strong>Mở bản nháp</strong> để
              tạo bản sao chỉnh sửa từ cấu hình hiện hành, hoặc xem cấu hình và
              lịch sử kỳ chạy ở các nút phía trên.
            </p>
          </div>
        )}
      </AdminPage>
    </div>
  );
}
