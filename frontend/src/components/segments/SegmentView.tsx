"use client";

import { useQuery } from "@tanstack/react-query";
import { Copy, Pencil } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Pagination } from "@/components/admin/Pagination";
import { Notice } from "@/components/ui/Notice";
import { Skeleton } from "@/components/ui/Skeleton";
import { cell, panel, primary, secondary } from "@/components/ui/styles";
import { display, problem, profileApi } from "@/lib/api/profiles";
import { operators, segmentsApi } from "@/lib/api/segments";

export function SegmentView({ id }: { id: number }) {
  const [cursors, setCursors] = useState<string[]>([]);
  const segment = useQuery({
    queryKey: ["segment", id],
    queryFn: () => segmentsApi.detail(id),
  });
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const expression = segment.data?.expression;
  const count = useQuery({
    queryKey: ["segment-count", expression],
    queryFn: () => segmentsApi.count(expression!),
    enabled: !!expression,
  });
  const members = useQuery({
    queryKey: ["segment-members", expression, cursors.at(-1)],
    queryFn: () => segmentsApi.preview(expression!, cursors.at(-1) ?? null),
    enabled: !!expression,
  });
  const usages = useQuery({
    queryKey: ["segment-usages", id],
    queryFn: () => segmentsApi.usages(id),
  });

  if (segment.error) return <Notice>{problem(segment.error).message}</Notice>;
  if (!segment.data) return <Skeleton label="Đang tải Segment…" />;
  const { name, updatedAt } = segment.data;
  const field = (fieldId: number) =>
    fields.data?.find((item) => item.id === fieldId);
  const columns = [
    ...new Set(segment.data.expression.conditions.map((c) => c.fieldId)),
  ].flatMap((fieldId) => field(fieldId) ?? []);

  return (
    <div className="space-y-4">
      <section className={`${panel} space-y-3 p-4 lg:p-6`}>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold">{name}</h2>
          <div className="flex gap-2">
            <Link className={secondary} href={`/segments/new?from=${id}`}>
              <Copy size={15} aria-hidden="true" />
              Nhân bản
            </Link>
            <Link className={primary} href={`/segments/${id}/edit`}>
              <Pencil size={15} aria-hidden="true" />
              Chỉnh sửa
            </Link>
          </div>
        </div>
        <p className="text-sm text-muted">
          {count.data
            ? `${count.data.total.toLocaleString("vi-VN")} hồ sơ khớp`
            : "Đang đếm…"}
          {updatedAt &&
            ` · Cập nhật ${new Date(updatedAt).toLocaleString("vi-VN")}`}
        </p>
        <h3 className="text-sm font-semibold">
          {segment.data.expression.mode === "ALL"
            ? "Khớp tất cả điều kiện"
            : "Khớp bất kỳ điều kiện"}
        </h3>
        <ul className="space-y-1 text-sm">
          {segment.data.expression.conditions.map((condition, index) => (
            <li
              key={index}
              className="rounded-control border border-line bg-surface-subtle px-3 py-2"
            >
              <strong>
                {field(condition.fieldId)?.label ?? `#${condition.fieldId}`}
              </strong>{" "}
              {operators[condition.operator].toLowerCase()}{" "}
              {condition.values.join(", ")}
            </li>
          ))}
        </ul>
        {!!usages.data?.length && (
          <p className="text-sm text-muted">
            Đang được dùng bởi: {usages.data.join(", ")}.
          </p>
        )}
      </section>
      <section aria-label="Hồ sơ khớp" className={panel}>
        <h2 className="border-b border-line px-4 py-3 font-semibold">
          Hồ sơ khớp
        </h2>
        {members.isPending && <Skeleton label="Đang truy vấn…" />}
        {members.error && (
          <div className="p-4">
            <Notice>{problem(members.error).message}</Notice>
          </div>
        )}
        {members.data?.items.length === 0 && (
          <p className="p-4 text-sm text-muted">Không có hồ sơ khớp.</p>
        )}
        {!!members.data?.items.length && (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr>
                  {["Mã hồ sơ", ...columns.map((item) => item.label)].map(
                    (label) => (
                      <th key={label} scope="col" className={cell}>
                        {label}
                      </th>
                    ),
                  )}
                </tr>
              </thead>
              <tbody>
                {members.data.items.map((profile) => (
                  <tr key={profile.id}>
                    <td className={cell}>{profile.externalId}</td>
                    {columns.map((item) => (
                      <td key={item.id} className={cell}>
                        {display(profile.attributes[item.code])}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination
          page={cursors.length + 1}
          previous={
            cursors.length ? () => setCursors(cursors.slice(0, -1)) : undefined
          }
          next={
            members.data?.nextCursor
              ? () => setCursors([...cursors, members.data.nextCursor!])
              : undefined
          }
        />
      </section>
    </div>
  );
}
