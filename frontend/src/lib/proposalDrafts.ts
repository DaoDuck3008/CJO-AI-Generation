import { useSyncExternalStore } from "react";
import type { JourneyScheduleValue } from "@/components/journeys/JourneyScheduleFields";
import { scheduleOf } from "@/components/journeys/useStarterSchedule";
import type { JourneyGraph } from "@/lib/api/journeyGraph";

/** Đề xuất đang sửa nhưng chưa lưu. Chỉ nằm trên trình duyệt của người dùng. */
export type ProposalDraft = {
  proposalId: string;
  conversationId?: string;
  name: string;
  /** Phiên bản đề xuất lúc bắt đầu sửa. */
  revision: number;
  graph: JourneyGraph;
  schedule: JourneyScheduleValue;
  /** Sơ đồ đã lưu lúc bắt đầu sửa, dạng chuỗi để so sánh. */
  saved: string;
};

export function isDraftDirty(draft: ProposalDraft) {
  return (
    JSON.stringify(draft.graph) !== draft.saved ||
    JSON.stringify(draft.schedule) !== JSON.stringify(scheduleOf(draft.graph))
  );
}

const storageKey = "agent.proposalDrafts";
const empty: Record<string, ProposalDraft> = {};
const listeners = new Set<() => void>();
let drafts: Record<string, ProposalDraft> | undefined;

function warn(event: BeforeUnloadEvent) {
  event.preventDefault();
}

/** Đóng tab sẽ mất sessionStorage nên nhắc người dùng khi còn bản đang sửa. */
function guard() {
  if (Object.keys(read()).length) window.addEventListener("beforeunload", warn);
  else window.removeEventListener("beforeunload", warn);
}

function read() {
  if (!drafts) {
    try {
      drafts = JSON.parse(sessionStorage.getItem(storageKey) ?? "{}");
    } catch {
      drafts = {};
    }
    guard();
  }
  return drafts!;
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** Các đề xuất của hội thoại còn thay đổi chưa lưu. */
export function unsavedDrafts(conversationId: string) {
  return Object.values(read()).filter(
    (draft) => draft.conversationId === conversationId && isDraftDirty(draft),
  );
}

export function setProposalDraft(
  proposalId: string,
  draft: ProposalDraft | undefined,
) {
  const next = { ...read() };
  if (draft) next[proposalId] = draft;
  else delete next[proposalId];
  drafts = next;
  try {
    sessionStorage.setItem(storageKey, JSON.stringify(next));
  } catch {
    // Bộ nhớ phiên đầy hoặc bị chặn thì bản sửa vẫn còn tới khi tải lại trang.
  }
  guard();
  listeners.forEach((listener) => listener());
}

export function useProposalDraft(proposalId: string) {
  return useSyncExternalStore(
    subscribe,
    () => read()[proposalId],
    () => empty[proposalId],
  );
}
