import type { Metadata } from "next";
import { AdminPage } from "@/components/admin/AdminPage";
import { Overview } from "@/components/admin/Overview";

export const metadata: Metadata = { title: "Tổng quan" };

export default function OverviewPage() {
  return (
    <AdminPage title="Tổng quan">
      <Overview />
    </AdminPage>
  );
}
