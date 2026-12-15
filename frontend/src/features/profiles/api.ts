import { ApiError, apiRequest } from "@/shared/api/client";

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
export type ImportBatch = {
  id: string;
  source: "CSV" | "SEED";
  seedVersion: string | null;
  columns: Field[];
  ignoredColumns: string[];
  status: "PREVIEW" | "QUEUED" | "COMPLETED";
  lastError: string | null;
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
  list: (after: string | null) =>
    json<Page<Profile, string>>(`${root}${after ? `?after=${after}` : ""}`),
  detail: (id: string) => json<Profile>(`${root}/${id}`),
  fields: () => json<Field[]>(`${root}/fields`),
  addField: (field: Omit<Field, "id">) => post<Field>(`${root}/fields`, field),
  create: (profile: {
    externalId: string;
    attributes: Record<string, string>;
  }) => post<Profile>(root, profile),
  imports: () => json<ImportBatch[]>(`${root}/imports`),
  batch: (id: string) => json<ImportBatch>(`${root}/imports/${id}`),
  rows: (id: string, after: number) =>
    json<Page<ImportRow, number>>(`${root}/imports/${id}/rows?after=${after}`),
  confirm: (id: string) =>
    json<ImportBatch>(`${root}/imports/${id}/confirm`, { method: "POST" }),
  seed: () => json<ImportBatch>(`${root}/imports/seed`, { method: "POST" }),
  upload(file: File) {
    const data = new FormData();
    data.set("file", file);
    return json<ImportBatch>(`${root}/imports`, { method: "POST", body: data });
  },
};

export function problem(error: unknown): { message: string; field?: string } {
  if (
    error instanceof ApiError &&
    error.problem &&
    typeof error.problem === "object"
  ) {
    const detail = "detail" in error.problem ? error.problem.detail : undefined;
    const field = "field" in error.problem ? error.problem.field : undefined;
    if (typeof detail === "string")
      return {
        message: detail,
        field: typeof field === "string" ? field : undefined,
      };
  }
  return { message: "Không thể hoàn thành yêu cầu. Hãy thử lại." };
}

export function display(value: Value | undefined) {
  if (value === null || value === undefined) return "—";
  if (typeof value === "boolean") return value ? "Đúng" : "Sai";
  return value;
}
