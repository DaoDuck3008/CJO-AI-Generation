"use client";

import { useState, type ReactNode } from "react";
import { usePathname, useParams } from "next/navigation";
import { AdminSidebar } from "./AdminSidebar";
import { AdminHeader } from "./AdminHeader";

export function AdminShell({ children }: { children: ReactNode }) {
  const [collapsed, setCollapsed] = useState(false);

  const pathname = usePathname();
  const { id } = useParams<{ id?: string }>();
  const journeyId =
    /^\/journeys\/[^/]+\/?$/.test(pathname) && id !== "new" ? id : undefined;
  return (
    <div
      className={journeyId ? "flex h-dvh overflow-hidden" : "flex min-h-dvh"}
    >
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-50 focus:bg-white focus:px-3 focus:py-2"
      >
        Đến nội dung
      </a>
      <AdminSidebar
        collapsed={collapsed}
        onToggle={() => setCollapsed((value) => !value)}
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <AdminHeader journeyId={journeyId} />
        <main
          id="main"
          tabIndex={-1}
          className={
            journeyId
              ? "flex min-h-0 flex-1 flex-col overflow-auto"
              : "flex-1 p-4 lg:p-6"
          }
        >
          {children}
        </main>
      </div>
    </div>
  );
}
