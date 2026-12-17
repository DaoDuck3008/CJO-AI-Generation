import type { Metadata } from "next";
import Link from "next/link";
import { Plus } from "lucide-react";
import { AdminPage } from "@/components/admin/AdminPage";
import { SegmentList } from "@/components/segments/SegmentList";
import { primary } from "@/components/ui/styles";

export const metadata: Metadata = { title: "Segment" };

export default function SegmentsPage() {
  return (
    <AdminPage
      title="Segment"
      actions={
        <Link className={primary} href="/segments/new">
          <Plus size={16} aria-hidden="true" />
          Tạo Segment
        </Link>
      }
    >
      <SegmentList />
    </AdminPage>
  );
}
