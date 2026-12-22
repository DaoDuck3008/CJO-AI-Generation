"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { useDeferredValue, useState, type ReactNode } from "react";
import { channelApi, type TemplateInput } from "@/lib/api/channelResources";
import { problem, profileApi } from "@/lib/api/profiles";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import { input, secondary } from "@/components/ui/styles";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { Send } from "lucide-react";
import { toast } from "react-toastify";

const csp =
  "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data:; form-action 'none'; base-uri 'none'\">";

/** Iframe cuộn được nên tắt bấm liên kết, tránh khung rời khỏi nội dung xem trước. */
const inactiveLinks = "<style>a,area{pointer-events:none!important}</style>";

export function TemplatePreview({
  draft,
  beside,
}: {
  draft: TemplateInput;
  beside?: ReactNode;
}) {
  const [search, setSearch] = useState("");
  const [chosen, setChosen] = useState("");
  const q = useDeferredValue(search.trim());
  const profiles = useQuery({
    queryKey: ["profiles", "preview-picker", q],
    queryFn: () =>
      profileApi.list(null, { q, contact: "ALL", sort: "EXTERNAL_ASC" }),
  });
  const options = profiles.data?.items ?? [];
  const profileId = options.some((item) => item.externalId === chosen)
    ? chosen
    : (options[0]?.externalId ?? "");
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
  const confirm = useConfirm();
  const [recipient, setRecipient] = useState("");
  const connections = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
  });
  const connection = connections.data?.find(
    ({ id }) => id === draft.content.connectorId,
  );
  const live = connection !== undefined && !connection.demo;
  const test = useMutation({
    mutationFn: () => channelApi.testSend(draft, profileId, recipient.trim()),
    onSuccess: ({ outcome, simulated, code }) => {
      if (outcome !== "ACCEPTED")
        toast.error(`Gửi thử chưa thành công: ${code}`);
      else if (simulated) toast.success("Gửi thử mô phỏng thành công.");
      else toast.success("Nhà cung cấp đã tiếp nhận thư gửi thử.");
    },
    onError: (error) => toast.error(problem(error).message),
  });

  async function sendTest() {
    const accepted =
      !live ||
      (await confirm({
        status: "alert",
        title: "Gửi thư thật?",
        message: `Thư sẽ được gửi tới ${recipient.trim()} bằng dữ liệu của hồ sơ đang chọn.`,
        confirmLabel: "Gửi thử",
      }));
    if (accepted) test.mutate();
  }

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
                referrerPolicy="no-referrer"
                srcDoc={`${csp}${inactiveLinks}${body}`}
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
          <label
            className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm"
            // Ô này nằm trong form sửa mẫu, Enter không được kích hoạt Lưu mẫu.
            onKeyDown={(event) => {
              if (event.key === "Enter") event.preventDefault();
            }}
          >
            Tìm hồ sơ
            <SearchField
              maxLength={255}
              value={search}
              placeholder="Mã, họ tên, email hoặc điện thoại"
              onChange={setSearch}
            />
          </label>
          <label className="grid min-w-0 flex-[1_1_12rem] gap-1 text-sm">
            Hồ sơ xem trước
            <select
              className={input}
              value={profileId}
              disabled={!options.length}
              onChange={(event) => setChosen(event.target.value)}
            >
              {!options.length && (
                <option value="">
                  {profiles.isPending ? "Đang tải…" : "Không có hồ sơ"}
                </option>
              )}
              {options.map((item) => (
                <option value={item.externalId} key={item.id}>
                  {item.attributes.full_name
                    ? `${item.attributes.full_name} (${item.externalId})`
                    : item.externalId}
                </option>
              ))}
            </select>
          </label>
          <button
            type="button"
            className={secondary}
            disabled={
              preview.isPending ||
              !profileId ||
              !draft.content.connectorId ||
              !draft.content.body.trim()
            }
            onClick={() =>
              preview.mutate({ template: draft, profile: profileId })
            }
          >
            {preview.isPending ? "Đang tải…" : "Điền dữ liệu"}
          </button>
        </div>
        <div className="flex flex-wrap items-end gap-2 border-t border-line pt-3">
          {live && (
            <label
              className="grid min-w-0 flex-[1_1_16rem] gap-1 text-sm"
              onKeyDown={(event) => {
                if (event.key === "Enter") event.preventDefault();
              }}
            >
              Người nhận thử
              <input
                type="email"
                className={input}
                value={recipient}
                placeholder="Địa chỉ trong resend.allowed_recipients"
                onChange={(event) => setRecipient(event.target.value)}
              />
            </label>
          )}
          <button
            type="button"
            className={secondary}
            disabled={
              test.isPending ||
              !profileId ||
              !connection ||
              !draft.content.body.trim() ||
              (live && !recipient.trim())
            }
            onClick={() => void sendTest()}
          >
            <Send size={15} aria-hidden="true" />
            {test.isPending ? "Đang gửi…" : "Gửi thử"}
          </button>
          {connection && !live && (
            <span className="text-xs text-muted">
              Kết nối giả lập, không gửi ra ngoài.
            </span>
          )}
        </div>
        {profiles.isError && <Notice>{problem(profiles.error).message}</Notice>}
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
