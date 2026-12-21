"use client";

import { Filter, Layers3, RotateCcw } from "lucide-react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { problem } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";

const pageSize = 10;

export function SegmentList() {
  const list = useQuery({ queryKey: ["segments"], queryFn: segmentsApi.list });
  const [search, setSearch] = useState("");
  const [mode, setMode] = useState<"" | "ALL" | "ANY">("");
  const [page, setPage] = useState(1);

  const matches = (list.data ?? []).filter(
    (segment) =>
      (!mode || segment.expression.mode === mode) &&
      segment.name
        .toLocaleLowerCase("vi")
        .includes(search.trim().toLocaleLowerCase("vi")),
  );
  const totalPages = Math.max(1, Math.ceil(matches.length / pageSize));
  const current = Math.min(page, totalPages);
  const start = (current - 1) * pageSize;

  return (
    <section aria-label="Segment đã lưu" className={panel}>
      <div className="flex flex-wrap items-end gap-3 border-b border-line p-4">
        <label className="grid min-w-60 flex-1 gap-1 text-sm">
          Tìm Segment
          <SearchField
            value={search}
            placeholder="Tên Segment"
            onChange={(value) => {
              setPage(1);
              setSearch(value);
            }}
          />
        </label>
        <label className="grid gap-1 text-sm">
          <span className="inline-flex items-center gap-1">
            <Filter size={13} className="text-muted" aria-hidden="true" />
            Cách khớp
          </span>
          <select
            className={input}
            value={mode}
            onChange={(event) => {
              setMode(event.target.value as "" | "ALL" | "ANY");
              setPage(1);
            }}
          >
            <option value="">Tất cả</option>
            <option value="ALL">Khớp tất cả</option>
            <option value="ANY">Khớp bất kỳ</option>
          </select>
        </label>
        {(search || mode) && (
          <button
            type="button"
            className={secondary}
            onClick={() => {
              setSearch("");
              setMode("");
              setPage(1);
            }}
          >
            <RotateCcw size={14} aria-hidden="true" />
            Đặt lại
          </button>
        )}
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
          {search.trim() || mode
            ? "Không tìm thấy Segment."
            : "Chưa có Segment."}
        </p>
      ) : (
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
                      className="inline-flex items-center gap-2 font-medium text-primary hover:underline"
                      href={`/segments/${segment.id}`}
                    >
                      <Layers3 size={15} aria-hidden="true" />
                      {segment.name}
                    </Link>
                  </td>
                  <td className={cell}>
                    <span
                      className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${
                        segment.expression.mode === "ALL"
                          ? "bg-primary-soft text-primary"
                          : "bg-check-soft text-check"
                      }`}
                    >
                      {segment.expression.mode === "ALL" ? "Tất cả" : "Bất kỳ"}
                    </span>
                  </td>
                  <td className={cell}>
                    <span className="rounded bg-neutral-soft px-2 py-0.5 text-xs font-medium text-neutral">
                      {segment.expression.conditions.length} điều kiện
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <Pagination
        page={current}
        totalPages={totalPages}
        totalItems={matches.length}
        pageSize={pageSize}
        onPageChange={setPage}
      />
    </section>
  );
}
