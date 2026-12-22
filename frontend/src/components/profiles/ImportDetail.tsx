"use client";

import { toast } from "react-toastify";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { ArrowLeft, Check, Download } from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { display, problem, profileApi } from "@/lib/api/profiles";
import { rowLabels } from "@/lib/profiles";
import { FlowSteps } from "@/components/admin/FlowSteps";
import { ImportStatus } from "./ImportStatus";
import { Pagination } from "@/components/admin/Pagination";
import { Notice } from "@/components/ui/Notice";
import { cell, panel, primary, secondary } from "@/components/ui/styles";

interface ImportDetailProps {
  id: string;
}

export function ImportDetail({ id }: ImportDetailProps) {
  const cache = useQueryClient();
  const [cursors, setCursors] = useState<number[]>([]);
  const [invalidOnly, setInvalidOnly] = useState(false);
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
    queryKey: [
      "profile-import-rows",
      id,
      cursors.at(-1),
      batch.data?.status,
      invalidOnly,
    ],
    queryFn: () => profileApi.rows(id, cursors.at(-1) ?? 0, invalidOnly),
    refetchInterval: batch.data?.status === "QUEUED" ? 2000 : false,
  });
  const confirm = useMutation({
    mutationFn: () => profileApi.confirm(id),
    onError: (error) => toast.error(problem(error).message),
    onSuccess: (result) => {
      setCursors([]);
      cache.setQueryData(queryKey, result);
      toast.success("Đã gửi đợt nhập để xử lý");
    },
  });
  const warnedBatch = useRef<string | null>(null);
  const hasIgnoredColumns = !!batch.data?.ignoredColumns.length;
  const hasInvalidRows = !!rows.data?.items.some(
    (row) => row.status === "INVALID",
  );

  useEffect(() => {
    if (
      preview &&
      (hasIgnoredColumns || hasInvalidRows) &&
      warnedBatch.current !== id
    ) {
      warnedBatch.current = id;
      toast.warn(
        "Bản xem trước có cột bị bỏ qua hoặc dòng lỗi. Kiểm tra chi tiết trước khi xác nhận.",
      );
    }
  }, [id, preview, hasIgnoredColumns, hasInvalidRows]);

  const columns = preview ? (batch.data?.columns ?? []) : [];

  return (
    <div className="space-y-3">
      <Link
        href="/profiles/imports"
        className="inline-flex items-center gap-1.5 text-sm text-primary hover:underline"
      >
        <ArrowLeft size={15} aria-hidden="true" />
        Về Nhập CSV
      </Link>
      {batch.data?.source === "CSV" && (
        <FlowSteps
          labels={["Tải CSV", "Xem trước", "Xác nhận và kết quả"]}
          current={preview ? 1 : 2}
        />
      )}
      {batch.isError && <Notice>{problem(batch.error).message}</Notice>}
      {batch.data?.lastError && (
        <Notice>{batch.data.lastError} Hệ thống sẽ tự thử lại.</Notice>
      )}
      {preview && !!batch.data?.ignoredColumns.length && (
        <Notice>
          Cột bị bỏ qua gồm {batch.data.ignoredColumns.join(", ")}.
        </Notice>
      )}
      {confirm.isError && <Notice>{problem(confirm.error).message}</Notice>}
      {batch.data && (
        <dl className="grid gap-3 sm:grid-cols-3">
          {[
            ["Tổng số dòng", batch.data.totalRows],
            ["Đã nhập", batch.data.succeededRows],
            ["Dòng lỗi", batch.data.invalidRows],
          ].map(([label, value]) => (
            <div key={label} className={`${panel} px-4 py-3`}>
              <dt className="text-xs text-muted">{label}</dt>
              <dd className="text-2xl font-bold tabular-nums">{value}</dd>
            </div>
          ))}
        </dl>
      )}
      {!!batch.data?.invalidRows && (
        <div className="flex flex-wrap items-center gap-3">
          <label className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={invalidOnly}
              onChange={(event) => {
                setInvalidOnly(event.target.checked);
                setCursors([]);
              }}
            />
            Chỉ xem dòng lỗi
          </label>
          <a
            className={secondary}
            href={`/api/v1/profiles/imports/${id}/errors.csv`}
          >
            <Download size={15} aria-hidden="true" />
            Tải dòng lỗi
          </a>
        </div>
      )}
      <section aria-label="Chi tiết đợt nhập" className={panel}>
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line px-4 py-3">
          <div className="space-y-1">
            <h2 className="text-base font-semibold">
              {preview ? "Xem trước" : "Kết quả nhập"}
            </h2>
            {batch.data && (
              <p
                role="status"
                className="flex flex-wrap items-center gap-2 text-xs text-muted"
              >
                {batch.data.seedVersion ?? "CSV"}
                <ImportStatus status={batch.data.status} />
              </p>
            )}
          </div>
          {preview && (
            <button
              type="button"
              className={primary}
              disabled={confirm.isPending || !rows.data || rows.isError}
              onClick={() => confirm.mutate()}
            >
              <Check size={16} aria-hidden="true" />
              {confirm.isPending ? "Đang xác nhận…" : "Xác nhận nhập"}
            </button>
          )}
        </div>
        {preview && (
          <p className="border-b border-line bg-primary-soft px-4 py-2.5 text-sm text-muted">
            Dòng hợp lệ sẽ được nhập. Ô trống xóa giá trị tùy chọn.
          </p>
        )}
        {batch.isPending && (
          <p role="status" className="p-4 text-muted">
            Đang tải đợt nhập…
          </p>
        )}
        {rows.isError && (
          <div className="p-4">
            <Notice>{problem(rows.error).message}</Notice>
          </div>
        )}
        {batch.data && rows.isPending && (
          <p role="status" className="p-4 text-muted">
            Đang tải kết quả từng dòng…
          </p>
        )}
        {rows.data && (
          <>
            <div className="overflow-x-auto">
              <table>
                <thead>
                  <tr>
                    {[
                      "Dòng",
                      "Mã hồ sơ",
                      ...columns.map((column) => column.label),
                      "Trạng thái",
                      "Chi tiết",
                    ].map((label, index) => (
                      <th key={index} scope="col" className={cell}>
                        {label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {rows.data.items.map((row) => (
                    <tr key={row.number}>
                      <td className={cell + " tabular-nums text-muted"}>
                        {row.number}
                      </td>
                      <td className={cell + " font-medium"}>
                        {display(row.externalId)}
                      </td>
                      {columns.map((column) => (
                        <td key={column.id} className={cell}>
                          {display(row.attributes[column.code])}
                        </td>
                      ))}
                      <td className={cell}>
                        <span
                          className={`inline-flex rounded-full px-2 py-1 text-xs font-medium ${
                            row.status === "INVALID"
                              ? "bg-warning-soft text-warning"
                              : "bg-neutral-soft text-neutral"
                          }`}
                        >
                          {preview && row.status === "PENDING"
                            ? "Hợp lệ"
                            : rowLabels[row.status]}
                        </span>
                      </td>
                      <td className={cell + " min-w-48 text-muted"}>
                        {row.error ?? "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
        <Pagination
          page={cursors.length + 1}
          first={cursors.length > 0 ? () => setCursors([]) : undefined}
          previous={
            cursors.length > 0
              ? () => setCursors(cursors.slice(0, -1))
              : undefined
          }
          next={
            rows.data?.nextCursor != null
              ? () => setCursors([...cursors, rows.data!.nextCursor!])
              : undefined
          }
        />
      </section>
    </div>
  );
}
