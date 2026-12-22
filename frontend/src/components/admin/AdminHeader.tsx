"use client";

import { useQuery } from "@tanstack/react-query";
import { journeysApi } from "@/lib/api/journeys";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { ChevronRight } from "lucide-react";
import { resourceLabels } from "@/lib/api/channelResources";
import { currentAdminItem } from "./navigation";
import type { ReactNode } from "react";

export function AdminHeader({
  journeyId,
  action,
}: {
  journeyId?: string;
  action?: ReactNode;
}) {
  const pathname = usePathname();
  const journey = useQuery({
    queryKey: ["journey", journeyId],
    queryFn: () => journeysApi.get(journeyId!),
    enabled: Boolean(journeyId),
  });
  const section = currentAdminItem(pathname);
  const isJourneyRoute = pathname.startsWith("/journeys");
  const isProposalRoute = pathname.startsWith("/agent/proposals/");
  const effectiveSection = isJourneyRoute
    ? { href: "/campaigns", label: "Campaign" }
    : isProposalRoute
      ? { href: "/campaigns", label: "Campaign" }
      : section;
  const isNested = effectiveSection && pathname !== effectiveSection.href;
  const resource = pathname.split("/")[2];
  const channelPage =
    resource === "email" || resource === "zns" || resource === "connections"
      ? resourceLabels[resource]
      : undefined;
  const profilePage = pathname.endsWith("/new")
    ? "Tạo mới"
    : effectiveSection?.href === "/profiles"
      ? "Chỉnh sửa hồ sơ"
      : "Đợt nhập";
  const page = isProposalRoute
    ? pathname.endsWith("/compare")
      ? "So sánh đề xuất"
      : "Đề xuất AI"
    : isJourneyRoute
      ? pathname.endsWith("/new")
        ? "Tạo Journey"
        : (journey.data?.name ?? "Chi tiết Journey")
      : effectiveSection?.href === "/campaigns"
        ? "Chi tiết Campaign"
        : effectiveSection?.href === "/channel-resources"
          ? channelPage
          : effectiveSection?.href === "/segments"
            ? pathname.endsWith("/new")
              ? "Tạo mới"
              : "Chỉnh sửa"
            : profilePage;

  return (
    <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center justify-between gap-3 border-b border-line bg-surface px-4 lg:px-6">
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
          href={effectiveSection?.href ?? "/profiles"}
          className="font-medium text-foreground hover:text-primary"
          aria-current={isNested ? undefined : "page"}
        >
          {effectiveSection?.label ?? "Hồ sơ"}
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
      {action}
    </header>
  );
}
