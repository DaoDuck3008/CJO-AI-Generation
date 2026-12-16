import type { Metadata } from "next";
import { ChannelTabs } from "@/components/channel-resources/ChannelTabs";
import { AdminPage } from "@/components/admin/AdminPage";

export const metadata: Metadata = { title: "Tài nguyên gửi" };

export default function ChannelResourcesPage() {
  return (
    <AdminPage title="Tài nguyên gửi">
      <ChannelTabs />
    </AdminPage>
  );
}
