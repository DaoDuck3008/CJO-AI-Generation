"use client";

import { useEffect, useRef, type ReactNode } from "react";
import { X } from "lucide-react";

export const primary =
  "inline-flex min-h-10 items-center justify-center gap-2 rounded-lg bg-teal px-4 text-sm font-semibold text-white hover:bg-[#00685d] disabled:cursor-not-allowed disabled:opacity-50";
export const secondary =
  "inline-flex min-h-10 items-center justify-center gap-2 rounded-lg border border-line bg-white px-4 text-sm font-semibold text-navy hover:bg-canvas disabled:cursor-not-allowed disabled:opacity-50";
export const input =
  "min-h-10 w-full rounded-lg border border-line bg-white px-3 text-navy";
export const cell = "border-b border-line px-4 py-3 text-left align-top";

export function Notice({ children }: { children: ReactNode }) {
  return (
    <p
      role="alert"
      className="rounded-lg bg-orange-50 px-4 py-3 text-sm text-warning"
    >
      {children}
    </p>
  );
}

export function Drawer({
  title,
  onClose,
  children,
}: {
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const node = dialog.current;
    node?.showModal();
    return () => node?.close();
  }, []);
  return (
    <dialog
      ref={dialog}
      aria-label={title}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      className="fixed inset-y-0 left-auto m-0 h-dvh max-h-dvh w-full max-w-xl border-l border-line bg-white p-0 text-navy shadow-xl backdrop:bg-navy/25"
    >
      <div className="sticky top-0 flex items-center justify-between gap-4 border-b border-line bg-white px-6 py-4">
        <h2 className="text-lg font-semibold">{title}</h2>
        <button
          type="button"
          aria-label="Đóng"
          onClick={onClose}
          className={secondary}
        >
          <X size={18} />
        </button>
      </div>
      <div className="space-y-5 p-6">{children}</div>
    </dialog>
  );
}

export function Pagination({
  previous,
  next,
}: {
  previous?: () => void;
  next?: () => void;
}) {
  return (
    <div className="flex justify-end gap-2">
      <button
        type="button"
        className={secondary}
        onClick={previous}
        disabled={!previous}
      >
        Trang trước
      </button>
      <button
        type="button"
        className={secondary}
        onClick={next}
        disabled={!next}
      >
        Trang sau
      </button>
    </div>
  );
}
