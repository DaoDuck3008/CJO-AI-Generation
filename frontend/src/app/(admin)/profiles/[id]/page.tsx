import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { AdminPage } from "@/components/admin/AdminPage";
import { ProfileEdit } from "@/components/profiles/ProfileEdit";
import { secondary } from "@/components/ui/styles";

export const metadata: Metadata = { title: "Chỉnh sửa hồ sơ" };

export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;

  return (
    <AdminPage
      title="Chỉnh sửa hồ sơ"
      actions={
        <Link className={secondary} href="/profiles">
          <ArrowLeft size={16} aria-hidden="true" />
          Về danh sách
        </Link>
      }
    >
      <ProfileEdit id={id} />
    </AdminPage>
  );
}
