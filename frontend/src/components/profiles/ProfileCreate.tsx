"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useRef, useState, type FormEvent } from "react";
import { toast } from "react-toastify";
import { Notice } from "@/components/ui/Notice";
import { input, panel, primary, secondary } from "@/components/ui/styles";
import { CancelButton } from "@/components/ui/CancelButton";
import { useUnsavedWarning } from "@/components/ui/useUnsavedWarning";
import { profileApi, problem, type Field } from "@/lib/api/profiles";
import { normalizeAttributes } from "@/lib/fieldValues";
import { ProfileAttributeRow, type AttributeRow } from "./ProfileAttributeRow";

export function ProfileCreate() {
  const cache = useQueryClient();
  const router = useRouter();
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });

  return (
    <section
      className={`${panel} w-full space-y-4 p-4 lg:p-6`}
      aria-labelledby="profile-form-heading"
    >
      <h2 id="profile-form-heading" className="text-base font-semibold">
        Thông tin hồ sơ
      </h2>
      {fields.isPending && (
        <p role="status" className="text-muted">
          Đang tải thuộc tính…
        </p>
      )}
      {fields.error && (
        <div className="space-y-2">
          <Notice>{problem(fields.error).message}</Notice>
          <button
            type="button"
            className={secondary}
            onClick={() => void fields.refetch()}
          >
            Thử lại
          </button>
        </div>
      )}
      {fields.data && (
        <CreateForm
          fields={fields.data}
          onCreated={() => {
            void cache.invalidateQueries({ queryKey: ["profiles"] });
            router.push("/profiles");
          }}
        />
      )}
    </section>
  );
}

function CreateForm({
  fields,
  onCreated,
}: {
  fields: Field[];
  onCreated: () => void;
}) {
  const additionalFields = fields.filter(
    (field) => field.code !== "full_name" && field.code !== "email",
  );
  const [rows, setRows] = useState<AttributeRow[]>(() =>
    additionalFields
      .filter((field) => field.required)
      .map((field) => ({
        id: `create-${field.code}`,
        code: field.code,
        value: "",
      })),
  );
  const [issue, setIssue] = useState<{ field?: string; message: string }>();
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  useUnsavedWarning(dirty);
  const externalId = useRef<string | null>(null);
  const available = additionalFields.filter(
    (field) => !rows.some((row) => row.code === field.code),
  );

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const fullName = String(form.get("full_name") ?? "").trim();
    const email = String(form.get("email") ?? "").trim();
    if (!fullName || !email) {
      setIssue(
        !fullName
          ? { field: "full_name", message: "Nhập họ tên." }
          : { field: "email", message: "Nhập email." },
      );
      return;
    }
    setIssue(undefined);
    setSaving(true);
    try {
      externalId.current ??= crypto.randomUUID();
      await profileApi.create({
        externalId: externalId.current,
        attributes: normalizeAttributes(
          {
            full_name: fullName,
            email,
            ...Object.fromEntries(rows.map(({ code, value }) => [code, value])),
          },
          fields,
        ),
      });
      toast.success("Đã tạo hồ sơ.");
      onCreated();
    } catch (error) {
      setIssue(problem(error));
    } finally {
      setSaving(false);
    }
  }

  if (
    !fields.some((field) => field.code === "full_name") ||
    !fields.some((field) => field.code === "email")
  ) {
    return (
      <Notice>Danh mục CDPField cần có thuộc tính Họ tên và Email.</Notice>
    );
  }

  return (
    <form onSubmit={submit} onChange={() => setDirty(true)}>
      <fieldset disabled={saving} className="min-w-0 space-y-5">
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="grid content-start gap-1.5 text-sm font-medium">
            Họ tên *
            <input
              className={input}
              name="full_name"
              autoComplete="name"
              required
              aria-invalid={issue?.field === "full_name"}
            />
            {issue?.field === "full_name" && (
              <span role="alert" className="text-danger">
                {issue.message}
              </span>
            )}
          </label>
          <label className="grid content-start gap-1.5 text-sm font-medium">
            Email *
            <input
              className={input}
              name="email"
              type="email"
              autoComplete="email"
              required
              aria-invalid={issue?.field === "email"}
            />
            {issue?.field === "email" && (
              <span role="alert" className="text-danger">
                {issue.message}
              </span>
            )}
          </label>
        </div>
        <section
          aria-labelledby="create-attributes"
          className="space-y-4 border-t border-line pt-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h3 id="create-attributes" className="text-sm font-semibold">
              Thuộc tính bổ sung
            </h3>
            <button
              type="button"
              className={secondary}
              disabled={!available.length || rows.some((row) => !row.code)}
              onClick={() =>
                setRows((current) => [
                  ...current,
                  { id: crypto.randomUUID(), code: "", value: "" },
                ])
              }
            >
              <Plus size={15} aria-hidden="true" />
              Thêm thuộc tính
            </button>
          </div>
          {rows.map((row) => {
            const field = additionalFields.find(
              (item) => item.code === row.code,
            );
            return (
              <ProfileAttributeRow
                key={row.id}
                row={row}
                field={field}
                options={additionalFields.filter(
                  (option) => option === field || available.includes(option),
                )}
                error={issue?.field === row.code ? issue.message : undefined}
                onChange={(next) =>
                  setRows((current) =>
                    current.map((item) => (item.id === row.id ? next : item)),
                  )
                }
                onRemove={() =>
                  setRows((current) =>
                    current.filter((item) => item.id !== row.id),
                  )
                }
              />
            );
          })}
        </section>
        {issue &&
          !["full_name", "email", ...rows.map((row) => row.code)].includes(
            issue.field ?? "",
          ) && <Notice>{issue.message}</Notice>}
        <div className="flex flex-wrap gap-2">
          <button type="submit" className={primary} disabled={saving}>
            {saving ? "Đang lưu…" : "Tạo hồ sơ"}
          </button>
          <CancelButton href="/profiles" dirty={dirty} />
        </div>
      </fieldset>
    </form>
  );
}
