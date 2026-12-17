"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { Notice } from "@/components/ui/Notice";
import { panel, secondary } from "@/components/ui/styles";
import { profileApi, problem } from "@/lib/api/profiles";
import { ProfileForm } from "./ProfileForm";

export function ProfileCreate() {
  const cache = useQueryClient();
  const router = useRouter();
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
  });

  return (
    <section
      className={`${panel} max-w-4xl space-y-4 p-4 lg:p-6`}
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
        <ProfileForm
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
