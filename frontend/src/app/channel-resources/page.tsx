import type { Metadata } from "next";
import { ChannelTabs } from "@/features/channel-resources/channel-tabs";
import { ResourcePage } from "@/shared/ui/resource-page";

export const metadata: Metadata = { title: "Tài nguyên gửi" };

export default function ChannelResourcesPage() {
  return (
    <ResourcePage title="Tài nguyên gửi">
      <ChannelTabs />
    </ResourcePage>
  );
}
