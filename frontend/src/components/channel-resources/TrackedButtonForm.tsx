"use client";

import { useState, type KeyboardEvent } from "react";
import { input, primary, secondary } from "@/components/ui/styles";

const buttonStyle =
  "display:inline-block;padding:12px 24px;border-radius:6px;background:#1d4ed8;color:#ffffff;text-decoration:none";

const escapeHtml = (text: string) =>
  text
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");

/** Trang đích có biến được backend kiểm tra sau khi điền hồ sơ. */
function validTarget(target: string) {
  if (!target || target.includes("{{")) return true;
  return /^https?:\/\//i.test(target) && URL.canParse(target);
}

/** Nằm trong form sửa mẫu nên không dùng thẻ form riêng. */
export function TrackedButtonForm({
  onInsert,
  onClose,
}: {
  onInsert: (html: string) => void;
  onClose: () => void;
}) {
  const [label, setLabel] = useState("Xác nhận lịch");
  const [target, setTarget] = useState("");
  const url = target.trim();
  const valid = validTarget(url);

  function insert() {
    if (!label.trim() || !valid) return;
    const href = url ? ` href="${escapeHtml(url)}"` : "";
    onInsert(
      `<a data-cjo-track${href} style="${buttonStyle}">${escapeHtml(label.trim())}</a>`,
    );
  }

  function onKeyDown(event: KeyboardEvent) {
    if (event.key === "Enter") {
      event.preventDefault();
      insert();
    } else if (event.key === "Escape") {
      onClose();
    }
  }

  return (
    <div
      role="group"
      aria-label="Chèn nút theo dõi"
      className="space-y-3 rounded-panel border border-line bg-surface-subtle p-3 text-sm"
    >
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="grid content-start gap-1">
          Chữ trên nút
          <input
            autoFocus
            className={input}
            maxLength={120}
            value={label}
            onChange={(event) => setLabel(event.target.value)}
            onKeyDown={onKeyDown}
          />
        </label>
        <label className="grid content-start gap-1">
          Trang đích (không bắt buộc)
          <input
            className={input}
            inputMode="url"
            placeholder="https://"
            value={target}
            aria-invalid={!valid}
            aria-describedby="tracked-button-hint"
            onChange={(event) => setTarget(event.target.value)}
            onKeyDown={onKeyDown}
          />
        </label>
      </div>
      <p
        id="tracked-button-hint"
        className={valid ? "text-muted" : "text-danger"}
      >
        {valid
          ? "Để trống trang đích thì khách thấy trang “Đã xác nhận”."
          : "Trang đích cần bắt đầu bằng http:// hoặc https://."}
      </p>
      <div className="flex gap-2">
        <button
          type="button"
          className={primary}
          disabled={!label.trim() || !valid}
          onClick={insert}
        >
          Chèn
        </button>
        <button type="button" className={secondary} onClick={onClose}>
          Hủy
        </button>
      </div>
    </div>
  );
}
