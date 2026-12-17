"use client";

import { toast } from "react-toastify";

import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import {
  fieldLabels,
  profileApi,
  problem,
  type Field,
} from "@/lib/api/profiles";
import { input, primary } from "@/components/ui/styles";
import { Notice } from "@/components/ui/Notice";
import { fieldInputNotes, normalizeAttributes } from "@/lib/fieldValues";

const schema = z.object({
  externalId: z
    .string()
    .trim()
    .min(1, "Nhập mã hồ sơ.")
    .max(255, "Mã hồ sơ tối đa 255 ký tự."),
  attributes: z.record(z.string(), z.string()),
});
type Values = z.infer<typeof schema>;

export function ProfileForm({
  fields,
  onCreated,
}: {
  fields: Field[];
  onCreated: (id: string) => void;
}) {
  const {
    handleSubmit,
    register,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { externalId: "", attributes: {} },
  });

  const submit = handleSubmit(async (values) => {
    try {
      const profile = await profileApi.create({
        ...values,
        attributes: normalizeAttributes(values.attributes, fields),
      });
      toast.success("Đã tạo hồ sơ.");
      onCreated(profile.id);
    } catch (error) {
      const detail = problem(error);
      const target =
        detail.field === "external_id"
          ? "externalId"
          : fields.some((field) => field.code === detail.field)
            ? (`attributes.${detail.field}` as const)
            : "root";
      if (target === "root" && detail.fieldErrors.length === 0) {
        toast.error(detail.message);
      }
      setError(target, { message: detail.message });
      for (const issue of detail.fieldErrors) {
        if (issue.field === "externalId") {
          setError("externalId", { message: issue.message });
        } else if (
          fields.some((field) => issue.field === `attributes.${field.code}`)
        ) {
          setError(issue.field as `attributes.${string}`, {
            message: issue.message,
          });
        }
      }
    }
  });

  return (
    <form onSubmit={submit} className="space-y-4">
      <label className="grid gap-1 text-sm font-medium">
        Mã hồ sơ (external_id) *
        <input
          className={input}
          required
          aria-invalid={!!errors.externalId}
          {...register("externalId")}
        />
        {errors.externalId && (
          <span role="alert" className="text-warning">
            {errors.externalId.message}
          </span>
        )}
      </label>
      {fields.map((field) => {
        const registered = register(`attributes.${field.code}`);
        const error = errors.attributes?.[field.code];
        return (
          <label key={field.id} className="grid gap-1 text-sm font-medium">
            {field.label}
            {field.required ? " *" : ""}
            {field.type === "BOOLEAN" ? (
              <select
                className={input}
                required={field.required}
                aria-invalid={!!error}
                {...registered}
              >
                <option value="">Chọn giá trị</option>
                <option value="true">Đúng</option>
                <option value="false">Sai</option>
              </select>
            ) : (
              <input
                className={input}
                required={field.required}
                aria-invalid={!!error}
                {...registered}
                type={
                  field.type === "DATE"
                    ? "date"
                    : field.type === "DATETIME"
                      ? "datetime-local"
                      : "text"
                }
                inputMode={
                  field.type === "DECIMAL"
                    ? "decimal"
                    : field.type === "INTEGER"
                      ? "numeric"
                      : undefined
                }
              />
            )}
            <span className="text-xs font-normal text-muted">
              {fieldLabels[field.type]} · {fieldInputNotes[field.type]}
            </span>
            {error && (
              <span role="alert" className="text-warning">
                {error.message}
              </span>
            )}
          </label>
        );
      })}
      {errors.root?.message && <Notice>{errors.root.message}</Notice>}
      <button type="submit" className={primary} disabled={isSubmitting}>
        {isSubmitting ? "Đang lưu…" : "Tạo hồ sơ"}
      </button>
    </form>
  );
}
