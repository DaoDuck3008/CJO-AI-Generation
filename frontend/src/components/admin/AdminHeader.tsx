"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ChevronRight } from "lucide-react";
import { resourceLabels } from "@/lib/api/channelResources";
import { currentAdminItem } from "./navigation";

export function AdminHeader() {
  const pathname = usePathname();
  const section = currentAdminItem(pathname);
  const isNested = section && pathname !== section.href;
  const resource = pathname.split("/")[2];
  const channelPage =
    resource === "email" || resource === "zns" || resource === "connections"
      ? resourceLabels[resource]
      : undefined;
  const profilePage = pathname.endsWith("/new") ? "Tạo mới" : "Đợt nhập";
  const page =
    section?.href === "/channel-resources"
      ? channelPage
      : section?.href === "/segments"
        ? pathname.endsWith("/new")
          ? "Tạo mới"
          : "Chỉnh sửa"
        : profilePage;

  return (
    <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center border-b border-line bg-surface px-4 lg:px-6">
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
        {isNested && page && (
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
