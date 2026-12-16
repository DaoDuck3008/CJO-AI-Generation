"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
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
import { cell, input, primary, secondary } from "@/components/ui/styles";

const empty: ConnectionInput = {
  channel: "EMAIL",
  code: "",
  name: "",
  provider: "",
  secretRef: "",
  demo: true,
};
const labels = {
  DEMO: "Giả lập",
  DECLARED: "Đã khai báo cấu hình",
  MISSING_CONFIGURATION: "Thiếu cấu hình",
};

export function ConnectionEditor() {
  const cache = useQueryClient();
  const records = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
  });
  const [selected, setSelected] = useState<Connection>();
  const [draft, setDraft] = useState(empty);
  const save = useMutation({
    mutationFn: () => channelApi.saveConnection(draft, selected?.id),
    onSuccess: (item) => {
      setSelected(item);
      setDraft(item);
      void cache.invalidateQueries({ queryKey: ["channel-connections"] });
      toast.success("Đã lưu kết nối.");
    },
  });

  function select(item?: Connection) {
    save.reset();
    setSelected(item);
    setDraft(item ?? empty);
  }

  return (
    <div className="space-y-4 p-4">
      <button className={secondary} onClick={() => select()}>
        Thêm kết nối
      </button>
      {records.isError && <Notice>{problem(records.error).message}</Notice>}
      <div className="overflow-x-auto">
        <table>
          <thead>
            <tr>
              {["Kết nối", "Kênh", "Nhà cung cấp", "Trạng thái"].map(
                (label) => (
                  <th className={cell} key={label}>
                    {label}
                  </th>
                ),
              )}
            </tr>
          </thead>
          <tbody>
            {records.data?.map((item) => (
              <tr key={item.id}>
                <td className={cell}>
                  <button
                    className="text-primary hover:underline"
                    onClick={() => select(item)}
                  >
                    {item.name}
                  </button>
                </td>
                <td className={cell}>{item.channel}</td>
                <td className={cell}>{item.provider}</td>
                <td className={cell}>{labels[item.status]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <form
        className="grid gap-3 border-t border-line pt-4 sm:grid-cols-2"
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
            disabled={!!selected}
            onChange={(event) =>
              setDraft({ ...draft, channel: event.target.value as Channel })
            }
          >
            <option>EMAIL</option>
            <option>ZNS</option>
          </select>
        </label>
        {(["name", "code", "provider", "secretRef"] as const).map((key) => (
          <label key={key} className="grid gap-1">
            {
              {
                name: "Tên kết nối",
                code: "Mã kết nối",
                provider: "Nhà cung cấp",
                secretRef: "Tên biến môi trường",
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
        <div>
          <button className={primary} disabled={save.isPending}>
            Lưu kết nối
          </button>
        </div>
      </form>
    </div>
  );
}
