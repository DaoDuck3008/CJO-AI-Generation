"use client";

import { useState } from "react";
import { Pagination } from "@/components/admin/Pagination";
import { toast } from "react-toastify";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { ArrowLeft, Download, Upload } from "lucide-react";
import { useMutation, useQuery } from "@tanstack/react-query";
import { problem, profileApi, type ImportBatch } from "@/lib/api/profiles";
import { FlowSteps } from "@/components/admin/FlowSteps";
import { ImportStatus } from "./ImportStatus";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";

export function CsvImport() {
  const router = useRouter();
  const [page, setPage] = useState(1);
  const pageSize = 10;

  const imports = useQuery({
    queryKey: ["profile-imports"],
    queryFn: profileApi.imports,
  });

  const total = imports.data?.length ?? 0;
  const current = Math.min(page, Math.max(1, Math.ceil(total / pageSize)));
  const start = (current - 1) * pageSize;

  function openBatch(batch: ImportBatch) {
    router.push(`/profiles/imports/${batch.id}`);
  }

  const upload = useMutation({
    mutationFn: profileApi.upload,
    onSuccess: openBatch,
    onError: (error) => toast.error(problem(error).message),
  });
  const seed = useMutation({
    mutationFn: profileApi.seed,
    onSuccess: openBatch,
    onError: (error) => toast.error(problem(error).message),
  });

  function handleUpload(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const file = new FormData(event.currentTarget).get("file");

    if (file instanceof File && file.size > 0) {
      upload.mutate(file);
    }
  }

  return (
    <div className="space-y-3">
      <Link
        href="/profiles"
        className="inline-flex items-center gap-1.5 text-sm text-primary hover:underline"
      >
        <ArrowLeft size={15} aria-hidden="true" />
        Về Hồ sơ
      </Link>
      <FlowSteps
        labels={["Tải CSV", "Xem trước", "Xác nhận và kết quả"]}
        current={0}
      />
      <section aria-labelledby="upload-title" className={panel}>
        <h2
          id="upload-title"
          className="border-b border-line px-4 py-3 text-base font-semibold"
        >
          Tải tệp
        </h2>
        <form className="space-y-4 p-4 lg:p-6" onSubmit={handleUpload}>
          <p className="text-sm text-muted">
            CSV UTF-8 có cột external_id, tối đa 5 MiB và 10.000 dòng.
          </p>
          <div className="flex flex-wrap items-end gap-3">
            <label className="grid w-full max-w-lg gap-1.5 text-sm font-medium">
              Tệp CSV
              <input
                type="file"
                accept=".csv,text/csv"
                required
                className={
                  input +
                  " py-1.5 file:mr-3 file:rounded-sm file:border-0 file:bg-canvas file:px-2 file:py-0.5 file:text-xs file:text-foreground"
                }
                name="file"
              />
            </label>
            <button
              type="submit"
              className={primary}
              disabled={upload.isPending}
            >
              <Upload size={15} aria-hidden="true" />
              {upload.isPending ? "Đang tải…" : "Xem trước"}
            </button>
            <a className={secondary} href="/api/v1/profiles/imports/example">
              <Download size={15} aria-hidden="true" />
              Tải CSV ví dụ
            </a>
          </div>
          {upload.isError && <Notice>{problem(upload.error).message}</Notice>}
        </form>
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-line bg-canvas/50 px-4 py-3">
          <span className="text-sm text-muted">
            Hồ sơ mẫu cho kịch bản bảo dưỡng và tư vấn
          </span>
          <button
            type="button"
            className={secondary}
            disabled={seed.isPending}
            onClick={() => seed.mutate()}
          >
            {seed.isPending ? "Đang nạp…" : "Nạp hồ sơ mẫu"}
          </button>
        </div>
        {seed.isError && (
          <div className="p-4">
            <Notice>{problem(seed.error).message}</Notice>
          </div>
        )}
      </section>
      <section aria-labelledby="import-history-title" className={panel}>
        <h2
          id="import-history-title"
          className="border-b border-line px-4 py-3 text-base font-semibold"
        >
          Đợt nhập gần đây
        </h2>
        {imports.isPending && (
          <p role="status" className="p-4 text-muted">
            Đang tải lịch sử…
          </p>
        )}
        {imports.isError && (
          <div className="p-4">
            <Notice>{problem(imports.error).message}</Notice>
          </div>
        )}
        {imports.data?.length === 0 && (
          <p className="px-4 py-8 text-center text-muted">Chưa có đợt nhập.</p>
        )}
        {!!imports.data?.length && (
          <div className="overflow-x-auto">
            <table>
              <thead>
                <tr>
                  {["Đợt nhập", "Nguồn", "Trạng thái"].map((label) => (
                    <th key={label} scope="col" className={cell}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {imports.data.slice(start, start + pageSize).map((batch) => (
                  <tr key={batch.id}>
                    <td className={cell}>
                      <Link
                        className="font-mono text-xs font-medium text-primary hover:underline"
                        href={`/profiles/imports/${batch.id}`}
                      >
                        {batch.id.slice(0, 8)}
                      </Link>
                    </td>
                    <td className={cell}>{batch.seedVersion ?? "CSV"}</td>
                    <td className={cell}>
                      <ImportStatus status={batch.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination
          page={current}
          previous={current > 1 ? () => setPage(current - 1) : undefined}
          next={
            start + pageSize < total ? () => setPage(current + 1) : undefined
          }
        />
      </section>
    </div>
  );
}
