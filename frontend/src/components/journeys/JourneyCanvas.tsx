"use client";

import { useConfirm } from "@/components/ui/ConfirmDialog";

import {
  memo,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import {
  Background,
  Controls,
  Handle,
  Position,
  ReactFlow,
  useUpdateNodeInternals,
  type Node,
  type NodeProps,
} from "@xyflow/react";
import "@xyflow/react/dist/style.css";
import {
  CalendarClock,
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
} from "lucide-react";
import { Drawer } from "@/components/admin/Drawer";
import { NodeFields } from "@/components/journeys/NodeFields";
import { input, secondary } from "@/components/ui/styles";
import {
  journeyGraphApi,
  type JourneyGraph,
  type JourneyNode,
  type NodeType,
  type GraphValidation,
} from "@/lib/api/journeyGraph";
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

const visuals = {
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
  openPorts: string[];
  onAdd?: (branch: Branch) => void;
}>;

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
  return (
    <div
      className={`relative min-w-44 rounded-lg border px-3 py-2 shadow-sm ${visual.color} ${isCondition ? "w-48" : ""} ${selected ? "ring-2 ring-primary" : ""}`}
    >
      {data.step.type !== "SCHEDULED" && data.step.type !== "RECURRING" && (
        <Handle type="target" position={Position.Left} />
      )}
      <p className="flex items-center gap-2 text-xs font-semibold">
        <Icon size={16} aria-hidden="true" />
        {visual.name}
      </p>
      <p className="font-medium">{data.step.label || labels[data.step.type]}</p>
      {data.metrics && (
        <p className="text-xs">
          {data.metrics.active} chờ · {data.metrics.completed} qua ·{" "}
          {data.metrics.failed} lỗi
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
  toolbar,
  footer,
  starterFields,
  validationBlocked = false,
  runtimeMetrics,
}: {
  graph: JourneyGraph;
  onChange?: (graph: JourneyGraph) => void;
  readOnly?: boolean;
  inspectReadOnly?: boolean;
  toolbar?: ReactNode;
  footer?: ReactNode;
  starterFields?: ReactNode;
  validationBlocked?: boolean;
  runtimeMetrics?: Record<string, RuntimeNodeMetrics>;
}) {
  const confirm = useConfirm();
  const [selected, setSelected] = useState("");
  const [editing, setEditing] = useState(false);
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
    setActions(undefined);
    setPalette(branch);
  }, []);
  const [validation, setValidation] = useState<{
    graph: JourneyGraph;
    result: GraphValidation;
  }>();
  const [error, setError] = useState("");
  const [checking, setChecking] = useState(false);
  const node = graph.nodes.find((item) => item.id === selected);
  const issues = validation?.graph === graph ? validation.result.issues : [];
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
        selected: item.id === selected,
        draggable: !readOnly,
      })),
    [graph.nodes, graph.edges, openPalette, readOnly, selected, runtimeMetrics],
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
    return { paths, flowEdges: [...connectedEdges, ...stubs] };
  }, [graph.edges, graph.nodes, openPalette, readOnly]);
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
          : { x: 80, y: 80 + graph.nodes.length * 125 };
    const added = makeNode(type, position);
    onChange?.({
      ...graph,
      nodes: [...graph.nodes, added],
      edges: branch
        ? [
            ...graph.edges,
            { ...branch, targetNodeId: added.id, terminal: false },
          ]
        : graph.edges,
    });
    setPalette(null);
    setEditing(true);
    setSelected(added.id);
  }

  async function validate() {
    setChecking(true);
    setError("");
    try {
      setValidation({
        graph,
        result: await journeyGraphApi.validate(graph, "PUBLISH"),
      });
    } catch (failure) {
      setError(
        failure instanceof Error
          ? failure.message
          : "Không thể kiểm tra hành trình.",
      );
    } finally {
      setChecking(false);
    }
  }

  function setBranch(sourceNodeId: string, branchKey: string, target: string) {
    const edges = graph.edges.filter(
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
    onChange?.({ ...graph, edges });
  }

  return (
    <section
      className={
        readOnly
          ? "rounded-lg border border-line bg-surface p-4"
          : "relative isolate flex min-h-0 flex-1 flex-col overflow-hidden border border-line bg-canvas"
      }
    >
      {!readOnly && (
        <div className="z-10 flex shrink-0 flex-wrap items-center gap-2 border-b border-line bg-surface px-4 py-2">
          {toolbar}
          <button
            type="button"
            className={secondary}
            onClick={() => openPalette("standalone")}
          >
            <Plus size={16} aria-hidden="true" />
            Thêm bước
          </button>
        </div>
      )}
      <div
        className={
          readOnly
            ? "h-96 overflow-hidden rounded border border-line"
            : "min-h-0 flex-1"
        }
      >
        <ReactFlow
          nodes={flowNodes}
          edges={flowEdges}
          onNodeClick={
            readOnly && !inspectReadOnly
              ? undefined
              : (_, item) => {
                  if (item.type === "branchEnd") return;
                  setActions(undefined);
                  setEditing(false);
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
            if (moving.size) setDragPositions(moving);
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
              setBranch(
                connection.source,
                connection.sourceHandle,
                connection.target,
              );
          }}
          deleteKeyCode={null}
          minZoom={inspectReadOnly ? 0.2 : minZoom}
          fitView
          fitViewOptions={{
            minZoom: inspectReadOnly ? 0.2 : minZoom,
            maxZoom: inspectReadOnly ? 1 : undefined,
          }}
        >
          <Background />
          <Controls
            showInteractive={false}
            fitViewOptions={{
              minZoom: inspectReadOnly ? 0.2 : minZoom,
              maxZoom: inspectReadOnly ? 1 : undefined,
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
            className={`${secondary} size-9 p-0`}
            onClick={() => {
              actionTrigger.current?.focus();
              setActions(undefined);
              setEditing(true);
              setSelected(actionNode.id);
            }}
          >
            <Pencil size={30} aria-hidden="true" />
          </button>
          <button
            type="button"
            aria-label="Xóa bước"
            title={
              actionNode.type === "SCHEDULED" || actionNode.type === "RECURRING"
                ? "Không thể xóa Starter"
                : "Xóa bước"
            }
            className={`${secondary} size-9 p-0 text-danger`}
            disabled={
              actionNode.type === "SCHEDULED" || actionNode.type === "RECURRING"
            }
            onClick={() => deleteNode(actionNode.id)}
          >
            <Trash2 size={30} aria-hidden="true" />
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
          title={`${visuals[node.type].name} · ${editing ? "Chỉnh sửa" : "Chi tiết"}`}
          onClose={() => setSelected("")}
        >
          <fieldset
            disabled={!editing}
            className="min-w-0 space-y-4 text-sm disabled:[&_button]:hidden disabled:[&_input]:bg-canvas disabled:[&_select]:bg-canvas"
          >
            <label className="grid gap-1">
              Tên bước
              <input
                className={input}
                value={node.label}
                onChange={(event) =>
                  onChange?.({
                    ...graph,
                    nodes: graph.nodes.map((item) =>
                      item.id === node.id
                        ? { ...item, label: event.target.value }
                        : item,
                    ),
                  })
                }
              />
            </label>
            {node.type === "CHECK_INTERACTION" &&
              validation?.graph === graph && (
                <p className="text-sm">
                  Bước gửi nguồn:{" "}
                  {graph.nodes.find(
                    (step) =>
                      step.id === validation.result.interactionSources[node.id],
                  )?.label ?? "Chưa xác định"}
                </p>
              )}
            {starter && starterFields}
            <NodeFields
              node={node}
              update={(updated) =>
                onChange?.({
                  ...graph,
                  nodes: graph.nodes.map((item) =>
                    item.id === updated.id ? updated : item,
                  ),
                })
              }
              removePath={async (pathId) => {
                if (node.type !== "CHECK_CONDITION") return;
                if (
                  graph.edges.some(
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
                onChange?.({
                  ...graph,
                  nodes: graph.nodes.map((item) =>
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
                  edges: graph.edges.filter(
                    (edge) =>
                      edge.sourceNodeId !== node.id ||
                      edge.branchKey !== pathId,
                  ),
                });
              }}
            />
            {getOutputPorts(node).map((port) => {
              const edge = graph.edges.find(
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
                      setBranch(node.id, port.branchKey, event.target.value)
                    }
                  >
                    <option value="">Chưa nối</option>
                    <option value="terminal">Kết thúc</option>
                    {graph.nodes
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
      {!readOnly && (
        <footer className="z-10 grid shrink-0 gap-2 border-t border-line bg-surface px-4 py-2">
          {error && (
            <p role="alert" className="text-sm text-danger">
              {error}
            </p>
          )}
          {validationBlocked && (
            <p className="text-sm text-muted">
              Áp dụng lịch trong STARTER trước khi kiểm tra sơ đồ.
            </p>
          )}
          {!validationBlocked && validation?.graph === graph && (
            <ul
              aria-live="polite"
              className="max-h-24 space-y-1 overflow-auto text-sm"
            >
              {issues.length === 0 && <li>Sơ đồ hợp lệ.</li>}
              {issues.map((issue, index) => (
                <li key={index}>
                  {issue.nodeId ? (
                    <button
                      className="text-danger underline"
                      type="button"
                      onClick={() => {
                        setEditing(false);
                        setSelected(issue.nodeId ?? "");
                      }}
                    >
                      {issue.message}
                    </button>
                  ) : (
                    issue.message
                  )}
                </li>
              ))}
            </ul>
          )}
          <div className="flex flex-wrap items-center justify-end gap-2">
            <button
              type="button"
              className={secondary}
              onClick={validate}
              disabled={checking || validationBlocked}
            >
              {checking ? "Đang kiểm tra…" : "Kiểm tra sơ đồ"}
            </button>
            {footer}
          </div>
        </footer>
      )}
    </section>
  );
}
