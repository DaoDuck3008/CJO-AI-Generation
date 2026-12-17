"use client";

import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Pagination } from "@/components/admin/Pagination";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { problem } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";

const pageSize = 10;
export function SegmentList() {
  const list = useQuery({ queryKey: ["segments"], queryFn: segmentsApi.list });
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(1);
  const matches = (list.data ?? []).filter(({ name }) =>
    name
      .toLocaleLowerCase("vi")
      .includes(search.trim().toLocaleLowerCase("vi")),
  );
  const current = Math.min(
    page,
    Math.max(1, Math.ceil(matches.length / pageSize)),
  );
  const start = (current - 1) * pageSize;

  return (
    <section aria-label="Segment đã lưu" className={panel}>
      <div className="border-b border-line p-4">
        <label className="grid max-w-sm gap-1 text-sm">
          Tìm Segment
          <input
            type="search"
            className={input}
            value={search}
            placeholder="Tên Segment"
            onChange={(event) => {
              setPage(1);
              setSearch(event.target.value);
            }}
          />
        </label>
      </div>
      {list.isPending ? (
        <p role="status" className="p-4 text-muted">
          Đang tải Segment…
        </p>
      ) : list.error ? (
        <div className="space-y-2 p-4">
          <Notice>{problem(list.error).message}</Notice>
          <button className={secondary} onClick={() => void list.refetch()}>
            Thử lại
          </button>
        </div>
      ) : matches.length === 0 ? (
        <p className="p-4 text-muted">
          {search.trim() ? "Không tìm thấy Segment." : "Chưa có Segment."}
        </p>
      ) : (
        <>
          <div className="overflow-x-auto">
            <table>
              <thead>
                <tr>
                  {["Tên Segment", "Cách khớp", "Số điều kiện"].map((label) => (
                    <th key={label} scope="col" className={cell}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {matches.slice(start, start + pageSize).map((segment) => (
                  <tr key={segment.id}>
                    <td className={cell}>
                      <Link
                        className="font-medium text-primary hover:underline"
                        href={`/segments/${segment.id}`}
                      >
                        {segment.name}
                      </Link>
                    </td>
                    <td className={cell}>
                      {segment.expression.mode === "ALL" ? "Tất cả" : "Bất kỳ"}
                    </td>
                    <td className={cell}>
                      {segment.expression.conditions.length}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
      <Pagination
        page={current}
        previous={current > 1 ? () => setPage(current - 1) : undefined}
        next={
          start + pageSize < matches.length
            ? () => setPage(current + 1)
            : undefined
        }
      />
    </section>
  );
}
