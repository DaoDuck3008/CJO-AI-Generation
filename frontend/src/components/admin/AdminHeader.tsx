"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ChevronRight } from "lucide-react";
import { adminNavigation } from "./navigation";

export function AdminHeader() {
  const pathname = usePathname();
  const section = adminNavigation.find(
    (item) => pathname === item.href || pathname.startsWith(`${item.href}/`),
  );
  const isNested = section && pathname !== section.href;
  const page = pathname.endsWith("/fields")
    ? "Thuộc tính"
    : pathname.endsWith("/imports")
      ? "Nhập CSV"
      : "Đợt nhập";

  return (
    <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center border-b border-line bg-white px-3 sm:px-4 lg:px-5">
      <nav
        aria-label="Đường dẫn"
        className="flex min-w-0 items-center gap-2 text-sm"
      >
        <span className="hidden text-muted sm:inline">Quản trị</span>
        <ChevronRight
          size={14}
          aria-hidden="true"
          className="hidden text-slate-400 sm:block"
        />
        <Link
          href={section?.href ?? "/profiles"}
          className="font-medium text-foreground hover:text-primary"
          aria-current={isNested ? undefined : "page"}
        >
          {section?.label ?? "Hồ sơ"}
        </Link>
        {isNested && (
          <>
            <ChevronRight
              size={14}
              aria-hidden="true"
              className="text-slate-400"
            />
            <span className="truncate text-muted" aria-current="page">
              {page}
            </span>
          </>
        )}
      </nav>
    </header>
  );
}
