import { z } from "zod";
import { apiRequest } from "@/lib/api/client";
import type { Expression } from "@/lib/api/segments";

export const nodeTypes = [
  "SCHEDULED",
  "RECURRING",
  "WAIT_DURATION",
  "WAIT_UNTIL_TIME",
  "CHECK_CONDITION",
  "CHECK_INTERACTION",
  "EMAIL",
  "ZNS",
] as const;

export type NodeType = (typeof nodeTypes)[number];

export const recurringFrequencies = ["DAILY", "WEEKLY", "MONTHLY"] as const;
export type RecurringFrequency = (typeof recurringFrequencies)[number];

export const waitUnits = [
  "MINUTES",
  "HOURS",
  "DAYS",
  "WEEKS",
  "MONTHS",
] as const;
export type WaitUnit = (typeof waitUnits)[number];

export const interactionEventTypes = [
  "EMAIL_CLICKED",
  "BUSINESS_CONFIRMED",
  "SEND_RESULT",
] as const;
export type InteractionEventType = (typeof interactionEventTypes)[number];

export const sendStatuses = ["SUCCESS", "FAILED"] as const;
export type SendStatus = (typeof sendStatuses)[number];

export type NodePosition = {
  x: number;
  y: number;
};

export type ScheduledConfig = {
  startAt?: string | null;
};

export type RecurringSchedule = {
  startAt?: string | null;
  frequency: RecurringFrequency;
};

export type RecurringConfig = {
  schedules: RecurringSchedule[];
  endAt?: string | null;
};

export type WaitDurationConfig = {
  amount?: number | null;
  unit: WaitUnit;
};

export type WaitUntilTimeConfig = {
  untilAt?: string | null;
};

export type ConditionPath = {
  id: string;
  label: string;
  expression: Expression;
};

export type CheckConditionConfig = {
  paths: ConditionPath[];
};

export type CheckInteractionConfig = {
  eventType?: InteractionEventType | null;
  sendStatus?: SendStatus | null;
};

export type ChannelConfig = {
  connectorId?: number | null;
  templateId?: number | null;
  templateVersion?: number | null;
};

type BaseNode<TType extends NodeType, TConfig> = {
  id: string;
  type: TType;
  label: string;
  position: NodePosition;
  configuration: TConfig;
};

export type JourneyNode =
  | BaseNode<"SCHEDULED", ScheduledConfig>
  | BaseNode<"RECURRING", RecurringConfig>
  | BaseNode<"WAIT_DURATION", WaitDurationConfig>
  | BaseNode<"WAIT_UNTIL_TIME", WaitUntilTimeConfig>
  | BaseNode<"CHECK_CONDITION", CheckConditionConfig>
  | BaseNode<"CHECK_INTERACTION", CheckInteractionConfig>
  | BaseNode<"EMAIL", ChannelConfig>
  | BaseNode<"ZNS", ChannelConfig>;

export type JourneyEdge = {
  sourceNodeId: string;
  branchKey: string;
  targetNodeId: string | null;
  terminal: boolean;
};

export type JourneyGraph = {
  timeZone: string;
  segmentIds: number[];
  nodes: JourneyNode[];
  edges: JourneyEdge[];
};

export type ValidationMode = "DRAFT" | "PUBLISH";
export type IssueSeverity = "ERROR" | "WARNING";

const graphIssueSchema = z.object({
  code: z.string(),
  message: z.string(),
  severity: z.enum(["ERROR", "WARNING"]),
  nodeId: z.string().nullish(),
  branchKey: z.string().nullish(),
  path: z.string().nullish(),
});

const graphValidationSchema = z.object({
  valid: z.boolean(),
  issues: z.array(graphIssueSchema),
  interactionSources: z.record(z.string(), z.string()),
});

export type GraphIssue = z.infer<typeof graphIssueSchema>;
export type GraphValidation = z.infer<typeof graphValidationSchema>;

export const journeyGraphApi = {
  async validate(
    graph: JourneyGraph,
    mode: ValidationMode,
  ): Promise<GraphValidation> {
    const raw = await apiRequest<unknown>("/api/v1/journey-graphs/validate", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ graph, mode }),
    });
    return graphValidationSchema.parse(raw);
  },
};
