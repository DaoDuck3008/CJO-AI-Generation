"use client";

import { useRouter } from "next/navigation";
import { useConfirm } from "./ConfirmDialog";
import { secondary } from "./styles";

/** Rời form, hỏi lại khi còn thay đổi chưa lưu. */
export function CancelButton({
  href,
  dirty,
}: {
  href: string;
  dirty: boolean;
}) {
  const router = useRouter();
  const confirm = useConfirm();

  async function leave() {
    const accepted =
      !dirty ||
      (await confirm({
        status: "alert",
        title: "Bỏ thay đổi?",
        message: "Các thay đổi chưa lưu sẽ bị mất.",
        confirmLabel: "Bỏ thay đổi",
        cancelLabel: "Ở lại",
      }));
    if (accepted) router.push(href);
  }

  return (
    <button type="button" className={secondary} onClick={() => void leave()}>
      Hủy
    </button>
  );
}
