"use client";

import * as Tabs from "@radix-ui/react-tabs";
import { Mail, MessageSquare, Plug } from "lucide-react";
import { panel } from "@/components/ui/styles";

const channels = [
  {
    id: "email",
    label: "Email",
    icon: Mail,
    message: "Chưa kết nối kho template Email.",
  },
  {
    id: "zns",
    label: "ZNS",
    icon: MessageSquare,
    message: "Chưa kết nối kho template ZNS.",
  },
  {
    id: "connections",
    label: "Kết nối",
    icon: Plug,
    message: "Quản lý kết nối gửi sẽ có ở bước tài nguyên gửi.",
  },
];

export function ChannelTabs() {
  return (
    <Tabs.Root defaultValue="email" className={panel}>
      <Tabs.List
        aria-label="Loại tài nguyên"
        className="flex max-w-full flex-wrap gap-1 border-b border-line px-3"
      >
        {channels.map(({ id, label, icon: Icon }) => (
          <Tabs.Trigger
            key={id}
            value={id}
            className="inline-flex items-center gap-2 border-b-2 border-transparent px-3 py-3 text-sm font-medium text-muted hover:text-foreground data-[state=active]:border-primary data-[state=active]:text-primary"
          >
            <Icon size={16} aria-hidden="true" />
            {label}
          </Tabs.Trigger>
        ))}
      </Tabs.List>
      {channels.map(({ id, message }) => (
        <Tabs.Content
          key={id}
          value={id}
          className="px-4 py-8 text-center text-sm text-muted"
        >
          {message}
        </Tabs.Content>
      ))}
    </Tabs.Root>
  );
}
