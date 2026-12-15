import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ImportDetail } from "@/features/profiles/import-detail";
import { ResourcePage } from "@/shared/ui/resource-page";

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
    <ResourcePage title="Đợt nhập hồ sơ">
      <ImportDetail id={id} />
    </ResourcePage>
  );
}
