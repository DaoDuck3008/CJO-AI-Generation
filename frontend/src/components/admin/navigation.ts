import {
  Bot,
  ContactRound,
  FileUp,
  Layers3,
  LayoutDashboard,
  Megaphone,
  Send,
  SlidersHorizontal,
} from "lucide-react";

export const adminGroups = [
  {
    label: "Chung",
    items: [{ href: "/overview", label: "Tổng quan", icon: LayoutDashboard }],
  },
  {
    label: "Đối tượng",
    items: [
      { href: "/profiles", label: "Hồ sơ", icon: ContactRound },
      {
        href: "/profiles/fields",
        label: "Thuộc tính",
        icon: SlidersHorizontal,
      },
      { href: "/profiles/imports", label: "Nhập CSV", icon: FileUp },
      { href: "/segments", label: "Segment", icon: Layers3 },
    ],
  },
  {
    label: "Chiến dịch",
    items: [
      { href: "/campaigns", label: "Campaign", icon: Megaphone },
      { href: "/agent/proposals", label: "Đề xuất AI", icon: Bot },
    ],
  },
  {
    label: "Kênh gửi",
    items: [
      { href: "/channel-resources", label: "Tài nguyên gửi", icon: Send },
    ],
  },
];

export function currentAdminItem(pathname: string) {
  return adminGroups
    .flatMap(({ items }) => items)
    .filter(({ href }) => pathname === href || pathname.startsWith(`${href}/`))
    .reduce<(typeof adminGroups)[number]["items"][number] | undefined>(
      (match, item) =>
        !match || item.href.length > match.href.length ? item : match,
      undefined,
    );
}
