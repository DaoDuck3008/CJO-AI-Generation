import type { Metadata } from "next";
import { FieldManager } from "@/components/profiles/FieldManager";
import { AdminPage } from "@/components/admin/AdminPage";

export const metadata: Metadata = { title: "Thuộc tính hồ sơ" };

export default function FieldsPage() {
  return (
    <AdminPage title="Thuộc tính hồ sơ">
      <FieldManager />
    </AdminPage>
  );
}
