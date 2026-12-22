"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";
import { ChevronLeft, ChevronRight, Workflow } from "lucide-react";
import { adminGroups, currentAdminItem } from "./navigation";

interface AdminSidebarProps {
  collapsed: boolean;
  onToggle: () => void;
}

export function AdminSidebar({ collapsed, onToggle }: AdminSidebarProps) {
  const pathname = usePathname();
  const [tabletExpanded, setTabletExpanded] = useState(false);
  const activeItem = currentAdminItem(pathname);
  const labels = `${tabletExpanded ? "inline" : "sr-only"} ${collapsed ? "lg:sr-only" : "lg:not-sr-only lg:inline"}`;

  return (
    <aside
      className={`sticky top-0 z-30 flex h-dvh shrink-0 flex-col border-r border-white/10 bg-sidebar text-sidebar-text [&_:focus-visible]:outline-blue-300 ${tabletExpanded ? "w-sidebar -mr-44 lg:mr-0" : "w-sidebar-rail"} ${collapsed ? "lg:w-sidebar-rail" : "lg:w-sidebar"}`}
    >
      <Link
        href="/overview"
        aria-label="CJO"
        className="flex h-14 shrink-0 items-center gap-2.5 border-b border-white/10 px-4 font-semibold text-white"
      >
        <span className="grid size-8 shrink-0 place-items-center rounded-control bg-sidebar-active">
          <Workflow size={20} aria-hidden="true" />
        </span>
        <span className={labels}>CJO</span>
      </Link>
      <nav
        aria-label="Điều hướng chính"
        id="admin-navigation"
        className="flex-1 space-y-4 overflow-y-auto px-2 py-4"
      >
        {adminGroups.map(({ label: group, items }) => (
          <div
            key={group}
            role="group"
            aria-label={group}
            className="space-y-1"
          >
            <div
              aria-hidden="true"
              className={`px-3 pb-1 text-xs font-medium ${tabletExpanded ? "block" : "hidden"} ${collapsed ? "lg:hidden" : "lg:block"}`}
            >
              {group}
            </div>
            {items.map(({ href, label, icon: Icon }) => {
              const active = activeItem?.href === href;

              return (
                <Link
                  key={href}
                  href={href}
                  aria-label={label}
                  aria-current={active ? "page" : undefined}
                  title={label}
                  onClick={() => setTabletExpanded(false)}
                  className={`flex h-10 items-center gap-3 rounded-control px-3.5 text-sm focus-visible:-outline-offset-2 ${active ? "bg-sidebar-active font-medium text-white" : "hover:bg-sidebar-hover hover:text-white"}`}
                >
                  <Icon size={18} aria-hidden="true" className="shrink-0" />
                  <span className={`truncate ${labels}`}>{label}</span>
                </Link>
              );
            })}
          </div>
        ))}
      </nav>
      <button
        type="button"
        aria-label={
          tabletExpanded ? "Thu gọn điều hướng" : "Mở rộng điều hướng"
        }
        aria-expanded={tabletExpanded}
        aria-controls="admin-navigation"
        onClick={() => setTabletExpanded((value) => !value)}
        className="flex h-12 shrink-0 items-center gap-3 border-t border-white/10 px-5 text-xs text-slate-300 hover:bg-white/5 lg:hidden"
      >
        {tabletExpanded ? (
          <ChevronLeft size={18} />
        ) : (
          <ChevronRight size={18} />
        )}
        {tabletExpanded && <span>Thu gọn</span>}
      </button>
      <button
        type="button"
        aria-label={collapsed ? "Mở rộng điều hướng" : "Thu gọn điều hướng"}
        aria-expanded={!collapsed}
        aria-controls="admin-navigation"
        onClick={onToggle}
        className="hidden h-12 shrink-0 items-center gap-3 border-t border-white/10 px-5 text-xs text-slate-300 hover:bg-white/5 lg:flex"
      >
        {collapsed ? <ChevronRight size={18} /> : <ChevronLeft size={18} />}
        {!collapsed && <span>Thu gọn</span>}
      </button>
    </aside>
  );
}
