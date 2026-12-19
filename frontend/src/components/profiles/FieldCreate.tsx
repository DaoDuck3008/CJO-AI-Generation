"use client";

import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "react-toastify";
import {
  fieldLabels,
  problem,
  profileApi,
  type FieldType,
} from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { input, panel, primary } from "@/components/ui/styles";

export function FieldCreate() {
  const client = useQueryClient();
  const router = useRouter();
  const add = useMutation({
    mutationFn: profileApi.addField,
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["cdp-fields"] });
      toast.success("Đã thêm thuộc tính.");
      router.push("/profiles/fields");
    },
    onError: (error) => {
      if (!problem(error).field) toast.error(problem(error).message);
    },
  });

  function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    add.mutate({
      code: String(data.get("code")),
      label: String(data.get("label")),
      type: data.get("type") as FieldType,
      required: data.has("required"),
    });
  }

  return (
    <section aria-labelledby="new-field-title" className={panel}>
      <h2
        id="new-field-title"
        className="border-b border-line px-4 py-3 text-base font-semibold"
      >
        Thông tin thuộc tính
      </h2>
      <form
        className="grid gap-4 p-4 sm:grid-cols-2 lg:p-6 xl:grid-cols-4"
        onSubmit={handleSubmit}
      >
        <label className="grid gap-1.5 text-sm">
          Mã thuộc tính
          <input
            name="code"
            className={input}
            required
            pattern="[a-z][a-z0-9_]{0,63}"
          />
        </label>
        <label className="grid gap-1.5 text-sm">
          Tên hiển thị
          <input name="label" className={input} required maxLength={120} />
        </label>
        <label className="grid gap-1.5 text-sm">
          Kiểu
          <select name="type" className={input}>
            {Object.entries(fieldLabels).map(([type, label]) => (
              <option key={type} value={type}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label className="flex items-center gap-2 self-end py-2 text-sm">
          <input name="required" type="checkbox" />
          Bắt buộc khi tạo hồ sơ
        </label>
        <div className="sm:col-span-2 xl:col-span-4">
          <button className={primary} disabled={add.isPending}>
            <Plus size={16} aria-hidden="true" />
            {add.isPending ? "Đang lưu…" : "Thêm thuộc tính"}
          </button>
        </div>
        {add.isError && (
          <div className="sm:col-span-2 xl:col-span-4">
            <Notice>{problem(add.error).message}</Notice>
          </div>
        )}
      </form>
    </section>
  );
}
