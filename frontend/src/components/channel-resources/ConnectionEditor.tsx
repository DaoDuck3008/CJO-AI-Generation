"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "react-toastify";
import {
  channelApi,
  type Connection,
  type ConnectionInput,
  type Channel,
} from "@/lib/api/channelResources";
import { problem } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { input, primary } from "@/components/ui/styles";
import { CancelButton } from "@/components/ui/CancelButton";
import { useUnsavedWarning } from "@/components/ui/useUnsavedWarning";

const empty: ConnectionInput = {
  channel: "EMAIL",
  code: "",
  name: "",
  provider: "",
  secretRef: "",
  demo: true,
};

export function ConnectionEditor({ item }: { item?: Connection }) {
  const cache = useQueryClient();
  const router = useRouter();
  const [draft, setValue] = useState<ConnectionInput>(() => item ?? empty);
  const [dirty, setDirty] = useState(false);
  useUnsavedWarning(dirty);
  const setDraft = (next: ConnectionInput) => {
    setDirty(true);
    setValue(next);
  };
  // Giữ lựa chọn cũ của bản ghi đã lưu nhà cung cấp ngoài danh sách.
  const providers = [
    ...new Set([
      draft.channel === "EMAIL" ? "RESEND" : "ZALO",
      ...(draft.provider ? [draft.provider] : []),
    ]),
  ];
  const save = useMutation({
    mutationFn: () => channelApi.saveConnection(draft, item?.id),
    onSuccess: (saved) => {
      cache.setQueryData(["channel-connection", saved.id], saved);
      void cache.invalidateQueries({ queryKey: ["channel-connections"] });
      setDirty(false);
      toast.success("Đã lưu kết nối.");
      router.push(`/channel-resources/connections/${saved.id}`);
    },
  });

  return (
    <form
      className="grid gap-4 rounded-panel border border-line bg-surface p-4 sm:grid-cols-2 lg:p-6"
      onSubmit={(event) => {
        event.preventDefault();
        save.mutate();
      }}
    >
      <label className="grid gap-1">
        Kênh
        <select
          className={input}
          value={draft.channel}
          disabled={!!item}
          onChange={(event) =>
            setDraft({
              ...draft,
              channel: event.target.value as Channel,
              provider: "",
            })
          }
        >
          <option>EMAIL</option>
          <option>ZNS</option>
        </select>
      </label>
      <label className="grid gap-1">
        Nhà cung cấp
        <select
          className={input}
          required
          value={draft.provider}
          onChange={(event) =>
            setDraft({ ...draft, provider: event.target.value })
          }
        >
          <option value="">Chọn nhà cung cấp</option>
          {providers.map((provider) => (
            <option key={provider}>{provider}</option>
          ))}
        </select>
      </label>
      {(["name", "code", "secretRef"] as const).map((key) => (
        <label key={key} className="grid gap-1">
          {
            {
              name: "Tên kết nối",
              code: "Mã kết nối",
              secretRef: "Tên khóa trong cấu hình",
            }[key]
          }
          <input
            className={input}
            required={key !== "secretRef"}
            value={draft[key] ?? ""}
            onChange={(event) =>
              setDraft({ ...draft, [key]: event.target.value })
            }
          />
        </label>
      ))}
      <label className="flex items-center gap-2">
        <input
          type="checkbox"
          checked={draft.demo}
          onChange={(event) =>
            setDraft({ ...draft, demo: event.target.checked })
          }
        />{" "}
        Giả lập
      </label>
      {save.isError && (
        <div className="sm:col-span-2">
          <Notice>{problem(save.error).message}</Notice>
        </div>
      )}
      <div className="flex flex-wrap gap-2 sm:col-span-2">
        <button className={primary} disabled={save.isPending}>
          Lưu kết nối
        </button>
        <CancelButton
          href={`/channel-resources/connections${item ? `/${item.id}` : ""}`}
          dirty={dirty}
        />
      </div>
    </form>
  );
}
