import { JourneyPublishedView } from "@/components/journeys/JourneyPublication";

export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  return <JourneyPublishedView id={(await params).id} />;
}
