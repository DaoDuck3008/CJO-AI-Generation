import { apiRequest } from "./client";
import type { JourneyGraph } from "./journeyGraph";

export type RunGraph = Omit<JourneyGraph, "timeZone" | "segmentIds"> & {
  metadata: { timeZone: string; segmentIds: number[] };
};
export type Run = {
  id: string;
  publicationId: string;
  scheduledAt: string;
  startedAt?: string;
  state: string;
  reason?: string;
  matched: number;
  enrolled: number;
  skipped: number;
  active: number;
  completed: number;
  failed: number;
  stopped: number;
};
export type Enrollment = {
  id: string;
  profileId: string;
  fullName?: string;
  email?: string;
  state: string;
  reason?: string;
  reasonDetail?: string;
  nodeId?: string;
  nodeType?: string;
  taskState?: string;
  taskId?: string;
  dueAt?: string;
  waitStartedAt?: string;
};
export type ManualExecution = {
  id: string;
  runId?: string | null;
  state: "QUEUED" | "RUNNING" | "COMPLETED" | "FAILED";
  finishedAt?: string | null;
  errorCode?: string | null;
};
export type ManualExecutionView = {
  action: "START" | "CONTINUE";
  available: boolean;
  scheduledAt: string | null;
  waiting: number;
  execution: ManualExecution | null;
};
export type RuntimeAction = "PAUSE" | "RESUME" | "STOP";
export type RuntimeState = {
  publicationId: string | null;
  runtimeRevision: number;
  status: string;
  availableActions: RuntimeAction[];
  simulation?: boolean;
};
export type Page<T> = { items: T[]; nextOffset: number | null };
export type RunDetail = {
  run: Run;
  nodes: {
    nodeId: string;
    active: number;
    completed: number;
    failed: number;
  }[];
  queue: {
    pending: number;
    overdue: number;
    expiredLeases: number;
    oldestDueAt?: string;
    unknownSends: number;
  };
};
export type Timeline = {
  enrollment: Enrollment;
  tasks: {
    id: string;
    nodeId: string;
    nodeType: string;
    state: string;
    outcome?: string;
    reason?: string;
    reasonDetail?: string;
    branchKey?: string;
    eventId?: string;
    decidedAt?: string;
    dueAt: string;
  }[];
  sends: {
    id: string;
    taskId: string;
    state: string;
    connectorId: number;
    templateVersion: number;
    recipient: string;
    sendMode: string;
  }[];
  attempts: {
    id: string;
    operationId: string;
    attemptNo: number;
    state: string;
    startedAt?: string;
    finishedAt?: string;
    resultCode?: string;
    providerRequestId?: string;
  }[];
  events: {
    id: string;
    operationId: string;
    eventType: string;
    source: string;
    occurredAt: string;
  }[];
};

export function journeyRuntimePath(id: string): `/api/${string}` {
  return `/api/v1/journeys/${id}`;
}
export function runtimePost<T>(path: `/api/${string}`, body: object) {
  return apiRequest<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
}
export const runtimeLabels: Record<string, string> = {
  SENT: "Đã xử lý",
  NOT_SENT: "Chờ xử lý",
  INACTIVE: "Ngừng chạy",
  EVALUATING: "Đang đọc đối tượng",
  RETRY_PENDING: "Chờ thử lại",
  FINALIZED: "Đã chốt",
  SKIPPED: "Bỏ qua",
  CLOSED: "Đã đóng",
  OPEN: "Đang mở",
  ACTIVE: "Đang chạy",
  COMPLETED: "Hoàn tất",
  FAILED: "Lỗi",
  STOPPED: "Đã dừng",
  RUNNING: "Đang chạy",
  PAUSED: "Tạm dừng",
  DONE: "Đã xử lý",
  PENDING: "Đang chờ",
  CLAIMED: "Đang xử lý",
  CANCELLED: "Đã hủy",
  ACCEPTED: "Đã tiếp nhận",
  RETRY: "Chờ gửi lại",
  IN_FLIGHT: "Đang gửi",
  PREPARED: "Đã chuẩn bị",
  UNKNOWN: "Chờ đối soát",
  VIEWED: "Đã mở email",
  CLICKED: "Đã bấm nút trong email",
  DELIVERED: "Đã giao tin",
  BOUNCED: "Bị máy chủ thư trả lại",
  DELIVERY_DELAYED: "Giao tin bị chậm",
  COMPLAINED: "Bị báo là thư rác",
  SUPPRESSED: "Resend chặn địa chỉ nhận",
  RESEND: "Resend",
  LINK: "Từ email của khách",
  SIMULATION: "Giả lập",
  SIMULATED_ACCEPTED: "Đối soát đã nhận",
  SIMULATED_RETRY: "Đối soát chưa nhận",
  ES_UNAVAILABLE: "Chưa đọc được danh sách hồ sơ",
  OUTSIDE_CATCH_UP_WINDOW: "Quá cửa sổ chạy bù",
  SUPERSEDED: "Đã có kỳ mới hơn",
  PUBLICATION_REPLACED: "Cấu hình đã thay đổi",
  CLOSE_ENROLLMENT: "Ngừng ghi danh",
  STOP: "Dừng hẳn",
  WAIT_BYPASSED: "Cho qua thời gian chờ",
  WAIT_COMPLETED: "Đã qua mốc chờ",
  STARTER_COMPLETED: "Đã khởi phát",
  GRAPH_END: "Kết thúc Journey",
  SEND_ACCEPTED: "Đã nhận yêu cầu gửi",
  SEND_FAILED: "Gửi thất bại",
  RESEND_ACCEPTED: "Resend đã tiếp nhận",
  RESEND_SEND_FAILED: "Resend báo gửi thất bại",
  RESEND_DISABLED: "Chưa bật gửi thật qua Resend",
  EMAIL_RECIPIENT_NOT_ALLOWED: "Hồ sơ không thuộc danh sách nhận thử",
  RESEND_FROM_MISSING: "Thiếu địa chỉ người gửi Resend",
  RESEND_API_KEY_MISSING: "Chưa cấu hình API key Resend",
  RESEND_SECRET_REF_MISSING: "Tên biến API key Resend không hợp lệ",
  RESEND_RESPONSE_UNAVAILABLE: "Chưa rõ kết quả từ Resend",
  CHANNEL_PROVIDER_UNSUPPORTED: "Nhà cung cấp chưa có adapter gửi thật",
  TRUE: "Đúng",
  FALSE: "Sai",
  INTERACTION_MATCHED: "Có tín hiệu khớp",
  INTERACTION_NOT_FOUND: "Chưa có tín hiệu khớp",
  NEXT: "Tiếp theo",
  CONDITION_MATCHED: "Khớp điều kiện",
  NO_CONDITION_MATCH: "Không khớp điều kiện",
  NOT_MATCHING: "Không khớp",
  JOURNEY_STOPPED: "Journey đã dừng",
  RECIPIENT_MISSING: "Thiếu người nhận",
  TEMPLATE_VARIABLE_INVALID: "Thiếu hoặc sai biến mẫu",
  PROFILE_NOT_FOUND: "Không tìm thấy hồ sơ",
  PROFILE_READ_RETRIES_EXHAUSTED: "Đã hết lượt thử đọc hồ sơ",
  STEP_EXECUTION_FAILED: "Lỗi hệ thống, đã hết lượt thử lại",
  NODE_CONFIGURATION_INVALID: "Cấu hình node có lỗi",
};
export function runtimeLabel(value?: string) {
  return value ? (runtimeLabels[value] ?? value) : "—";
}
/** Phần làm rõ lý do lỗi. Biến mẫu lưu dạng "ten_bien:MISSING", phần khác là câu có sẵn. */
export function reasonDetail(reason?: string, detail?: string) {
  if (!detail || reason !== "TEMPLATE_VARIABLE_INVALID") return detail;
  return detail
    .split(",")
    .map((item) => {
      const [name, issue] = item.split(":");
      return issue === "MISSING"
        ? `Hồ sơ chưa có giá trị cho biến ${name}`
        : `Giá trị của biến ${name} không đúng kiểu`;
    })
    .join(". ");
}
/** Mốc lịch và mốc phát hành chỉ cần đến phút. */
export function runtimeMinute(value?: string | null) {
  return value
    ? new Date(value).toLocaleString("vi-VN", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      })
    : "—";
}
export function runtimeTime(value?: string) {
  return value ? new Date(value).toLocaleString("vi-VN") : "—";
}
