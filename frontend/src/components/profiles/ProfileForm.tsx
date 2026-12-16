"use client";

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
      const profile = await profileApi.create(values);
      onCreated(profile.id);
    } catch (error) {
      const detail = problem(error);
      const target =
        detail.field === "external_id"
          ? "externalId"
          : fields.some((field) => field.code === detail.field)
            ? (`attributes.${detail.field}` as const)
            : "root";
      setError(target, { message: detail.message });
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
                type={field.type === "DATE" ? "date" : "text"}
                inputMode={field.type === "DECIMAL" ? "decimal" : undefined}
                placeholder={
                  field.type === "DATETIME"
                    ? "2027-01-15T09:00:00+07:00"
                    : undefined
                }
              />
            )}
            <span className="text-xs text-muted">
              {fieldLabels[field.type]}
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
