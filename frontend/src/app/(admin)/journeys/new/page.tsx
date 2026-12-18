import { AdminPage } from "@/components/admin/AdminPage";
import { JourneyWizard } from "@/components/journeys/JourneyWizard";

export default async function NewJourneyPage({
  searchParams,
}: {
  searchParams: Promise<{ campaignId?: string }>;
}) {
  const { campaignId } = await searchParams;
  return (
    <AdminPage title="Tạo Journey mới">
      <JourneyWizard initialCampaignId={campaignId} />
    </AdminPage>
  );
}
