import type { Metadata } from "next";
import { Suspense } from "react";
import { ProposalInbox } from "@/components/agent/ProposalInbox";

export const metadata: Metadata = { title: "Đề xuất AI" };

export default function ProposalsPage() {
  return (
    <Suspense fallback={<p className="text-sm text-muted">Đang tải…</p>}>
      <ProposalInbox />
    </Suspense>
  );
}
