import type { ImportBatch } from "@/lib/api/profiles";
import { batchLabels } from "@/lib/profiles";

const tones = {
  PREVIEW: "bg-primary-soft text-primary",
  QUEUED: "bg-warning-soft text-warning",
  COMPLETED: "bg-neutral-soft text-neutral",
};

export function ImportStatus({ status }: { status: ImportBatch["status"] }) {
  return (
    <span
      className={`inline-flex rounded-full px-2 py-1 text-xs font-medium ${tones[status]}`}
    >
      {batchLabels[status]}
    </span>
  );
}
