import type { ReactNode } from "react";

interface AdminPageProps {
  title: string;
  actions?: ReactNode;
  children: ReactNode;
}

export function AdminPage({ title, actions, children }: AdminPageProps) {
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl leading-8 font-bold tracking-tight">{title}</h1>
        {actions}
      </div>
      {children}
    </div>
  );
}
