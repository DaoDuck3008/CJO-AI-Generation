"use client";

import { useMutation } from "@tanstack/react-query";
import { useDeferredValue, useState, type ReactNode } from "react";
import { channelApi, type TemplateInput } from "@/lib/api/channelResources";
import { problem } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { input, secondary } from "@/components/ui/styles";

const samples = [
  { id: "demo-maintenance-001", label: "Khách mẫu Bảo dưỡng" },
  { id: "demo-consulting-001", label: "Khách mẫu Tư vấn" },
  { id: "demo-missing-contact-001", label: "Khách mẫu thiếu lịch tư vấn" },
];
const csp =
  "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data:; form-action 'none'; base-uri 'none'\">";

export function TemplatePreview({
  draft,
  beside,
}: {
  draft: TemplateInput;
  beside?: ReactNode;
}) {
  const [profileId, setProfileId] = useState(
    draft.code.includes("consulting") ? samples[1].id : samples[0].id,
  );
  const current = useDeferredValue(draft);
  const preview = useMutation({
    mutationFn: ({
      template,
      profile,
    }: {
      template: TemplateInput;
      profile: string;
    }) => channelApi.preview(template, profile),
  });
  const matches =
    preview.variables?.template === draft &&
    preview.variables.profile === profileId;
  const rendered = matches ? preview.data : undefined;
  const body = rendered?.body ?? current.content.body;
  const email = draft.channel === "EMAIL";

  return (
    <div className="min-w-0 space-y-4">
      <div className={beside ? "grid gap-4 xl:grid-cols-2" : undefined}>
        {beside}
        <section aria-label="Xem trước" className="min-w-0 space-y-2">
          <div className="flex min-h-9 items-center justify-between gap-2">
            <h2 className="text-base font-semibold">Xem trước</h2>
            {email && (
              <p
                className="truncate text-sm text-muted"
                title={rendered?.title ?? current.content.title}
              >
                {rendered?.title ??
                  (current.content.title || "Chưa có tiêu đề")}
              </p>
            )}
          </div>
          <div
            className={
              email
                ? "min-w-0"
                : "space-y-2 rounded-panel border border-line bg-surface-subtle p-4"
            }
          >
            {!email && (
              <p className="text-sm text-muted">
                {current.content.unit || "ZNS"} · Giả lập
              </p>
            )}
            {!email && (
              <h3 className="font-semibold">
                {rendered?.title ??
                  (current.content.title || "Chưa có tiêu đề")}
              </h3>
            )}
            {email ? (
              <iframe
                title="Xem trước nội dung Email"
                className="block h-96 w-full rounded-control border border-line bg-surface"
                sandbox=""
                inert
                referrerPolicy="no-referrer"
                srcDoc={`${csp}${body}`}
              />
            ) : (
              <>
                <p className="whitespace-pre-wrap break-words">{body}</p>
                {current.content.button && (
                  <span className="inline-block rounded-sm border border-line px-3 py-1 text-primary">
                    {current.content.button}
                  </span>
                )}
              </>
            )}
          </div>
        </section>
      </div>
      <section
        aria-label="Dữ liệu xem trước"
        className="space-y-3 rounded-panel border border-line bg-surface p-4"
      >
        <div className="flex flex-wrap items-end gap-2">
          <label className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm">
            Hồ sơ mẫu
            <select
              className={input}
              value={profileId}
              onChange={(event) => setProfileId(event.target.value)}
            >
              {samples.map((sample) => (
                <option value={sample.id} key={sample.id}>
                  {sample.label}
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            className={secondary}
            disabled={
              preview.isPending ||
              !draft.content.connectorId ||
              !draft.content.body.trim()
            }
            onClick={() =>
              preview.mutate({ template: draft, profile: profileId })
            }
          >
            {preview.isPending ? "Đang tải…" : "Điền dữ liệu mẫu"}
          </button>
        </div>
        {matches && preview.isError && (
          <Notice>{problem(preview.error).message}</Notice>
        )}

        {rendered && (
          <dl className="space-y-1">
            {rendered.values.map((value) => (
              <div key={value.name} className="flex flex-wrap gap-2 text-sm">
                <dt className="font-mono">{value.name}</dt>
                <dd>{value.value || "—"}</dd>
                {value.issue && <dd className="text-warning">{value.issue}</dd>}
              </div>
            ))}
          </dl>
        )}
      </section>
    </div>
  );
}
