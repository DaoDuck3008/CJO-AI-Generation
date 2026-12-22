import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AdminPage } from "@/components/admin/AdminPage";
import { ExistingSegment } from "@/components/segments/ExistingSegment";

export const metadata: Metadata = { title: "Chỉnh sửa Segment" };

export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const id = Number((await params).id);
  if (!Number.isSafeInteger(id) || id <= 0) notFound();
  return (
    <AdminPage title="Chỉnh sửa Segment">
      <ExistingSegment id={id} />
    </AdminPage>
  );
}
