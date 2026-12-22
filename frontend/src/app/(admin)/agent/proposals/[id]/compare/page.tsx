import { ProposalReview } from "@/components/agent/ProposalReview";

export default async function Page({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <ProposalReview key={id} id={id} compare />;
}
