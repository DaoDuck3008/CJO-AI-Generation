"use client";

import { useQuery } from "@tanstack/react-query";
import { ContactRound, Layers3, Mail, Megaphone } from "lucide-react";
import Link from "next/link";
import { panel } from "@/components/ui/styles";
import { channelApi } from "@/lib/api/channelResources";
import { campaignsApi } from "@/lib/api/journeys";
import { profileApi } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";

/** Số đếm lấy trực tiếp từ các API danh sách đang có. */
export function Overview() {
  const profiles = useQuery({
    queryKey: ["profiles", "overview"],
    queryFn: () =>
      profileApi.search({
        q: "",
        contact: "ALL",
        sort: "EXTERNAL_ASC",
        expression: null,
        after: null,
      }),
  });
  const segments = useQuery({
    queryKey: ["segments"],
    queryFn: segmentsApi.list,
  });
  const campaigns = useQuery({
    queryKey: ["campaigns", "overview"],
    queryFn: () => campaignsApi.list({ pageSize: 1 }),
  });
  const email = useQuery({
    queryKey: ["channel-templates", "EMAIL"],
    queryFn: () => channelApi.templates("EMAIL"),
  });
  const zns = useQuery({
    queryKey: ["channel-templates", "ZNS"],
    queryFn: () => channelApi.templates("ZNS"),
  });
  const cards = [
    {
      label: "Hồ sơ",
      href: "/profiles",
      icon: ContactRound,
      value: profiles.data?.total,
      error: profiles.isError,
    },
    {
      label: "Segment",
      href: "/segments",
      icon: Layers3,
      value: segments.data?.length,
      error: segments.isError,
    },
    {
      label: "Campaign",
      href: "/campaigns",
      icon: Megaphone,
      value: campaigns.data?.totalItems,
      error: campaigns.isError,
    },
    {
      label: "Mẫu gửi",
      href: "/channel-resources",
      icon: Mail,
      value: email.data && zns.data && email.data.length + zns.data.length,
      error: email.isError || zns.isError,
    },
  ];

  return (
    <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      {cards.map(({ label, href, icon: Icon, value, error }) => (
        <Link
          key={label}
          href={href}
          className={`${panel} space-y-2 p-4 hover:border-primary hover:bg-primary-soft`}
        >
          <span className="flex items-center gap-2 text-sm text-muted">
            <Icon size={18} aria-hidden="true" />
            {label}
          </span>
          <strong className="block text-2xl tabular-nums">
            {error ? "—" : (value?.toLocaleString("vi-VN") ?? "…")}
          </strong>
        </Link>
      ))}
    </div>
  );
}
