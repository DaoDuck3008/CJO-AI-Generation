import type { Metadata } from "next";
import { ProfileList } from "@/components/profiles/ProfileList";

export const metadata: Metadata = { title: "Hồ sơ" };

export default function ProfilesPage() {
  return <ProfileList />;
}
