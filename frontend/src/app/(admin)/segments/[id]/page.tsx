import { notFound } from "next/navigation";
import { AdminPage } from "@/components/admin/AdminPage";
import { SegmentEditor } from "@/components/segments/SegmentEditor";
import { ExistingSegment } from "@/components/segments/ExistingSegment";

export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  if (id === "new")
    return (
      <AdminPage title="Tạo Segment">
        <SegmentEditor />
      </AdminPage>
    );
  if (!/^[1-9][0-9]*$/.test(id) || !Number.isSafeInteger(Number(id)))
    notFound();
  return (
    <AdminPage title="Chỉnh sửa Segment">
      <ExistingSegment id={Number(id)} />
    </AdminPage>
  );
}
