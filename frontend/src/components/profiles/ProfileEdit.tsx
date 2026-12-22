"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { toast } from "react-toastify";
import { Notice } from "@/components/ui/Notice";
import { input, panel, primary, secondary } from "@/components/ui/styles";
import { CancelButton } from "@/components/ui/CancelButton";
import { useUnsavedWarning } from "@/components/ui/useUnsavedWarning";
import {
  profileApi,
  problem,
  type Field,
  type Profile,
} from "@/lib/api/profiles";
import {
  normalizeAttributes,
  toDateInputValue,
  toDateTimeLocalInputValue,
} from "@/lib/fieldValues";
import { ProfileAttributeRow, type AttributeRow } from "./ProfileAttributeRow";

export function ProfileEdit({ id }: { id: string }) {
  const profile = useQuery({
    queryKey: ["profile", id],
    queryFn: () => profileApi.detail(id),
  });
  const catalog = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });
  const error = profile.error ?? catalog.error;

  return (
    <section
      className={`${panel} w-full space-y-4 p-4 lg:p-6`}
      aria-labelledby="edit-profile-heading"
    >
      <h2 id="edit-profile-heading" className="text-base font-semibold">
        Thông tin hồ sơ
      </h2>
      {error ? (
        <div className="space-y-4">
          <Notice>{problem(error).message}</Notice>
          <button
            type="button"
            className={secondary}
            onClick={() => {
              if (profile.error) void profile.refetch();
              if (catalog.error) void catalog.refetch();
            }}
          >
            Thử lại
          </button>
        </div>
      ) : profile.data && catalog.data ? (
        <EditForm key={id} profile={profile.data} fields={catalog.data} />
      ) : (
        <p role="status" className="text-muted">
          Đang tải hồ sơ…
        </p>
      )}
    </section>
  );
}

function EditForm({ profile, fields }: { profile: Profile; fields: Field[] }) {
  const cache = useQueryClient();
  const router = useRouter();
  const additionalFields = fields.filter(
    (field) => field.code !== "full_name" && field.code !== "email",
  );
  const [initialRows] = useState<AttributeRow[]>(() =>
    additionalFields
      .filter(
        (field) => field.required || profile.attributes[field.code] != null,
      )
      .map((field) => {
        const stored = String(profile.attributes[field.code] ?? "");
        const value =
          field.type === "DATETIME"
            ? toDateTimeLocalInputValue(stored)
            : field.type === "DATE"
              ? toDateInputValue(stored)
              : stored;
        return { id: `edit-${field.code}`, code: field.code, value };
      }),
  );
  const [original] = useState(() => ({
    full_name: String(profile.attributes.full_name ?? ""),
    email: String(profile.attributes.email ?? ""),
  }));
  const [rows, setRows] = useState(initialRows);
  const [issue, setIssue] = useState<{ field?: string; message: string }>();
  const [saving, setSaving] = useState(false);
  const [dirty, setDirty] = useState(false);
  useUnsavedWarning(dirty);
  const available = additionalFields.filter(
    (field) => !rows.some((row) => row.code === field.code),
  );

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const fullName = String(form.get("full_name") ?? "");
    const email = String(form.get("email") ?? "");
    if (!fullName.trim()) {
      setIssue({ field: "full_name", message: "Nhập họ tên." });
      return;
    }
    const patch: Record<string, string> = {};
    if (fullName !== original.full_name) patch.full_name = fullName.trim();
    if (email !== original.email) patch.email = email.trim();
    for (const row of initialRows) {
      if (!rows.some((current) => current.code === row.code))
        patch[row.code] = "";
    }
    for (const row of rows) {
      const previous = initialRows.find((initial) => initial.code === row.code);
      if (row.value !== (previous?.value ?? "")) patch[row.code] = row.value;
    }
    if (Object.keys(patch).length === 0) {
      router.push("/profiles");
      return;
    }

    setIssue(undefined);
    setSaving(true);
    try {
      const saved = await profileApi.update(
        profile.id,
        normalizeAttributes(patch, fields),
      );
      cache.setQueryData(["profile", profile.id], saved);
      void cache.invalidateQueries({ queryKey: ["profiles"] });
      toast.success("Đã cập nhật hồ sơ.");
      router.push("/profiles");
    } catch (error) {
      setIssue(problem(error));
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} onChange={() => setDirty(true)}>
      <fieldset disabled={saving} className="min-w-0 space-y-5">
        <p className="break-all text-sm text-muted">
          Mã hồ sơ{" "}
          <span className="font-mono text-foreground">
            {profile.externalId}
          </span>
        </p>
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="grid content-start gap-1.5 text-sm font-medium">
            Họ tên *
            <input
              className={input}
              name="full_name"
              autoComplete="name"
              defaultValue={original.full_name}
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
            Email
            <input
              className={input}
              name="email"
              type="email"
              autoComplete="email"
              defaultValue={original.email}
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
          aria-labelledby="edit-attributes"
          className="space-y-4 border-t border-line pt-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h3 id="edit-attributes" className="text-sm font-semibold">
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
            {saving ? "Đang lưu…" : "Lưu thay đổi"}
          </button>
          <CancelButton href="/profiles" dirty={dirty} />
        </div>
      </fieldset>
    </form>
  );
}
