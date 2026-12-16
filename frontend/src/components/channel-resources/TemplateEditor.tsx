"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "react-toastify";
import {
  channelApi,
  type Channel,
  type Template,
  type TemplateInput,
  type Variable,
} from "@/lib/api/channelResources";
import { fieldLabels, problem, profileApi } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { cell, input, primary, secondary } from "@/components/ui/styles";

const samples = [
  { id: "demo-maintenance-001", label: "Khách mẫu Bảo dưỡng" },
  { id: "demo-consulting-001", label: "Khách mẫu Tư vấn" },
  { id: "demo-missing-contact-001", label: "Khách mẫu thiếu lịch tư vấn" },
];
const empty = (channel: Channel): TemplateInput => ({
  channel,
  code: "",
  content: {
    name: "",
    connectorId: 0,
    providerTemplateCode: "",
    unit: "",
    title: "",
    body: "",
    button: "",
    variables: [],
  },
});
const csp =
  "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'; img-src data:; form-action 'none'; base-uri 'none'\">";

export function TemplateEditor({ channel }: { channel: Channel }) {
  const cache = useQueryClient();
  const templates = useQuery({
    queryKey: ["channel-templates", channel],
    queryFn: () => channelApi.templates(channel),
  });
  const connections = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
  });
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const [selected, setSelected] = useState<Template>();
  const [draft, setDraft] = useState(() => empty(channel));
  const [profileId, setProfileId] = useState(samples[0].id);
  const preview = useMutation({
    mutationFn: () => channelApi.preview(draft, profileId),
  });
  const save = useMutation({
    mutationFn: () => channelApi.saveTemplate(draft, selected?.id),
    onSuccess: (item) => {
      setSelected(item);
      void cache.invalidateQueries({
        queryKey: ["channel-templates", channel],
      });
      toast.success("Đã lưu mẫu.");
    },
  });
  const content = draft.content;

  function select(item?: Template) {
    save.reset();
    preview.reset();
    setSelected(item);
    setDraft(item ?? empty(channel));
    setProfileId(
      item?.code.includes("consulting") ? samples[1].id : samples[0].id,
    );
  }

  function update(patch: Partial<TemplateInput["content"]>) {
    preview.reset();
    setDraft((current) => ({
      ...current,
      content: { ...current.content, ...patch },
    }));
  }

  function changeVariable(index: number, patch: Partial<Variable>) {
    update({
      variables: content.variables.map((variable, i) =>
        i === index ? { ...variable, ...patch } : variable,
      ),
    });
  }

  return (
    <div className="space-y-4 p-4">
      <button className={secondary} onClick={() => select()}>
        Thêm mẫu {channel === "EMAIL" ? "Email" : "ZNS"}
      </button>
      {templates.isError && <Notice>{problem(templates.error).message}</Notice>}
      {connections.isError && (
        <Notice>{problem(connections.error).message}</Notice>
      )}
      {fields.isError && <Notice>{problem(fields.error).message}</Notice>}
      <div className="overflow-x-auto">
        <table>
          <thead>
            <tr>
              {["Tên mẫu", "Mã mẫu", "Kết nối", "Phiên bản"].map((label) => (
                <th className={cell} key={label}>
                  {label}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {templates.data?.map((item) => {
              const connection = connections.data?.find(
                (itemConnection) =>
                  itemConnection.id === item.content.connectorId,
              );
              return (
                <tr key={item.id}>
                  <td className={cell}>
                    <button
                      className="text-primary hover:underline"
                      onClick={() => select(item)}
                    >
                      {item.content.name}
                    </button>
                  </td>
                  <td className={cell}>
                    {channel === "ZNS"
                      ? item.content.providerTemplateCode
                      : item.code}
                  </td>
                  <td className={cell}>
                    {connection?.name ?? "—"}
                    {connection?.demo && " · Giả lập"}
                  </td>
                  <td className={cell}>{item.version}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <div className="grid gap-4 border-t border-line pt-4 xl:grid-cols-2">
        <form
          className="min-w-0 space-y-3"
          onSubmit={(event) => {
            event.preventDefault();
            save.mutate();
          }}
        >
          <h2 className="font-semibold">
            {selected ? "Chỉnh sửa mẫu" : "Mẫu mới"}
          </h2>
          <label className="grid gap-1">
            Mã nội bộ
            <input
              className={input}
              required
              value={draft.code}
              onChange={(event) =>
                setDraft({ ...draft, code: event.target.value })
              }
            />
          </label>
          <label className="grid gap-1">
            Kết nối
            <select
              className={input}
              required
              value={content.connectorId || ""}
              onChange={(event) =>
                update({ connectorId: Number(event.target.value) })
              }
            >
              <option value="">Chọn kết nối</option>
              {connections.data
                ?.filter((item) => item.channel === channel)
                .map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.name}
                  </option>
                ))}
            </select>
          </label>
          {(
            [
              "name",
              "title",
              ...(channel === "ZNS"
                ? (["providerTemplateCode", "unit", "button"] as const)
                : []),
            ] as const
          ).map((key) => (
            <label key={key} className="grid gap-1">
              {
                {
                  name: "Tên mẫu",
                  title: "Tiêu đề",
                  providerTemplateCode: "Mã mẫu ZNS",
                  unit: "Tên đơn vị",
                  button: "Nhãn nút",
                }[key]
              }
              <input
                className={input}
                required
                value={content[key]}
                onChange={(event) => update({ [key]: event.target.value })}
              />
            </label>
          ))}
          <label className="grid gap-1">
            {channel === "EMAIL" ? "Nội dung HTML" : "Nội dung tin ZNS"}
            <textarea
              className={input + " py-2 font-mono"}
              rows={7}
              required
              value={content.body}
              onChange={(event) => update({ body: event.target.value })}
            />
          </label>
          <div className="overflow-x-auto">
            <table>
              <thead>
                <tr>
                  {["Biến", "CDPField", "Kiểu", "Bắt buộc", ""].map((label) => (
                    <th className={cell} key={label}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {content.variables.map((variable, index) => (
                  <tr key={index}>
                    <td className={cell}>
                      <input
                        aria-label="Tên biến"
                        className={input + " min-w-24"}
                        required
                        value={variable.name}
                        onChange={(event) =>
                          changeVariable(index, { name: event.target.value })
                        }
                      />
                    </td>
                    <td className={cell}>
                      <select
                        aria-label="CDPField"
                        className={input + " min-w-28"}
                        required
                        value={variable.fieldId || ""}
                        onChange={(event) => {
                          const field = fields.data?.find(
                            (field) => field.id === Number(event.target.value),
                          );
                          changeVariable(index, {
                            fieldId: field?.id ?? 0,
                            type: field?.type ?? "TEXT",
                          });
                        }}
                      >
                        <option value="">Chọn trường</option>
                        {fields.data?.map((field) => (
                          <option value={field.id} key={field.id}>
                            {field.label}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className={cell}>{fieldLabels[variable.type]}</td>
                    <td className={cell}>
                      <input
                        aria-label="Biến bắt buộc"
                        type="checkbox"
                        checked={variable.required}
                        onChange={(event) =>
                          changeVariable(index, {
                            required: event.target.checked,
                          })
                        }
                      />
                    </td>
                    <td className={cell}>
                      <button
                        type="button"
                        className="text-warning"
                        onClick={() =>
                          update({
                            variables: content.variables.filter(
                              (_, i) => i !== index,
                            ),
                          })
                        }
                      >
                        Xóa
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {save.isError && (
            <Notice>
              {problem(save.error).field && `${problem(save.error).field} · `}
              {problem(save.error).message}
            </Notice>
          )}
          <div className="flex gap-2">
            <button
              type="button"
              className={secondary}
              onClick={() =>
                update({
                  variables: [
                    ...content.variables,
                    { name: "", type: "TEXT", required: true, fieldId: 0 },
                  ],
                })
              }
            >
              Thêm biến
            </button>
            <button className={primary} disabled={save.isPending}>
              Lưu mẫu
            </button>
          </div>
        </form>
        <section className="min-w-0 space-y-3 rounded-md border border-line bg-canvas p-3">
          <h2 className="font-semibold">Xem trước</h2>
          <label className="grid gap-1">
            Hồ sơ mẫu
            <select
              className={input}
              value={profileId}
              onChange={(event) => {
                preview.reset();
                setProfileId(event.target.value);
              }}
            >
              {samples.map((sample) => (
                <option value={sample.id} key={sample.id}>
                  {sample.label}
                </option>
              ))}
            </select>
          </label>
          <button
            className={secondary}
            disabled={preview.isPending}
            onClick={() => preview.mutate()}
          >
            Xem nội dung
          </button>
          {preview.isError && <Notice>{problem(preview.error).message}</Notice>}
          {preview.data && (
            <>
              <div className="space-y-2 rounded-md border border-line bg-white p-4">
                {channel === "ZNS" && (
                  <p className="text-muted">{content.unit} · Giả lập</p>
                )}
                <h3 className="font-semibold">{preview.data.title}</h3>
                {channel === "EMAIL" ? (
                  <iframe
                    title="Xem trước nội dung Email"
                    className="h-64 w-full border border-line"
                    sandbox=""
                    inert
                    referrerPolicy="no-referrer"
                    srcDoc={`${csp}${preview.data.body}`}
                  />
                ) : (
                  <>
                    <p className="whitespace-pre-wrap">{preview.data.body}</p>
                    <span className="inline-block rounded-sm border border-line px-3 py-1 text-primary">
                      {content.button}
                    </span>
                  </>
                )}
              </div>
              <dl className="space-y-2">
                {preview.data.values.map((value) => (
                  <div
                    key={value.name}
                    className="flex flex-wrap gap-2 text-sm"
                  >
                    <dt className="font-mono">{value.name}</dt>
                    <dd>{value.value || "—"}</dd>
                    {value.issue && (
                      <dd className="text-warning">{value.issue}</dd>
                    )}
                  </div>
                ))}
              </dl>
            </>
          )}
        </section>
      </div>
    </div>
  );
}
