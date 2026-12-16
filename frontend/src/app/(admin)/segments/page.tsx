import type { Metadata } from "next";
import { AdminPage } from "@/components/admin/AdminPage";
import { SegmentEditor } from "@/components/segments/SegmentEditor";

export const metadata: Metadata = { title: "Segment" };

export default function SegmentsPage() {
  return (
    <AdminPage title="Segment">
      <SegmentEditor />
    </AdminPage>
  );
}
