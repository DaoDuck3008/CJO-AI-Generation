import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AdminPage } from "@/components/admin/AdminPage";
import { SegmentEditor } from "@/components/segments/SegmentEditor";
import { ExistingSegment } from "@/components/segments/ExistingSegment";
import { SegmentView } from "@/components/segments/SegmentView";

export const metadata: Metadata = { title: "Segment" };

export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ from?: string }>;
}) {
  const { id } = await params;
  const from = Number((await searchParams).from);
  if (id === "new" && Number.isSafeInteger(from) && from > 0)
    return (
      <AdminPage title="Nhân bản Segment">
        <ExistingSegment id={from} copy />
      </AdminPage>
    );
  if (id === "new")
    return (
      <AdminPage title="Tạo Segment">
        <SegmentEditor />
      </AdminPage>
    );
  if (!/^[1-9][0-9]*$/.test(id) || !Number.isSafeInteger(Number(id)))
    notFound();
  return (
    <AdminPage title="Chi tiết Segment">
      <SegmentView id={Number(id)} />
    </AdminPage>
  );
}
