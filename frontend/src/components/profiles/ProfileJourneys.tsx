"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { Notice } from "@/components/ui/Notice";
import { problem, profileApi, type ProfileJourney } from "@/lib/api/profiles";

const states: Record<ProfileJourney["state"], string> = {
  ACTIVE: "Đang chạy",
  COMPLETED: "Hoàn tất",
  FAILED: "Lỗi",
  STOPPED: "Đã dừng",
};

/** Lịch sử tham gia Journey của một hồ sơ trong drawer chi tiết. */
export function ProfileJourneys({ id }: { id: string }) {
  const history = useQuery({
    queryKey: ["profile-journeys", id],
    queryFn: () => profileApi.journeys(id),
  });

  return (
    <section aria-label="Lịch sử hành trình" className="space-y-2 text-sm">
      <h3 className="font-semibold">Lịch sử hành trình</h3>
      {history.isPending && <p role="status">Đang tải…</p>}
      {history.isError && <Notice>{problem(history.error).message}</Notice>}
      {history.data?.length === 0 && (
        <p className="text-muted">Chưa tham gia Journey nào.</p>
      )}
      <ul className="space-y-1">
        {history.data?.map((item) => (
          <li
            key={item.enrollmentId}
            className="flex flex-wrap justify-between gap-2 rounded-control border border-line px-3 py-2"
          >
            <Link
              className="font-medium text-primary hover:underline"
              href={`/journeys/${item.journeyId}/runs/${item.runId}`}
            >
              {item.journeyName}
            </Link>
            <span className="text-muted">
              {new Date(item.scheduledAt).toLocaleString("vi-VN")} ·{" "}
              {states[item.state]}
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}
