import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { AdminPage } from "@/components/admin/AdminPage";
import { FieldCreate } from "@/components/profiles/FieldCreate";
import { secondary } from "@/components/ui/styles";

export const metadata: Metadata = { title: "Tạo thuộc tính" };

export default function Page() {
  return (
    <AdminPage
      title="Tạo thuộc tính"
      actions={
        <Link className={secondary} href="/profiles/fields">
          <ArrowLeft size={16} aria-hidden="true" />
          Về danh sách
        </Link>
      }
    >
      <FieldCreate />
    </AdminPage>
  );
}
