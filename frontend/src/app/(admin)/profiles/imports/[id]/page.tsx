import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ImportDetail } from "@/components/profiles/ImportDetail";
import { AdminPage } from "@/components/admin/AdminPage";

export const metadata: Metadata = { title: "Đợt nhập hồ sơ" };

export default async function ImportPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  if (
    !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(id)
  )
    notFound();
  return (
    <AdminPage title="Đợt nhập hồ sơ">
      <ImportDetail id={id} />
    </AdminPage>
  );
}
