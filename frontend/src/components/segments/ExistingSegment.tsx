"use client";

import { useQuery } from "@tanstack/react-query";
import { Notice } from "@/components/ui/Notice";
import { secondary } from "@/components/ui/styles";
import { problem } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";
import { SegmentEditor } from "./SegmentEditor";

export function ExistingSegment({
  id,
  copy = false,
}: {
  id: number;
  copy?: boolean;
}) {
  const segment = useQuery({
    queryKey: ["segment", id],
    queryFn: () => segmentsApi.detail(id),
  });
  if (segment.error)
    return (
      <div className="space-y-2">
        <Notice>{problem(segment.error).message}</Notice>
        <button className={secondary} onClick={() => void segment.refetch()}>
          Thử lại
        </button>
      </div>
    );
  if (!segment.data)
    return (
      <p role="status" className="text-sm text-muted">
        Đang tải Segment…
      </p>
    );
  const { name, expression } = segment.data;
  return copy ? (
    <SegmentEditor
      key={`copy-${id}`}
      initial={{ name: `${name} (bản sao)`.slice(0, 160), expression }}
    />
  ) : (
    <SegmentEditor key={id} segment={segment.data} />
  );
}
