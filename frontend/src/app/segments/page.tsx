import type { Metadata } from "next";
import { ResourcePage } from "@/shared/ui/resource-page";

export const metadata: Metadata = { title: "Segment" };

export default function SegmentsPage() {
  return (
    <ResourcePage title="Segment">
      <p className="text-muted">Bộ lọc Segment sẽ có khi kết nối kho hồ sơ.</p>
    </ResourcePage>
  );
}
