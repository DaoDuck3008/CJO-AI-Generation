"use client";

import { useLayoutEffect, useRef, useState, type CSSProperties } from "react";
import { useInfiniteQuery } from "@tanstack/react-query";
import {
  Bot,
  ChevronDown,
  Maximize2,
  MessageSquare,
  Minimize2,
  RotateCcw,
  SquarePen,
  X,
} from "lucide-react";
import { agentApi } from "@/lib/api/agent";
import { readJourneyProblem } from "@/lib/api/journeys";
import { iconButton, secondary } from "@/components/ui/styles";
import { AgentConversation } from "./AgentConversation";

export const agentOpenEvent = "cjo:open-agent";
const widthKey = "cjo.agent.width";
const defaultWidth = 520;
const minWidth = 380;
const maxWidth = () => Math.max(minWidth, window.innerWidth - 64);
const clampWidth = (value: number) =>
  Math.round(Math.min(maxWidth(), Math.max(minWidth, value)));

export function AgentPanel({
  conversationId,
  select,
  close,
  journeyId,
  proposalId,
}: {
  conversationId: string;
  select: (id: string) => void;
  close: () => void;
  journeyId?: string;
  proposalId?: string;
}) {
  const panel = useRef<HTMLDialogElement>(null);
  const historyButton = useRef<HTMLButtonElement>(null);
  const [expanded, setExpanded] = useState(false);
  const [closing, setClosing] = useState(false);
  // Panel chỉ được gắn ở trình duyệt, sau khi người dùng mở trợ lý.
  const [width, setWidth] = useState(() =>
    clampWidth(Number(localStorage.getItem(widthKey)) || defaultWidth),
  );
  const [history, setHistory] = useState(false);
  // Giữ nguyên luồng chat khi hội thoại nháp nhận ID sau tin nhắn đầu tiên.
  const [draft, setDraft] = useState<{ version: number; id?: string }>({
    version: 0,
  });
  const sessions = useInfiniteQuery({
    queryKey: ["agent", "conversations"],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => agentApi.conversations(pageParam),
    getNextPageParam: (page) => page.nextOffset ?? undefined,
  });
  const items = sessions.data?.pages.flatMap((page) => page.items) ?? [];
  const current = items.find((item) => item.id === conversationId);
  const title = conversationId
    ? (current?.title ?? "Hội thoại chưa đặt tên")
    : "Hội thoại mới";

  // Mở trước khi ô soạn tin nhận tiêu điểm trong effect của luồng chat.
  useLayoutEffect(() => {
    const dialog = panel.current;
    dialog?.showModal();
    return () => dialog?.close();
  }, []);

  /** Trượt panel ra ngoài, sau đó mới gỡ khỏi trang. */
  function dismiss() {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) close();
    else setClosing(true);
  }

  function resize(value: number) {
    const next = clampWidth(value);
    setWidth(next);
    localStorage.setItem(widthKey, String(next));
  }

  function stepBack() {
    if (history) closeHistory();
    else if (expanded) setExpanded(false);
    else dismiss();
  }

  function startNew() {
    setDraft(({ version }) => ({ version: version + 1 }));
    setHistory(false);
    select("");
  }

  function closeHistory() {
    setHistory(false);
    historyButton.current?.focus();
  }

  return (
    <dialog
      id="agent-panel"
      ref={panel}
      aria-label="Trợ lý CJO"
      data-closing={closing || undefined}
      style={{ "--agent-width": `${width}px` } as CSSProperties}
      onAnimationEnd={(event) => {
        if (closing && event.target === event.currentTarget) close();
      }}
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) dismiss();
      }}
      onKeyDown={(event) => {
        if (event.key !== "Escape" || event.nativeEvent.isComposing) return;
        event.preventDefault();
        stepBack();
      }}
      onCancel={(event) => {
        event.preventDefault();
        stepBack();
      }}
      onClose={(event) => {
        if (!event.currentTarget.open) close();
      }}
      className={`agent-panel fixed m-0 flex-col overflow-hidden bg-surface p-0 text-foreground shadow-xl open:flex ${
        expanded
          ? "inset-0 h-dvh max-h-none w-full max-w-none sm:inset-4 sm:h-[calc(100dvh-2rem)] sm:w-[calc(100%-2rem)] sm:rounded-panel sm:border sm:border-line"
          : "inset-y-0 right-0 left-auto h-dvh max-h-none w-full max-w-none border-l border-line sm:w-(--agent-width) sm:max-w-[calc(100vw-4rem)]"
      }`}
    >
      <div className="flex h-14 shrink-0 items-center gap-1 border-b border-line px-2">
        <h2 className="min-w-0 flex-1">
          <button
            type="button"
            ref={historyButton}
            className="flex h-9 max-w-full items-center gap-2 rounded-control px-2 font-semibold hover:bg-neutral-soft"
            aria-expanded={history}
            aria-controls="agent-history"
            title="Lịch sử hội thoại"
            onClick={() => setHistory((open) => !open)}
          >
            <Bot
              size={17}
              className="shrink-0 text-primary"
              aria-hidden="true"
            />
            <span className="truncate">{title}</span>
            <ChevronDown
              size={15}
              className={`shrink-0 text-muted transition-transform ${history ? "rotate-180" : ""}`}
              aria-hidden="true"
            />
          </button>
        </h2>
        <button
          type="button"
          className={iconButton}
          onClick={startNew}
          title="Hội thoại mới"
          aria-label="Hội thoại mới"
        >
          <SquarePen size={16} aria-hidden="true" />
        </button>
        <button
          type="button"
          className={`${iconButton} max-sm:hidden`}
          onClick={() => setExpanded((value) => !value)}
          title={expanded ? "Thu nhỏ" : "Mở rộng"}
          aria-label={expanded ? "Thu nhỏ" : "Mở rộng"}
        >
          {expanded ? (
            <Minimize2 size={16} aria-hidden="true" />
          ) : (
            <Maximize2 size={16} aria-hidden="true" />
          )}
        </button>
        <button
          type="button"
          className={iconButton}
          onClick={dismiss}
          title="Đóng trợ lý"
          aria-label="Đóng trợ lý"
        >
          <X size={17} aria-hidden="true" />
        </button>
      </div>
      {history && (
        <nav
          id="agent-history"
          aria-label="Lịch sử hội thoại"
          className="min-h-0 flex-1 overflow-y-auto"
        >
          <div className="mx-auto max-w-3xl space-y-1 p-2">
            {sessions.isPending && (
              <p role="status" className="p-3 text-sm text-muted">
                Đang tải hội thoại…
              </p>
            )}
            {sessions.isError && (
              <div
                role="alert"
                className="space-y-2 rounded-panel bg-danger-soft p-3 text-sm text-danger"
              >
                <p>{readJourneyProblem(sessions.error).message}</p>
                <button
                  type="button"
                  className={secondary}
                  onClick={() => void sessions.refetch()}
                >
                  <RotateCcw size={14} aria-hidden="true" /> Thử lại
                </button>
              </div>
            )}
            {sessions.isSuccess && items.length === 0 && (
              <p className="p-6 text-center text-sm text-muted">
                Chưa có hội thoại nào.
              </p>
            )}
            {items.map((item) => (
              <button
                key={item.id}
                type="button"
                aria-current={item.id === conversationId || undefined}
                className={`flex w-full items-center gap-2 rounded-control px-3 py-2 text-left text-sm ${item.id === conversationId ? "bg-primary-soft font-medium" : "hover:bg-neutral-soft"}`}
                onClick={() => {
                  select(item.id);
                  setHistory(false);
                }}
              >
                <MessageSquare
                  size={15}
                  className="shrink-0 text-muted"
                  aria-hidden="true"
                />
                <span className="min-w-0 flex-1 truncate">
                  {item.title ?? "Hội thoại chưa đặt tên"}
                </span>
                <time
                  dateTime={item.updatedAt}
                  className="shrink-0 text-xs font-normal text-muted"
                >
                  {activityTime(item.updatedAt)}
                </time>
              </button>
            ))}
            {sessions.hasNextPage && (
              <button
                type="button"
                className={`${secondary} w-full`}
                disabled={sessions.isFetchingNextPage}
                onClick={() => void sessions.fetchNextPage()}
              >
                {sessions.isFetchingNextPage ? "Đang tải…" : "Tải thêm"}
              </button>
            )}
          </div>
        </nav>
      )}
      {/* Giữ luồng chat trong DOM để không mất nội dung đang soạn khi xem lịch sử. */}
      <div className={history ? "hidden" : "flex min-h-0 flex-1 flex-col"}>
        <AgentConversation
          key={
            conversationId && conversationId !== draft.id
              ? conversationId
              : `draft-${draft.version}`
          }
          id={conversationId}
          journeyId={journeyId}
          proposalId={proposalId}
          onCreated={(id) => {
            setDraft(({ version }) => ({ version, id }));
            select(id);
          }}
          onNavigate={dismiss}
        />
      </div>
      {!expanded && (
        <div
          role="separator"
          aria-orientation="vertical"
          aria-label="Độ rộng trợ lý"
          aria-valuenow={width}
          aria-valuemin={minWidth}
          aria-valuemax={maxWidth()}
          tabIndex={0}
          title="Kéo để đổi độ rộng, bấm đúp để đặt lại"
          className="absolute inset-y-0 left-0 z-10 w-2 cursor-col-resize touch-none transition-colors hover:bg-primary/20 focus-visible:bg-primary/20 focus-visible:-outline-offset-2 active:bg-primary/40 max-sm:hidden"
          onPointerDown={(event) => {
            if (event.button !== 0) return;
            event.preventDefault();
            event.currentTarget.setPointerCapture(event.pointerId);
          }}
          onPointerMove={(event) => {
            if (event.currentTarget.hasPointerCapture(event.pointerId))
              resize(document.documentElement.clientWidth - event.clientX);
          }}
          onDoubleClick={() => resize(defaultWidth)}
          onKeyDown={(event) => {
            if (event.key === "ArrowLeft") resize(width + 24);
            else if (event.key === "ArrowRight") resize(width - 24);
            else if (event.key === "Home") resize(minWidth);
            else if (event.key === "End") resize(maxWidth());
            else return;
            event.preventDefault();
          }}
        />
      )}
    </dialog>
  );
}

function activityTime(value: string) {
  const date = new Date(value);
  const today = new Date().toDateString() === date.toDateString();
  return today
    ? date.toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" })
    : date.toLocaleDateString("vi-VN", { day: "2-digit", month: "2-digit" });
}
