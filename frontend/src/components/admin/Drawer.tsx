"use client";

import { useEffect, useRef, type ReactNode } from "react";
import { X } from "lucide-react";

interface DrawerProps {
  title: string;
  onClose: () => void;
  children: ReactNode;
}

export function Drawer({ title, onClose, children }: DrawerProps) {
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
      className="fixed inset-y-0 left-auto m-0 h-dvh max-h-dvh w-full max-w-lg border-l border-line bg-white p-0 text-foreground shadow-xl backdrop:bg-black/25"
    >
      <div className="sticky top-0 z-10 flex h-14 items-center justify-between gap-3 border-b border-line bg-white px-4">
        <h2 className="text-base font-semibold">{title}</h2>
        <button
          type="button"
          aria-label="Đóng"
          onClick={onClose}
          className="grid size-8 place-items-center rounded-sm text-muted hover:bg-canvas hover:text-foreground"
        >
          <X size={18} aria-hidden="true" />
        </button>
      </div>
      <div className="space-y-4 p-4">{children}</div>
    </dialog>
  );
}
