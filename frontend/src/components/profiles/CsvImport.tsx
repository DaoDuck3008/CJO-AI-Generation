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
import { Skeleton } from "@/components/ui/Skeleton";
import { Notice } from "@/components/ui/Notice";
import { cell, panel, primary, secondary } from "@/components/ui/styles";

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

  const [fileName, setFileName] = useState("");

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
            <label className="relative grid w-full max-w-lg cursor-pointer justify-items-center gap-1 rounded-panel border border-dashed border-control p-6 text-center text-sm focus-within:border-primary hover:bg-primary-soft">
              <Upload size={20} className="text-muted" aria-hidden="true" />
              <span className="font-medium">
                {fileName || "Kéo tệp CSV vào đây hoặc bấm để chọn"}
              </span>
              {/* Input phủ kín vùng này nên nhận được cả thao tác kéo thả của trình duyệt. */}
              <input
                type="file"
                accept=".csv,text/csv"
                required
                aria-label="Tệp CSV"
                className="absolute inset-0 cursor-pointer opacity-0"
                name="file"
                onChange={(event) =>
                  setFileName(event.target.files?.[0]?.name ?? "")
                }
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
        {imports.isPending && <Skeleton label="Đang tải lịch sử…" />}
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
                  {[
                    "Đợt nhập",
                    "Thời gian",
                    "Nguồn",
                    "Đã nhập",
                    "Lỗi",
                    "Trạng thái",
                  ].map((label) => (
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
                    <td className={cell}>
                      {new Date(batch.createdAt).toLocaleString("vi-VN")}
                    </td>
                    <td className={`${cell} break-all`}>
                      {batch.fileName ?? batch.seedVersion ?? "CSV"}
                    </td>
                    <td className={`${cell} tabular-nums`}>
                      {batch.succeededRows}/{batch.totalRows}
                    </td>
                    <td
                      className={`${cell} tabular-nums ${batch.invalidRows ? "text-warning" : ""}`}
                    >
                      {batch.invalidRows}
                    </td>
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
          totalPages={Math.max(1, Math.ceil(total / pageSize))}
          totalItems={total}
          pageSize={pageSize}
          onPageChange={setPage}
        />
      </section>
    </div>
  );
}
