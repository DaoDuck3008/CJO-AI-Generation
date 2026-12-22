"use client";

import {
  Activity,
  ArrowLeft,
  CheckCircle2,
  ChevronDown,
  CircleDashed,
  CircleDot,
  CirclePause,
  Clock,
  Eye,
  FileEdit,
  History,
  ListChecks,
  LoaderCircle,
  Plus,
  RefreshCw,
  Rocket,
  Save,
} from "lucide-react";
import { useConfirm } from "@/components/ui/ConfirmDialog";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { toast } from "react-toastify";
import {
  JourneyCanvas,
  type CanvasFocus,
  type CanvasHandle,
} from "@/components/journeys/JourneyCanvas";
import {
  IconAction,
  IssueList,
  JourneyPills,
  JourneyWorkspace,
  MetaPill,
  StatusBadge,
  WorkspaceBanner,
  WorkspaceBar,
} from "@/components/journeys/JourneyWorkspace";
import { AdminPage } from "@/components/admin/AdminPage";
import {
  defaultScheduleValue,
  type JourneyScheduleValue,
} from "@/components/journeys/JourneyScheduleFields";
import {
  findStarter,
  scheduleOf,
  useStarterSchedule,
} from "@/components/journeys/useStarterSchedule";
import { PendingProposalsPill } from "@/components/agent/proposalActions";
import { Notice } from "@/components/ui/Notice";
import { primary, secondary } from "@/components/ui/styles";
import {
  journeyGraphApi,
  type GraphIssue,
  type JourneyGraph,
} from "@/lib/api/journeyGraph";
import {
  journeysApi,
  readJourneyProblem,
  type JourneyDraft,
} from "@/lib/api/journeys";
import { apiRequest } from "@/lib/api/client";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

export function JourneyDetail({ journeyId }: { journeyId: string }) {
  const client = useQueryClient();
  const router = useRouter();
  const confirm = useConfirm();

  const journey = useQuery({
    queryKey: ["journey", journeyId],
    queryFn: () => journeysApi.get(journeyId),
  });

  const openPublished = Boolean(
    journey.data?.hasPublished && !journey.data.hasDraft,
  );

  useEffect(() => {
    if (openPublished && !journey.isFetching && !journey.isError) {
      router.replace(`/journeys/${journeyId}/published`);
    }
  }, [journey.isError, journey.isFetching, journeyId, openPublished, router]);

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
      setSchedule(scheduleOf(draft.data.graph));
    }
  }, [draft.data, localGraph]);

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
      setSchedule(scheduleOf(saved.graph));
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

  const canvas = useRef<CanvasHandle>(null);
  const [focus, setFocus] = useState<CanvasFocus>();
  const [sidebar, setSidebar] = useState(false);
  // Kết quả gắn với đúng sơ đồ đã kiểm tra, tự hết hiệu lực khi sơ đồ đổi.
  const [checked, setChecked] = useState<{
    graph: JourneyGraph;
    issues: GraphIssue[];
    sources?: Record<string, string>;
  }>();
  const check = useMutation({
    mutationFn: (graph: JourneyGraph) =>
      journeyGraphApi.validate(graph, "PUBLISH"),
    onSuccess: (result, graph) => {
      setChecked({
        graph,
        issues: result.issues,
        sources: result.interactionSources,
      });
      setSidebar(result.issues.length > 0);
    },
    onError: (error) => toast.error(readJourneyProblem(error).message),
  });
  const publish = useMutation({
    mutationFn: ({ revision }: { revision: number; graph: JourneyGraph }) =>
      apiRequest(`/api/v1/journeys/${journeyId}/publish`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ revision }),
      }),
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["journey", journeyId] });
      void client.invalidateQueries({ queryKey: ["campaign-journeys"] });
      void client.invalidateQueries({
        queryKey: ["journey-publication", journeyId],
      });
      router.push(`/journeys/${journeyId}/published`);
    },
    onError: (error, { graph }) => {
      const { issues } = readJourneyProblem(error);
      if (!issues.length) return;
      setChecked({ graph, issues });
      setSidebar(true);
    },
  });

  const starter = findStarter(localGraph);
  const starterSchedule = useStarterSchedule({
    graph: localGraph,
    value: schedule,
    onChange: setSchedule,
    onApply: (graph, value) => {
      setLocalGraph(graph);
      setSchedule(value);
    },
    disabled: saveDraft.isPending,
  });
  const scheduleChanged = starterSchedule.changed;

  async function handleSave() {
    if (!localGraph || saveDraft.isPending) return;
    const graph = await starterSchedule.resolve();
    if (!graph) {
      toast.error("Kiểm tra lại cấu hình lịch trong bước STARTER.");
      return;
    }
    setLocalGraph(graph);
    setSchedule(scheduleOf(graph));
    saveDraft.mutate({ revision: localRevision, graph });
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
    setSchedule(scheduleOf(latest.graph));
    setConflictState(null);
    toast.success(`Đã nạp bản nháp v${latest.revision}`);
  }

  const back = journey.data && (
    <Link href={`/campaigns/${journey.data.campaignId}`} className={secondary}>
      <ArrowLeft size={15} aria-hidden="true" /> Về Campaign
    </Link>
  );

  if (!journey.data || !journey.data.hasDraft || !draft.data || !localGraph) {
    const error =
      journey.error ?? (journey.data?.hasDraft ? draft.error : null);
    return (
      <div className="p-4 lg:p-6">
        <AdminPage title={journey.data?.name ?? "Journey"} actions={back}>
          {error ? (
            <div className="space-y-2">
              <Notice>{readJourneyProblem(error).message}</Notice>
              <button
                type="button"
                className={secondary}
                onClick={() =>
                  void (journey.error ? journey.refetch() : draft.refetch())
                }
              >
                <RefreshCw size={15} aria-hidden="true" /> Thử lại
              </button>
            </div>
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
              {openPublished
                ? "Đang mở cấu hình đã phát hành…"
                : "Đang tải Journey…"}
            </p>
          )}
        </AdminPage>
      </div>
    );
  }

  const { data: summary } = journey;
  const savedDraft = draft.data;
  const unsaved =
    scheduleChanged ||
    JSON.stringify(localGraph) !== JSON.stringify(savedDraft.graph);
  const running = summary.status === "ACTIVE";
  const result = checked?.graph === localGraph ? checked : undefined;
  const issues = result?.issues ?? [];
  const updatedAt = formatInstantInTimeZone(
    savedDraft.updatedAt,
    localGraph.timeZone,
  );
  // Backend chỉ nhận phát hành bản đã lưu, khi Journey không còn chạy.
  const blocked = conflictState
    ? "Xử lý xung đột trước khi phát hành"
    : unsaved
      ? "Lưu bản nháp trước khi phát hành"
      : running
        ? "Dừng Journey trước khi phát hành lại"
        : undefined;

  function show(nodeId: string) {
    setFocus({ id: nodeId, at: Date.now() });
  }

  async function publishDraft() {
    if (
      await confirm({
        status: "success",
        title: "Phát hành Journey?",
        message: `Hệ thống sẽ kiểm tra và phát hành cấu hình từ bản nháp v${localRevision} đã lưu.`,
        confirmLabel: "Phát hành",
      })
    )
      publish.mutate({ revision: localRevision, graph: localGraph! });
  }

  return (
    <JourneyWorkspace
      canvas={(insets) => (
        <JourneyCanvas
          ref={canvas}
          graph={localGraph}
          insets={insets}
          focus={focus}
          highlighted={sidebar && issues.length ? focus?.id : undefined}
          interactionSources={result?.sources}
          onChange={(graph) => {
            if (!starter && findStarter(graph)) setSchedule(scheduleOf(graph));
            setLocalGraph(graph);
          }}
          starterFields={starterSchedule.fields}
        />
      )}
      bar={
        <WorkspaceBar
          tone="draft"
          tag={`Bản nháp v${localRevision}`}
          icon={FileEdit}
          title={summary.name}
          badges={
            running ? (
              <StatusBadge icon={Activity} color="bg-success-soft text-success">
                Đang chạy bản đã phát hành
              </StatusBadge>
            ) : summary.hasPublished ? (
              <StatusBadge
                icon={CirclePause}
                color="bg-warning-soft text-warning"
              >
                Đang dừng
              </StatusBadge>
            ) : (
              <StatusBadge icon={CircleDashed} color="bg-surface text-neutral">
                Chưa phát hành
              </StatusBadge>
            )
          }
          actions={
            <>
              {summary.hasPublished && (
                <>
                  <IconAction
                    icon={Eye}
                    label="Xem cấu hình đã phát hành"
                    href={`/journeys/${journeyId}/published`}
                  />
                  <IconAction
                    icon={History}
                    label="Lịch sử kỳ chạy"
                    href={`/journeys/${journeyId}/runs`}
                  />
                  <span className="h-6 w-px bg-primary/20" aria-hidden="true" />
                </>
              )}
              <IconAction
                icon={Plus}
                label="Thêm bước"
                onClick={() => canvas.current?.addStep()}
              />
              <IconAction
                icon={check.isPending ? LoaderCircle : ListChecks}
                spinning={check.isPending}
                label={
                  scheduleChanged
                    ? "Áp dụng lịch trong bước bắt đầu rồi mới kiểm tra"
                    : "Kiểm tra sơ đồ"
                }
                disabled={check.isPending || scheduleChanged}
                onClick={() => check.mutate(localGraph)}
              />
              <IconAction
                icon={saveDraft.isPending ? LoaderCircle : Save}
                spinning={saveDraft.isPending}
                label={
                  saveDraft.isPending
                    ? "Đang lưu…"
                    : unsaved
                      ? "Lưu bản nháp"
                      : "Đã lưu"
                }
                dot={unsaved}
                disabled={!unsaved || saveDraft.isPending}
                onClick={() => void handleSave()}
              />
              <button
                type="button"
                className={primary}
                disabled={
                  Boolean(blocked) || saveDraft.isPending || publish.isPending
                }
                title={blocked}
                onClick={() => void publishDraft()}
              >
                <Rocket size={15} aria-hidden="true" />
                {publish.isPending ? "Đang phát hành…" : "Phát hành"}
              </button>
            </>
          }
          pills={
            <>
              <JourneyPills
                graph={localGraph}
                campaignId={summary.campaignId}
              />
              <PendingProposalsPill journeyId={journeyId} />
              <MetaPill icon={Clock} label="Lưu lần cuối">
                {updatedAt}
              </MetaPill>
            </>
          }
          aside={
            <>
              {blocked && (
                <span className="inline-flex items-center gap-1.5 font-medium text-warning">
                  <CircleDot size={13} aria-hidden="true" />
                  {running && !unsaved && !conflictState ? (
                    <Link
                      href={`/journeys/${journeyId}/published`}
                      className="underline underline-offset-2"
                    >
                      {blocked}
                    </Link>
                  ) : (
                    blocked
                  )}
                </span>
              )}
              {result &&
                (issues.length ? (
                  <button
                    type="button"
                    aria-expanded={sidebar}
                    aria-controls="workspace-sidebar"
                    onClick={() => setSidebar((open) => !open)}
                    className="inline-flex items-center gap-1.5 font-medium text-warning hover:text-foreground"
                  >
                    <ListChecks size={13} aria-hidden="true" />
                    {issues.length} mục cần xem
                    <ChevronDown
                      size={13}
                      aria-hidden="true"
                      className={sidebar ? "rotate-180" : ""}
                    />
                  </button>
                ) : (
                  <span className="inline-flex items-center gap-1.5 font-medium text-success">
                    <CheckCircle2 size={13} aria-hidden="true" />
                    Sơ đồ hợp lệ
                  </span>
                ))}
            </>
          }
        >
          {publish.error && (
            <WorkspaceBanner tone="danger">
              {readJourneyProblem(publish.error).message}
            </WorkspaceBanner>
          )}
          {conflictState && (
            <WorkspaceBanner tone="danger">
              <p>
                {conflictState.message} Máy chủ đang có
                {conflictState.currentRevision !== undefined
                  ? ` v${conflictState.currentRevision}`
                  : " bản mới hơn"}
                , bạn đang sửa từ v{localRevision}. Nội dung bạn đang sửa vẫn
                được giữ trên trình duyệt.
              </p>
              {conflictState.latestDraft && (
                <p className="mt-1 text-xs">
                  Bản trên máy chủ có{" "}
                  {conflictState.latestDraft.graph.nodes.length} bước,{" "}
                  {conflictState.latestDraft.graph.segmentIds.length} Segment,
                  lưu lúc{" "}
                  {formatInstantInTimeZone(
                    conflictState.latestDraft.updatedAt,
                    conflictState.latestDraft.graph.timeZone,
                  )}
                  .
                </p>
              )}
              <div className="mt-2 flex flex-wrap gap-2">
                {conflictState.latestDraft ? (
                  <button
                    type="button"
                    className="inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-danger bg-danger px-3 text-sm font-medium text-white hover:opacity-90"
                    onClick={() => void handleConfirmDiscardLocal()}
                  >
                    Bỏ thay đổi của tôi, dùng v
                    {conflictState.latestDraft.revision}
                  </button>
                ) : (
                  <button
                    type="button"
                    className={secondary}
                    disabled={loadLatestForCompare.isPending}
                    onClick={() => loadLatestForCompare.mutate()}
                  >
                    <RefreshCw size={14} aria-hidden="true" />
                    {loadLatestForCompare.isPending
                      ? "Đang tải…"
                      : "Xem bản trên máy chủ"}
                  </button>
                )}
              </div>
            </WorkspaceBanner>
          )}
        </WorkspaceBar>
      }
      sidebarLabel="Kết quả kiểm tra"
      sidebar={
        sidebar &&
        issues.length > 0 && (
          <IssueList issues={issues} graph={localGraph} show={show} />
        )
      }
    />
  );
}
