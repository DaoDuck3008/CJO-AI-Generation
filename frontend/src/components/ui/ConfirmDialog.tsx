"use client";

import { CircleAlert, CircleCheck, CircleX } from "lucide-react";
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from "react";
import { primary, secondary } from "./styles";

const variants = {
  success: { Icon: CircleCheck, color: "bg-success-soft text-success" },
  alert: { Icon: CircleAlert, color: "bg-warning-soft text-warning" },
  error: { Icon: CircleX, color: "bg-danger-soft text-danger" },
};

type ConfirmOptions = {
  status: keyof typeof variants;
  title: string;
  message: string;
  confirmLabel: string;
  cancelLabel?: string;
};

type Pending = ConfirmOptions & { resolve: (accepted: boolean) => void };

const ConfirmContext = createContext<
  ((options: ConfirmOptions) => Promise<boolean>) | null
>(null);

export function useConfirm() {
  const confirm = useContext(ConfirmContext);
  if (!confirm) throw new Error("ConfirmProvider is required.");
  return confirm;
}

export function ConfirmProvider({ children }: { children: ReactNode }) {
  const pending = useRef<Pending | null>(null);
  const [request, setRequest] = useState<Pending | null>(null);
  const confirm = useCallback((options: ConfirmOptions) => {
    if (pending.current) return Promise.resolve(false);
    return new Promise<boolean>((resolve) => {
      pending.current = { ...options, resolve };
      setRequest(pending.current);
    });
  }, []);

  function settle(accepted: boolean) {
    const current = pending.current;
    pending.current = null;
    setRequest(null);
    current?.resolve(accepted);
  }

  return (
    <ConfirmContext.Provider value={confirm}>
      {children}
      {request && <ConfirmDialog request={request} settle={settle} />}
    </ConfirmContext.Provider>
  );
}

function ConfirmDialog({
  request,
  settle,
}: {
  request: ConfirmOptions;
  settle: (accepted: boolean) => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const cancel = useRef<HTMLButtonElement>(null);
  const { Icon, color } = variants[request.status];
  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    cancel.current?.focus();
    return () => element?.close();
  }, []);

  function close(accepted: boolean) {
    dialog.current?.close();
    settle(accepted);
  }

  return (
    <dialog
      ref={dialog}
      aria-labelledby="confirm-title"
      aria-describedby="confirm-message"
      onCancel={(event) => {
        event.preventDefault();
        close(false);
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) close(false);
      }}
      className="m-auto w-[calc(100%_-_2rem)] max-w-md rounded-panel border border-line bg-surface p-0 text-foreground shadow-xl backdrop:bg-slate-900/45"
    >
      <div className="grid justify-items-center gap-3 p-6 text-center">
        <span
          className={`grid size-16 place-items-center rounded-full ${color}`}
        >
          <Icon size={36} aria-hidden="true" />
        </span>
        <h2 id="confirm-title" className="text-lg font-semibold">
          {request.title}
        </h2>
        <p id="confirm-message" className="text-sm text-muted">
          {request.message}
        </p>
        <div className="mt-2 flex flex-wrap justify-center gap-2">
          <button
            type="button"
            ref={cancel}
            className={secondary}
            onClick={() => close(false)}
          >
            {request.cancelLabel ?? "Hủy"}
          </button>
          <button
            type="button"
            className={
              request.status === "error"
                ? `${secondary} border-danger bg-danger-soft text-danger`
                : primary
            }
            onClick={() => close(true)}
          >
            {request.confirmLabel}
          </button>
        </div>
      </div>
    </dialog>
  );
}
