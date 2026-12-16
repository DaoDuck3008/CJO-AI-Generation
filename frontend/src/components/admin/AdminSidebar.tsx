"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";
import { ChevronLeft, ChevronRight, Workflow } from "lucide-react";
import { adminNavigation } from "./navigation";

interface AdminSidebarProps {
  collapsed: boolean;
  onToggle: () => void;
}

export function AdminSidebar({ collapsed, onToggle }: AdminSidebarProps) {
  const pathname = usePathname();
  const [tabletExpanded, setTabletExpanded] = useState(false);

  return (
    <aside
      className={`sticky top-0 z-30 flex h-dvh shrink-0 flex-col border-r border-sidebar-active bg-sidebar text-slate-200 ${tabletExpanded ? "w-52" : "w-16"} ${collapsed ? "lg:w-16" : "lg:w-56"}`}
    >
      <Link
        href="/profiles"
        aria-label="CJO"
        className="flex h-14 shrink-0 items-center gap-2.5 border-b border-white/10 px-4 font-semibold text-white"
      >
        <Workflow
          size={23}
          aria-hidden="true"
          className="shrink-0 text-blue-300"
        />
        <span
          className={`${tabletExpanded ? "inline" : "hidden"} ${collapsed ? "lg:hidden" : "lg:inline"}`}
        >
          CJO
        </span>
      </Link>
      <nav
        aria-label="Điều hướng chính"
        id="admin-navigation"
        className="flex-1 space-y-1 overflow-y-auto px-2 py-3"
      >
        {adminNavigation.map(({ href, label, icon: Icon }) => {
          const active = pathname === href || pathname.startsWith(`${href}/`);

          return (
            <Link
              key={href}
              href={href}
              aria-label={label}
              aria-current={active ? "page" : undefined}
              title={label}
              onClick={() => setTabletExpanded(false)}
              className={`flex h-10 items-center gap-3 rounded-sm border-l-2 px-3 text-sm ${active ? "border-blue-400 bg-sidebar-active font-medium text-white" : "border-transparent text-slate-300 hover:bg-white/5 hover:text-white"}`}
            >
              <Icon size={18} aria-hidden="true" className="shrink-0" />
              <span
                className={`truncate ${tabletExpanded ? "inline" : "hidden"} ${collapsed ? "lg:hidden" : "lg:inline"}`}
              >
                {label}
              </span>
            </Link>
          );
        })}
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
