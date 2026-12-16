import type { Metadata } from "next";
import { CsvImport } from "@/components/profiles/CsvImport";
import { AdminPage } from "@/components/admin/AdminPage";

export const metadata: Metadata = { title: "Nhập CSV" };

export default function ImportsPage() {
  return (
    <AdminPage title="Nhập CSV">
      <CsvImport />
    </AdminPage>
  );
}
