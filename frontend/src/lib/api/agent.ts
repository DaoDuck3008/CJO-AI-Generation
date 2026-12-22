import { z } from "zod";
import { apiRequest } from "./client";
import { nodeTypes, type JourneyGraph } from "./journeyGraph";

const id = z.uuid();
const conversation = z.object({
  id,
  title: z.string().nullable(),
  createdAt: z.string(),
  updatedAt: z.string(),
});
const message = z.object({
  id,
  sequenceNo: z.number(),
  role: z.enum(["USER", "ASSISTANT"]),
  content: z.string(),
  createdAt: z.string(),
});
const turn = z.object({
  requestId: id,
  status: z.enum(["PROCESSING", "COMPLETED", "FAILED"]),
  userMessageId: id,
  assistantMessage: message.nullish(),
  errorCode: z.string().nullish(),
});
const proposalStatus = z.enum(["PENDING", "APPLIED", "REJECTED"]);
const proposalKind = z.enum(["CREATE", "UPDATE"]);
const summary = z.object({
  id,
  name: z.string().nullish(),
  campaignName: z.string(),
  kind: proposalKind,
  status: proposalStatus,
  warningCount: z.number().default(0),
  createdAt: z.string(),
});
const entry = z.object({
  id,
  conversationId: id.nullish(),
  journeyId: id.nullish(),
  campaignId: id,
  name: z.string().nullish(),
  campaignName: z.string(),
  kind: proposalKind,
  status: proposalStatus,
  baseRevision: z.number().nullish(),
  stale: z.boolean(),
  warningCount: z.number(),
  createdAt: z.string(),
  appliedAt: z.string().nullish(),
});
const overview = z.object({
  page: z.object({
    items: z.array(entry),
    page: z.number(),
    pageSize: z.number(),
    totalItems: z.number(),
  }),
  counts: z.object({
    PENDING: z.number(),
    APPLIED: z.number(),
    REJECTED: z.number(),
  }),
});
const graph = z
  .object({
    timeZone: z.string().nullish(),
    segmentIds: z.array(z.number()).nullish(),
    nodes: z.array(
      z.object({
        id,
        type: z.enum(nodeTypes),
        label: z.string().nullish(),
        position: z.object({ x: z.number(), y: z.number() }),
        configuration: z.record(z.string(), z.unknown()).nullish(),
      }),
    ),
    edges: z.array(
      z.object({
        sourceNodeId: id,
        branchKey: z.string(),
        targetNodeId: id.nullish(),
        terminal: z.boolean(),
      }),
    ),
  })
  .transform((value): JourneyGraph => ({
    timeZone: value.timeZone ?? "Asia/Ho_Chi_Minh",
    segmentIds: value.segmentIds ?? [],
    nodes: value.nodes.map((node) => ({
      ...node,
      label: node.label || node.type,
      configuration: node.configuration ?? {},
    })) as JourneyGraph["nodes"],
    edges: value.edges.map((edge) => ({
      ...edge,
      targetNodeId: edge.targetNodeId ?? null,
    })),
  }));
const issue = z.object({
  code: z.string(),
  message: z.string(),
  severity: z.enum(["WARNING", "ERROR"]),
  nodeId: z.string().nullish(),
  branchKey: z.string().nullish(),
});
const proposal = z.object({
  proposal: z.object({
    id,
    campaignId: id,
    journeyId: id.nullish(),
    conversationId: id.nullish(),
    baseRevision: z.number().nullish(),
    revision: z.number(),
    appliedJourneyId: id.nullish(),
    kind: proposalKind,
    status: proposalStatus,
    payload: z.object({ name: z.string().nullish(), graph }),
  }),
  validation: z.object({ valid: z.boolean(), issues: z.array(issue) }),
});
const change = z.object({
  key: z.string(),
  before: z.record(z.string(), z.unknown()).nullish(),
  after: z.record(z.string(), z.unknown()).nullish(),
});
const diff = z.object({
  before: graph.nullish(),
  after: graph,
  nodes: z.array(change),
  edges: z.array(change),
  metadataChanged: z.boolean(),
  stale: z.boolean(),
});
const base = "/api/v1/agent/conversations";
const proposals = "/api/v1/agent/proposals";

export type AgentMessage = z.infer<typeof message>;
export type AgentTurn = z.infer<typeof turn>;
export type ProposalStatus = z.infer<typeof proposalStatus>;
export type ProposalEntry = z.infer<typeof entry>;
export type ProposalSummary = z.infer<typeof summary>;
export type ProposalChange = z.infer<typeof change>;
export type AgentSubmission = {
  requestId: string;
  content: string;
  pageContext?: { journeyId?: string; proposalId?: string };
};

export const proposalPath = (proposalId: string) =>
  `/agent/proposals/${proposalId}` as const;

export const proposalStatusLabel = {
  PENDING: "Chờ áp dụng",
  APPLIED: "Đã áp dụng",
  REJECTED: "Đã từ chối",
};

export const agentApi = {
  async create(title?: string) {
    return conversation.parse(await apiRequest(base, write({ title })));
  },
  async conversations(offset: number) {
    return z
      .object({
        items: z.array(conversation),
        nextOffset: z.number().nullish(),
      })
      .parse(await apiRequest(`${base}?offset=${offset}`));
  },
  async messages(conversationId: string, signal: AbortSignal) {
    const page = z.object({
      items: z.array(message),
      nextSequence: z.number().nullish(),
    });
    const messages: AgentMessage[] = [];
    let after = 0;
    while (true) {
      const result = page.parse(
        await apiRequest(
          `${base}/${conversationId}/messages?afterSequence=${after}&limit=100`,
          { signal, cache: "no-store" },
        ),
      );
      messages.push(...result.items);
      if (result.nextSequence == null) return messages;
      after = result.nextSequence;
    }
  },
  async latest(conversationId: string, signal: AbortSignal) {
    return (
      turn.optional().parse(
        await apiRequest(`${base}/${conversationId}/turns`, {
          signal,
          cache: "no-store",
        }),
      ) ?? null
    );
  },
  async submit(conversationId: string, submission: AgentSubmission) {
    return turn.parse(
      await apiRequest(`${base}/${conversationId}/messages`, write(submission)),
    );
  },
  async retry(conversationId: string, requestId: string) {
    return turn.parse(
      await apiRequest(`${base}/${conversationId}/turns/${requestId}/retry`, {
        method: "POST",
      }),
    );
  },
  async proposals(conversationId: string, signal: AbortSignal) {
    const page = z.object({
      items: z.array(summary),
      nextOffset: z.number().nullish(),
    });
    const items: ProposalSummary[] = [];
    let offset = 0;
    while (true) {
      const result = page.parse(
        await apiRequest(
          `${base}/${conversationId}/proposals?offset=${offset}&limit=100`,
          { signal, cache: "no-store" },
        ),
      );
      items.push(...result.items);
      if (result.nextOffset == null) return items;
      offset = result.nextOffset;
    }
  },
  /** Tìm đề xuất của mọi hội thoại. Giá trị rỗng được bỏ khỏi bộ lọc. */
  async search(filter: Record<string, string | number | undefined>) {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(filter))
      if (value) query.set(key, String(value));
    return overview.parse(
      await apiRequest(`${proposals}?${query}`, { cache: "no-store" }),
    );
  },
  async reject(proposalId: string) {
    await apiRequest(`${proposals}/${proposalId}/reject`, { method: "POST" });
  },
  async proposal(proposalId: string) {
    return proposal.parse(await apiRequest(`${proposals}/${proposalId}`));
  },
  /** Lưu sơ đồ người dùng chỉnh, đúng phiên bản đề xuất đang xem. */
  async update(
    proposalId: string,
    payload: { revision: number; graph: JourneyGraph },
  ) {
    return proposal.parse(
      await apiRequest(`${proposals}/${proposalId}`, {
        ...write(payload),
        method: "PUT",
      }),
    );
  },
  async diff(proposalId: string) {
    return diff.parse(
      await apiRequest(`${proposals}/${proposalId}/diff`, {
        cache: "no-store",
      }),
    );
  },
  async apply(proposalId: string, revision: number) {
    return z
      .object({ journeyId: id, revision: z.number().nullish() })
      .parse(
        await apiRequest(
          `${proposals}/${proposalId}/apply`,
          write({ revision }),
        ),
      );
  },
};

function write(body: object): RequestInit {
  return {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  };
}
