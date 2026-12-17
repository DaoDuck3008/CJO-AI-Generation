import { connectionStatus, type Connection } from "@/lib/api/channelResources";

const tones = {
  DEMO: "bg-neutral-soft text-neutral",
  DECLARED: "bg-primary-soft text-primary",
  MISSING_CONFIGURATION: "bg-warning-soft text-warning",
};

export function ConnectionStatus({ status }: { status: Connection["status"] }) {
  return (
    <span
      className={`inline-flex rounded-full px-2 py-1 text-xs font-medium ${tones[status]}`}
    >
      {connectionStatus[status]}
    </span>
  );
}
