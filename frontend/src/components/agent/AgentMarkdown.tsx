"use client";

import { createContext, memo, useContext, type ReactNode } from "react";
import Link from "next/link";
import Markdown, { type Components, type Options } from "react-markdown";
import remarkGfm from "remark-gfm";
import { CopyButton } from "./CopyButton";

const proposalUrl =
  /^(?:https?:\/\/[^/]+)?(\/agent\/proposals\/[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}(?:\/compare)?)\/?$/i;

type HastNode = { tagName?: string; value?: string; children?: HastNode[] };

const NavigateContext = createContext<() => void>(() => {});

function plainText(node: HastNode | undefined): string {
  return node?.value ?? node?.children?.map(plainText).join("") ?? "";
}

/** Khối chỉ hiện khi đã trọn vẹn. */
const wholeBlocks = new Set(["pre", "table", "a", "code"]);

/** Giữ phần đầu của nội dung đã định dạng, cắt tại ranh giới từ. */
function revealPart({ progress }: { progress: number }) {
  return (tree: HastNode) => {
    let budget = plainText(tree).length * progress;
    function trim(node: HastNode) {
      node.children = node.children?.filter((child) => {
        if (budget <= 0) return false;
        if (child.children && !wholeBlocks.has(child.tagName ?? "")) {
          trim(child);
          return true;
        }
        const text = plainText(child);
        if (child.value !== undefined && text.length > budget) {
          const end = text.slice(0, Math.ceil(budget)).search(/\s\S*$/);
          child.value = text.slice(0, Math.max(0, end));
        }
        budget -= text.length;
        return true;
      });
    }
    trim(tree);
  };
}

// Khai báo ngoài component để các khối giữ nguyên trạng thái qua mỗi nhịp hiện chữ.
const components: Components = {
  p: ({ children }) => <p className="leading-relaxed">{children}</p>,
  h1: ({ children }) => <Heading>{children}</Heading>,
  h2: ({ children }) => <Heading>{children}</Heading>,
  h3: ({ children }) => (
    <h4 className="pt-1 font-semibold text-foreground">{children}</h4>
  ),
  h4: ({ children }) => (
    <h5 className="font-semibold text-foreground">{children}</h5>
  ),
  ul: ({ children, className }) => (
    <ul
      className={
        className?.includes("contains-task-list")
          ? "space-y-1.5"
          : "list-disc space-y-1.5 pl-5 marker:text-control"
      }
    >
      {children}
    </ul>
  ),
  ol: ({ children, start }) => (
    <ol
      start={start}
      className="list-decimal space-y-1.5 pl-6 marker:text-muted"
    >
      {children}
    </ol>
  ),
  li: ({ children }) => (
    <li className="leading-relaxed [&>ol]:mt-1.5 [&>p+p]:mt-2 [&>ul]:mt-1.5">
      {children}
    </li>
  ),
  blockquote: ({ children }) => (
    <blockquote className="space-y-2 border-l-2 border-line pl-3 text-muted">
      {children}
    </blockquote>
  ),
  hr: () => <hr className="border-line" />,
  a: ({ href, children, node }) => (
    <MessageLink href={href} label={plainText(node)}>
      {children}
    </MessageLink>
  ),
  img: ({ alt }) => <span className="text-muted">{alt}</span>,
  pre: ({ children, node }) => {
    const source = plainText(node).replace(/\n$/, "");
    const code = node?.children[0];
    const classes =
      code?.type === "element" ? code.properties.className : undefined;
    const language = Array.isArray(classes)
      ? classes
          .map(String)
          .find((name) => name.startsWith("language-"))
          ?.slice(9)
      : undefined;
    return (
      <div className="overflow-hidden rounded-panel border border-line bg-surface-subtle">
        <div className="flex items-center justify-between border-b border-line pl-3 pr-1 text-xs text-muted">
          <span className="font-mono">{language ?? "văn bản"}</span>
          <CopyButton text={source} label="Sao chép đoạn mã" />
        </div>
        <pre
          tabIndex={0}
          className="overflow-x-auto p-3 font-mono text-xs leading-relaxed [&>code]:bg-transparent [&>code]:p-0"
        >
          {children}
        </pre>
      </div>
    );
  },
  code: ({ children }) => (
    <code className="rounded bg-neutral-soft px-1 py-0.5 font-mono text-xs text-neutral">
      {children}
    </code>
  ),
  table: ({ children }) => (
    <div
      tabIndex={0}
      className="overflow-x-auto rounded-panel border border-line"
    >
      <table>{children}</table>
    </div>
  ),
  th: ({ children, style }) => (
    <th
      scope="col"
      style={style}
      className="border-b border-line px-3 py-2 text-left"
    >
      {children}
    </th>
  ),
  td: ({ children, style }) => (
    <td
      style={style}
      className="min-w-24 border-b border-line px-3 py-2 align-top wrap-break-word"
    >
      {children}
    </td>
  ),
};

/** Hiển thị Markdown của trợ lý. HTML thô và ảnh từ bên ngoài không được tải. */
export const AgentMarkdown = memo(function AgentMarkdown({
  text,
  progress = 1,
  onNavigate,
}: {
  text: string;
  progress?: number;
  onNavigate: () => void;
}) {
  const rehypePlugins =
    progress < 1
      ? ([[revealPart, { progress }]] as Options["rehypePlugins"])
      : undefined;
  return (
    <NavigateContext value={onNavigate}>
      <div className="space-y-3 text-sm wrap-anywhere">
        <Markdown
          remarkPlugins={[remarkGfm]}
          rehypePlugins={rehypePlugins}
          components={components}
        >
          {text}
        </Markdown>
      </div>
    </NavigateContext>
  );
});

function MessageLink({
  href,
  label,
  children,
}: {
  href?: string;
  label: string;
  children: ReactNode;
}) {
  const onNavigate = useContext(NavigateContext);
  const internal = href?.match(proposalUrl)?.[1];
  const style =
    "font-medium text-primary underline decoration-primary/30 underline-offset-2 hover:decoration-primary";
  if (internal)
    return (
      <Link href={internal} onClick={onNavigate} className={style}>
        {label !== href
          ? children
          : internal.endsWith("/compare")
            ? "So sánh"
            : "Xem đề xuất"}
      </Link>
    );
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" className={style}>
      {children}
    </a>
  );
}

function Heading({ children }: { children: ReactNode }) {
  return (
    <h3 className="pt-1 text-base font-semibold text-foreground">{children}</h3>
  );
}
