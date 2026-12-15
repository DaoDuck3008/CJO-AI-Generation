import type { Metadata } from "next";
import { CsvImport } from "@/features/profiles/csv-import";
import { ResourcePage } from "@/shared/ui/resource-page";

export const metadata: Metadata = { title: "Nhập CSV" };

export default function ImportsPage() {
  return <ResourcePage title="Nhập CSV"><CsvImport /></ResourcePage>;
}
