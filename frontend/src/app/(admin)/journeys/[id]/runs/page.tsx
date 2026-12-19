import { JourneyRunList } from "@/components/journeys/JourneyRunList";
export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  return <JourneyRunList id={(await params).id} />;
}
