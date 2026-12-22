import { ApiError, apiRequest } from "@/lib/api/client";
import type { Expression } from "@/lib/api/segments";

const root = "/api/v1/profiles";

export const fieldLabels = {
  TEXT: "Văn bản",
  INTEGER: "Số nguyên",
  DECIMAL: "Số thập phân",
  BOOLEAN: "Đúng / Sai",
  DATE: "Ngày",
  DATETIME: "Ngày giờ",
} as const;
export type FieldType = keyof typeof fieldLabels;
export type Field = {
  id: number;
  code: string;
  label: string;
  type: FieldType;
  required: boolean;
};
export type Value = string | boolean | null;
export type Profile = {
  id: string;
  externalId: string;
  attributes: Record<string, Value>;
};
export type Page<T, Cursor> = { items: T[]; nextCursor: Cursor | null };
export type ProfileSearch = {
  q: string;
  contact: "ALL" | "HAS_EMAIL" | "HAS_PHONE" | "NO_CONTACT";
  sort: "EXTERNAL_ASC" | "EXTERNAL_DESC";
};
export type ProfileQuery = ProfileSearch & {
  after: string | null;
  expression: Expression | null;
};
export type ProfileJourney = {
  enrollmentId: string;
  journeyId: string;
  journeyName: string;
  runId: string;
  scheduledAt: string;
  state: "ACTIVE" | "COMPLETED" | "FAILED" | "STOPPED";
};
export type ImportBatch = {
  id: string;
  source: "CSV" | "SEED";
  seedVersion: string | null;
  columns: Field[];
  ignoredColumns: string[];
  status: "PREVIEW" | "QUEUED" | "COMPLETED";
  lastError: string | null;
  createdAt: string;
  fileName: string | null;
  totalRows: number;
  succeededRows: number;
  invalidRows: number;
};
export type ImportRow = {
  number: number;
  externalId: string | null;
  status: "PENDING" | "WRITING" | "INVALID" | "SUCCEEDED";
  error: string | null;
  attributes: Record<string, Value>;
};

async function json<T>(path: `/api/${string}`, init?: RequestInit): Promise<T> {
  const result = await apiRequest<T>(path, init);
  if (result === undefined) throw new Error("Máy chủ chưa trả về dữ liệu.");
  return result;
}

function post<T>(path: `/api/${string}`, body: unknown) {
  return json<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}

export const profileApi = {
  list: (after: string | null, search: ProfileSearch) => {
    const params = new URLSearchParams(search);
    if (after !== null) params.set("after", after);
    return json<Page<Profile, string>>(`${root}?${params}`);
  },
  detail: (id: string) => json<Profile>(`${root}/${id}`),
  fields: () => json<Field[]>(`${root}/fields`),
  addField: (field: Omit<Field, "id">) => post<Field>(`${root}/fields`, field),
  create: (profile: {
    externalId: string;
    attributes: Record<string, string>;
  }) => post<Profile>(root, profile),
  update: (id: string, attributes: Record<string, string>) =>
    json<Profile>(`${root}/${id}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ attributes }),
    }),
  remove: (id: string) =>
    apiRequest<void>(`${root}/${id}`, { method: "DELETE" }),
  search: ({ after, ...search }: ProfileQuery) =>
    post<Page<Profile, string> & { total: number }>(`${root}/search`, {
      ...search,
      after,
    }),
  removeMany: (ids: string[]) =>
    post<{ deleted: number }>(`${root}/delete`, { ids }),
  journeys: (id: string) => json<ProfileJourney[]>(`${root}/${id}/journeys`),
  imports: (page: number, size: number) =>
    json<{ items: ImportBatch[]; total: number }>(
      `${root}/imports?page=${page}&size=${size}`,
    ),
  batch: (id: string) => json<ImportBatch>(`${root}/imports/${id}`),
  rows: (id: string, after: number, invalidOnly = false) =>
    json<Page<ImportRow, number>>(
      `${root}/imports/${id}/rows?after=${after}${invalidOnly ? "&status=INVALID" : ""}`,
    ),
  updateField: (id: number, input: { label: string; required: boolean }) =>
    json<Field>(`${root}/fields/${id}`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(input),
    }),
  removeField: (id: number) =>
    apiRequest<void>(`${root}/fields/${id}`, { method: "DELETE" }),
  confirm: (id: string) =>
    json<ImportBatch>(`${root}/imports/${id}/confirm`, { method: "POST" }),
  seed: () => json<ImportBatch>(`${root}/imports/seed`, { method: "POST" }),
  upload(file: File) {
    const data = new FormData();
    data.set("file", file);
    return json<ImportBatch>(`${root}/imports`, { method: "POST", body: data });
  },
};

export function problem(error: unknown) {
  if (
    error instanceof ApiError &&
    error.problem &&
    typeof error.problem === "object"
  ) {
    const detail = "detail" in error.problem ? error.problem.detail : undefined;
    const field = "field" in error.problem ? error.problem.field : undefined;
    const requestId =
      "requestId" in error.problem &&
      typeof error.problem.requestId === "string"
        ? error.problem.requestId
        : undefined;
    const rawFields =
      "fieldErrors" in error.problem ? error.problem.fieldErrors : undefined;
    const fieldErrors = Array.isArray(rawFields)
      ? rawFields.filter(
          (item): item is { field: string; message: string } =>
            item &&
            typeof item.field === "string" &&
            typeof item.message === "string",
        )
      : [];
    if (typeof detail === "string")
      return {
        message:
          error.status >= 500 && requestId
            ? `${detail} Mã tra cứu: ${requestId}.`
            : detail,
        field: typeof field === "string" ? field : undefined,
        fieldErrors,
        requestId,
      };
  }
  return {
    message: "Không thể hoàn thành yêu cầu. Hãy thử lại.",
    fieldErrors: [],
  };
}

export function display(value: Value | undefined) {
  if (value === null || value === undefined) return "—";
  if (typeof value === "boolean") return value ? "Đúng" : "Sai";
  return value;
}
