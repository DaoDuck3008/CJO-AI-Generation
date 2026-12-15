import type { Metadata } from "next";
import { ResourcePage } from "@/shared/ui/resource-page";

export const metadata: Metadata = { title: "Hồ sơ" };

export default function ProfilesPage() {
  return (
    <ResourcePage title="Hồ sơ">
      <p className="text-muted">Tạo hồ sơ hoặc nhập CSV sẽ có khi kết nối kho hồ sơ.</p>
    </ResourcePage>
  );
}
