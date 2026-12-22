"use client";

import { useMutation } from "@tanstack/react-query";
import { Trash2 } from "lucide-react";
import { toast } from "react-toastify";
import { problem } from "@/lib/api/profiles";
import { useConfirm } from "./ConfirmDialog";
import { squareButton } from "./styles";

/** Nút xóa dạng icon: xác nhận, gọi API và báo lý do nếu tài nguyên đang được dùng. */
export function DeleteButton({
  name,
  remove,
  onRemoved,
}: {
  name: string;
  remove: () => Promise<unknown>;
  onRemoved: () => void;
}) {
  const confirm = useConfirm();
  const removal = useMutation({
    mutationFn: remove,
    onSuccess: () => {
      toast.success(`Đã xóa ${name}.`);
      onRemoved();
    },
    onError: (error) => toast.error(problem(error).message),
  });

  async function ask() {
    const accepted = await confirm({
      status: "error",
      title: `Xóa ${name}?`,
      message: "Bạn không thể hoàn tác thao tác này.",
      confirmLabel: "Xóa",
    });
    if (accepted) removal.mutate();
  }

  return (
    <button
      type="button"
      className={`${squareButton} border-danger/30 bg-danger-soft text-danger`}
      title={`Xóa ${name}`}
      aria-label={`Xóa ${name}`}
      disabled={removal.isPending}
      onClick={() => void ask()}
    >
      <Trash2 size={15} aria-hidden="true" />
    </button>
  );
}
