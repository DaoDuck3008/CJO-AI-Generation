import { Check } from "lucide-react";
import { panel } from "@/components/ui/styles";

export function FlowSteps({
  labels,
  current,
}: {
  labels: string[];
  current: number;
}) {
  return (
    <ol
      aria-label="Các bước"
      className={`${panel} flex flex-wrap items-center gap-x-5 gap-y-3 p-3 sm:justify-between sm:px-4`}
    >
      {labels.map((label, index) => (
        <li
          key={label}
          aria-current={current === index ? "step" : undefined}
          className={`flex items-center gap-2 text-sm ${current === index ? "font-semibold text-primary" : "text-muted"}`}
        >
          <span
            className={`grid size-7 shrink-0 place-items-center rounded-full text-xs font-semibold ${index < current ? "bg-success-soft text-success" : index === current ? "bg-primary text-white" : "bg-neutral-soft text-neutral"}`}
          >
            {index < current ? (
              <Check size={15} aria-label="Đã hoàn thành" />
            ) : (
              index + 1
            )}
          </span>
          {label}
        </li>
      ))}
    </ol>
  );
}
