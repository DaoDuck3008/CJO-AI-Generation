"use client";

import { html } from "@codemirror/lang-html";
import CodeMirror from "@uiw/react-codemirror";
import { useState } from "react";
import { Notice } from "@/components/ui/Notice";
import { secondary } from "@/components/ui/styles";

const extensions = [html()];

export function HtmlEditor({
  value,
  onChange,
}: {
  value: string;
  onChange: (html: string) => void;
}) {
  const [formatting, setFormatting] = useState(false);
  const [error, setError] = useState(false);

  async function formatHtml() {
    setFormatting(true);
    setError(false);
    try {
      const [{ format }, html, css, javascript, estree] = await Promise.all([
        import("prettier/standalone"),
        import("prettier/plugins/html"),
        import("prettier/plugins/postcss"),
        import("prettier/plugins/babel"),
        import("prettier/plugins/estree"),
      ]);
      onChange(
        await format(value, {
          parser: "html",
          plugins: [
            html.default,
            css.default,
            javascript.default,
            estree.default,
          ],
        }),
      );
    } catch {
      setError(true);
    } finally {
      setFormatting(false);
    }
  }

  return (
    <section className="min-w-0 space-y-2">
      <div className="flex min-h-9 flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-semibold" id="email-editor-heading">
          Nội dung HTML
        </h2>
        <button
          className={secondary}
          type="button"
          disabled={formatting || !value.trim()}
          onClick={() => void formatHtml()}
        >
          {formatting ? "Đang định dạng…" : "Định dạng HTML"}
        </button>
      </div>
      <CodeMirror
        className="h-96 overflow-hidden rounded-control border border-line"
        aria-labelledby="email-editor-heading"
        height="100%"
        value={value}
        extensions={extensions}
        readOnly={formatting}
        onChange={onChange}
      />
      {error && (
        <Notice>
          Không định dạng được HTML. Kiểm tra cú pháp rồi thử lại.
        </Notice>
      )}
    </section>
  );
}
