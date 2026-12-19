import type {
  GraphIssue,
  JourneyEdge,
  JourneyNode,
} from "@/lib/api/journeyGraph";

export type OutputPortKind =
  "NEXT" | "TRUE" | "FALSE" | "CONDITION" | "NOT_MATCHING";

export type OutputPort = {
  branchKey: string;
  label: string;
  kind: OutputPortKind;
};

export type PortStatus = "EMPTY" | "CONNECTED" | "TERMINAL";

export type NodeIssueGroup = {
  nodeIssues: GraphIssue[];
  byBranch: Record<string, GraphIssue[]>;
};

export type GroupedGraphIssues = {
  graphIssues: GraphIssue[];
  byNode: Record<string, NodeIssueGroup>;
};

export function getOutputPorts(node: JourneyNode): OutputPort[] {
  switch (node.type) {
    case "CHECK_CONDITION": {
      const conditionPorts: OutputPort[] = (node.configuration.paths ?? []).map(
        (path) => ({
          branchKey: path.id,
          label: path.label,
          kind: "CONDITION",
        }),
      );
      return [
        ...conditionPorts,
        {
          branchKey: "NOT_MATCHING",
          label: "Mặc định",
          kind: "NOT_MATCHING",
        },
      ];
    }
    case "CHECK_INTERACTION":
      return [
        { branchKey: "TRUE", label: "Đúng", kind: "TRUE" },
        { branchKey: "FALSE", label: "Sai", kind: "FALSE" },
      ];
    default:
      return [{ branchKey: "NEXT", label: "Tiếp theo", kind: "NEXT" }];
  }
}

export function getPortStatus(edge?: JourneyEdge | null): PortStatus {
  if (!edge) return "EMPTY";
  if (edge.terminal) return "TERMINAL";
  return edge.targetNodeId ? "CONNECTED" : "EMPTY";
}

export function groupGraphIssues(issues: GraphIssue[]): GroupedGraphIssues {
  const graphIssues: GraphIssue[] = [];
  const byNode: Record<string, NodeIssueGroup> = {};

  for (const issue of issues) {
    if (!issue.nodeId) {
      graphIssues.push(issue);
      continue;
    }

    const group = (byNode[issue.nodeId] ??= {
      nodeIssues: [],
      byBranch: {},
    });

    if (issue.branchKey) {
      (group.byBranch[issue.branchKey] ??= []).push(issue);
    } else {
      group.nodeIssues.push(issue);
    }
  }

  return { graphIssues, byNode };
}
