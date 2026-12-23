"use client";

import { useConfirm } from "@/components/ui/ConfirmDialog";

import {
  memo,
  useCallback,
  useEffect,
  useImperativeHandle,
  useMemo,
  useRef,
  useState,
  type ReactNode,
  type Ref,
  type RefObject,
} from "react";
import {
  Background,
  Controls,
  Handle,
  Position,
  ReactFlow,
  useReactFlow,
  useUpdateNodeInternals,
  type Node,
  type NodeProps,
  type ReactFlowInstance,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import {
  AlertCircle,
  CalendarClock,
  CheckCircle2,
  Repeat,
  Hourglass,
  Clock,
  GitBranch,
  MousePointerClick,
  Mail,
  MessageSquare,
  Plus,
  Pencil,
  Trash2,
  CircleStop,
  LoaderCircle,
} from "lucide-react";
import { Drawer } from "@/components/admin/Drawer";
import { NodeFields } from "@/components/journeys/NodeFields";
import {
  input,
  primary,
  secondary,
  squareButton,
} from "@/components/ui/styles";
import type {
  JourneyGraph,
  JourneyNode,
  NodeType,
} from "@/lib/api/journeyGraph";
import { edgeKey, type CanvasDiff, type DiffStatus } from "@/lib/journeyDiff";
import { getOutputPorts } from "@/lib/journeyGraph";

const labels: Record<NodeType, string> = {
  SCHEDULED: "Bắt đầu theo lịch",
  RECURRING: "Bắt đầu định kỳ",
  WAIT_DURATION: "Chờ theo thời lượng",
  WAIT_UNTIL_TIME: "Chờ tới thời điểm",
  CHECK_CONDITION: "Kiểm tra điều kiện",
  CHECK_INTERACTION: "Kiểm tra tương tác",
  EMAIL: "Email",
  ZNS: "ZNS",
};

export const visuals = {
  SCHEDULED: {
    name: "STARTER",
    icon: CalendarClock,
    color: "border-blue-300 bg-blue-50 text-blue-900",
  },
  RECURRING: {
    name: "STARTER · RECURRING",
    icon: Repeat,
    color: "border-indigo-300 bg-indigo-50 text-indigo-900",
  },
  WAIT_DURATION: {
    name: "WAIT DURATION",
    icon: Hourglass,
    color: "border-amber-300 bg-amber-50 text-amber-900",
  },
  WAIT_UNTIL_TIME: {
    name: "WAIT UNTIL TIME",
    icon: Clock,
    color: "border-orange-300 bg-orange-50 text-orange-900",
  },
  CHECK_CONDITION: {
    name: "CHECK CONDITION",
    icon: GitBranch,
    color: "border-violet-300 bg-violet-50 text-violet-900",
  },
  CHECK_INTERACTION: {
    name: "CHECK INTERACTION",
    icon: MousePointerClick,
    color: "border-fuchsia-300 bg-fuchsia-50 text-fuchsia-900",
  },
  EMAIL: {
    name: "EMAIL",
    icon: Mail,
    color: "border-emerald-300 bg-emerald-50 text-emerald-900",
  },
  ZNS: {
    name: "ZNS",
    icon: MessageSquare,
    color: "border-cyan-300 bg-cyan-50 text-cyan-900",
  },
};
type Branch = { sourceNodeId: string; branchKey: string };
type RuntimeNodeMetrics = { active: number; completed: number; failed: number };
type CanvasNode = Node<{
  step: JourneyNode;
  metrics?: RuntimeNodeMetrics;
  diff?: DiffStatus | "same";
  openPorts: string[];
  onAdd?: (branch: Branch) => void;
}>;

const diffStyles = {
  added: { name: "Mới", card: "ring-2 ring-success", tag: "bg-success" },
  changed: { name: "Đã sửa", card: "ring-2 ring-warning", tag: "bg-warning" },
  removed: {
    name: "Đã xóa",
    card: "border-dashed opacity-70 ring-2 ring-danger/60",
    tag: "bg-danger",
  },
};

export type CanvasInsets = { top: number; right: number; bottom: number };
export type CanvasFocus = { id: string; at: number };
export type CanvasHandle = { addStep: () => void };
/** Form lịch của bước bắt đầu. Trang giữ giá trị nhập, sơ đồ quyết định lúc chốt. */
export type StarterForm = {
  fields: ReactNode;
  differs: (graph: JourneyGraph) => boolean;
  resolve: (graph: JourneyGraph) => Promise<JourneyGraph | null>;
  reset: (graph: JourneyGraph) => void;
};
/** Bản sao đang sửa trong drawer, chỉ ghi vào sơ đồ khi người dùng chốt. */
type Working = { graph: JourneyGraph; initial: JourneyGraph; adding: boolean };

/** Giữ sơ đồ trong vùng không bị thanh nổi che và đưa bước được chọn vào giữa. */
function CanvasView({
  insets,
  focus,
  touched,
}: {
  insets: CanvasInsets;
  focus?: CanvasFocus;
  touched: RefObject<boolean>;
}) {
  const { fitView } = useReactFlow();
  const { top, right, bottom } = insets;
  useEffect(() => {
    // Người dùng đã tự di chuyển sơ đồ thì giữ nguyên góc nhìn của họ.
    if (touched.current) return;
    const frame = requestAnimationFrame(
      () =>
        void fitView({
          padding: {
            top: `${top}px`,
            right: `${right}px`,
            bottom: `${bottom}px`,
            left: "24px",
          },
          minZoom: 0.2,
          maxZoom: 1,
        }),
    );
    return () => cancelAnimationFrame(frame);
  }, [fitView, touched, top, right, bottom]);
  useEffect(() => {
    if (!focus) return;
    void fitView({
      nodes: [{ id: focus.id }],
      padding: {
        top: `${top}px`,
        right: `${right}px`,
        bottom: `${bottom}px`,
        left: "24px",
      },
      minZoom: 0.8,
      maxZoom: 1,
      duration: window.matchMedia("(prefers-reduced-motion: reduce)").matches
        ? 0
        : 300,
    });
    // Chỉ di chuyển khi người dùng chọn bước, không phải khi vùng nổi đổi kích thước.
  }, [focus]);
  return null;
}

const JourneyNodeCard = memo(function JourneyNodeCard({
  id,
  data,
  selected,
}: NodeProps<CanvasNode>) {
  const update = useUpdateNodeInternals();
  const ports = getOutputPorts(data.step);
  const portKey = ports.map((port) => port.branchKey).join("|");
  useEffect(() => {
    update(id);
  }, [id, portKey, update]);
  const isCondition = data.step.type === "CHECK_CONDITION";
  const visual = visuals[data.step.type];
  const Icon = visual.icon;
  const changed =
    data.diff && data.diff !== "same" ? diffStyles[data.diff] : undefined;
  return (
    <div
      className={`relative min-w-44 rounded-lg border px-3 py-2 shadow-sm ${visual.color} ${isCondition ? "w-48" : ""} ${changed?.card ?? ""} ${data.diff === "same" ? "opacity-60" : ""} ${selected ? "outline-2 outline-offset-4 outline-primary" : ""}`}
    >
      {changed && (
        <span
          className={`absolute -top-2.5 right-2 rounded-full px-2 text-xs leading-5 font-medium text-white ${changed.tag}`}
        >
          {changed.name}
        </span>
      )}
      {data.step.type !== "SCHEDULED" && data.step.type !== "RECURRING" && (
        <Handle type="target" position={Position.Left} />
      )}
      <p className="flex items-center gap-2 text-xs font-semibold">
        <Icon size={16} aria-hidden="true" />
        {visual.name}
      </p>
      <p className="font-medium">{data.step.label || labels[data.step.type]}</p>
      {data.metrics && (
        <p className="mt-1 flex gap-2.5 text-xs font-medium">
          <span
            className="inline-flex items-center gap-1"
            title="Khách đang ở bước này"
          >
            <Clock size={12} aria-label="Đang chờ" />
            {data.metrics.active}
          </span>
          <span
            className="inline-flex items-center gap-1"
            title="Khách đã qua bước này"
          >
            <CheckCircle2 size={12} aria-label="Đã qua" />
            {data.metrics.completed}
          </span>
          {data.metrics.failed > 0 && (
            <span
              className="inline-flex items-center gap-1 text-danger"
              title="Khách lỗi ở bước này"
            >
              <AlertCircle size={12} aria-label="Lỗi" />
              {data.metrics.failed}
            </span>
          )}
        </p>
      )}
      {isCondition &&
        ports.map((port, index) => (
          <Handle
            key={port.branchKey}
            id={port.branchKey}
            type="source"
            position={Position.Right}
            style={{
              top: `${((index + 1) / (ports.length + 1)) * 100}%`,
              width: 4,
              height: 4,
            }}
          />
        ))}
      {!isCondition &&
        ports.map((port) => (
          <div
            className="relative min-h-5 py-1 pr-3 text-right text-xs"
            key={port.branchKey}
          >
            {port.kind !== "NEXT" && port.label}
            <Handle
              id={port.branchKey}
              type="source"
              position={Position.Right}
            />
            {data.onAdd && data.openPorts.includes(port.branchKey) && (
              <button
                type="button"
                className="nodrag nopan group absolute top-1/2 -right-9 z-10 grid size-6 -translate-y-1/2 place-items-center rounded-full border border-line bg-surface text-primary shadow-sm"
                aria-label={`ADD NEXT STEP · ${port.label}`}
                onClick={(event) => {
                  event.stopPropagation();
                  data.onAdd?.({ sourceNodeId: id, branchKey: port.branchKey });
                }}
              >
                <Plus size={14} aria-hidden="true" />
                <span className="pointer-events-none absolute bottom-full mb-1 hidden whitespace-nowrap rounded bg-slate-900 px-2 py-1 text-white group-hover:block group-focus-visible:block">
                  ADD NEXT STEP
                </span>
              </button>
            )}
          </div>
        ))}
    </div>
  );
});

type BranchEndNode = Node<{
  label: string;
  terminal: boolean;
  onAdd?: () => void;
}>;

const BranchEnd = memo(function BranchEnd({ data }: NodeProps<BranchEndNode>) {
  return (
    <div className="flex h-8 items-center gap-2 rounded-control border border-line bg-surface px-2 text-xs shadow-sm">
      <Handle
        type="target"
        position={Position.Left}
        isConnectable={false}
        className="opacity-0"
      />
      <span className="max-w-40 truncate" title={data.label}>
        {data.label}
      </span>
      {data.terminal && (
        <span className="inline-flex items-center gap-1 text-muted">
          <CircleStop size={14} aria-hidden="true" /> Kết thúc
        </span>
      )}
      {data.onAdd && (
        <button
          type="button"
          aria-label={`Thêm bước cho nhánh ${data.label}`}
          title="Thêm bước"
          className="nodrag nopan grid size-5 shrink-0 place-items-center rounded-full border border-line text-primary hover:bg-selected"
          onClick={(event) => {
            event.stopPropagation();
            data.onAdd?.();
          }}
        >
          <Plus size={14} aria-hidden="true" />
        </button>
      )}
    </div>
  );
});

function branchPosition(
  position: JourneyNode["position"],
  index: number,
  count: number,
) {
  return {
    x: position.x + 240,
    y: position.y + 16 + (index - (count - 1) / 2) * 62,
  };
}

const nodeTypes = { journey: JourneyNodeCard, branchEnd: BranchEnd };
const minZoom = 1.5;
const cardSize = { width: 180, height: 72 };
const slots = [0, -110, 110, -220, 220]
  .flatMap((y) => [0, -230, 230, -460, 460].map((x) => ({ x, y })))
  .sort((a, b) => Math.hypot(a.x, a.y) - Math.hypot(b.x, b.y));

function makeNode(
  type: NodeType,
  position: JourneyNode["position"],
): JourneyNode {
  const base = { id: crypto.randomUUID(), label: labels[type], position };
  switch (type) {
    case "RECURRING":
      return { ...base, type, configuration: { schedules: [] } };
    case "WAIT_DURATION":
      return { ...base, type, configuration: { unit: "DAYS" } };
    case "CHECK_CONDITION":
      return { ...base, type, configuration: { paths: [] } };
    default:
      return { ...base, type, configuration: {} };
  }
}

export function JourneyCanvas({
  graph,
  onChange,
  readOnly = false,
  inspectReadOnly = false,
  insets,
  focus,
  highlighted,
  diff,
  onInspect,
  starterFields,
  starterForm,
  interactionSources,
  ref,
  runtimeMetrics,
}: {
  graph: JourneyGraph;
  onChange?: (graph: JourneyGraph) => void;
  readOnly?: boolean;
  inspectReadOnly?: boolean;
  /** Có giá trị khi sơ đồ phủ kín vùng chứa và bị các khối nổi che một phần. */
  insets?: CanvasInsets;
  focus?: CanvasFocus;
  /** Bước đang chọn ở danh sách bên ngoài sơ đồ. */
  highlighted?: string;
  diff?: CanvasDiff;
  /** Trả true khi trang tự xử lý bước được bấm thay cho drawer chi tiết. */
  onInspect?: (nodeId: string) => boolean;
  /** Nội dung chỉ đọc của bước bắt đầu. */
  starterFields?: ReactNode;
  starterForm?: StarterForm;
  /** Bước gửi nguồn do lần kiểm tra gần nhất suy ra. */
  interactionSources?: Record<string, string>;
  ref?: Ref<CanvasHandle>;
  runtimeMetrics?: Record<string, RuntimeNodeMetrics>;
}) {
  const confirm = useConfirm();
  const [selected, setSelected] = useState("");
  const [working, setWorking] = useState<Working | null>(null);
  const [committing, setCommitting] = useState(false);
  const flow = useRef<Pick<
    ReactFlowInstance,
    "screenToFlowPosition" | "getZoom" | "setCenter"
  > | null>(null);
  const frame = useRef<HTMLDivElement>(null);
  const editing = working !== null;
  const shown = working?.graph ?? graph;
  const [dragPositions, setDragPositions] = useState<
    Map<string, JourneyNode["position"]>
  >(() => new Map());
  const [actions, setActions] = useState<{
    id: string;
    x: number;
    y: number;
  }>();
  const actionPanel = useRef<HTMLDivElement>(null);
  const actionTrigger = useRef<HTMLElement | null>(null);
  useEffect(() => {
    if (!actions) return;
    actionPanel.current?.querySelector("button")?.focus();
    function dismiss(event: PointerEvent) {
      if (!actionPanel.current?.contains(event.target as HTMLElement))
        setActions(undefined);
    }
    function escape(event: KeyboardEvent) {
      if (event.key === "Escape") {
        setActions(undefined);
        actionTrigger.current?.focus();
      }
    }
    window.addEventListener("pointerdown", dismiss);
    window.addEventListener("keydown", escape);
    return () => {
      window.removeEventListener("pointerdown", dismiss);
      window.removeEventListener("keydown", escape);
    };
  }, [actions]);
  const [palette, setPalette] = useState<Branch | "standalone" | null>(null);
  const openPalette = useCallback((branch: Branch | "standalone") => {
    setSelected("");
    setWorking(null);
    setActions(undefined);
    setPalette(branch);
  }, []);
  useImperativeHandle(
    ref,
    () => ({ addStep: () => openPalette("standalone") }),
    [openPalette],
  );
  const touched = useRef(false);
  const wide = inspectReadOnly || Boolean(insets);
  const node = shown.nodes.find((item) => item.id === selected);
  const hasStarter = graph.nodes.some(
    (item) => item.type === "SCHEDULED" || item.type === "RECURRING",
  );
  const starter = node?.type === "SCHEDULED" || node?.type === "RECURRING";

  const baseNodes = useMemo<CanvasNode[]>(
    () =>
      graph.nodes.map((item) => ({
        id: item.id,
        position: item.position,
        type: "journey",
        data: {
          step: item,
          metrics: runtimeMetrics?.[item.id],
          diff: diff && (diff.nodes[item.id] ?? "same"),
          openPorts: getOutputPorts(item)
            .filter(
              (port) =>
                !graph.edges.some(
                  (edge) =>
                    edge.sourceNodeId === item.id &&
                    edge.branchKey === port.branchKey,
                ),
            )
            .map((port) => port.branchKey),
          onAdd: readOnly ? undefined : openPalette,
        },
        selected: item.id === (selected || highlighted),
        draggable: !readOnly,
      })),
    [
      graph.nodes,
      graph.edges,
      openPalette,
      readOnly,
      selected,
      highlighted,
      runtimeMetrics,
      diff,
    ],
  );
  // Vị trí trong lúc kéo chỉ thuộc canvas. Graph bản nháp cập nhật khi thả.
  const positionedNodes = dragPositions.size
    ? baseNodes.map((item) => {
        const position = dragPositions.get(item.id);
        return position ? { ...item, position, dragging: true } : item;
      })
    : baseNodes;
  const { paths, flowEdges } = useMemo(() => {
    const nodesById = new Map(graph.nodes.map((item) => [item.id, item]));
    const paths = graph.nodes.flatMap((item) => {
      if (item.type !== "CHECK_CONDITION") return [];
      const ports = getOutputPorts(item);
      return ports.flatMap((port, index) => {
        const branch = { sourceNodeId: item.id, branchKey: port.branchKey };
        const edge = graph.edges.find(
          (edge) =>
            edge.sourceNodeId === item.id && edge.branchKey === port.branchKey,
        );
        if (edge?.targetNodeId || (readOnly && !edge?.terminal)) return [];
        const marker: BranchEndNode = {
          // Các điểm cuối chỉ có trên canvas, không ghi vào graph.
          id: `branch-end:${item.id}:${port.branchKey}`,
          type: "branchEnd",
          position: branchPosition(item.position, index, ports.length),
          data: {
            label: port.label,
            terminal: Boolean(edge?.terminal),
            onAdd:
              readOnly || edge?.terminal
                ? undefined
                : () => openPalette(branch),
          },
          draggable: false,
          selectable: false,
          focusable: false,
          connectable: false,
        };
        return [{ marker, branch, index, count: ports.length }];
      });
    });
    const connectedEdges = graph.edges.flatMap((edge) => {
      const source = nodesById.get(edge.sourceNodeId);
      if (!source || !edge.targetNodeId) return [];
      const port = getOutputPorts(source).find(
        (port) => port.branchKey === edge.branchKey,
      );
      return [
        {
          id: JSON.stringify([edge.sourceNodeId, edge.branchKey]),
          source: source.id,
          sourceHandle: edge.branchKey,
          target: edge.targetNodeId,
          label:
            port?.kind === "NEXT" ? undefined : (port?.label ?? edge.branchKey),
          style: diff?.addedEdges.has(edgeKey(edge))
            ? { stroke: "var(--color-success)", strokeWidth: 2.5 }
            : undefined,
        },
      ];
    });
    const stubs = paths.map(({ marker, branch }) => ({
      id: marker.id,
      source: branch.sourceNodeId,
      sourceHandle: branch.branchKey,
      target: marker.id,
      selectable: false,
    }));
    const removedEdges = (diff?.removedEdges ?? []).flatMap((edge) => {
      const source = nodesById.get(edge.sourceNodeId);
      if (!source || !edge.targetNodeId || !nodesById.has(edge.targetNodeId))
        return [];
      // Nhánh đã bị xóa khỏi bước thì vẽ từ cổng đầu tiên của bước.
      const port = getOutputPorts(source).find(
        (item) => item.branchKey === edge.branchKey,
      );
      return [
        {
          id: `removed:${edgeKey(edge)}`,
          source: source.id,
          sourceHandle: port?.branchKey ?? getOutputPorts(source)[0]?.branchKey,
          target: edge.targetNodeId,
          selectable: false,
          style: {
            stroke: "var(--color-danger)",
            strokeWidth: 2,
            strokeDasharray: "6 5",
          },
        },
      ];
    });
    return {
      paths,
      flowEdges: [...removedEdges, ...connectedEdges, ...stubs],
    };
  }, [graph.edges, graph.nodes, openPalette, readOnly, diff]);
  const flowNodes = useMemo(
    () => [
      ...positionedNodes,
      ...paths.map(({ marker, branch, index, count }) => {
        const moving = dragPositions.get(branch.sourceNodeId);
        return moving
          ? { ...marker, position: branchPosition(moving, index, count) }
          : marker;
      }),
    ],
    [positionedNodes, paths, dragPositions],
  );

  const actionNode = graph.nodes.find((item) => item.id === actions?.id);

  async function deleteNode(id: string) {
    setActions(undefined);
    if (
      !(await confirm({
        status: "error",
        title: "Xóa bước?",
        message:
          "Bước này và các đường nối liên quan sẽ bị xóa khỏi sơ đồ bản nháp.",
        confirmLabel: "Xóa bước",
      }))
    ) {
      actionTrigger.current?.focus();
      return;
    }
    onChange?.({
      ...graph,
      nodes: graph.nodes.filter((item) => item.id !== id),
      edges: graph.edges.filter(
        (edge) => edge.sourceNodeId !== id && edge.targetNodeId !== id,
      ),
    });
  }

  function add(type: NodeType) {
    const branch = palette === "standalone" ? null : palette;
    const source = graph.nodes.find((item) => item.id === branch?.sourceNodeId);
    const portIndex = source
      ? getOutputPorts(source).findIndex(
          (port) => port.branchKey === branch?.branchKey,
        )
      : 0;
    const position =
      source?.type === "CHECK_CONDITION"
        ? branchPosition(
            source.position,
            portIndex,
            getOutputPorts(source).length,
          )
        : source
          ? {
              x: source.position.x + 290,
              y: source.position.y + portIndex * 125,
            }
          : freeSpot();
    const added = makeNode(type, position);
    const next: JourneyGraph = {
      ...graph,
      nodes: [...graph.nodes, added],
      edges: branch
        ? [
            ...graph.edges,
            { ...branch, targetNodeId: added.id, terminal: false },
          ]
        : graph.edges,
    };
    setPalette(null);
    startEditing(added.id, next, true);
  }

  /** Vùng sơ đồ người dùng đang nhìn thấy, trừ phần bị các khối nổi che. */
  function visibleArea() {
    const bounds = frame.current?.getBoundingClientRect();
    if (!bounds || !flow.current) return;
    const start = flow.current.screenToFlowPosition({
      x: bounds.left,
      y: bounds.top + (insets?.top ?? 0),
    });
    const end = flow.current.screenToFlowPosition({
      x: bounds.right - (insets?.right ?? 0),
      y: bounds.bottom - (insets?.bottom ?? 0),
    });
    return { start, end };
  }

  function inside(
    position: JourneyNode["position"],
    area: NonNullable<ReturnType<typeof visibleArea>>,
  ) {
    return (
      position.x >= area.start.x &&
      position.y >= area.start.y &&
      position.x + cardSize.width <= area.end.x &&
      position.y + cardSize.height <= area.end.y
    );
  }

  /** Tâm khung nhìn, hoặc chỗ trống gần nhất nếu tâm đã có bước khác. */
  function freeSpot() {
    const area = visibleArea();
    if (!area) return { x: 80, y: 80 + graph.nodes.length * 125 };
    const center = {
      x: Math.round((area.start.x + area.end.x - cardSize.width) / 2),
      y: Math.round((area.start.y + area.end.y - cardSize.height) / 2),
    };
    return (
      slots
        .map(({ x, y }) => ({ x: center.x + x, y: center.y + y }))
        .find(
          (spot) =>
            inside(spot, area) &&
            graph.nodes.every(
              ({ position }) =>
                Math.abs(position.x - spot.x) >= cardSize.width + 20 ||
                Math.abs(position.y - spot.y) >= cardSize.height + 20,
            ),
        ) ?? center
    );
  }

  /** Bước thêm từ một nhánh đứng cạnh bước nguồn, nên có thể nằm ngoài khung nhìn. */
  function reveal(position: JourneyNode["position"]) {
    touched.current = true;
    const area = visibleArea();
    if (!area || !flow.current || inside(position, area)) return;
    const zoom = flow.current.getZoom();
    void flow.current.setCenter(
      position.x + cardSize.width / 2 + (insets?.right ?? 0) / 2 / zoom,
      position.y +
        cardSize.height / 2 +
        ((insets?.bottom ?? 0) - (insets?.top ?? 0)) / 2 / zoom,
      {
        zoom,
        duration: window.matchMedia("(prefers-reduced-motion: reduce)").matches
          ? 0
          : 300,
      },
    );
  }

  function startEditing(id: string, initial = graph, adding = false) {
    const step = initial.nodes.find((item) => item.id === id);
    if (step?.type === "SCHEDULED" || step?.type === "RECURRING")
      starterForm?.reset(initial);
    setWorking({ graph: initial, initial, adding });
    setSelected(id);
  }

  function edit(next: JourneyGraph) {
    setWorking((current) => current && { ...current, graph: next });
  }

  const dirty =
    working !== null &&
    (JSON.stringify(working.graph) !== JSON.stringify(working.initial) ||
      (starter && Boolean(starterForm?.differs(working.graph))));

  async function closeStep() {
    if (committing) return;
    if (
      dirty &&
      !(await confirm({
        status: "alert",
        title: working?.adding ? "Bỏ bước đang thêm?" : "Bỏ thay đổi?",
        message: working?.adding
          ? "Bước này chưa được thêm vào sơ đồ."
          : "Các thay đổi vừa nhập chưa được ghi vào sơ đồ.",
        confirmLabel: "Bỏ",
        cancelLabel: "Tiếp tục sửa",
      }))
    )
      return;
    if (working && starter) starterForm?.reset(graph);
    setWorking(null);
    setSelected("");
  }

  async function commitStep() {
    if (!working || !node || committing) return;
    let next: JourneyGraph | null = working.graph;
    if (starter && starterForm) {
      setCommitting(true);
      try {
        next = await starterForm.resolve(next);
      } finally {
        setCommitting(false);
      }
      // Form lịch tự hiện lỗi tại ô nhập.
      if (!next) return;
    }
    onChange?.(next);
    if (working.adding) reveal(node.position);
    setWorking(null);
    setSelected("");
  }

  function withBranch(
    current: JourneyGraph,
    sourceNodeId: string,
    branchKey: string,
    target: string,
  ): JourneyGraph {
    const edges = current.edges.filter(
      (edge) =>
        edge.sourceNodeId !== sourceNodeId || edge.branchKey !== branchKey,
    );
    if (target) {
      edges.push({
        sourceNodeId,
        branchKey,
        targetNodeId: target === "terminal" ? null : target,
        terminal: target === "terminal",
      });
    }
    return { ...current, edges };
  }

  return (
    <section
      className={
        insets
          ? "absolute inset-0 isolate bg-canvas"
          : "rounded-lg border border-line bg-surface p-4"
      }
    >
      <div
        ref={frame}
        className={
          insets ? "h-full" : "h-96 overflow-hidden rounded border border-line"
        }
      >
        <ReactFlow
          onInit={(instance) => {
            flow.current = instance;
          }}
          nodes={flowNodes}
          edges={flowEdges}
          onNodeClick={
            readOnly && !inspectReadOnly
              ? undefined
              : (_, item) => {
                  if (item.type === "branchEnd") return;
                  if (onInspect?.(item.id)) return;
                  setActions(undefined);
                  setWorking(null);
                  setSelected(item.id);
                }
          }
          onNodeContextMenu={
            readOnly
              ? undefined
              : (event, item) => {
                  event.preventDefault();
                  if (item.type === "branchEnd") return;
                  actionTrigger.current = event.currentTarget as HTMLElement;
                  setActions({
                    id: item.id,
                    x: Math.max(
                      8,
                      Math.min(event.clientX, window.innerWidth - 100),
                    ),
                    y: Math.max(
                      8,
                      Math.min(event.clientY, window.innerHeight - 54),
                    ),
                  });
                }
          }
          onPaneClick={() => setActions(undefined)}
          onMoveStart={(event) => {
            if (event) touched.current = true;
          }}
          nodeDragThreshold={5}
          selectNodesOnDrag={false}
          onNodesChange={(changes) => {
            const moving = new Map<string, JourneyNode["position"]>();
            const settled = new Map<string, JourneyNode["position"]>();
            for (const change of changes) {
              if (change.type !== "position" || !change.position) continue;
              (change.dragging ? moving : settled).set(
                change.id,
                change.position,
              );
            }
            if (moving.size) {
              touched.current = true;
              setDragPositions(moving);
            }
            if (settled.size) {
              setDragPositions(new Map());
              onChange?.({
                ...graph,
                nodes: graph.nodes.map((item) => {
                  const position = settled.get(item.id);
                  return position ? { ...item, position } : item;
                }),
              });
            }
          }}
          nodeTypes={nodeTypes}
          nodesDraggable={!readOnly}
          nodesConnectable={!readOnly}
          isValidConnection={(connection) =>
            connection.source !== connection.target
          }
          onConnect={(connection) => {
            if (connection.sourceHandle)
              onChange?.(
                withBranch(
                  graph,
                  connection.source,
                  connection.sourceHandle,
                  connection.target,
                ),
              );
          }}
          deleteKeyCode={null}
          minZoom={wide ? 0.2 : minZoom}
          fitView
          fitViewOptions={{
            minZoom: wide ? 0.2 : minZoom,
            maxZoom: wide ? 1 : undefined,
          }}
        >
          {insets && (
            <CanvasView
              // Chừa chỗ cho nút thêm bước ở cạnh phải khi đang sửa.
              insets={
                readOnly ? insets : { ...insets, right: insets.right + 32 }
              }
              focus={focus}
              touched={touched}
            />
          )}
          <Background />
          <Controls
            showInteractive={false}
            style={insets && { marginBottom: insets.bottom }}
            fitViewOptions={{
              minZoom: wide ? 0.2 : minZoom,
              maxZoom: wide ? 1 : undefined,
              padding: insets && {
                top: `${insets.top}px`,
                right: `${insets.right}px`,
                bottom: `${insets.bottom}px`,
                left: "24px",
              },
            }}
          />
        </ReactFlow>
      </div>
      {actions && actionNode && (
        <div
          ref={actionPanel}
          role="group"
          aria-label={`Thao tác với ${actionNode.label}`}
          className="fixed z-30 flex gap-1 rounded-control border border-line bg-surface p-1 shadow-md"
          style={{ left: actions.x, top: actions.y }}
        >
          <button
            type="button"
            aria-label="Chỉnh sửa bước"
            title="Chỉnh sửa bước"
            className={squareButton}
            onClick={() => {
              actionTrigger.current?.focus();
              setActions(undefined);
              startEditing(actionNode.id);
            }}
          >
            <Pencil size={16} aria-hidden="true" />
          </button>
          <button
            type="button"
            aria-label="Xóa bước"
            title={
              actionNode.type === "SCHEDULED" || actionNode.type === "RECURRING"
                ? "Không thể xóa Starter"
                : "Xóa bước"
            }
            className={`${squareButton} text-danger`}
            disabled={
              actionNode.type === "SCHEDULED" || actionNode.type === "RECURRING"
            }
            onClick={() => deleteNode(actionNode.id)}
          >
            <Trash2 size={16} aria-hidden="true" />
          </button>
        </div>
      )}
      {palette && (
        <Drawer title="Thêm bước" onClose={() => setPalette(null)}>
          <div className="grid grid-cols-2 gap-2">
            {(Object.keys(visuals) as NodeType[])
              .filter(
                (type) =>
                  !(hasStarter || palette !== "standalone") ||
                  (type !== "SCHEDULED" && type !== "RECURRING"),
              )
              .map((type) => {
                const { icon: Icon, name, color } = visuals[type];
                return (
                  <button
                    key={type}
                    type="button"
                    title={name}
                    className={`flex items-center gap-2 rounded-control border p-3 text-left text-xs font-semibold hover:brightness-95 ${color}`}
                    onClick={() => add(type)}
                  >
                    <Icon size={18} aria-hidden="true" />
                    {name}
                  </button>
                );
              })}
          </div>
        </Drawer>
      )}
      {node && (
        <Drawer
          title={`${visuals[node.type].name} · ${working ? (working.adding ? "Thêm mới" : "Chỉnh sửa") : "Chi tiết"}`}
          onClose={() => void closeStep()}
          footer={
            working && (
              <>
                <button
                  type="button"
                  className={secondary}
                  disabled={committing}
                  onClick={() => void closeStep()}
                >
                  Hủy
                </button>
                <button
                  type="button"
                  className={primary}
                  disabled={committing || (!working.adding && !dirty)}
                  onClick={() => void commitStep()}
                >
                  {committing ? (
                    <LoaderCircle
                      size={15}
                      className="motion-safe:animate-spin"
                      aria-hidden="true"
                    />
                  ) : working.adding ? (
                    <Plus size={15} aria-hidden="true" />
                  ) : (
                    <Pencil size={15} aria-hidden="true" />
                  )}
                  {working.adding ? "Thêm mới" : "Chỉnh sửa"}
                </button>
              </>
            )
          }
        >
          {!readOnly && !editing && (
            <div className="flex justify-end gap-2">
              <button
                type="button"
                className={secondary}
                onClick={() => startEditing(node.id)}
              >
                <Pencil size={15} aria-hidden="true" /> Sửa bước
              </button>
              {!starter && (
                <button
                  type="button"
                  aria-label="Xóa bước"
                  title="Xóa bước"
                  className={`${squareButton} text-danger`}
                  onClick={() => {
                    setSelected("");
                    void deleteNode(node.id);
                  }}
                >
                  <Trash2 size={15} aria-hidden="true" />
                </button>
              )}
            </div>
          )}
          <fieldset
            disabled={!editing || committing}
            className="min-w-0 space-y-4 text-sm disabled:[&_button]:hidden disabled:[&_input]:bg-canvas disabled:[&_select]:bg-canvas"
          >
            <label className="grid gap-1">
              Tên bước
              <input
                className={input}
                value={node.label}
                onChange={(event) =>
                  edit({
                    ...shown,
                    nodes: shown.nodes.map((item) =>
                      item.id === node.id
                        ? { ...item, label: event.target.value }
                        : item,
                    ),
                  })
                }
              />
            </label>
            {node.type === "CHECK_INTERACTION" && interactionSources && (
              <p className="text-sm">
                Bước gửi nguồn:{" "}
                {shown.nodes.find(
                  (step) => step.id === interactionSources[node.id],
                )?.label ?? "Chưa xác định"}
              </p>
            )}
            {starter && (starterForm?.fields ?? starterFields)}
            <NodeFields
              node={node}
              update={(updated) =>
                edit({
                  ...shown,
                  nodes: shown.nodes.map((item) =>
                    item.id === updated.id ? updated : item,
                  ),
                })
              }
              removePath={async (pathId) => {
                if (node.type !== "CHECK_CONDITION") return;
                if (
                  shown.edges.some(
                    (edge) =>
                      edge.sourceNodeId === node.id &&
                      edge.branchKey === pathId,
                  ) &&
                  !(await confirm({
                    status: "error",
                    title: "Xóa nhánh đã nối?",
                    message:
                      "Nhánh điều kiện và đường nối của nhánh sẽ bị xóa. Bước đích vẫn nằm trên sơ đồ.",
                    confirmLabel: "Xóa nhánh",
                  }))
                )
                  return;
                edit({
                  ...shown,
                  nodes: shown.nodes.map((item) =>
                    item.id === node.id
                      ? {
                          ...node,
                          configuration: {
                            paths: (node.configuration.paths ?? []).filter(
                              (path) => path.id !== pathId,
                            ),
                          },
                        }
                      : item,
                  ),
                  edges: shown.edges.filter(
                    (edge) =>
                      edge.sourceNodeId !== node.id ||
                      edge.branchKey !== pathId,
                  ),
                });
              }}
            />
            {getOutputPorts(node).map((port) => {
              const edge = shown.edges.find(
                (item) =>
                  item.sourceNodeId === node.id &&
                  item.branchKey === port.branchKey,
              );
              return (
                <label className="grid gap-1" key={port.branchKey}>
                  {port.label}
                  <select
                    className={input}
                    value={
                      edge?.terminal ? "terminal" : (edge?.targetNodeId ?? "")
                    }
                    onChange={(event) =>
                      edit(
                        withBranch(
                          shown,
                          node.id,
                          port.branchKey,
                          event.target.value,
                        ),
                      )
                    }
                  >
                    <option value="">Chưa nối</option>
                    <option value="terminal">Kết thúc</option>
                    {shown.nodes
                      .filter(
                        (item) =>
                          item.id !== node.id &&
                          item.type !== "SCHEDULED" &&
                          item.type !== "RECURRING",
                      )
                      .map((item) => (
                        <option key={item.id} value={item.id}>
                          {item.label || labels[item.type]}
                        </option>
                      ))}
                  </select>
                </label>
              );
            })}
          </fieldset>
        </Drawer>
      )}
    </section>
  );
}
