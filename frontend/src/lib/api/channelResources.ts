import { apiRequest } from "./client";
import type { FieldType } from "./profiles";

export type Channel = "EMAIL" | "ZNS";
export const resourceLabels = {
  email: "Email",
  zns: "ZNS",
  connections: "Kết nối",
};
export type Resource = keyof typeof resourceLabels;
export const connectionStatus = {
  DEMO: "Giả lập",
  DECLARED: "Đã khai báo cấu hình",
  MISSING_CONFIGURATION: "Thiếu cấu hình",
};
export type ConnectionInput = {
  channel: Channel;
  code: string;
  name: string;
  provider: string;
  secretRef: string | null;
  demo: boolean;
};
export type Connection = ConnectionInput & {
  id: number;
  status: "DEMO" | "DECLARED" | "MISSING_CONFIGURATION";
};
export type ConnectionCheck = {
  ready: boolean;
  items: { label: string; ok: boolean; detail: string }[];
};
export type TestResult = {
  outcome: string;
  simulated: boolean;
  code: string;
};
export type Variable = {
  name: string;
  type: FieldType;
  required: boolean;
  fieldId: number;
};
export type TemplateInput = {
  channel: Channel;
  code: string;
  content: {
    name: string;
    connectorId: number;
    providerTemplateCode: string;
    unit: string;
    title: string;
    body: string;
    button: string;
    variables: Variable[];
  };
};
export type Template = TemplateInput & { id: number; version: number };
export type Preview = {
  title: string;
  body: string;
  values: { name: string; value: string; issue: string | null }[];
};

async function request<T>(
  path: `/api/${string}`,
  body?: unknown,
  method = "POST",
) {
  const result = await apiRequest<T>(
    path,
    body === undefined
      ? undefined
      : {
          method,
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(body),
        },
  );
  if (result === undefined) throw new Error("Máy chủ chưa trả về dữ liệu.");
  return result;
}

export const channelApi = {
  connections: () => request<Connection[]>("/api/v1/channel-connectors"),
  connection: (id: number) =>
    request<Connection>(`/api/v1/channel-connectors/${id}`),
  saveConnection: (draft: ConnectionInput, id?: number) =>
    id === undefined
      ? request<Connection>("/api/v1/channel-connectors", draft)
      : request<Connection>(`/api/v1/channel-connectors/${id}`, draft, "PUT"),
  templates: (channel: Channel) =>
    request<Template[]>(`/api/v1/message-templates?channel=${channel}`),
  template: (id: number, version?: number) =>
    request<Template>(
      `/api/v1/message-templates/${id}${version == null ? "" : `?version=${version}`}`,
    ),
  versions: (id: number) =>
    request<number[]>(`/api/v1/message-templates/${id}/versions`),
  saveTemplate: (draft: TemplateInput, id?: number) =>
    id === undefined
      ? request<Template>("/api/v1/message-templates", draft)
      : request<Template>(`/api/v1/message-templates/${id}`, draft, "PUT"),
  check: (id: number) =>
    request<ConnectionCheck>(`/api/v1/channel-connectors/${id}/check`, {}),
  deleteConnection: (id: number) =>
    apiRequest<void>(`/api/v1/channel-connectors/${id}`, { method: "DELETE" }),
  deleteTemplate: (id: number) =>
    apiRequest<void>(`/api/v1/message-templates/${id}`, { method: "DELETE" }),
  testSend: (template: TemplateInput, profileId: string, recipient: string) =>
    request<TestResult>("/api/v1/message-templates/test-send", {
      template,
      profileId,
      recipient,
    }),
  preview: (template: TemplateInput, profileId: string) =>
    request<Preview>("/api/v1/message-templates/preview", {
      template,
      profileId,
    }),
};
