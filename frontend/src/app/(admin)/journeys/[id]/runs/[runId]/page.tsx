import { JourneyRunDetail } from "@/components/journeys/JourneyRunDetail";
export default async function Page({
  params,
}: {
  params: Promise<{ id: string; runId: string }>;
}) {
  const { id, runId } = await params;
  return <JourneyRunDetail id={id} runId={runId} />;
}
