import type { ImportBatch, ImportRow } from "@/lib/api/profiles";

export const batchLabels: Record<ImportBatch["status"], string> = {
  PREVIEW: "Chờ xác nhận",
  QUEUED: "Đang xử lý",
  COMPLETED: "Đã xử lý",
};

export const rowLabels: Record<ImportRow["status"], string> = {
  PENDING: "Chờ nhập",
  WRITING: "Đang đối soát",
  INVALID: "Lỗi",
  SUCCEEDED: "Đã nhập",
};
