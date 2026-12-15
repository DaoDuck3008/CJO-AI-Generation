"use client";

import { ContactRound, Layers3, PanelLeft, Send, Workflow } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useState } from "react";

const sections = [
  { href: "/profiles", label: "Hồ sơ", icon: ContactRound },
  { href: "/segments", label: "Segment", icon: Layers3 },
  { href: "/channel-resources", label: "Tài nguyên gửi", icon: Send },
];

export function Sidebar() {
  const pathname = usePathname();
  const [expanded, setExpanded] = useState(false);

  return (
    <div className="sticky top-0 z-10 h-dvh w-16 shrink-0 lg:w-60">
      <aside className={`flex h-full flex-col gap-5 border-r border-line bg-white px-2 py-5 lg:w-full lg:px-4 ${expanded ? "max-lg:w-52 max-lg:shadow-xl" : "w-full"}`}>
        <Link href="/" aria-label="CJO" className="flex h-10 items-center gap-3 rounded-lg px-2 font-semibold">
          <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-navy text-white">
            <Workflow aria-hidden="true" size={19} />
          </span>
          <span aria-hidden="true" className={expanded ? "" : "hidden lg:block"}>CJO</span>
        </Link>
        <nav id="section-navigation" aria-label="Điều hướng chính" className="grid gap-1">
          {sections.map(({ href, label, icon: Icon }) => {
            const active = pathname === href || pathname.startsWith(`${href}/`);
            return (
              <Link key={href} href={href} aria-label={label} title={label} aria-current={active ? "page" : undefined}
                onClick={() => setExpanded(false)}
                className={`flex h-11 items-center gap-3 rounded-lg px-3 text-sm font-medium ${active ? "bg-teal text-white" : "text-navy hover:bg-canvas"}`}>
                <Icon aria-hidden="true" size={20} className="shrink-0" />
                <span aria-hidden="true" className={expanded ? "" : "hidden lg:block"}>{label}</span>
              </Link>
            );
          })}
        </nav>
        <button type="button" aria-expanded={expanded} aria-controls="section-navigation"
          aria-label={expanded ? "Thu gọn điều hướng" : "Mở rộng điều hướng"}
          onClick={() => setExpanded(!expanded)}
          className="mt-auto grid size-11 cursor-pointer place-items-center rounded-lg text-muted hover:bg-canvas lg:hidden">
          <PanelLeft aria-hidden="true" size={20} />
        </button>
      </aside>
    </div>
  );
}
