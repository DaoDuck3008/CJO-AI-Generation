"use client";

import { useEffect, useRef, type ReactNode } from "react";
import { X } from "lucide-react";

interface DrawerProps {
  title: string;
  onClose: () => void;
  children: ReactNode;
  /** Thanh thao tác luôn nằm ở đáy khi nội dung dài. */
  footer?: ReactNode;
}

export function Drawer({ title, onClose, children, footer }: DrawerProps) {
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
      onClick={(event) => {
        if (event.target !== event.currentTarget) return;
        const bounds = event.currentTarget.getBoundingClientRect();
        if (
          event.clientX < bounds.left ||
          event.clientX > bounds.right ||
          event.clientY < bounds.top ||
          event.clientY > bounds.bottom
        )
          onClose();
      }}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      className="fixed inset-y-0 left-auto m-0 h-dvh max-h-dvh w-full max-w-[480px] border-l border-line bg-surface p-0 text-foreground shadow-[0_8px_24px_rgb(15_23_42_/_12%)] backdrop:bg-slate-900/40"
    >
      <div className="sticky top-0 z-10 flex h-14 items-center justify-between gap-3 border-b border-line bg-surface px-4">
        <h2 className="text-base font-semibold">{title}</h2>
        <button
          type="button"
          aria-label="Đóng"
          onClick={onClose}
          className="grid size-9 place-items-center rounded-control text-muted hover:bg-canvas hover:text-foreground"
        >
          <X size={18} aria-hidden="true" />
        </button>
      </div>
      <div
        className={`space-y-4 p-4 ${footer ? "min-h-[calc(100dvh-7.5rem)]" : ""}`}
      >
        {children}
      </div>
      {footer && (
        <div className="sticky bottom-0 z-10 flex h-16 items-center justify-end gap-2 border-t border-line bg-surface px-4">
          {footer}
        </div>
      )}
    </dialog>
  );
}
