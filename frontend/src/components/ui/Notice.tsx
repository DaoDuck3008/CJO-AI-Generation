import type { ReactNode } from "react";
import { AlertCircle } from "lucide-react";

export function Notice({ children }: { children: ReactNode }) {
  return (
    <div
      role="alert"
      className="flex items-start gap-2 rounded-sm border border-orange-200 bg-orange-50 px-3 py-2.5 text-sm text-warning"
    >
      <AlertCircle size={16} aria-hidden="true" className="mt-0.5 shrink-0" />
      <p>{children}</p>
    </div>
  );
}
