"use client";

import {
  useEffect,
  useEffectEvent,
  useLayoutEffect,
  useRef,
  useState,
  type FormEvent,
} from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Bot,
  CircleAlert,
  FilePen,
  FilePlus2,
  GitCompareArrows,
  LoaderCircle,
  RotateCcw,
  Route,
} from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { toast } from "react-toastify";
import { applySchedule } from "@/components/journeys/useStarterSchedule";
import { useConfirm } from "@/components/ui/ConfirmDialog";
import { setProposalDraft, unsavedDrafts } from "@/lib/proposalDrafts";
import {
  agentApi,
  proposalPath,
  proposalStatusLabel,
  type AgentMessage,
  type AgentSubmission,
  type AgentTurn,
  type ProposalSummary,
} from "@/lib/api/agent";
import { readJourneyProblem } from "@/lib/api/journeys";
import { secondary } from "@/components/ui/styles";
import { AgentMarkdown } from "./AgentMarkdown";
import { CopyButton } from "./CopyButton";

// Backend tự báo lượt gián đoạn khi hết lease, đây là chốt chặn cuối.
const chatTimeout = 600_000;
const revealSpeed = 200; // ký tự mỗi giây
const revealLimit = 3000;
const errorMessages: Record<string, string> = {
  AGENT_MODEL_NOT_CONFIGURED: "Chưa cấu hình API key hoặc model cho trợ lý.",
  AGENT_MODEL_AUTH_FAILED: "API key của trợ lý không hợp lệ.",
  AGENT_MODEL_BALANCE_REQUIRED: "Tài khoản DeepSeek đã hết số dư.",
  AGENT_MODEL_RATE_LIMITED:
    "DeepSeek đang giới hạn lượt gọi. Đợi ít phút rồi thử lại.",
  AGENT_MODEL_UNAVAILABLE: "Không kết nối được DeepSeek. Thử lại sau ít phút.",
  AGENT_MODEL_TIMEOUT: "DeepSeek phản hồi quá lâu.",
  AGENT_MODEL_OUTPUT_LIMIT: "Câu trả lời quá dài. Hãy chia nhỏ yêu cầu.",
  AGENT_MODEL_ROUND_LIMIT:
    "Trợ lý chưa xong sau nhiều bước. Hãy thu hẹp yêu cầu.",
  AGENT_CONTEXT_LIMIT: "Tin nhắn vượt giới hạn xử lý. Hãy tạo hội thoại mới.",
  AGENT_TURN_INTERRUPTED: "Lượt xử lý bị gián đoạn.",
};
const suggestions = [
  "Tạo Journey nhắc lịch bảo dưỡng qua email",
  "Liệt kê các Segment và mẫu email đang có",
  "Tóm tắt kỳ chạy gần nhất của một Journey",
];
const statusStyle = {
  PENDING: "bg-warning-soft text-warning",
  APPLIED: "bg-success-soft text-success",
  REJECTED: "bg-neutral-soft text-neutral",
};
const turnKey = (id: string) => ["agent", id, "turn"] as const;
const messageKey = (id: string) => ["agent", id, "messages"] as const;
const proposalKey = (id: string) => ["agent", id, "proposals"] as const;

/** Luồng chat. Khi chưa có id, hội thoại được tạo cùng tin nhắn đầu tiên. */
export function AgentConversation({
  id,
  journeyId,
  proposalId,
  onCreated,
  onNavigate,
}: {
  id: string;
  journeyId?: string;
  proposalId?: string;
  onCreated: (id: string) => void;
  onNavigate: () => void;
}) {
  const client = useQueryClient();
  // Đóng khung chat để quay lại sửa thì giữ tin đang soạn.
  const composerKey = `agent.composer.${id}`;
  const saveBeforeSending = useSaveDrafts(id, () => {
    sessionStorage.setItem(composerKey, content);
    onNavigate();
  });
  const [saving, setSaving] = useState(false);
  const [content, setContent] = useState(
    () => sessionStorage.getItem(`agent.composer.${id}`) ?? "",
  );
  const [outgoing, setOutgoing] = useState<{ text: string; id?: string }>();
  const [expired, setExpired] = useState<string>();
  const [retryVersion, setRetryVersion] = useState(0);
  const [atBottom, setAtBottom] = useState(true);
  // Lượt đã theo dõi từ lúc đang xử lý, câu trả lời của nó được hiện dần.
  const [liveTurn, setLiveTurn] = useState<string>();
  const [revealed, setRevealed] = useState<string>();
  const pendingSubmission = useRef<AgentSubmission | null>(null);
  // Giữ hội thoại vừa tạo để lần gửi lại không tạo thêm hội thoại trống.
  const created = useRef("");
  const scroller = useRef<HTMLDivElement>(null);
  const thread = useRef<HTMLDivElement>(null);
  const composer = useRef<HTMLTextAreaElement>(null);
  const stick = useRef(true);
  const lastTop = useRef(0);

  const messages = useQuery({
    queryKey: messageKey(id),
    queryFn: ({ signal }) => agentApi.messages(id, signal),
    enabled: Boolean(id),
  });
  const proposals = useQuery({
    queryKey: proposalKey(id),
    queryFn: ({ signal }) => agentApi.proposals(id, signal),
    enabled: Boolean(id),
  });
  const latest = useQuery({
    queryKey: turnKey(id),
    queryFn: ({ signal }) => agentApi.latest(id, signal),
    enabled: Boolean(id),
    refetchInterval: ({ state }) =>
      state.data?.status === "PROCESSING" && state.data.requestId !== expired
        ? 1500
        : false,
    refetchIntervalInBackground: true,
  });
  const turn = latest.data;
  const requestId = turn?.requestId;
  const status = turn?.status;
  const timedOut = Boolean(
    requestId && expired === requestId && status === "PROCESSING",
  );

  /** Bám theo nội dung mới, trừ khi người đọc vừa cuộn lên mà sự kiện chưa kịp báo. */
  const followEnd = useEffectEvent(() => {
    const box = scroller.current;
    if (!box || !stick.current || box.scrollTop < lastTop.current) return;
    box.scrollTop = box.scrollHeight;
    lastTop.current = box.scrollTop;
  });

  if (status === "PROCESSING" && liveTurn !== requestId) setLiveTurn(requestId);

  function updateTurn(target: string, value: AgentTurn) {
    if (value.status === "PROCESSING")
      sessionStorage.removeItem(`agent.deadline.${value.requestId}`);
    setExpired(undefined);
    client.setQueryData(turnKey(target), value);
    void client.invalidateQueries({ queryKey: messageKey(target) });
    void client.invalidateQueries({ queryKey: ["agent", "conversations"] });
  }

  const submit = useMutation({
    mutationFn: async (data: AgentSubmission) => {
      const target =
        id ||
        created.current ||
        (await agentApi.create(conversationTitle(data.content))).id;
      created.current = target;
      await client.cancelQueries({ queryKey: turnKey(target) });
      return { target, turn: await agentApi.submit(target, data) };
    },
    onSuccess: ({ target, turn: value }, data) => {
      pendingSubmission.current = null;
      setOutgoing({ text: data.content, id: value.userMessageId });
      updateTurn(target, value);
      if (target !== id) onCreated(target);
    },
    onError: (_, data) => {
      setOutgoing(undefined);
      setContent((current) => current || data.content);
    },
  });
  const retry = useMutation({
    mutationFn: async (request: string) => {
      await client.cancelQueries({ queryKey: turnKey(id) });
      return agentApi.retry(id, request);
    },
    onSuccess: (value) => {
      updateTurn(id, value);
      setRetryVersion((version) => version + 1);
    },
  });

  useEffect(() => {
    if (window.matchMedia("(pointer: fine)").matches)
      composer.current?.focus({ preventScroll: true });
  }, []);

  useEffect(() => {
    if (!requestId) return;
    const key = `agent.deadline.${requestId}`;
    if (status === "COMPLETED" || status === "FAILED") {
      sessionStorage.removeItem(key);
      void client.invalidateQueries({ queryKey: messageKey(id) });
      void client.invalidateQueries({ queryKey: proposalKey(id) });
      // Trợ lý có thể vừa sửa đề xuất đang mở.
      void client.invalidateQueries({ queryKey: ["agent", "proposal"] });
      return;
    }
    if (status !== "PROCESSING") return;
    const deadline =
      Number(sessionStorage.getItem(key)) || Date.now() + chatTimeout;
    sessionStorage.setItem(key, String(deadline));
    const timer = window.setTimeout(
      () => setExpired(requestId),
      Math.max(0, deadline - Date.now()),
    );
    return () => window.clearTimeout(timer);
  }, [client, id, requestId, status, retryVersion]);

  const processing = status === "PROCESSING";
  const failed = status === "FAILED";
  const answer = turn?.assistantMessage;
  const visible: Pick<AgentMessage, "id" | "role" | "content" | "createdAt">[] =
    [...(messages.data ?? [])];
  // Danh sách tin có thể về trước trạng thái lượt. Chờ trạng thái để hiện dần từ đầu.
  const asked = visible.findIndex(({ id }) => id === turn?.userMessageId);
  if (processing && asked >= 0) visible.splice(asked + 1);
  const showOutgoing =
    outgoing && !visible.some((message) => message.id === outgoing.id);
  if (showOutgoing)
    visible.push({
      id: outgoing.id ?? "outgoing",
      role: "USER",
      content: outgoing.text,
      createdAt: "",
    });
  // Câu trả lời đi kèm trạng thái lượt, hiển thị ngay trong lúc tải lại danh sách.
  if (answer && !visible.some((message) => message.id === answer.id)) {
    const next = visible.findIndex(({ id }) => id === "outgoing");
    visible.splice(next < 0 ? visible.length : next, 0, answer);
  }
  const revealing =
    answer && liveTurn === requestId && revealed !== answer.id
      ? answer.id
      : undefined;
  const placed = placeProposals(visible, proposals.data ?? []);

  useEffect(() => {
    if (!thread.current) return;
    const observer = new ResizeObserver(() => followEnd());
    observer.observe(thread.current);
    return () => observer.disconnect();
  }, []);

  useLayoutEffect(() => {
    followEnd();
  }, [messages.data, proposals.data, status, outgoing, timedOut]);

  const busy = submit.isPending || retry.isPending || (processing && !timedOut);
  const blocked = busy || saving || processing || latest.isLoading;
  const error =
    submit.error ??
    retry.error ??
    messages.error ??
    latest.error ??
    proposals.error;
  const empty = !showOutgoing && !error && (!id || messages.data?.length === 0);

  /** Lưu các bản đang sửa trước khi trợ lý đọc đề xuất. */
  async function ensureSaved() {
    setSaving(true);
    try {
      return await saveBeforeSending();
    } finally {
      setSaving(false);
    }
  }

  async function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const text = content.trim();
    if (!text || blocked || !(await ensureSaved())) return;
    const pending = pendingSubmission.current;
    const data =
      pending?.content === text
        ? pending
        : {
            requestId: crypto.randomUUID(),
            content: text,
            pageContext:
              journeyId || proposalId ? { journeyId, proposalId } : undefined,
          };
    pendingSubmission.current = data;
    sessionStorage.removeItem(composerKey);
    stick.current = true;
    setRevealed(answer?.id);
    setContent("");
    setOutgoing({ text });
    submit.mutate(data);
  }

  function scrollToEnd() {
    const box = scroller.current;
    if (!box) return;
    stick.current = true;
    box.scrollTop = box.scrollHeight;
  }

  return (
    <>
      <div className="relative min-h-0 flex-1">
        <div
          ref={scroller}
          role="log"
          aria-label="Nội dung hội thoại"
          aria-busy={busy || Boolean(revealing)}
          tabIndex={0}
          className="h-full overflow-y-auto overscroll-contain"
          onScroll={(event) => {
            const box = event.currentTarget;
            const gap = box.scrollHeight - box.scrollTop - box.clientHeight;
            // Cuộn lên dù chỉ một chút cũng ngừng bám theo chữ đang hiện.
            const movedUp = box.scrollTop < lastTop.current;
            lastTop.current = box.scrollTop;
            stick.current = gap < 2 || (gap < 48 && !movedUp);
            setAtBottom(gap < 48);
          }}
        >
          <div
            ref={thread}
            className="mx-auto flex min-h-full w-full max-w-3xl flex-col gap-5 px-4 py-5"
          >
            {messages.isLoading && (
              <p role="status" className="text-sm text-muted">
                Đang tải tin nhắn…
              </p>
            )}
            {empty && (
              <Welcome
                pick={(text) => {
                  setContent(text);
                  composer.current?.focus();
                }}
              />
            )}
            {visible.map((message) =>
              message.role === "USER" ? (
                <UserMessage key={message.id} text={message.content} />
              ) : (
                <AssistantMessage
                  key={message.id}
                  text={message.content}
                  proposals={placed.byMessage.get(message.id)}
                  onNavigate={onNavigate}
                  reveal={message.id === revealing}
                  onRevealed={() => setRevealed(message.id)}
                />
              ),
            )}
            {placed.rest.length > 0 && (
              <ProposalList items={placed.rest} onNavigate={onNavigate} />
            )}
            {busy && (
              <p
                role="status"
                className="flex items-center gap-2 text-sm text-muted"
              >
                <LoaderCircle
                  size={15}
                  className="text-primary motion-safe:animate-spin"
                  aria-hidden="true"
                />
                <span className="motion-safe:animate-pulse">Đang xử lý…</span>
              </p>
            )}
            {(failed || timedOut) && !retry.isPending && !submit.isPending && (
              <Problem
                message={
                  timedOut
                    ? "Đã hết thời gian chờ phản hồi."
                    : (errorMessages[turn?.errorCode ?? ""] ??
                      "Trợ lý gặp lỗi khi xử lý tin nhắn này.")
                }
                code={failed ? turn?.errorCode : undefined}
                action="Thử lại lượt này"
                onAction={async () => {
                  if (requestId && (await ensureSaved()))
                    retry.mutate(requestId);
                }}
              />
            )}
            {error && (
              <Problem
                message={readJourneyProblem(error).message}
                action={submit.isError || retry.isError ? undefined : "Tải lại"}
                onAction={() => {
                  void messages.refetch();
                  void latest.refetch();
                  void proposals.refetch();
                }}
              />
            )}
          </div>
        </div>
        {!atBottom && (
          <button
            type="button"
            onClick={scrollToEnd}
            aria-label="Đến tin mới nhất"
            title="Đến tin mới nhất"
            className="absolute bottom-3 left-1/2 inline-flex size-8 -translate-x-1/2 items-center justify-center rounded-full border border-line bg-surface text-muted shadow-md hover:text-foreground"
          >
            <ArrowDown size={16} aria-hidden="true" />
          </button>
        )}
      </div>
      <form
        onSubmit={send}
        className="mx-auto w-full max-w-3xl shrink-0 px-3 pb-3"
      >
        <div className="rounded-panel border border-control bg-surface shadow-sm focus-within:border-primary focus-within:ring-2 focus-within:ring-primary/15">
          <textarea
            ref={composer}
            className="block field-sizing-content max-h-48 min-h-16 w-full resize-none bg-transparent px-3 pt-3 pb-1 text-sm leading-relaxed outline-none placeholder:text-muted"
            aria-label="Tin nhắn"
            rows={2}
            maxLength={8000}
            placeholder="Hỏi hoặc mô tả Journey bạn muốn tạo…"
            value={content}
            onChange={(event) => setContent(event.target.value)}
            onKeyDown={(event) => {
              if (
                event.key === "Enter" &&
                !event.shiftKey &&
                !event.nativeEvent.isComposing
              ) {
                event.preventDefault();
                event.currentTarget.form?.requestSubmit();
              }
            }}
          />
          <div className="flex items-center justify-between gap-2 p-2 pl-3">
            {journeyId ? (
              <span
                className="inline-flex min-w-0 items-center gap-1.5 rounded-full bg-neutral-soft px-2 py-0.5 text-xs text-neutral"
                title="Trợ lý biết bạn đang mở Journey này"
              >
                <Route size={12} className="shrink-0" aria-hidden="true" />
                <span className="truncate">Journey đang mở</span>
              </span>
            ) : (
              <span className="truncate text-xs text-muted">
                Shift + Enter để xuống dòng
              </span>
            )}
            <button
              type="submit"
              className="inline-flex size-8 shrink-0 items-center justify-center rounded-full bg-primary text-white hover:bg-primary-hover disabled:cursor-not-allowed disabled:bg-neutral-soft disabled:text-control"
              disabled={blocked || !content.trim()}
              aria-label="Gửi tin nhắn"
              title="Gửi tin nhắn"
            >
              <ArrowUp size={17} aria-hidden="true" />
            </button>
          </div>
        </div>
      </form>
    </>
  );
}

/** Hỏi người dùng rồi lưu các đề xuất đang sửa dở. Trả false khi chưa nên gửi. */
function useSaveDrafts(conversationId: string, onNavigate: () => void) {
  const client = useQueryClient();
  const confirm = useConfirm();
  const router = useRouter();

  return async () => {
    const drafts = unsavedDrafts(conversationId);
    if (!drafts.length) return true;
    const names = drafts.map((draft) => `“${draft.name}”`).join(", ");
    if (
      !(await confirm({
        status: "alert",
        title: "Lưu đề xuất trước khi gửi?",
        message: `${names} còn thay đổi chưa lưu. Trợ lý chỉ đọc được bản đã lưu.`,
        confirmLabel: "Lưu rồi gửi",
        cancelLabel: "Quay lại sửa",
      }))
    ) {
      open(drafts[0].proposalId);
      return false;
    }
    for (const draft of drafts) {
      try {
        const { graph } = await applySchedule(draft.graph, draft.schedule);
        if (!graph) {
          toast.error(`Lịch của “${draft.name}” còn lỗi nên chưa gửi tin.`);
          open(draft.proposalId);
          return false;
        }
        await agentApi.update(draft.proposalId, {
          revision: draft.revision,
          graph,
        });
      } catch (error) {
        const problem = readJourneyProblem(error);
        // Đề xuất đã đóng ở nơi khác thì không còn gì để lưu.
        if (problem.code !== "PROPOSAL_NOT_PENDING") {
          toast.error(`Chưa lưu được “${draft.name}”: ${problem.message}`);
          open(draft.proposalId);
          return false;
        }
      }
      await client.invalidateQueries({ queryKey: ["agent", "proposal"] });
      setProposalDraft(draft.proposalId, undefined);
    }
    return true;
  };

  function open(proposalId: string) {
    router.push(proposalPath(proposalId));
    onNavigate();
  }
}

function Welcome({ pick }: { pick: (text: string) => void }) {
  return (
    <div className="my-auto space-y-4">
      <div className="space-y-2">
        <Bot size={28} className="text-primary" aria-hidden="true" />
        <h3 className="text-lg font-semibold">Bạn muốn làm gì hôm nay?</h3>
        <p className="text-sm leading-relaxed text-muted">
          Trợ lý tra cứu dữ liệu, soạn đề xuất Journey và theo dõi kỳ chạy. Bạn
          luôn là người áp dụng và phát hành.
        </p>
      </div>
      <ul className="divide-y divide-line border-y border-line">
        {suggestions.map((text) => (
          <li key={text}>
            <button
              type="button"
              onClick={() => pick(text)}
              className="w-full px-1 py-2.5 text-left text-sm hover:text-primary"
            >
              {text}
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

function UserMessage({ text }: { text: string }) {
  return (
    <div className="ml-auto max-w-[85%] rounded-panel bg-neutral-soft px-3 py-2 text-sm leading-relaxed whitespace-pre-wrap wrap-anywhere">
      <span className="sr-only">Bạn: </span>
      {text}
    </div>
  );
}

function AssistantMessage({
  text,
  proposals,
  reveal,
  onRevealed,
  onNavigate,
}: {
  text: string;
  proposals?: ProposalSummary[];
  reveal: boolean;
  onRevealed: () => void;
  onNavigate: () => void;
}) {
  const progress = useReveal(text, reveal, onRevealed);
  return (
    <div
      className="group min-w-0 space-y-3"
      onClick={reveal ? onRevealed : undefined}
      title={reveal ? "Bấm để hiện hết" : undefined}
    >
      <span className="sr-only">Trợ lý: </span>
      <AgentMarkdown text={text} progress={progress} onNavigate={onNavigate} />
      {!reveal && (
        <>
          {proposals && (
            <ProposalList items={proposals} onNavigate={onNavigate} />
          )}
          <div className="-mt-2 -ml-2 opacity-60 group-hover:opacity-100 focus-within:opacity-100">
            <CopyButton text={text} label="Sao chép câu trả lời" />
          </div>
        </>
      )}
    </div>
  );
}

/** Tính phần nội dung cần hiện. Câu dài tự tăng tốc để xong trong giới hạn. */
function useReveal(text: string, active: boolean, onDone: () => void) {
  const [progress, setProgress] = useState(0);
  const finish = useEffectEvent(onDone);

  useLayoutEffect(() => {
    if (!active) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      finish();
      return;
    }
    const duration = Math.min(revealLimit, (text.length / revealSpeed) * 1000);
    const start = performance.now();
    let last = 0;
    let frame = requestAnimationFrame(function step(now) {
      const elapsed = now - start;
      if (elapsed >= duration) {
        finish();
        return;
      }
      // Khoảng 30 nhịp mỗi giây đủ mượt và giảm số lần dựng lại Markdown.
      if (elapsed - last >= 32) {
        last = elapsed;
        setProgress(elapsed / duration);
      }
      frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [active, text]);

  return active ? progress : 1;
}

function ProposalList({
  items,
  onNavigate,
}: {
  items: ProposalSummary[];
  onNavigate: () => void;
}) {
  return (
    <div className="space-y-2">
      {items.map((item) => {
        const Icon = item.kind === "CREATE" ? FilePlus2 : FilePen;
        return (
          <article
            key={item.id}
            className="overflow-hidden rounded-panel border border-line bg-surface text-sm"
          >
            <div className="flex items-start gap-3 p-3">
              <Icon
                size={17}
                className="mt-0.5 shrink-0 text-primary"
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="font-semibold wrap-anywhere">
                  {item.name || "Đề xuất Journey"}
                </p>
                <p className="mt-0.5 text-xs text-muted wrap-anywhere">
                  {item.kind === "CREATE" ? "Tạo mới" : "Chỉnh sửa"} ·{" "}
                  {item.campaignName}
                </p>
                {item.warningCount > 0 && (
                  <p className="mt-1 flex items-center gap-1.5 text-xs text-warning">
                    <AlertTriangle size={12} aria-hidden="true" />
                    {item.warningCount} cảnh báo cần xem
                  </p>
                )}
              </div>
              <span
                className={`shrink-0 rounded-full px-2 py-0.5 text-xs font-medium ${statusStyle[item.status]}`}
              >
                {proposalStatusLabel[item.status]}
              </span>
            </div>
            <div className="flex divide-x divide-line border-t border-line font-medium">
              <Link
                className="flex flex-1 items-center justify-center gap-2 py-2 text-primary hover:bg-primary-soft"
                href={proposalPath(item.id)}
                onClick={onNavigate}
              >
                <Route size={15} aria-hidden="true" /> Xem đề xuất
              </Link>
              {/* Journey mới chưa có bản gốc để so sánh. */}
              {item.kind === "UPDATE" && (
                <Link
                  className="flex flex-1 items-center justify-center gap-2 py-2 hover:bg-surface-subtle"
                  href={`${proposalPath(item.id)}/compare`}
                  onClick={onNavigate}
                >
                  <GitCompareArrows size={15} aria-hidden="true" /> So sánh
                </Link>
              )}
            </div>
          </article>
        );
      })}
    </div>
  );
}

function Problem({
  message,
  code,
  action,
  onAction,
}: {
  message: string;
  code?: string | null;
  action?: string;
  onAction: () => void;
}) {
  return (
    <div
      role="alert"
      className="flex items-start gap-2 rounded-panel bg-danger-soft p-3 text-sm text-danger"
    >
      <CircleAlert size={16} className="mt-0.5 shrink-0" aria-hidden="true" />
      <div className="min-w-0 space-y-2">
        <p className="wrap-anywhere">{message}</p>
        {code && <p className="font-mono text-xs wrap-anywhere">{code}</p>}
        {action && (
          <button type="button" className={secondary} onClick={onAction}>
            <RotateCcw size={14} aria-hidden="true" /> {action}
          </button>
        )}
      </div>
    </div>
  );
}

function conversationTitle(text: string) {
  const line = text.replace(/\s+/g, " ").trim();
  return line.length > 80 ? `${line.slice(0, 79).trimEnd()}…` : line;
}

/** Gắn đề xuất vào câu trả lời đầu tiên xuất hiện sau khi đề xuất được lưu. */
function placeProposals(
  messages: Pick<AgentMessage, "id" | "role" | "createdAt">[],
  proposals: ProposalSummary[],
) {
  const answers = messages.filter((message) => message.role === "ASSISTANT");
  const byMessage = new Map<string, ProposalSummary[]>();
  const rest: ProposalSummary[] = [];
  for (const proposal of [...proposals].reverse()) {
    const at = Date.parse(proposal.createdAt);
    const owner = answers.find(
      (message) => Date.parse(message.createdAt) >= at,
    );
    if (!owner) rest.push(proposal);
    else
      byMessage.set(owner.id, [...(byMessage.get(owner.id) ?? []), proposal]);
  }
  return { byMessage, rest };
}
