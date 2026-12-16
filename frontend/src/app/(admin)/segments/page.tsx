import type { Metadata } from "next";
import { AdminPage } from "@/components/admin/AdminPage";

export const metadata: Metadata = { title: "Segment" };

export default function SegmentsPage() {
  return (
    <AdminPage title="Segment">
      <p className="rounded-md border border-line bg-white px-4 py-8 text-center text-sm text-muted">
        Bộ lọc Segment sẽ có khi kết nối kho hồ sơ.
      </p>
    </AdminPage>
  );
}
