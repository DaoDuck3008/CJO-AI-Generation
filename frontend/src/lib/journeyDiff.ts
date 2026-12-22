import type {
  JourneyEdge,
  JourneyGraph,
  JourneyNode,
} from "@/lib/api/journeyGraph";
import { operators } from "@/lib/api/segments";
import { getOutputPorts } from "@/lib/journeyGraph";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

export type DiffStatus = "added" | "changed" | "removed";
export type NodeFact = { label: string; value: string };
export type FactChange = { label: string; before?: string; after?: string };
export type NodeChange = {
  id: string;
  status: DiffStatus;
  name: string;
  facts: FactChange[];
};
export type EdgeChange = {
  key: string;
  status: DiffStatus;
  sourceNodeId: string;
  from: string;
  before?: string;
  after?: string;
};
export type CanvasDiff = {
  nodes: Record<string, DiffStatus>;
  addedEdges: ReadonlySet<string>;
  removedEdges: JourneyEdge[];
};
/** Tên tài nguyên dùng khi mô tả cấu hình, trả về ID nếu chưa tải được. */
export type ResourceNames = {
  connection: (id: number) => string;
  template: (id: number, version: number | null | undefined) => string;
  field: (id: number) => string;
};

const empty = "Chưa chọn";
const units = {
  MINUTES: "phút",
  HOURS: "giờ",
  DAYS: "ngày",
  WEEKS: "tuần",
  MONTHS: "tháng",
};
const frequencies = {
  DAILY: "hằng ngày",
  WEEKLY: "hằng tuần",
  MONTHLY: "hằng tháng",
};
const events = {
  EMAIL_CLICKED: "Khách bấm liên kết trong email",
  BUSINESS_CONFIRMED: "Khách đã xác nhận",
  SEND_RESULT: "Kết quả gửi",
};
const sendResults = { SUCCESS: "Thành công", FAILED: "Thất bại" };

export const edgeKey = (edge: JourneyEdge) =>
  `${edge.sourceNodeId}/${edge.branchKey}`;

export function describeSchedule(graph: JourneyGraph): string[] {
  return graph.nodes.flatMap((node) =>
    node.type === "SCHEDULED" || node.type === "RECURRING"
      ? describeNode(node, graph.timeZone).map(({ label, value }) =>
          label === "Kết thúc" ? `Kết thúc ${value}` : value,
        )
      : [],
  );
}

/** Diễn giải cấu hình của bước thành các dòng người vận hành đọc được. */
export function describeNode(
  node: JourneyNode,
  timeZone: string,
  names?: ResourceNames,
): NodeFact[] {
  const at = (value?: string | null) =>
    value ? formatInstantInTimeZone(value, timeZone) : empty;
  switch (node.type) {
    case "SCHEDULED":
      return [{ label: "Bắt đầu", value: at(node.configuration.startAt) }];
    case "RECURRING": {
      const schedules = (node.configuration.schedules ?? []).map(
        (item) =>
          `${at(item.startAt)}, ${frequencies[item.frequency] ?? "chưa chọn chu kỳ"}`,
      );
      return [
        { label: "Lịch", value: schedules.join("; ") || empty },
        ...(node.configuration.endAt
          ? [{ label: "Kết thúc", value: at(node.configuration.endAt) }]
          : []),
      ];
    }
    case "WAIT_DURATION":
      return [
        {
          label: "Thời gian chờ",
          value: node.configuration.amount
            ? `${node.configuration.amount} ${units[node.configuration.unit]}`
            : empty,
        },
      ];
    case "WAIT_UNTIL_TIME":
      return [{ label: "Chờ tới", value: at(node.configuration.untilAt) }];
    case "CHECK_INTERACTION": {
      const { eventType, sendStatus } = node.configuration;
      return [
        {
          label: "Sự kiện",
          value: eventType
            ? events[eventType] +
              (sendStatus ? `: ${sendResults[sendStatus]}` : "")
            : empty,
        },
      ];
    }
    case "CHECK_CONDITION":
      return (node.configuration.paths ?? []).map((path, index) => ({
        label: `Nhánh ${index + 1}`,
        value: `${path.label}: ${
          path.expression.conditions
            .map((item) =>
              [
                names?.field(item.fieldId) ?? `Trường ${item.fieldId}`,
                operators[item.operator].toLowerCase(),
                item.values.join(", "),
              ]
                .filter(Boolean)
                .join(" "),
            )
            .join(path.expression.mode === "ALL" ? " và " : " hoặc ") ||
          "chưa có điều kiện"
        }`,
      }));
    case "EMAIL":
    case "ZNS": {
      const { connectorId, templateId, templateVersion } = node.configuration;
      return [
        {
          label: "Kết nối",
          value: connectorId
            ? (names?.connection(connectorId) ?? `Kết nối ${connectorId}`)
            : empty,
        },
        {
          label: "Mẫu",
          value: templateId
            ? (names?.template(templateId, templateVersion) ??
              `Mẫu ${templateId}`)
            : empty,
        },
      ];
    }
  }
}

/** So sánh hai graph. Bước chỉ đổi vị trí được đếm riêng vì không đổi cách chạy. */
export function compareGraphs(
  before: JourneyGraph,
  after: JourneyGraph,
  names?: ResourceNames,
) {
  const oldNodes = new Map(before.nodes.map((node) => [node.id, node]));
  const newNodes = new Map(after.nodes.map((node) => [node.id, node]));
  const nodes: NodeChange[] = [];
  let moved = 0;
  for (const node of after.nodes) {
    const old = oldNodes.get(node.id);
    const facts = describeNode(node, after.timeZone, names);
    if (!old) {
      nodes.push({
        id: node.id,
        status: "added",
        name: node.label,
        facts: facts.map(({ label, value }) => ({ label, after: value })),
      });
    } else if (settings(old) !== settings(node)) {
      const previous = describeNode(old, before.timeZone, names);
      nodes.push({
        id: node.id,
        status: "changed",
        name: node.label,
        facts: compareFacts(
          [{ label: "Tên bước", value: old.label }, ...previous],
          [{ label: "Tên bước", value: node.label }, ...facts],
        ),
      });
    } else if (
      old.position.x !== node.position.x ||
      old.position.y !== node.position.y
    ) {
      moved++;
    }
  }
  const removed = before.nodes.filter((node) => !newNodes.has(node.id));
  for (const node of removed)
    nodes.push({ id: node.id, status: "removed", name: node.label, facts: [] });

  const oldEdges = new Map(before.edges.map((edge) => [edgeKey(edge), edge]));
  const newEdges = new Map(after.edges.map((edge) => [edgeKey(edge), edge]));
  const edges: EdgeChange[] = [];
  const addedEdges = new Set<string>();
  const removedEdges: JourneyEdge[] = [];
  for (const key of new Set([...oldEdges.keys(), ...newEdges.keys()])) {
    const old = oldEdges.get(key);
    const next = newEdges.get(key);
    if (
      old &&
      next &&
      old.targetNodeId === next.targetNodeId &&
      old.terminal === next.terminal
    )
      continue;
    if (next) addedEdges.add(key);
    if (old) removedEdges.push(old);
    edges.push({
      key,
      status: old && next ? "changed" : next ? "added" : "removed",
      sourceNodeId: (next ?? old)!.sourceNodeId,
      from: branchName(next ? after : before, (next ?? old)!),
      before: old && targetName(before, old),
      after: next && targetName(after, next),
    });
  }

  return {
    nodes,
    edges,
    moved,
    merged: {
      ...after,
      nodes: [...after.nodes, ...placeRemoved(after.nodes, removed)],
    } satisfies JourneyGraph,
    canvas: {
      nodes: Object.fromEntries(nodes.map(({ id, status }) => [id, status])),
      addedEdges,
      removedEdges,
    } satisfies CanvasDiff,
  };
}

function settings(node: JourneyNode) {
  return JSON.stringify([node.type, node.label, node.configuration]);
}

function compareFacts(before: NodeFact[], after: NodeFact[]): FactChange[] {
  const old = new Map(before.map(({ label, value }) => [label, value]));
  const next = new Map(after.map(({ label, value }) => [label, value]));
  return [...new Set([...old.keys(), ...next.keys()])]
    .filter((label) => old.get(label) !== next.get(label))
    .map((label) => ({
      label,
      before: old.get(label),
      after: next.get(label),
    }));
}

/** Bước đã xóa giữ chỗ cũ, dời xuống khi chỗ đó có bước khác. */
function placeRemoved(kept: JourneyNode[], removed: JourneyNode[]) {
  const placed = [...kept];
  return removed.map((node) => {
    let { x, y } = node.position;
    while (
      placed.some(
        ({ position }) =>
          Math.abs(position.x - x) < 220 && Math.abs(position.y - y) < 100,
      )
    )
      y += 110;
    const moved = { ...node, position: { x, y } };
    placed.push(moved);
    return moved;
  });
}

function branchName(graph: JourneyGraph, edge: JourneyEdge) {
  const source = graph.nodes.find((node) => node.id === edge.sourceNodeId);
  const port =
    source &&
    getOutputPorts(source).find((item) => item.branchKey === edge.branchKey);
  const name = source?.label ?? "Bước nguồn";
  return port && port.kind !== "NEXT" ? `${name}, nhánh ${port.label}` : name;
}

function targetName(graph: JourneyGraph, edge: JourneyEdge) {
  return edge.terminal
    ? "Kết thúc"
    : (graph.nodes.find((node) => node.id === edge.targetNodeId)?.label ??
        "Chưa nối");
}
