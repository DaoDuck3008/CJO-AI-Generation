"use client";

import { useMemo, useState, type ReactNode } from "react";
import {
  useMutation,
  useQueries,
  useQuery,
  useQueryClient,
} from "@tanstack/react-query";
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Bot,
  Check,
  ChevronDown,
  CircleMinus,
  CirclePlus,
  FileEdit,
  FilePlus2,
  GitCompareArrows,
  MessageSquare,
  PencilLine,
  RotateCcw,
  X,
} from "lucide-react";
import Link from "next/link";
import { toast } from "react-toastify";
import {
  JourneyCanvas,
  type CanvasFocus,
} from "@/components/journeys/JourneyCanvas";
import {
  IconAction,
  IssueList,
  JourneyPills,
  JourneyWorkspace,
  StatusBadge,
  WorkspaceBanner,
  WorkspaceBar,
} from "@/components/journeys/JourneyWorkspace";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { panel, primary, secondary } from "@/components/ui/styles";
import { agentApi, proposalPath } from "@/lib/api/agent";
import { channelApi } from "@/lib/api/channelResources";
import { ApiError } from "@/lib/api/client";
import type { JourneyGraph } from "@/lib/api/journeyGraph";
import { journeysApi, readJourneyProblem } from "@/lib/api/journeys";
import { profileApi } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";
import {
  compareGraphs,
  describeSchedule,
  type DiffStatus,
  type FactChange,
  type ResourceNames,
} from "@/lib/journeyDiff";
import { agentOpenEvent } from "./AgentPanel";
import { ProposalStatusBadge, useRejectProposal } from "./proposalActions";

const changeStyle = {
  added: { Icon: CirclePlus, color: "text-success", name: "Thêm" },
  changed: { Icon: PencilLine, color: "text-warning", name: "Sửa" },
  removed: { Icon: CircleMinus, color: "text-danger", name: "Xóa" },
};
const views = {
  diff: "Thay đổi",
  before: "Bản gốc",
  after: "Bản AI",
} as const;
const noGraph: JourneyGraph = {
  timeZone: "Asia/Ho_Chi_Minh",
  segmentIds: [],
  nodes: [],
  edges: [],
};

export function ProposalReview({
  id,
  compare = false,
}: {
  id: string;
  compare?: boolean;
}) {
  const confirm = useConfirm();
  const client = useQueryClient();
  const [view, setView] = useState<keyof typeof views>("diff");
  const [selected, setSelected] = useState("");
  const [focus, setFocus] = useState<CanvasFocus>();
  const [sidebar, setSidebar] = useState(compare);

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
  const journey = useQuery({
    queryKey: ["journey", item?.journeyId],
    queryFn: () => journeysApi.get(item!.journeyId!),
    enabled: Boolean(item?.journeyId),
  });
  const before = compare ? diff.data?.before : undefined;
  const after = diff.data?.after ?? item?.payload.graph;
  const names = useResourceNames(before, before ? after : undefined);
  const comparison = useMemo(
    () => (before && after ? compareGraphs(before, after, names) : undefined),
    [before, after, names],
  );
  const { reject, pending: rejecting } = useRejectProposal();
  const apply = useMutation({
    mutationFn: () => agentApi.apply(id),
    onSuccess: (result) => {
      toast.success("Đã áp dụng vào bản nháp");
      void client.invalidateQueries({ queryKey: ["agent"] });
      void client.invalidateQueries({
        queryKey: ["journey", result.journeyId],
      });
      void client.invalidateQueries({
        queryKey: ["journey-draft", result.journeyId],
      });
      void client.invalidateQueries({ queryKey: ["journeys"] });
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409)
        void diff.refetch();
    },
  });

  const error = proposal.error ?? (compare ? diff.error : null);
  if (error)
    return (
      <section className="p-4 lg:p-6">
        <div className={`${panel} space-y-3 p-4`} role="alert">
          <p className="text-danger">{readJourneyProblem(error).message}</p>
          <button
            type="button"
            className={secondary}
            onClick={() =>
              void (proposal.isError ? proposal.refetch() : diff.refetch())
            }
          >
            <RotateCcw size={15} aria-hidden="true" /> Thử lại
          </button>
        </div>
      </section>
    );
  if (!item || !after || (compare && !diff.data))
    return (
      <p role="status" className="p-4 text-sm text-muted lg:p-6">
        Đang tải đề xuất…
      </p>
    );

  const { issues, valid } = proposal.data!.validation;
  const appliedId = apply.data?.journeyId ?? item.appliedJourneyId;
  const status = appliedId ? "APPLIED" : item.status;
  const conflict =
    apply.error instanceof ApiError && apply.error.status === 409;
  const stale = status === "PENDING" && (diff.data?.stale || conflict);
  const requestId =
    apply.error instanceof ApiError
      ? (apply.error.problem as { requestId?: unknown } | null)?.requestId
      : undefined;
  const path = proposalPath(id);
  const title = item.payload.name || journey.data?.name || "Đề xuất Journey";
  const segmentNames = (graph: JourneyGraph) =>
    graph.segmentIds
      .map(
        (segmentId) =>
          segments.data?.find((segment) => segment.id === segmentId)?.name ??
          `Segment ${segmentId}`,
      )
      .join(", ") || "Chưa chọn Segment";
  const shown = comparison
    ? { diff: comparison.merged, before: before!, after }[view]
    : after;

  async function applyDraft() {
    if (
      await confirm({
        status: "success",
        title: "Áp dụng đề xuất?",
        message:
          item!.kind === "CREATE"
            ? "CJO sẽ tạo Journey mới ở trạng thái bản nháp. Bạn phát hành riêng sau khi kiểm tra."
            : "CJO sẽ thay sơ đồ trong bản nháp hiện tại. Cấu hình đang phát hành giữ nguyên.",
        confirmLabel: "Áp dụng",
      })
    )
      apply.mutate();
  }

  /** Đưa sơ đồ tới bước, chuyển về sơ đồ gộp nếu bản đang xem không có bước đó. */
  function show(nodeId: string) {
    if (!shown.nodes.some((node) => node.id === nodeId)) setView("diff");
    setSelected(nodeId);
    setFocus({ id: nodeId, at: Date.now() });
  }

  const issueList = issues.length > 0 && (
    <IssueList issues={issues} graph={after} show={show} />
  );
  const hasSidebar = Boolean(comparison) || issues.length > 0;

  return (
    <JourneyWorkspace
      canvas={(insets) =>
        shown.nodes.length > 0 ? (
          <JourneyCanvas
            graph={shown}
            readOnly
            inspectReadOnly
            insets={insets}
            focus={focus}
            highlighted={selected}
            diff={view === "diff" ? comparison?.canvas : undefined}
            onInspect={(nodeId) => {
              setSelected(nodeId);
              if (!comparison?.canvas.nodes[nodeId]) return false;
              setSidebar(true);
              return true;
            }}
            starterFields={
              <div className="space-y-1">
                {describeSchedule(shown).map((line) => (
                  <p key={line}>{line}</p>
                ))}
              </div>
            }
          />
        ) : (
          <p className="absolute inset-0 grid place-items-center text-sm text-muted">
            Sơ đồ chưa có bước.
          </p>
        )
      }
      bar={
        <WorkspaceBar
          tone="ai"
          tag="Đề xuất AI"
          icon={Bot}
          title={title}
          badges={
            <>
              <ProposalStatusBadge status={status} stale={Boolean(stale)} />
              <StatusBadge
                icon={item.kind === "CREATE" ? FilePlus2 : FileEdit}
                color="bg-surface text-ai"
              >
                {item.kind === "CREATE"
                  ? "Journey mới"
                  : `Sửa từ bản nháp v${item.baseRevision}`}
              </StatusBadge>
            </>
          }
          actions={
            <>
              {item.conversationId && (
                <IconAction
                  icon={MessageSquare}
                  label="Mở hội thoại"
                  onClick={() =>
                    window.dispatchEvent(
                      new CustomEvent(agentOpenEvent, {
                        detail: item.conversationId,
                      }),
                    )
                  }
                />
              )}
              {status === "PENDING" && (
                <IconAction
                  icon={X}
                  label="Từ chối"
                  color="text-danger"
                  disabled={rejecting || apply.isPending}
                  onClick={() => void reject(id, title)}
                />
              )}
              {compare ? (
                <Link className={secondary} href={path}>
                  <ArrowLeft size={15} aria-hidden="true" /> Xem đề xuất
                </Link>
              ) : (
                item.kind === "UPDATE" && (
                  <Link className={secondary} href={`${path}/compare`}>
                    <GitCompareArrows size={15} aria-hidden="true" /> So sánh
                  </Link>
                )
              )}
              {appliedId ? (
                <Link className={primary} href={`/journeys/${appliedId}`}>
                  <FileEdit size={15} aria-hidden="true" /> Mở bản nháp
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
                      !valid
                    }
                  >
                    <Check size={15} aria-hidden="true" />
                    {apply.isPending ? "Đang áp dụng…" : "Áp dụng vào bản nháp"}
                  </button>
                )
              )}
            </>
          }
          pills={<JourneyPills graph={after} campaignId={item.campaignId} />}
          aside={
            <>
              {comparison && (
                <div
                  role="group"
                  aria-label="Bản đang xem"
                  className="flex rounded-control border border-ai/20 bg-surface/60 p-0.5"
                >
                  {(Object.keys(views) as (keyof typeof views)[]).map((key) => (
                    <button
                      key={key}
                      type="button"
                      aria-pressed={view === key}
                      onClick={() => setView(key)}
                      className={`h-6 rounded px-2.5 text-xs ${view === key ? "bg-surface font-medium text-ai shadow-sm" : "text-muted hover:text-foreground"}`}
                    >
                      {views[key]}
                    </button>
                  ))}
                </div>
              )}
              {hasSidebar && (
                <button
                  type="button"
                  aria-expanded={sidebar}
                  aria-controls="workspace-sidebar"
                  onClick={() => setSidebar((open) => !open)}
                  className={`inline-flex items-center gap-1.5 font-medium hover:text-primary ${!comparison && !valid ? "text-danger" : !comparison ? "text-warning" : "text-foreground"}`}
                >
                  {!comparison && (
                    <AlertTriangle size={13} aria-hidden="true" />
                  )}
                  {comparison
                    ? `${sidebar ? "Ẩn" : "Hiện"} danh sách thay đổi`
                    : `${issues.length} mục cần xem`}
                  <ChevronDown
                    size={13}
                    aria-hidden="true"
                    className={sidebar ? "rotate-180" : ""}
                  />
                </button>
              )}
            </>
          }
        >
          {stale && (
            <WorkspaceBanner tone="warning">
              Bản nháp đã thay đổi sau khi AI tạo đề xuất này nên không áp dụng
              được. Mở hội thoại và yêu cầu AI tạo lại từ bản nháp hiện tại.
            </WorkspaceBanner>
          )}
          {apply.error && !conflict && (
            <WorkspaceBanner tone="danger">
              {readJourneyProblem(apply.error).message}
              {typeof requestId === "string" && ` Mã yêu cầu: ${requestId}`}
            </WorkspaceBanner>
          )}
          {!compare && diff.error && (
            <WorkspaceBanner tone="danger">
              Chưa kiểm tra được bản nháp hiện tại nên tạm khóa nút áp dụng.{" "}
              <button
                type="button"
                className="font-medium underline"
                onClick={() => void diff.refetch()}
              >
                Thử lại
              </button>
            </WorkspaceBanner>
          )}
          {compare && !comparison && (
            <WorkspaceBanner tone="neutral">
              Đây là Journey mới nên chưa có bản gốc để so sánh.
            </WorkspaceBanner>
          )}
        </WorkspaceBar>
      }
      sidebarLabel={comparison ? "Danh sách thay đổi" : "Kết quả kiểm tra"}
      sidebar={
        hasSidebar &&
        sidebar && (
          <>
            {comparison && (
              <>
                <GeneralChanges
                  facts={[
                    {
                      label: "Segment",
                      before: segmentNames(before!),
                      after: segmentNames(after),
                    },
                    {
                      label: "Múi giờ",
                      before: before!.timeZone,
                      after: after.timeZone,
                    },
                  ].filter((fact) => fact.before !== fact.after)}
                />
                {comparison.nodes.length > 0 && (
                  <Group title="Bước">
                    {comparison.nodes.map((change) => (
                      <ChangeRow
                        key={change.id}
                        status={change.status}
                        name={change.name}
                        active={selected === change.id}
                        onClick={() => show(change.id)}
                      >
                        <Facts
                          facts={
                            change.status === "changed" && !change.facts.length
                              ? [
                                  {
                                    label: "Cấu hình",
                                    after: "Thay đổi chi tiết bên trong",
                                  },
                                ]
                              : change.facts
                          }
                        />
                      </ChangeRow>
                    ))}
                  </Group>
                )}
                {comparison.edges.length > 0 && (
                  <Group title="Đường nối">
                    {comparison.edges.map((change) => (
                      <ChangeRow
                        key={change.key}
                        status={change.status}
                        name={change.from}
                        onClick={() => show(change.sourceNodeId)}
                      >
                        <Facts
                          facts={[
                            {
                              label: "Đi tới",
                              before: change.before,
                              after: change.after,
                            },
                          ]}
                        />
                      </ChangeRow>
                    ))}
                  </Group>
                )}
                {!comparison.nodes.length &&
                  !comparison.edges.length &&
                  !diff.data!.metadataChanged && (
                    <p className="text-muted">
                      Hai bản có cùng cách chạy, không có thay đổi cần duyệt.
                    </p>
                  )}
                {comparison.moved > 0 && (
                  <p className="text-xs text-muted">
                    {comparison.moved} bước chỉ đổi vị trí trên sơ đồ, cách chạy
                    giữ nguyên.
                  </p>
                )}
              </>
            )}
            {issueList}
          </>
        )
      }
    />
  );
}

/** Tải tên kết nối, mẫu và thuộc tính xuất hiện trong hai bản. */
function useResourceNames(
  ...graphs: (JourneyGraph | null | undefined)[]
): ResourceNames {
  const nodes = graphs.flatMap((graph) => (graph ?? noGraph).nodes);
  const templates = new Map<string, [number, number]>();
  for (const node of nodes) {
    if (node.type !== "EMAIL" && node.type !== "ZNS") continue;
    const { templateId, templateVersion } = node.configuration;
    if (templateId && templateVersion)
      templates.set(`${templateId}/${templateVersion}`, [
        templateId,
        templateVersion,
      ]);
  }
  const connections = useQuery({
    queryKey: ["journey-connections"],
    queryFn: channelApi.connections,
    enabled: nodes.some((node) => node.type === "EMAIL" || node.type === "ZNS"),
  });
  const fields = useQuery({
    queryKey: ["journey-fields"],
    queryFn: profileApi.fields,
    enabled: nodes.some((node) => node.type === "CHECK_CONDITION"),
  });
  const pinned = useQueries({
    queries: [...templates.values()].map(([id, version]) => ({
      queryKey: ["journey-pinned-template", id, version],
      queryFn: () => channelApi.template(id, version),
    })),
    combine: combineTemplates,
  });
  return useMemo(
    () => ({
      connection: (id) =>
        connections.data?.find((item) => item.id === id)?.name ??
        `Kết nối ${id}`,
      template: (id, version) => {
        const name = pinned.find(
          (item) => item.id === id && item.version === version,
        )?.content.name;
        return `${name ?? `Mẫu ${id}`}${version ? ` (v${version})` : ""}`;
      },
      field: (id) =>
        fields.data?.find((item) => Number(item.id) === id)?.label ??
        `Trường ${id}`,
    }),
    [connections.data, fields.data, pinned],
  );
}

function combineTemplates(
  results: { data?: Awaited<ReturnType<typeof channelApi.template>> }[],
) {
  return results.flatMap(({ data }) => (data ? [data] : []));
}

function Group({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-1.5">
      <h2 className="font-semibold">{title}</h2>
      <ul className="-mx-2 space-y-0.5">{children}</ul>
    </section>
  );
}

function GeneralChanges({ facts }: { facts: FactChange[] }) {
  if (!facts.length) return null;
  return (
    <section className="space-y-1.5">
      <h2 className="font-semibold">Cấu hình chung</h2>
      <Facts facts={facts} />
    </section>
  );
}

function ChangeRow({
  status,
  name,
  active = false,
  onClick,
  children,
}: {
  status: DiffStatus;
  name: string;
  active?: boolean;
  onClick: () => void;
  children: ReactNode;
}) {
  const { Icon, color, name: action } = changeStyle[status];
  return (
    <li>
      <button
        type="button"
        ref={(element) => {
          if (active) element?.scrollIntoView({ block: "nearest" });
        }}
        aria-current={active || undefined}
        onClick={onClick}
        className={`flex w-full items-start gap-2 rounded-control px-2 py-1.5 text-left ${active ? "bg-primary-soft" : "hover:bg-surface-subtle"}`}
      >
        <Icon
          size={15}
          className={`mt-0.5 shrink-0 ${color}`}
          aria-hidden="true"
        />
        <span className="min-w-0 flex-1 space-y-1">
          <span className="block font-medium wrap-anywhere">
            <span className="sr-only">{action}: </span>
            {name}
          </span>
          {children}
        </span>
      </button>
    </li>
  );
}

function Facts({ facts }: { facts: FactChange[] }) {
  return facts.map((fact) => (
    <span key={fact.label} className="block text-xs wrap-anywhere">
      <span className="text-muted">{fact.label}: </span>
      {fact.before !== undefined && (
        <del className="text-danger">
          <span className="sr-only">trước là </span>
          {fact.before}
        </del>
      )}
      {fact.before !== undefined && fact.after !== undefined && (
        <ArrowRight
          size={11}
          className="mx-1 inline text-muted"
          aria-hidden="true"
        />
      )}
      {fact.after !== undefined && (
        <span
          className={
            fact.before === undefined ? "" : "font-medium text-success"
          }
        >
          {fact.after}
        </span>
      )}
    </span>
  ));
}
