import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { useConfirm } from "./ConfirmDialog";

/**
 * Hỏi lại khi còn thay đổi chưa lưu mà người dùng đóng tab, tải lại hoặc bấm liên kết trong ứng
 * dụng. Nút Back của trình duyệt không chặn được.
 */
export function useUnsavedWarning(dirty: boolean) {
  const confirm = useConfirm();
  const router = useRouter();
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();

    async function leave(href: string) {
      const accepted = await confirm({
        status: "alert",
        title: "Rời trang?",
        message: "Các thay đổi chưa lưu sẽ bị mất.",
        confirmLabel: "Rời trang",
        cancelLabel: "Ở lại",
      });
      if (accepted) router.push(href);
    }

    // Bắt ở pha capture trên window để chạy trước bộ xử lý của next/link.
    function intercept(event: MouseEvent) {
      if (event.button || event.metaKey || event.ctrlKey || event.shiftKey)
        return;
      const link = (event.target as Element).closest?.("a[href]");
      if (
        !(link instanceof HTMLAnchorElement) ||
        link.target === "_blank" ||
        link.hasAttribute("download") ||
        link.origin !== location.origin ||
        link.getAttribute("href")?.startsWith("#")
      )
        return;
      event.preventDefault();
      event.stopPropagation();
      void leave(link.pathname + link.search);
    }

    window.addEventListener("beforeunload", warn);
    window.addEventListener("click", intercept, true);
    return () => {
      window.removeEventListener("beforeunload", warn);
      window.removeEventListener("click", intercept, true);
    };
  }, [dirty, confirm, router]);
}
