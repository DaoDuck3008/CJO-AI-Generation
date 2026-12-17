import type { Metadata } from "next";
import Link from "next/link";
import { Plus } from "lucide-react";
import { FieldManager } from "@/components/profiles/FieldManager";
import { AdminPage } from "@/components/admin/AdminPage";
import { primary } from "@/components/ui/styles";

export const metadata: Metadata = { title: "Thuộc tính hồ sơ" };

export default function FieldsPage() {
  return (
    <AdminPage
      title="Thuộc tính hồ sơ"
      actions={
        <Link className={primary} href="/profiles/fields/new">
          <Plus size={16} aria-hidden="true" />
          Thêm thuộc tính
        </Link>
      }
    >
      <FieldManager />
    </AdminPage>
  );
}
