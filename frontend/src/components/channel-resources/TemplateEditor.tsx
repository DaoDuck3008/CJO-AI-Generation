"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Plus, Trash2, Wand2 } from "lucide-react";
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
import { CancelButton } from "@/components/ui/CancelButton";
import { useUnsavedWarning } from "@/components/ui/useUnsavedWarning";
import {
  cell,
  input,
  panel,
  primary,
  secondary,
  squareButton,
} from "@/components/ui/styles";
import { TemplatePreview } from "./TemplatePreview";
import { HtmlEditor } from "./HtmlEditor";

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

export function TemplateEditor({
  channel,
  item,
  initial,
}: {
  channel: Channel;
  item?: Template;
  /** Nội dung điền sẵn khi nhân bản từ mẫu khác. */
  initial?: TemplateInput;
}) {
  const cache = useQueryClient();
  const router = useRouter();
  const connections = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
  });
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const [draft, setDraft] = useState<TemplateInput>(
    () => item ?? initial ?? empty(channel),
  );
  const [dirty, setDirty] = useState(false);
  useUnsavedWarning(dirty);
  const save = useMutation({
    mutationFn: () => channelApi.saveTemplate(draft, item?.id),
    onSuccess: (saved) => {
      cache.setQueryData(["channel-template", saved.id], saved);
      void cache.invalidateQueries({
        queryKey: ["channel-template-versions", saved.id],
      });
      void cache.invalidateQueries({
        queryKey: ["channel-templates", channel],
      });
      setDirty(false);
      toast.success("Đã lưu mẫu.");
      router.push(`/channel-resources/${channel.toLowerCase()}/${saved.id}`);
    },
  });
  const content = draft.content;

  const missing = [
    ...new Set(
      [
        ...`${content.title}\n${content.body}`.matchAll(
          /\{\{([a-zA-Z][a-zA-Z0-9_]*)\}\}/g,
        ),
      ].map((match) => match[1]),
    ),
  ].filter((name) => !content.variables.some((item) => item.name === name));

  /** Thêm biến đang dùng trong nội dung, tự chọn thuộc tính trùng mã. */
  function addMissing() {
    update({
      variables: [
        ...content.variables,
        ...missing.map((name) => {
          const field = fields.data?.find(({ code }) => code === name);
          return {
            name,
            type: field?.type ?? "TEXT",
            required: true,
            fieldId: field?.id ?? 0,
          };
        }),
      ],
    });
  }

  function update(patch: Partial<TemplateInput["content"]>) {
    setDirty(true);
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
    <form
      className={`${panel} space-y-4 p-4 lg:p-6`}
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate();
      }}
    >
      {connections.error && (
        <Notice>{problem(connections.error).message}</Notice>
      )}
      {fields.error && <Notice>{problem(fields.error).message}</Notice>}
      <fieldset disabled={save.isPending} className="min-w-0 space-y-4">
        <div className="grid gap-3 text-sm sm:grid-cols-2 2xl:grid-cols-4">
          <label className="grid gap-1">
            Mã nội bộ
            <input
              className={input}
              required
              value={draft.code}
              onChange={(event) => {
                setDirty(true);
                setDraft({ ...draft, code: event.target.value });
              }}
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
        </div>
        <TemplatePreview
          draft={draft}
          beside={
            channel === "EMAIL" ? (
              <HtmlEditor
                value={content.body}
                onChange={(body) => update({ body })}
              />
            ) : (
              <label className="grid content-start gap-1 text-sm">
                Nội dung tin ZNS
                <textarea
                  className={input + " py-2"}
                  rows={12}
                  required
                  value={content.body}
                  onChange={(event) => update({ body: event.target.value })}
                />
              </label>
            )
          }
        />
        <h2 className="text-base font-semibold">Ánh xạ biến</h2>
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
                      className={`${squareButton} text-danger`}
                      title="Xóa biến"
                      aria-label={`Xóa biến ${variable.name}`}
                      onClick={() =>
                        update({
                          variables: content.variables.filter(
                            (_, i) => i !== index,
                          ),
                        })
                      }
                    >
                      <Trash2 size={15} aria-hidden="true" />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="flex flex-wrap gap-2">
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
            <Plus size={15} aria-hidden="true" />
            Thêm biến
          </button>
          {missing.length > 0 && (
            <button type="button" className={secondary} onClick={addMissing}>
              <Wand2 size={15} aria-hidden="true" />
              Khai báo {missing.map((name) => `{{${name}}}`).join(", ")}
            </button>
          )}
          <button
            className={primary}
            disabled={!content.body.trim() || save.isPending}
          >
            {save.isPending ? "Đang lưu…" : "Lưu mẫu"}
          </button>
          <CancelButton
            href={`/channel-resources/${channel.toLowerCase()}${item ? `/${item.id}` : ""}`}
            dirty={dirty}
          />
        </div>
      </fieldset>
      {save.isError && <Notice>{problem(save.error).message}</Notice>}
    </form>
  );
}
