import { Suspense } from "react";
import { CampaignList } from "@/components/campaigns/CampaignList";

export default function CampaignsPage() {
  return (
    <Suspense fallback={<p className="text-sm text-muted">Đang tải…</p>}>
      <CampaignList />
    </Suspense>
  );
}
