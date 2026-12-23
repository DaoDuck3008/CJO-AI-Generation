"use client";

import {
  Activity,
  AlertCircle,
  CalendarClock,
  CheckCircle2,
  Eye,
  Filter,
  History,
  LoaderCircle,
  Play,
  RefreshCw,
  Route,
  User,
  UserCheck,
  Users,
  UserX,
  X,
} from "lucide-react";
import { useMemo, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { JourneyEnrollmentDrawer } from "@/components/journeys/JourneyEnrollmentDrawer";
import {
  IconAction,
  MetaPill,
  WorkspaceBanner,
  WorkspaceBar,
} from "@/components/journeys/JourneyWorkspace";
import {
  RunProgress,
  RuntimeBadge,
} from "@/components/journeys/runtimeDisplay";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { journeysApi, readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  reasonDetail,
  runtimeLabel,
  runtimeMinute,
  runtimeTime,
  type Enrollment,
  type Page,
  type Run,
  type RunDetail,
  type RunGraph,
  type RuntimeState,
} from "@/lib/api/journeyRuntime";

const canvasInsets = { top: 24, right: 24, bottom: 24 };
const personStates = ["ACTIVE", "COMPLETED", "FAILED", "STOPPED"];

export function JourneyRunDetail({ id, runId }: { id: string; runId: string }) {
  const [filters, setFilters] = useState({
    node: "",
    state: "",
    search: "",
    offset: 0,
  });
  const { node, state, search, offset } = filters;
  const [selected, setSelected] = useState("");
  const url = journeyRuntimePath(id);
  const base = `${url}/runs/${runId}` as const;
  const journey = useQuery({
    queryKey: ["journey", id],
    queryFn: () => journeysApi.get(id),
  });
  const stats = useQuery({
    queryKey: ["journey-run-detail", id, runId],
    queryFn: () => apiRequest<RunDetail>(base),
    refetchInterval: 3000,
  });
  const graph = useQuery({
    queryKey: ["journey-run-graph", id, runId],
    queryFn: () => apiRequest<RunGraph>(`${base}/graph`),
  });
  const runtime = useQuery({
    queryKey: ["journey-runtime", id],
    queryFn: () => apiRequest<RuntimeState>(`${url}/runtime`),
    refetchInterval: 3000,
  });
  const params = new URLSearchParams({ state, search, offset: String(offset) });
  if (node) params.set("node", node);
  const people = useQuery({
    queryKey: ["journey-run-enrollments", id, runId, filters],
    queryFn: () =>
      apiRequest<Page<Enrollment>>(`${base}/enrollments?${params}`),
    refetchInterval: 3000,
  });
  const canvasGraph = useMemo(
    () => graph.data && { ...graph.data, ...graph.data.metadata },
    [graph.data],
  );
  const metrics = useMemo(
    () =>
      Object.fromEntries(
        (graph.data?.nodes ?? []).map((item) => [
          item.id,
          stats.data?.nodes.find((metric) => metric.nodeId === item.id) ?? {
            active: 0,
            completed: 0,
            failed: 0,
          },
        ]),
      ),
    [graph.data, stats.data],
  );
  const labels = Object.fromEntries(
    graph.data?.nodes.map((item) => [item.id, item.label || item.type]) ?? [],
  );
  const run = stats.data?.run;
  const nextOffset = people.data?.nextOffset;
  const error = stats.error ?? graph.error;

  /** Đổi bộ lọc luôn đưa bảng khách về trang đầu. */
  function filter(next: Partial<typeof filters>) {
    setFilters((current) => ({ ...current, offset: 0, ...next }));
  }

  return (
    <div className="space-y-4">
      <WorkspaceBar
        tone="published"
        tag={run ? `Kỳ ${runtimeMinute(run.scheduledAt)}` : "Kỳ chạy"}
        icon={CalendarClock}
        title={journey.data?.name ?? "Journey"}
        badges={run && <RuntimeBadge state={run.state} onBar />}
        actions={
          <>
            <IconAction
              icon={RefreshCw}
              label="Làm mới"
              spinning={stats.isRefetching}
              onClick={() => {
                void stats.refetch();
                void people.refetch();
              }}
            />
            <IconAction
              icon={History}
              label="Lịch sử kỳ chạy"
              href={`/journeys/${id}/runs`}
            />
            <IconAction
              icon={Eye}
              label="Cấu hình đã phát hành"
              href={`/journeys/${id}/published`}
            />
          </>
        }
        pills={
          run && (
            <>
              {run.startedAt && (
                <MetaPill icon={Play} label="Bắt đầu lúc">
                  {runtimeMinute(run.startedAt)}
                </MetaPill>
              )}
              <MetaPill icon={Users} label="Hồ sơ khớp Segment">
                {run.matched} khớp
              </MetaPill>
              {run.skipped > 0 && (
                <MetaPill icon={UserX} label="Bỏ qua vì còn ở kỳ trước">
                  {run.skipped} bỏ qua
                </MetaPill>
              )}
              {run.reason && (
                <MetaPill icon={AlertCircle} label="Ghi chú">
                  {runtimeLabel(run.reason)}
                </MetaPill>
              )}
            </>
          )
        }
      >
        <Warnings queue={stats.data?.queue} />
      </WorkspaceBar>

      {error && (
        <div className="space-y-2">
          <Notice>{readJourneyProblem(error).message}</Notice>
          <button
            type="button"
            className={secondary}
            onClick={() => {
              void stats.refetch();
              void graph.refetch();
            }}
          >
            <RefreshCw size={14} aria-hidden="true" /> Thử lại
          </button>
        </div>
      )}
      {stats.isPending && <Loading>Đang tải kỳ chạy…</Loading>}

      {run && (
        <Results
          run={run}
          state={state}
          pick={(next) => filter({ state: next === state ? "" : next })}
        />
      )}

      {canvasGraph && (
        <section aria-label="Sơ đồ của kỳ" className={panel}>
          <p className="flex items-center gap-2 border-b border-line px-4 py-2.5 text-xs text-muted">
            <Route size={14} aria-hidden="true" />
            Bấm vào một bước để lọc khách hiện ở bước đó
          </p>
          <div className="relative h-80 overflow-hidden rounded-b-panel">
            <JourneyCanvas
              readOnly
              inspectReadOnly
              insets={canvasInsets}
              highlighted={node}
              onInspect={(next) => {
                filter({ node: next === node ? "" : next });
                return true;
              }}
              graph={canvasGraph}
              runtimeMetrics={metrics}
            />
          </div>
        </section>
      )}

      <section aria-label="Khách trong kỳ" className={panel}>
        <div className="flex flex-wrap items-center gap-3 border-b border-line p-4 text-sm">
          <h2 className="mr-auto flex items-center gap-2 text-base font-semibold">
            <Users size={17} className="text-primary" aria-hidden="true" />
            Khách trong kỳ
          </h2>
          <SearchField
            ariaLabel="Tìm theo mã hồ sơ"
            placeholder="Mã hồ sơ"
            className="w-52"
            value={search}
            onChange={(value) => filter({ search: value })}
          />
          <Filter size={15} className="text-muted" aria-hidden="true" />
          <select
            aria-label="Lọc theo bước"
            className={`${input} max-w-48`}
            value={node}
            onChange={(event) => filter({ node: event.target.value })}
          >
            <option value="">Mọi bước</option>
            {graph.data?.nodes.map((item) => (
              <option key={item.id} value={item.id}>
                {labels[item.id]}
              </option>
            ))}
          </select>
          <select
            aria-label="Lọc trạng thái khách"
            className={`${input} max-w-44`}
            value={state}
            onChange={(event) => filter({ state: event.target.value })}
          >
            <option value="">Mọi trạng thái</option>
            {personStates.map((item) => (
              <option key={item} value={item}>
                {runtimeLabel(item)}
              </option>
            ))}
          </select>
          {(node || state || search) && (
            <IconAction
              icon={X}
              label="Bỏ bộ lọc"
              onClick={() => filter({ node: "", state: "", search: "" })}
            />
          )}
        </div>

        {people.isPending ? (
          <Loading>Đang tải khách…</Loading>
        ) : people.error ? (
          <div className="space-y-2 p-4">
            <Notice>{readJourneyProblem(people.error).message}</Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => void people.refetch()}
            >
              <RefreshCw size={14} aria-hidden="true" /> Thử lại
            </button>
          </div>
        ) : people.data?.items.length === 0 ? (
          <p className="p-8 text-center text-sm text-muted">
            {node || state || search
              ? "Không có khách phù hợp bộ lọc."
              : "Kỳ này chưa có khách ghi danh."}
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr>
                  {[
                    "Khách",
                    "Email",
                    "Trạng thái",
                    "Bước hiện tại",
                    "Đến hạn",
                    "Kết quả",
                  ].map((label) => (
                    <th className={cell} scope="col" key={label}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {people.data?.items.map((person) => (
                  <tr key={person.id}>
                    <td className={cell}>
                      <button
                        type="button"
                        title={`Xem tiến độ của ${person.fullName ?? person.profileId}`}
                        className="flex items-center gap-1.5 text-left font-medium text-primary hover:underline"
                        onClick={() => setSelected(person.id)}
                      >
                        <User
                          size={14}
                          className="shrink-0"
                          aria-hidden="true"
                        />
                        {person.fullName ?? "Không đọc được hồ sơ"}
                      </button>
                      <span
                        title={person.profileId}
                        className="ml-5 font-mono text-xs text-muted"
                      >
                        {person.profileId.length > 12
                          ? `${person.profileId.slice(0, 12)}…`
                          : person.profileId}
                      </span>
                    </td>
                    <td className={`${cell} break-all`}>
                      {person.email ?? "—"}
                    </td>
                    <td className={cell}>
                      <RuntimeBadge state={person.state} />
                    </td>
                    <td className={cell}>
                      {labels[person.nodeId ?? ""] || "—"}
                    </td>
                    <td className={`${cell} text-muted`}>
                      {person.state === "ACTIVE"
                        ? runtimeTime(person.dueAt)
                        : "—"}
                    </td>
                    <td className={`${cell} text-muted`}>
                      {runtimeLabel(person.reason)}
                      {person.reasonDetail && (
                        <span className="block text-xs">
                          {reasonDetail(person.reason, person.reasonDetail)}
                        </span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination
          page={Math.floor(offset / 20) + 1}
          first={offset > 0 ? () => filter({}) : undefined}
          previous={
            offset > 0
              ? () => filter({ offset: Math.max(0, offset - 20) })
              : undefined
          }
          next={
            nextOffset != null
              ? () => filter({ offset: nextOffset })
              : undefined
          }
        />
      </section>

      {selected && (
        <JourneyEnrollmentDrawer
          key={selected}
          id={id}
          runId={runId}
          enrollmentId={selected}
          close={() => setSelected("")}
          simulation={Boolean(runtime.data?.simulation)}
          nodeLabels={labels}
        />
      )}
    </div>
  );
}

/** Bốn số liệu chính. Bấm vào để lọc bảng khách theo trạng thái. */
function Results({
  run,
  state,
  pick,
}: {
  run: Run;
  state: string;
  pick: (state: string) => void;
}) {
  const items = [
    {
      state: "",
      label: "Ghi danh",
      value: run.enrolled,
      icon: UserCheck,
      color: "text-foreground",
    },
    {
      state: "ACTIVE",
      label: "Đang chạy",
      value: run.active,
      icon: Activity,
      color: "text-primary",
    },
    {
      state: "COMPLETED",
      label: "Hoàn tất",
      value: run.completed,
      icon: CheckCircle2,
      color: "text-success",
    },
    {
      state: "FAILED",
      label: "Lỗi",
      value: run.failed,
      icon: AlertCircle,
      color: run.failed ? "text-danger" : "text-muted",
    },
  ];
  return (
    <section aria-label="Kết quả của kỳ" className={panel}>
      <div className="grid grid-cols-2 divide-line max-sm:[&>*:nth-child(-n+2)]:border-b sm:grid-cols-4 sm:divide-x">
        {items.map(
          ({ state: value, label, value: count, icon: Icon, color }) => (
            <button
              key={label}
              type="button"
              aria-pressed={state === value}
              onClick={() => pick(value)}
              className={`flex items-center gap-3 border-line px-5 py-4 text-left hover:bg-surface-subtle ${state === value ? "bg-surface-subtle" : ""}`}
            >
              <Icon size={20} className={color} aria-hidden="true" />
              <span>
                <span
                  className={`block text-2xl leading-7 font-semibold ${color}`}
                >
                  {count}
                </span>
                <span className="text-xs text-muted">{label}</span>
              </span>
            </button>
          ),
        )}
      </div>
      <div className="border-t border-line px-5 py-3">
        <RunProgress run={run} counts={false} />
        {run.stopped > 0 && (
          <p className="mt-1.5 text-xs text-muted">
            {run.stopped} khách bị dừng giữa chừng.
          </p>
        )}
      </div>
    </section>
  );
}

/** Tình trạng hàng đợi cần người vận hành để ý, chỉ hiện khi có. */
function Warnings({ queue }: { queue?: RunDetail["queue"] }) {
  if (!queue) return null;
  const items = [
    queue.overdue > 0 &&
      `${queue.overdue} bước đã đến hạn, sẽ chạy ở lượt quét kế tiếp.`,
    queue.expiredLeases > 0 &&
      `${queue.expiredLeases} bước bị gián đoạn khi đang xử lý, hệ thống sẽ nhận lại.`,
    queue.unknownSends > 0 &&
      `${queue.unknownSends} lần gửi chưa rõ kết quả, cần đối soát.`,
  ].filter((text): text is string => Boolean(text));
  if (!items.length) return null;
  return (
    <WorkspaceBanner tone="warning">
      {items.map((text) => (
        <p key={text}>{text}</p>
      ))}
    </WorkspaceBanner>
  );
}

function Loading({ children }: { children: string }) {
  return (
    <p role="status" className="flex items-center gap-2 p-4 text-sm text-muted">
      <LoaderCircle
        size={15}
        className="motion-safe:animate-spin"
        aria-hidden="true"
      />
      {children}
    </p>
  );
}
