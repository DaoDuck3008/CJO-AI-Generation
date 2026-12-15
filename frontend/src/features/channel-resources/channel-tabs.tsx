"use client";

import * as Tabs from "@radix-ui/react-tabs";

const channels = [
  { id: "email", label: "Email", message: "Chưa kết nối kho template Email." },
  { id: "zns", label: "ZNS", message: "Chưa kết nối kho template ZNS." },
  { id: "connections", label: "Kết nối", message: "Quản lý kết nối gửi sẽ có ở bước tài nguyên gửi." },
];

export function ChannelTabs() {
  return (
    <Tabs.Root defaultValue="email">
      <Tabs.List aria-label="Loại tài nguyên" className="flex max-w-full flex-wrap gap-1 border-b border-line">
        {channels.map(({ id, label }) => (
          <Tabs.Trigger key={id} value={id}
            className="cursor-pointer border-b-2 border-transparent px-3 py-2 text-sm font-semibold text-muted hover:text-navy data-[state=active]:border-teal data-[state=active]:text-teal">
            {label}
          </Tabs.Trigger>
        ))}
      </Tabs.List>
      {channels.map(({ id, message }) => (
        <Tabs.Content key={id} value={id} className="mt-5 rounded text-muted">
          {message}
        </Tabs.Content>
      ))}
    </Tabs.Root>
  );
}
