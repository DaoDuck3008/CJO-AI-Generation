"use client";

import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type ReactNode,
  type Ref,
  type RefObject,
} from "react";
import {
  AlertTriangle,
  CalendarClock,
  CircleAlert,
  Globe,
  Layers3,
  Megaphone,
  Workflow,
  type LucideIcon,
} from "lucide-react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import type { CanvasInsets } from "@/components/journeys/JourneyCanvas";
import { panel, squareButton } from "@/components/ui/styles";
import type { GraphIssue, JourneyGraph } from "@/lib/api/journeyGraph";
import { campaignsApi } from "@/lib/api/journeys";
import { segmentsApi } from "@/lib/api/segments";
import { describeSchedule } from "@/lib/journeyDiff";
import { getOutputPorts } from "@/lib/journeyGraph";

/** Màu thanh nổi cho biết đang xem đề xuất AI, bản nháp hay cấu hình đã phát hành. */
const tones = {
  ai: { bar: "border-ai/40 bg-ai-soft", tag: "bg-ai", line: "border-ai/20" },
  draft: {
    bar: "border-primary/40 bg-primary-soft",
    tag: "bg-primary",
    line: "border-primary/20",
  },
  published: {
    bar: "border-success/40 bg-success-soft",
    tag: "bg-success",
    line: "border-success/20",
  },
};

/** Khung trang sơ đồ: canvas phủ kín, thanh thông tin và bảng phụ nổi phía trên. */
export function JourneyWorkspace({
  canvas,
  bar,
  sidebar,
  sidebarLabel,
}: {
  canvas: (insets: CanvasInsets) => ReactNode;
  bar: ReactNode;
  sidebar?: ReactNode;
  sidebarLabel?: string;
}) {
  const overlay = useOverlayInsets();
  return (
    <div className="relative min-h-[32rem] flex-1 overflow-hidden">
      {canvas(overlay.insets)}
      {/* Lớp nổi không chặn thao tác kéo sơ đồ ở các khoảng trống. */}
      <div
        ref={overlay.container}
        className="pointer-events-none absolute inset-0 flex flex-col gap-3 p-3"
      >
        <div
          ref={overlay.header}
          className="pointer-events-auto relative z-10 shrink-0"
        >
          {bar}
        </div>
        {sidebar && (
          <div className="flex min-h-0 flex-1 items-end justify-end lg:items-start">
            <aside
              id="workspace-sidebar"
              ref={overlay.sidebar}
              aria-label={sidebarLabel}
              className={`${panel} pointer-events-auto max-h-[45%] w-full space-y-5 overflow-y-auto overscroll-contain p-4 text-sm shadow-md lg:max-h-full lg:w-[340px]`}
            >
              {sidebar}
            </aside>
          </div>
        )}
      </div>
    </div>
  );
}

export function WorkspaceBar({
  tone,
  tag,
  icon: Icon,
  title,
  badges,
  actions,
  pills,
  aside,
  children,
}: {
  tone: keyof typeof tones;
  tag: string;
  icon: LucideIcon;
  title: string;
  badges?: ReactNode;
  actions?: ReactNode;
  pills?: ReactNode;
  aside?: ReactNode;
  /** Các dải thông báo bên dưới. */
  children?: ReactNode;
}) {
  const style = tones[tone];
  return (
    <header className={`rounded-panel border shadow-md ${style.bar}`}>
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2.5">
        <div className="mr-auto flex min-w-0 flex-wrap items-center gap-2">
          <span
            className={`inline-flex h-7 shrink-0 items-center gap-1.5 rounded-control px-2 text-xs font-semibold text-white ${style.tag}`}
          >
            <Icon size={15} aria-hidden="true" />
            {tag}
          </span>
          <h1 className="min-w-0 text-base font-semibold wrap-anywhere">
            {title}
          </h1>
          {badges}
        </div>
        <div className="flex flex-wrap items-center gap-2">{actions}</div>
      </div>
      <div
        className={`flex flex-wrap items-center gap-1.5 border-t px-4 py-2 ${style.line}`}
      >
        {pills}
        {aside && (
          <div className="ml-auto flex flex-wrap items-center gap-3 text-xs">
            {aside}
          </div>
        )}
      </div>
      {children}
    </header>
  );
}

export function StatusBadge({
  icon: Icon,
  color,
  children,
}: {
  icon: LucideIcon;
  color: string;
  children: ReactNode;
}) {
  return (
    <span
      className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${color}`}
    >
      <Icon size={13} aria-hidden="true" />
      {children}
    </span>
  );
}

/** Thông tin ngắn có icon. Phần giải thích nằm trong nhãn khi rê chuột. */
export function MetaPill({
  icon: Icon,
  label,
  href,
  children,
}: {
  icon: LucideIcon;
  label: string;
  href?: string;
  children: ReactNode;
}) {
  const style =
    "inline-flex min-h-6 max-w-72 items-center gap-1.5 rounded-full border border-line bg-surface px-2.5 text-xs text-foreground";
  const content = (
    <>
      <Icon size={13} className="shrink-0 text-muted" aria-hidden="true" />
      <span className="sr-only">{label}: </span>
      <span className="truncate">{children}</span>
    </>
  );
  return href ? (
    <Link
      href={href}
      title={label}
      className={`${style} hover:border-primary hover:text-primary`}
    >
      {content}
    </Link>
  ) : (
    <span title={label} className={style}>
      {content}
    </span>
  );
}

/** Bộ pill dùng chung ở trang đề xuất AI và các trang Journey. */
export function JourneyPills({
  graph,
  campaignId,
}: {
  graph: JourneyGraph;
  campaignId: string;
}) {
  const campaign = useQuery({
    queryKey: ["campaign", campaignId],
    queryFn: () => campaignsApi.get(campaignId),
  });
  const segments = useQuery({
    queryKey: ["segments"],
    queryFn: segmentsApi.list,
  });
  const names = graph.segmentIds.map(
    (id) =>
      segments.data?.find((segment) => segment.id === id)?.name ??
      `Segment ${id}`,
  );
  const schedule = describeSchedule(graph);
  return (
    <>
      <MetaPill
        icon={Megaphone}
        label="Campaign"
        href={`/campaigns/${campaignId}`}
      >
        {campaign.data?.name ?? "Campaign"}
      </MetaPill>
      {names.length === 0 && (
        <MetaPill icon={Layers3} label="Segment">
          Chưa chọn
        </MetaPill>
      )}
      {names.slice(0, 2).map((name, index) => (
        <MetaPill
          key={graph.segmentIds[index]}
          icon={Layers3}
          label="Segment"
          href={`/segments/${graph.segmentIds[index]}`}
        >
          {name}
        </MetaPill>
      ))}
      {names.length > 2 && (
        <MetaPill icon={Layers3} label={names.slice(2).join(", ")}>
          +{names.length - 2}
        </MetaPill>
      )}
      <MetaPill
        icon={CalendarClock}
        label={schedule.length > 1 ? schedule.join("\n") : "Lịch chạy"}
      >
        {schedule[0] ?? "Chưa có lịch"}
        {schedule.length > 1 && ` +${schedule.length - 1}`}
      </MetaPill>
      <MetaPill icon={Globe} label="Múi giờ">
        {graph.timeZone}
      </MetaPill>
      <MetaPill icon={Workflow} label="Số bước">
        {graph.nodes.length} bước
      </MetaPill>
    </>
  );
}

/** Nhãn nằm ở top layer nên không bị vùng cuộn chứa nút cắt mất hoặc sinh thêm thanh cuộn. */
function IconHint({
  anchor,
  label,
  onClose,
}: {
  anchor: RefObject<HTMLSpanElement | null>;
  label: string;
  onClose: () => void;
}) {
  const hint = useRef<HTMLSpanElement>(null);

  useLayoutEffect(() => {
    const element = hint.current;
    if (!element || !anchor.current) return;
    element.showPopover();
    const gap = 6;
    const button = anchor.current.getBoundingClientRect();
    const { width, height } = element.getBoundingClientRect();
    const below = button.bottom + gap;
    const fits = below + height <= window.innerHeight;
    element.style.top = `${fits ? below : button.top - gap - height}px`;
    element.style.left = `${Math.max(gap, button.right - width)}px`;
  }, [anchor, label]);

  // Nhãn đặt theo màn hình nên đóng khi trang hoặc bảng cuộn.
  useEffect(() => {
    window.addEventListener("scroll", onClose, true);
    return () => window.removeEventListener("scroll", onClose, true);
  }, [onClose]);

  return (
    <span
      ref={hint}
      popover="manual"
      aria-hidden="true"
      className="pointer-events-none fixed inset-auto m-0 w-max max-w-56 rounded-control bg-foreground px-2 py-1 text-xs text-white"
    >
      {label}
    </span>
  );
}

/** Nút chỉ có icon, nhãn hiện khi rê chuột hoặc focus bằng bàn phím. */
export function IconAction({
  icon: Icon,
  label,
  href,
  onClick,
  disabled,
  spinning = false,
  dot = false,
  color = "",
  ref,
}: {
  icon: LucideIcon;
  label: string;
  href?: string;
  onClick?: () => void;
  disabled?: boolean;
  spinning?: boolean;
  /** Chấm báo có việc cần làm. */
  dot?: boolean;
  /** Màu icon cho thao tác có ngữ nghĩa như tạm dừng hoặc dừng. */
  color?: string;
  ref?: Ref<HTMLButtonElement>;
}) {
  const style = squareButton;
  const anchor = useRef<HTMLSpanElement>(null);
  const [hinted, setHinted] = useState(false);
  const closeHint = useCallback(() => setHinted(false), []);
  const content = (
    <>
      <Icon
        size={16}
        aria-hidden="true"
        className={`${color} ${spinning ? "motion-safe:animate-spin" : ""}`}
      />
      {dot && (
        <span className="absolute -top-1 -right-1 size-2.5 rounded-full border-2 border-surface bg-warning" />
      )}
    </>
  );
  return (
    <span
      ref={anchor}
      className="relative inline-flex"
      onPointerEnter={(event) => {
        if (event.pointerType !== "touch") setHinted(true);
      }}
      onPointerLeave={closeHint}
      onFocus={(event) => {
        if (event.target.matches(":focus-visible")) setHinted(true);
      }}
      onBlur={closeHint}
      onClick={closeHint}
    >
      {href ? (
        <Link href={href} aria-label={label} className={style}>
          {content}
        </Link>
      ) : (
        <button
          ref={ref}
          type="button"
          aria-label={label}
          className={style}
          disabled={disabled}
          onClick={onClick}
        >
          {content}
        </button>
      )}
      {hinted && <IconHint anchor={anchor} label={label} onClose={closeHint} />}
    </span>
  );
}

export function WorkspaceBanner({
  tone,
  children,
}: {
  tone: "warning" | "danger" | "neutral";
  children: ReactNode;
}) {
  const color = {
    warning: "bg-warning-soft text-warning",
    danger: "bg-danger-soft text-danger",
    neutral: "border-t border-line text-muted",
  }[tone];
  return (
    <div
      role={tone === "neutral" ? undefined : "alert"}
      className={`flex items-start gap-2 px-4 py-2 text-sm last:rounded-b-panel ${color}`}
    >
      <CircleAlert size={15} className="mt-0.5 shrink-0" aria-hidden="true" />
      <div className="min-w-0 flex-1 wrap-anywhere">{children}</div>
    </div>
  );
}

/** Danh sách lỗi sơ đồ, bấm vào để tới bước liên quan. */
export function IssueList({
  issues,
  graph,
  show,
}: {
  issues: GraphIssue[];
  graph: JourneyGraph;
  show: (nodeId: string) => void;
}) {
  return (
    <section className="space-y-1.5">
      <h2 className="font-semibold">Cần hoàn thiện trước khi phát hành</h2>
      <ul className="-mx-2 space-y-0.5">
        {issues.map((issue, index) => {
          const node = graph.nodes.find(({ id }) => id === issue.nodeId);
          const branch =
            node &&
            getOutputPorts(node).find(
              (port) => port.branchKey === issue.branchKey,
            )?.label;
          return (
            <li key={index}>
              <button
                type="button"
                disabled={!node}
                onClick={() => node && show(node.id)}
                className="flex w-full items-start gap-2 rounded-control px-2 py-1.5 text-left enabled:hover:bg-surface-subtle"
              >
                <AlertTriangle
                  size={15}
                  aria-hidden="true"
                  className={`mt-0.5 shrink-0 ${issue.severity === "ERROR" ? "text-danger" : "text-warning"}`}
                />
                <span className="min-w-0 wrap-anywhere">
                  {node && (
                    <span className="block font-medium">
                      {[node.label, branch].filter(Boolean).join(", ")}
                    </span>
                  )}
                  {issue.message}
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

/** Đo phần các khối nổi che để sơ đồ canh vào vùng còn trống. */
function useOverlayInsets() {
  const [container, setContainer] = useState<HTMLElement | null>(null);
  const [header, setHeader] = useState<HTMLElement | null>(null);
  const [sidebar, setSidebar] = useState<HTMLElement | null>(null);
  const [insets, setInsets] = useState<CanvasInsets>({
    top: 140,
    right: 24,
    bottom: 24,
  });
  const last = useRef("");

  useLayoutEffect(() => {
    if (!container || !header) return;
    const measure = () => {
      const wide = window.matchMedia("(min-width: 64rem)").matches;
      const next = {
        top: header.offsetHeight + 40,
        right: sidebar && wide ? sidebar.offsetWidth + 40 : 24,
        bottom: sidebar && !wide ? sidebar.offsetHeight + 28 : 24,
      };
      const key = Object.values(next).join();
      if (key === last.current) return;
      last.current = key;
      setInsets(next);
    };
    measure();
    const observer = new ResizeObserver(measure);
    for (const element of [container, header, sidebar])
      if (element) observer.observe(element);
    return () => observer.disconnect();
  }, [container, header, sidebar]);

  return {
    insets,
    container: setContainer,
    header: setHeader,
    sidebar: setSidebar,
  };
}
