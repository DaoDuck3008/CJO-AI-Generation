import { useEffect } from "react";

/** Cảnh báo khi đóng hoặc tải lại tab trong lúc form còn thay đổi chưa lưu. */
export function useUnsavedWarning(dirty: boolean) {
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);
}
