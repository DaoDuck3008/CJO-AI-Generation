import type { Metadata } from "next";
import { ResourcePage } from "@/shared/ui/resource-page";
import { ProfileList } from "@/features/profiles/profile-list";

export const metadata: Metadata = { title: "Hồ sơ" };

export default function ProfilesPage() {
  return (
    <ResourcePage title="Hồ sơ">
      <ProfileList />
    </ResourcePage>
  );
}
