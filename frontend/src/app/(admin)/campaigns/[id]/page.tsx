import { Suspense } from "react";
import { CampaignDetail } from "@/components/campaigns/CampaignDetail";

export default async function CampaignDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return (
    <Suspense fallback={<p className="text-sm text-muted">Đang tải…</p>}>
      <CampaignDetail campaignId={id} />
    </Suspense>
  );
}
