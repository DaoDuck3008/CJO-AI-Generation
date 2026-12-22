import {
  Activity,
  AlertCircle,
  Archive,
  CheckCircle2,
  CirclePause,
  Clock,
  RotateCcw,
  SkipForward,
  Square,
  type LucideIcon,
} from "lucide-react";
import { StatusBadge } from "@/components/journeys/JourneyWorkspace";
import { runtimeLabel, type Run } from "@/lib/api/journeyRuntime";

type Look = { icon: LucideIcon; color: string };

const looks: Record<string, Look> = {
  EVALUATING: { icon: Clock, color: "bg-primary-soft text-primary" },
  RETRY_PENDING: { icon: RotateCcw, color: "bg-warning-soft text-warning" },
  FINALIZED: { icon: CheckCircle2, color: "bg-success-soft text-success" },
  SKIPPED: { icon: SkipForward, color: "bg-danger-soft text-danger" },
  CLOSED: { icon: Archive, color: "bg-neutral-soft text-neutral" },
  ACTIVE: { icon: Activity, color: "bg-primary-soft text-primary" },
  COMPLETED: { icon: CheckCircle2, color: "bg-success-soft text-success" },
  FAILED: { icon: AlertCircle, color: "bg-danger-soft text-danger" },
  STOPPED: { icon: Square, color: "bg-neutral-soft text-neutral" },
};

/** Trạng thái kỳ chạy hoặc lượt khách. Dùng nền trắng khi đặt trên thanh có màu. */
export function RuntimeBadge({
  state,
  onBar = false,
}: {
  state: string;
  onBar?: boolean;
}) {
  const look = looks[state] ?? {
    icon: Clock,
    color: "bg-neutral-soft text-neutral",
  };
  return (
    <StatusBadge
      icon={look.icon}
      color={onBar ? `bg-surface ${look.color.split(" ")[1]}` : look.color}
    >
      {runtimeLabel(state)}
    </StatusBadge>
  );
}

/** Trạng thái vận hành của Journey đã phát hành. */
export function JourneyStatusBadge({ status }: { status: string }) {
  const running = status === "ACTIVE";
  return (
    <StatusBadge
      icon={running ? Activity : CirclePause}
      color={running ? "bg-success text-white" : "bg-warning-soft text-warning"}
    >
      {runtimeLabel(status)}
    </StatusBadge>
  );
}

const parts = [
  {
    key: "completed",
    label: "hoàn tất",
    icon: CheckCircle2,
    bar: "bg-success",
    text: "text-success",
  },
  {
    key: "active",
    label: "đang chạy",
    icon: Activity,
    bar: "bg-primary",
    text: "text-primary",
  },
  {
    key: "failed",
    label: "lỗi",
    icon: AlertCircle,
    bar: "bg-danger",
    text: "text-danger",
  },
  {
    key: "stopped",
    label: "đã dừng",
    icon: Square,
    bar: "bg-control",
    text: "text-muted",
  },
] as const;

/** Tỷ lệ khách theo kết quả trong một kỳ. */
export function RunProgress({
  run,
  counts = true,
}: {
  run: Run;
  counts?: boolean;
}) {
  if (!run.enrolled)
    return <span className="text-xs text-muted">Chưa có khách ghi danh</span>;
  const shown = parts.filter(({ key }) => run[key] > 0);
  return (
    <div className="space-y-1">
      <div
        role="img"
        aria-label={shown
          .map(({ key, label }) => `${run[key]} ${label}`)
          .join(", ")}
        className="flex h-1.5 gap-0.5 overflow-hidden rounded-full bg-neutral-soft"
      >
        {shown.map(({ key, bar }) => (
          <span key={key} className={bar} style={{ flexGrow: run[key] }} />
        ))}
      </div>
      {counts && (
        <div aria-hidden="true" className="flex gap-3 text-xs">
          {shown.map(({ key, label, icon: Icon, text }) => (
            <span
              key={key}
              title={`${run[key]} ${label}`}
              className={`inline-flex items-center gap-1 ${text}`}
            >
              <Icon size={12} />
              {run[key]}
            </span>
          ))}
        </div>
      )}
    </div>
  );
}
