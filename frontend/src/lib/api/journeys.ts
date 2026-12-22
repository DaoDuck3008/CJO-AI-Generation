import { z } from "zod";
import { ApiError, apiRequest } from "@/lib/api/client";
import type { GraphIssue, JourneyGraph } from "@/lib/api/journeyGraph";

export const campaignSchema = z.object({
  id: z.string(),
  name: z.string(),
});

export type Campaign = z.infer<typeof campaignSchema>;

export type PageResult<T> = {
  items: T[];
  page: number;
  pageSize: number;
  totalItems: number;
};

function pageSchema<T extends z.ZodTypeAny>(item: T) {
  return z.object({
    items: z.array(item),
    page: z.number(),
    pageSize: z.number(),
    totalItems: z.number(),
  });
}

export const journeySummarySchema = z.object({
  id: z.string(),
  campaignId: z.string(),
  campaignName: z.string().optional(),
  name: z.string(),
  status: z.string(),
  hasDraft: z.boolean(),
  hasPublished: z.boolean(),
  draftRevision: z.number(),
  updatedAt: z.string(),
  publishedAt: z.string().nullish(),
});

export type JourneySummary = z.infer<typeof journeySummarySchema>;

const nodePositionSchema = z.object({
  x: z.number(),
  y: z.number(),
});

const journeyEdgeSchema = z.object({
  sourceNodeId: z.string(),
  branchKey: z.string(),
  targetNodeId: z.string().nullable(),
  terminal: z.boolean(),
});

const journeyGraphSchema: z.ZodType<JourneyGraph> = z.object({
  timeZone: z.string(),
  segmentIds: z.array(z.number()),
  nodes: z.array(
    z.object({
      id: z.string(),
      type: z.enum([
        "SCHEDULED",
        "RECURRING",
        "WAIT_DURATION",
        "WAIT_UNTIL_TIME",
        "CHECK_CONDITION",
        "CHECK_INTERACTION",
        "EMAIL",
        "ZNS",
      ]),
      label: z.string(),
      position: nodePositionSchema,
      configuration: z.record(z.string(), z.unknown()),
    }),
  ) as unknown as z.ZodType<JourneyGraph["nodes"]>,
  edges: z.array(journeyEdgeSchema),
});

export const journeyDraftSchema = z.object({
  journeyId: z.string(),
  revision: z.number(),
  graph: journeyGraphSchema,
  updatedAt: z.string(),
});

export type JourneyDraft = z.infer<typeof journeyDraftSchema>;

const graphIssueSchema = z.object({
  code: z.string(),
  message: z.string(),
  severity: z.enum(["ERROR", "WARNING"]),
  nodeId: z.string().nullish(),
  branchKey: z.string().nullish(),
  path: z.string().nullish(),
});

export const saveDraftResponseSchema = z.object({
  journeyId: z.string(),
  revision: z.number(),
  graph: journeyGraphSchema,
  updatedAt: z.string(),
  issues: z.array(graphIssueSchema).default([]),
});

export type SaveDraftResponse = z.infer<typeof saveDraftResponseSchema>;

export const createJourneyResponseSchema = z.object({
  journey: journeySummarySchema,
  draft: journeyDraftSchema,
  issues: z.array(graphIssueSchema).default([]),
});

export type CreateJourneyResponse = z.infer<typeof createJourneyResponseSchema>;

export const resolveTimeResponseSchema = z.object({
  utcIso: z.string(),
  offset: z.string().optional(),
});

export type ResolveTimeResponse = z.infer<typeof resolveTimeResponseSchema>;

export type JourneyProblem = {
  code?: string;
  message: string;
  currentRevision?: number;
  issues: GraphIssue[];
  availableOffsets?: string[];
};

export function readJourneyProblem(error: unknown): JourneyProblem {
  if (!(error instanceof ApiError)) {
    return {
      message: "Không thể hoàn thành yêu cầu. Hãy thử lại.",
      issues: [],
    };
  }
  const body =
    error.problem && typeof error.problem === "object"
      ? (error.problem as Record<string, unknown>)
      : {};
  const detail =
    typeof body.detail === "string" && body.detail
      ? body.detail
      : error.message;
  const code = typeof body.code === "string" ? body.code : undefined;
  const currentRevision =
    typeof body.currentRevision === "number" ? body.currentRevision : undefined;
  const issues = Array.isArray(body.issues)
    ? body.issues
        .map((item) => graphIssueSchema.safeParse(item))
        .filter((parsed) => parsed.success)
        .map((parsed) => parsed.data)
    : [];
  const availableOffsets = Array.isArray(body.availableOffsets)
    ? body.availableOffsets.filter(
        (item): item is string => typeof item === "string",
      )
    : undefined;
  return { code, message: detail, currentRevision, issues, availableOffsets };
}

function queryString(
  params: Record<string, string | number | boolean | undefined>,
): string {
  const sp = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== "") {
      sp.set(key, String(value));
    }
  }
  const qs = sp.toString();
  return qs ? `?${qs}` : "";
}

export const campaignsApi = {
  async list(params: {
    q?: string;
    sort?: "name_asc" | "name_desc";
    page?: number;
    pageSize?: number;
  }): Promise<PageResult<Campaign>> {
    const raw = await apiRequest<unknown>(
      `/api/v1/campaigns${queryString(params)}`,
    );
    return pageSchema(campaignSchema).parse(raw);
  },

  async get(id: string): Promise<Campaign> {
    const raw = await apiRequest<unknown>(`/api/v1/campaigns/${id}`);
    return campaignSchema.parse(raw);
  },

  async create(name: string): Promise<Campaign> {
    const raw = await apiRequest<unknown>("/api/v1/campaigns", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name }),
    });
    return campaignSchema.parse(raw);
  },

  async update(id: string, name: string): Promise<Campaign> {
    const raw = await apiRequest<unknown>(`/api/v1/campaigns/${id}`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name }),
    });
    return campaignSchema.parse(raw);
  },

  async listJourneys(
    campaignId: string,
    params: {
      q?: string;
      published?: "all" | "published" | "unpublished";
      sort?: "updated_desc" | "name_asc" | "name_desc";
      page?: number;
      pageSize?: number;
    },
  ): Promise<PageResult<JourneySummary>> {
    const publishedParam =
      params.published === "published"
        ? "true"
        : params.published === "unpublished"
          ? "false"
          : undefined;
    const raw = await apiRequest<unknown>(
      `/api/v1/campaigns/${campaignId}/journeys${queryString({
        q: params.q,
        published: publishedParam,
        sort: params.sort,
        page: params.page,
        pageSize: params.pageSize,
      })}`,
    );
    return pageSchema(journeySummarySchema).parse(raw);
  },
};

export const journeysApi = {
  async create(payload: {
    id: string;
    campaignId?: string;
    newCampaign?: { name: string };
    name: string;
    graph: JourneyGraph;
  }): Promise<CreateJourneyResponse> {
    const raw = await apiRequest<unknown>("/api/v1/journeys", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    return createJourneyResponseSchema.parse(raw);
  },

  async get(id: string): Promise<JourneySummary> {
    const raw = await apiRequest<unknown>(`/api/v1/journeys/${id}`);
    return journeySummarySchema.parse(raw);
  },

  async getDraft(id: string): Promise<JourneyDraft> {
    const raw = await apiRequest<unknown>(`/api/v1/journeys/${id}/draft`);
    return journeyDraftSchema.parse(raw);
  },

  async openDraft(id: string): Promise<JourneyDraft> {
    const raw = await apiRequest<unknown>(`/api/v1/journeys/${id}/draft/open`, {
      method: "POST",
    });
    return journeyDraftSchema.parse(raw);
  },

  async saveDraft(
    id: string,
    payload: { revision: number; graph: JourneyGraph },
  ): Promise<SaveDraftResponse> {
    const raw = await apiRequest<unknown>(`/api/v1/journeys/${id}/draft`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    });
    return saveDraftResponseSchema.parse(raw);
  },

  async resolveTime(payload: {
    timeZone: string;
    localDateTime: string;
    offset?: string;
  }): Promise<ResolveTimeResponse> {
    const raw = await apiRequest<unknown>(
      "/api/v1/journey-graphs/resolve-time",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      },
    );
    return resolveTimeResponseSchema.parse(raw);
  },
};
