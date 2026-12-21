import {
  Calendar,
  Clock,
  Hash,
  Percent,
  ToggleLeft,
  Type,
  type LucideIcon,
} from "lucide-react";
import { fieldLabels, type FieldType } from "@/lib/api/profiles";

const typeStyle: Record<FieldType, { cls: string; icon: LucideIcon }> = {
  TEXT: { cls: "bg-neutral-soft text-neutral", icon: Type },
  INTEGER: { cls: "bg-primary-soft text-primary", icon: Hash },
  DECIMAL: { cls: "bg-primary-soft text-primary", icon: Percent },
  BOOLEAN: { cls: "bg-check-soft text-check", icon: ToggleLeft },
  DATE: { cls: "bg-success-soft text-success", icon: Calendar },
  DATETIME: { cls: "bg-warning-soft text-warning", icon: Clock },
};

export function FieldTypeBadge({ type }: { type: FieldType }) {
  const { cls, icon: Icon } = typeStyle[type];

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium whitespace-nowrap ${cls}`}
    >
      <Icon size={12} aria-hidden="true" />
      {fieldLabels[type]}
    </span>
  );
}
