import { JourneyDetail } from "@/components/journeys/JourneyDetail";

export default async function JourneyDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <JourneyDetail journeyId={id} />;
}
