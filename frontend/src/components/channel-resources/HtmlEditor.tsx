"use client";

import { html } from "@codemirror/lang-html";
import CodeMirror, { type EditorView } from "@uiw/react-codemirror";
import { MousePointerClick } from "lucide-react";
import { useRef, useState } from "react";
import { Notice } from "@/components/ui/Notice";
import { secondary } from "@/components/ui/styles";
import { TrackedButtonForm } from "./TrackedButtonForm";

const extensions = [html()];

/** Vị trí chèn theo con trỏ, đẩy ra ngoài thẻ đang đứng. Chưa đặt con trỏ thì chèn cuối thư. */
function insertPosition(view: EditorView) {
  const text = view.state.doc.toString();
  const cursor = view.state.selection.main.to;
  if (cursor === 0) {
    const end = text.search(/<\/body\s*>/i);
    return end < 0 ? text.length : end;
  }
  const before = text.slice(0, cursor);
  if (before.lastIndexOf("<") <= before.lastIndexOf(">")) return cursor;
  const close = text.indexOf(">", cursor);
  return close < 0 ? text.length : close + 1;
}

export function HtmlEditor({
  value,
  onChange,
}: {
  value: string;
  onChange: (html: string) => void;
}) {
  const [formatting, setFormatting] = useState(false);
  const [error, setError] = useState(false);
  const [adding, setAdding] = useState(false);
  const editor = useRef<EditorView | null>(null);
  const tracked = /\sdata-cjo-track(?=[\s=>])/i.test(value);

  function insertButton(button: string) {
    const view = editor.current;
    if (!view) return;
    const from = insertPosition(view);
    view.dispatch({
      changes: { from, insert: button },
      selection: { anchor: from + button.length },
      scrollIntoView: true,
    });
    view.focus();
    setAdding(false);
  }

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
        <div className="flex flex-wrap items-center gap-2">
          {tracked ? (
            <span className="inline-flex items-center gap-1.5 text-sm text-muted">
              <MousePointerClick size={15} aria-hidden="true" />
              Đã có nút theo dõi
            </span>
          ) : (
            <button
              className={secondary}
              type="button"
              disabled={formatting}
              aria-expanded={adding}
              onClick={() => setAdding(!adding)}
            >
              <MousePointerClick size={15} aria-hidden="true" />
              Chèn nút theo dõi
            </button>
          )}
          <button
            className={secondary}
            type="button"
            disabled={formatting || !value.trim()}
            onClick={() => void formatHtml()}
          >
            {formatting ? "Đang định dạng…" : "Định dạng HTML"}
          </button>
        </div>
      </div>
      {adding && !tracked && (
        <TrackedButtonForm
          onInsert={insertButton}
          onClose={() => setAdding(false)}
        />
      )}
      <CodeMirror
        className="h-96 overflow-hidden rounded-control border border-line"
        aria-labelledby="email-editor-heading"
        height="100%"
        value={value}
        extensions={extensions}
        readOnly={formatting}
        onChange={onChange}
        onCreateEditor={(view) => {
          editor.current = view;
        }}
      />
      {error && (
        <Notice>
          Không định dạng được HTML. Kiểm tra cú pháp rồi thử lại.
        </Notice>
      )}
    </section>
  );
}
