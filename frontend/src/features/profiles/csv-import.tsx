"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMutation, useQuery } from "@tanstack/react-query";
import { cell, input, Notice, primary, secondary } from "./controls";
import { problem, profileApi, type ImportBatch } from "./api";

export const batchLabels: Record<ImportBatch["status"], string> = {
  PREVIEW: "Chờ xác nhận",
  QUEUED: "Đang xử lý",
  COMPLETED: "Đã xử lý",
};

export function CsvImport() {
  const router = useRouter();
  const imports = useQuery({
    queryKey: ["profile-imports"],
    queryFn: profileApi.imports,
  });
  const opened = (batch: ImportBatch) =>
    router.push(`/profiles/imports/${batch.id}`);
  const upload = useMutation({
    mutationFn: profileApi.upload,
    onSuccess: opened,
  });
  const seed = useMutation({ mutationFn: profileApi.seed, onSuccess: opened });

  return (
    <div className="space-y-6">
      <Link
        href="/profiles"
        className="text-sm font-semibold text-teal hover:underline"
      >
        Về Hồ sơ
      </Link>
      <form
        className="space-y-4"
        onSubmit={(event) => {
          event.preventDefault();
          const file = new FormData(event.currentTarget).get("file");
          if (file instanceof File && file.size > 0) upload.mutate(file);
        }}
      >
        <h2 className="text-lg font-semibold">Tải tệp</h2>
        <p className="text-sm text-muted">
          CSV UTF-8 có cột external_id, tối đa 5 MiB và 10.000 dòng.
        </p>
        <label className="grid max-w-md gap-1 text-sm font-medium">
          Tệp CSV
          <input
            type="file"
            accept=".csv,text/csv"
            required
            className={input + " py-2"}
            name="file"
          />
        </label>
        <div className="flex flex-wrap gap-2">
          <button type="submit" className={primary} disabled={upload.isPending}>
            {upload.isPending ? "Đang tải…" : "Xem trước"}
          </button>
          <a className={secondary} href="/api/v1/profiles/imports/example">
            Tải CSV ví dụ
          </a>
        </div>
        {upload.isError && <Notice>{problem(upload.error).message}</Notice>}
      </form>
      <div className="flex flex-wrap items-center gap-3 border-y border-line py-4">
        <span className="text-sm text-muted">
          Hồ sơ mẫu cho kịch bản bảo dưỡng và tư vấn
        </span>
        <button
          type="button"
          className={secondary}
          disabled={seed.isPending}
          onClick={() => seed.mutate()}
        >
          Nạp hồ sơ mẫu
        </button>
      </div>
      {seed.isError && <Notice>{problem(seed.error).message}</Notice>}
      <h2 className="text-lg font-semibold">Đợt nhập gần đây</h2>
      {imports.isPending && (
        <p role="status" className="text-muted">
          Đang tải lịch sử…
        </p>
      )}
      {imports.isError && <Notice>{problem(imports.error).message}</Notice>}
      {imports.data?.length === 0 && (
        <p className="text-muted">Chưa có đợt nhập.</p>
      )}
      {!!imports.data?.length && (
        <div className="overflow-x-auto rounded-lg border border-line">
          <table className="w-full text-sm">
            <thead className="bg-canvas">
              <tr>
                <th scope="col" className={cell}>
                  Đợt nhập
                </th>
                <th scope="col" className={cell}>
                  Nguồn
                </th>
                <th scope="col" className={cell}>
                  Trạng thái
                </th>
              </tr>
            </thead>
            <tbody>
              {imports.data.map((batch) => (
                <tr key={batch.id}>
                  <td className={cell}>
                    <Link
                      className="font-semibold text-teal hover:underline"
                      href={`/profiles/imports/${batch.id}`}
                    >
                      {batch.id.slice(0, 8)}
                    </Link>
                  </td>
                  <td className={cell}>{batch.seedVersion ?? "CSV"}</td>
                  <td className={cell}>{batchLabels[batch.status]}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
