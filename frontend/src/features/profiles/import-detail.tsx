"use client";

import Link from "next/link";
import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { display, problem, profileApi, type ImportRow } from "./api";
import { batchLabels } from "./csv-import";
import { cell, Notice, Pagination, primary } from "./controls";

const rowLabels: Record<ImportRow["status"], string> = {
  PENDING: "Chờ nhập",
  WRITING: "Đang đối soát",
  INVALID: "Lỗi",
  SUCCEEDED: "Đã nhập",
};

export function ImportDetail({ id }: { id: string }) {
  const cache = useQueryClient();
  const [cursors, setCursors] = useState<number[]>([]);
  const queryKey = ["profile-import", id];
  const batch = useQuery({
    queryKey,
    queryFn: () => profileApi.batch(id),
    refetchInterval: (query) =>
      query.state.data?.status === "QUEUED" ? 2000 : false,
  });
  const preview = batch.data?.status === "PREVIEW";
  const rows = useQuery({
    enabled: !!batch.data,
    queryKey: ["profile-import-rows", id, cursors.at(-1), batch.data?.status],
    queryFn: () => profileApi.rows(id, cursors.at(-1) ?? 0),
    refetchInterval: batch.data?.status === "QUEUED" ? 2000 : false,
  });
  const confirm = useMutation({
    mutationFn: () => profileApi.confirm(id),
    onSuccess: (result) => {
      setCursors([]);
      cache.setQueryData(queryKey, result);
    },
  });
  const columns = preview ? (batch.data?.columns ?? []) : [];

  return (
    <div className="space-y-5">
      <Link
        href="/profiles/imports"
        className="text-sm font-semibold text-teal hover:underline"
      >
        Về Nhập CSV
      </Link>
      <h2 className="text-lg font-semibold">
        {preview ? "Xem trước" : "Kết quả nhập"}
      </h2>
      {batch.isPending && <p role="status">Đang tải đợt nhập…</p>}
      {batch.isError && <Notice>{problem(batch.error).message}</Notice>}
      {batch.data && (
        <div role="status" className="text-sm text-muted">
          {batch.data.seedVersion ?? "CSV"} · {batchLabels[batch.data.status]}
        </div>
      )}
      {batch.data?.lastError && (
        <Notice>{batch.data.lastError} Hệ thống sẽ tự thử lại.</Notice>
      )}
      {preview && !!batch.data?.ignoredColumns.length && (
        <Notice>
          Cột bị bỏ qua gồm {batch.data.ignoredColumns.join(", ")}.
        </Notice>
      )}
      {preview && (
        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            className={primary}
            disabled={confirm.isPending || !rows.data || rows.isError}
            onClick={() => confirm.mutate()}
          >
            {confirm.isPending ? "Đang xác nhận…" : "Xác nhận nhập"}
          </button>
          <span className="text-sm text-muted">
            Dòng hợp lệ sẽ được nhập. Ô trống xóa giá trị tùy chọn.
          </span>
        </div>
      )}
      {confirm.isError && <Notice>{problem(confirm.error).message}</Notice>}
      {rows.isError && <Notice>{problem(rows.error).message}</Notice>}
      {batch.data && rows.isPending && (
        <p role="status">Đang tải kết quả từng dòng…</p>
      )}
      {rows.data && (
        <>
          <div className="overflow-x-auto rounded-lg border border-line">
            <table className="w-full text-sm">
              <thead className="bg-canvas">
                <tr>
                  {[
                    "Dòng",
                    "Mã hồ sơ",
                    ...columns.map((column) => column.label),
                    "Trạng thái",
                    "Chi tiết",
                  ].map((label, idx) => (
                    <th key={idx} scope="col" className={cell}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.data.items.map((row) => (
                  <tr key={row.number}>
                    <td className={cell}>{row.number}</td>
                    <td className={cell}>{display(row.externalId)}</td>
                    {columns.map((column) => (
                      <td key={column.id} className={cell}>
                        {display(row.attributes[column.code])}
                      </td>
                    ))}
                    <td
                      className={
                        cell + (row.status === "INVALID" ? " text-warning" : "")
                      }
                    >
                      {preview && row.status === "PENDING"
                        ? "Hợp lệ ở bước xem trước"
                        : rowLabels[row.status]}
                    </td>
                    <td className={cell}>{row.error ?? "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {(cursors.length > 0 || rows.data.nextCursor !== null) && (
            <Pagination
              previous={
                cursors.length
                  ? () => setCursors(cursors.slice(0, -1))
                  : undefined
              }
              next={
                rows.data.nextCursor !== null
                  ? () => setCursors([...cursors, rows.data!.nextCursor!])
                  : undefined
              }
            />
          )}
        </>
      )}
    </div>
  );
}
