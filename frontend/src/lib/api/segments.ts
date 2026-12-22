import { apiRequest } from "@/lib/api/client";
import type { Page, Profile } from "@/lib/api/profiles";

export const operators = {
  EQ: "Bằng",
  NE: "Khác",
  IN: "Thuộc danh sách",
  GT: "Lớn hơn",
  GTE: "Lớn hơn hoặc bằng",
  LT: "Nhỏ hơn",
  LTE: "Nhỏ hơn hoặc bằng",
  EMPTY: "Trống",
  NOT_EMPTY: "Có giá trị",
} as const;

export type Operator = keyof typeof operators;
export type Condition = {
  fieldId: number;
  operator: Operator;
  values: string[];
};
export type Expression = { mode: "ALL" | "ANY"; conditions: Condition[] };
export type Draft = { name: string; expression: Expression };
export type Segment = Draft & { id: number; updatedAt: string | null };

const root = "/api/v1/segments";
async function request<T>(
  path: `/api/${string}`,
  method = "GET",
  body?: unknown,
) {
  const result = await apiRequest<T>(path, {
    method,
    ...(body === undefined
      ? {}
      : {
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        }),
  });
  if (result === undefined) throw new Error("Máy chủ chưa trả về dữ liệu.");
  return result;
}

export const segmentsApi = {
  list: () => request<Segment[]>(root),
  detail: (id: number) => request<Segment>(`${root}/${id}`),
  save: (id: number | null, draft: Draft) =>
    id === null
      ? request<Segment>(root, "POST", draft)
      : request<Segment>(`${root}/${id}`, "PUT", draft),
  remove: (id: number) =>
    apiRequest<void>(`${root}/${id}`, { method: "DELETE" }),
  usages: (id: number) => request<string[]>(`${root}/${id}/usages`),
  count: (expression: Expression) =>
    request<{ total: number }>(`${root}/preview/count`, "POST", expression),
  preview: (expression: Expression, after: string | null) =>
    request<Page<Profile, string>>(
      `${root}/preview${after ? `?after=${encodeURIComponent(after)}` : ""}`,
      "POST",
      expression,
    ),
};
