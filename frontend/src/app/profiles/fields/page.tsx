import type { Metadata } from "next";
import { FieldManager } from "@/features/profiles/field-manager";
import { ResourcePage } from "@/shared/ui/resource-page";

export const metadata: Metadata = { title: "Thuộc tính hồ sơ" };

export default function FieldsPage() {
  return <ResourcePage title="Thuộc tính hồ sơ"><FieldManager /></ResourcePage>;
}
