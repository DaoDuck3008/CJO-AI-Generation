import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { AdminPage } from "@/components/admin/AdminPage";
import { ProfileCreate } from "@/components/profiles/ProfileCreate";
import { secondary } from "@/components/ui/styles";

export const metadata: Metadata = { title: "Tạo hồ sơ" };

export default function Page() {
  return (
    <AdminPage
      title="Tạo hồ sơ"
      actions={
        <Link className={secondary} href="/profiles">
          <ArrowLeft size={16} aria-hidden="true" />
          Về danh sách
        </Link>
      }
    >
      <ProfileCreate />
    </AdminPage>
  );
}
