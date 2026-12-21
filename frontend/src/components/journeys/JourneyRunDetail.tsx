"use client";

import {
  Activity,
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  Filter,
  GitBranch,
  HelpCircle,
  RefreshCw,
  ShieldAlert,
  Square,
  User,
  UserCheck,
  Users,
  UserX,
  X,
} from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AdminPage } from "@/components/admin/AdminPage";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { JourneyEnrollmentDrawer } from "@/components/journeys/JourneyEnrollmentDrawer";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import { readJourneyProblem } from "@/lib/api/journeys";
import {
  journeyRuntimePath,
  runtimeLabel,
  runtimeTime,
  type Enrollment,
  type Page,
  type RunDetail,
  type RunGraph,
  type RuntimeState,
} from "@/lib/api/journeyRuntime";

function EnrollmentBadge({ state }: { state: string }) {
  const styles: Record<string, { cls: string; icon: typeof Activity }> = {
    ACTIVE: { cls: "bg-primary-soft text-primary", icon: Activity },
    COMPLETED: { cls: "bg-success-soft text-success", icon: CheckCircle2 },
    FAILED: { cls: "bg-danger-soft text-danger", icon: AlertCircle },
    STOPPED: { cls: "bg-neutral-soft text-neutral", icon: Square },
  };
  const cfg = styles[state] ?? {
    cls: "bg-neutral-soft text-neutral",
    icon: Clock,
  };
  const Icon = cfg.icon;
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${cfg.cls}`}
    >
      <Icon size={12} aria-hidden="true" />
      {runtimeLabel(state)}
    </span>
  );
}

export function JourneyRunDetail({ id, runId }: { id: string; runId: string }) {
  const [node, setNode] = useState("");
  const [state, setState] = useState("");
  const [search, setSearch] = useState("");
  const [offset, setOffset] = useState(0);
  const [selected, setSelected] = useState("");
  const url = journeyRuntimePath(id);
  const base = `${url}/runs/${runId}` as const;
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
    queryKey: [
      "journey-run-enrollments",
      id,
      runId,
      node,
      state,
      search,
      offset,
    ],
    queryFn: () =>
      apiRequest<Page<Enrollment>>(`${base}/enrollments?${params}`),
    refetchInterval: 3000,
  });
  const labels = Object.fromEntries(
    graph.data?.nodes.map((item) => [item.id, item.label || item.type]) ?? [],
  );
  const run = stats.data?.run;
  const queue = stats.data?.queue;
  const currentPage = Math.floor(offset / 20) + 1;

  const kpis = run
    ? [
        {
          label: "Hồ sơ khớp",
          count: run.matched,
          icon: Users,
          tone: "bg-primary-soft text-primary",
        },
        {
          label: "Ghi danh",
          count: run.enrolled,
          icon: UserCheck,
          tone: "bg-success-soft text-success",
        },
        {
          label: "Bỏ qua",
          count: run.skipped,
          icon: UserX,
          tone:
            run.skipped > 0
              ? "bg-warning-soft text-warning"
              : "bg-neutral-soft text-neutral",
        },
        {
          label: "Đang chạy",
          count: run.active,
          icon: Activity,
          tone: "bg-primary-soft text-primary",
        },
        {
          label: "Hoàn tất",
          count: run.completed,
          icon: CheckCircle2,
          tone: "bg-success-soft text-success",
        },
        {
          label: "Lỗi",
          count: run.failed,
          icon: AlertCircle,
          tone:
            run.failed > 0
              ? "bg-danger-soft text-danger"
              : "bg-neutral-soft text-neutral",
        },
        {
          label: "Đã dừng",
          count: run.stopped,
          icon: Square,
          tone: "bg-neutral-soft text-neutral",
        },
        {
          label: "Đến hạn chưa chạy",
          count: queue?.overdue ?? 0,
          icon: Clock,
          tone:
            (queue?.overdue ?? 0) > 0
              ? "bg-warning-soft text-warning"
              : "bg-neutral-soft text-neutral",
        },
        {
          label: "Lease hết hạn",
          count: queue?.expiredLeases ?? 0,
          icon: ShieldAlert,
          tone:
            (queue?.expiredLeases ?? 0) > 0
              ? "bg-danger-soft text-danger"
              : "bg-neutral-soft text-neutral",
        },
        {
          label: "Gửi chờ đối soát",
          count: queue?.unknownSends ?? 0,
          icon: HelpCircle,
          tone:
            (queue?.unknownSends ?? 0) > 0
              ? "bg-warning-soft text-warning"
              : "bg-neutral-soft text-neutral",
        },
      ]
    : [];

  return (
    <AdminPage
      title={
        run ? `Kỳ chạy ${runtimeTime(run.scheduledAt)}` : "Chi tiết kỳ chạy"
      }
      actions={
        <div className="flex flex-wrap gap-2">
          <Link className={secondary} href={`/journeys/${id}/runs`}>
            <ArrowLeft size={15} aria-hidden="true" />
            Về lịch sử kỳ chạy
          </Link>
          <button
            type="button"
            className={secondary}
            onClick={() => {
              void stats.refetch();
              void people.refetch();
            }}
          >
            <RefreshCw size={14} aria-hidden="true" />
            Làm mới
          </button>
        </div>
      }
    >
      <div className="space-y-4">
        {stats.isPending && (
          <p role="status" className="text-sm text-muted">
            Đang tải kỳ chạy…
          </p>
        )}
        {(stats.error || graph.error) && (
          <div className="space-y-2">
            <Notice>
              {readJourneyProblem(stats.error || graph.error).message}
            </Notice>
            <button
              type="button"
              className={secondary}
              onClick={() => {
                void stats.refetch();
                void graph.refetch();
              }}
            >
              <RefreshCw size={14} aria-hidden="true" />
              Thử lại
            </button>
          </div>
        )}
        {run && (
          <section className={`${panel} space-y-4 p-4`}>
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-primary-soft px-2.5 py-0.5 text-xs font-semibold text-primary">
                {runtimeLabel(run.state)}
              </span>
              {run.reason && (
                <span className="text-xs text-muted">
                  · {runtimeLabel(run.reason)}
                </span>
              )}
            </div>
            <dl className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
              {kpis.map((item) => {
                const Icon = item.icon;
                return (
                  <div
                    key={item.label}
                    className="flex items-center gap-3 rounded-panel border border-line bg-surface-subtle p-3"
                  >
                    <span
                      className={`grid size-9 shrink-0 place-items-center rounded-control ${item.tone}`}
                    >
                      <Icon size={17} aria-hidden="true" />
                    </span>
                    <div className="min-w-0">
                      <dt className="truncate text-xs text-muted">
                        {item.label}
                      </dt>
                      <dd className="text-lg font-bold leading-tight text-foreground">
                        {item.count}
                      </dd>
                    </div>
                  </div>
                );
              })}
            </dl>
          </section>
        )}

        {graph.data && (
          <section className={`${panel} space-y-3 p-4`}>
            <h2 className="flex items-center gap-2 text-base font-semibold">
              <GitBranch
                size={17}
                className="text-primary"
                aria-hidden="true"
              />
              Sơ đồ của kỳ
            </h2>
            <JourneyCanvas
              readOnly
              graph={{ ...graph.data, ...graph.data.metadata }}
              runtimeMetrics={Object.fromEntries(
                graph.data.nodes.map((item) => [
                  item.id,
                  stats.data?.nodes.find(
                    (metric) => metric.nodeId === item.id,
                  ) ?? { active: 0, completed: 0, failed: 0 },
                ]),
              )}
            />
            <div
              className="flex flex-wrap gap-2 pt-1"
              aria-label="Lọc khách theo node"
            >
              {graph.data.nodes.map((n) => {
                const metric = stats.data?.nodes.find(
                  (item) => item.nodeId === n.id,
                );
                const selectedNode = node === n.id;
                return (
                  <button
                    className={`inline-flex items-center gap-2 rounded-control border px-3 py-1.5 text-xs font-medium transition-colors ${
                      selectedNode
                        ? "border-primary bg-primary-soft text-primary"
                        : "border-line bg-surface text-foreground hover:bg-canvas"
                    }`}
                    type="button"
                    key={n.id}
                    aria-pressed={selectedNode}
                    onClick={() => {
                      setNode(selectedNode ? "" : n.id);
                      setOffset(0);
                    }}
                  >
                    <span>{labels[n.id]}</span>
                    <span className="rounded bg-primary-soft px-1.5 py-0.5 text-primary">
                      {metric?.active ?? 0} chờ
                    </span>
                    <span className="rounded bg-success-soft px-1.5 py-0.5 text-success">
                      {metric?.completed ?? 0} qua
                    </span>
                    {(metric?.failed ?? 0) > 0 && (
                      <span className="rounded bg-danger-soft px-1.5 py-0.5 text-danger">
                        {metric?.failed} lỗi
                      </span>
                    )}
                  </button>
                );
              })}
            </div>
          </section>
        )}

        <section className={panel}>
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line p-4">
            <h2 className="flex items-center gap-2 text-base font-semibold">
              <Users size={17} className="text-primary" aria-hidden="true" />
              Khách trong kỳ
            </h2>
            <div className="flex flex-wrap items-center gap-3 text-sm">
              <SearchField
                ariaLabel="Tìm theo mã hồ sơ"
                placeholder="Tìm mã hồ sơ..."
                className="w-56"
                value={search}
                onChange={(value) => {
                  setSearch(value);
                  setOffset(0);
                }}
              />
              <label className="flex items-center gap-2 font-medium">
                <Filter size={15} className="text-muted" aria-hidden="true" />
                <select
                  aria-label="Lọc trạng thái khách"
                  className={`${input} w-auto`}
                  value={state}
                  onChange={(e) => {
                    setState(e.target.value);
                    setOffset(0);
                  }}
                >
                  <option value="">Tất cả trạng thái</option>
                  {["ACTIVE", "COMPLETED", "FAILED", "STOPPED"].map((item) => (
                    <option key={item} value={item}>
                      {runtimeLabel(item)}
                    </option>
                  ))}
                </select>
              </label>
              {node && (
                <button
                  type="button"
                  className={secondary}
                  onClick={() => {
                    setNode("");
                    setOffset(0);
                  }}
                >
                  <X size={14} aria-hidden="true" />
                  Bỏ lọc {labels[node]}
                </button>
              )}
            </div>
          </div>

          {people.isPending ? (
            <p role="status" className="p-4 text-sm text-muted">
              Đang tải khách…
            </p>
          ) : people.error ? (
            <div className="space-y-2 p-4">
              <Notice>{readJourneyProblem(people.error).message}</Notice>
              <button
                type="button"
                className={secondary}
                onClick={() => void people.refetch()}
              >
                <RefreshCw size={14} aria-hidden="true" />
                Thử lại
              </button>
            </div>
          ) : people.data?.items.length === 0 ? (
            <p className="p-6 text-center text-sm text-muted">
              Không có khách trong bộ lọc này.
            </p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr>
                    {[
                      "Mã hồ sơ",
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
                      <td className={`${cell} max-w-xs break-all`}>
                        <button
                          type="button"
                          className="inline-flex items-center gap-1.5 text-left font-medium text-primary hover:underline"
                          onClick={() => setSelected(person.id)}
                        >
                          <User size={14} aria-hidden="true" />
                          {person.profileId}
                        </button>
                      </td>
                      <td className={cell}>
                        <EnrollmentBadge state={person.state} />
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
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          <Pagination
            page={currentPage}
            first={offset > 0 ? () => setOffset(0) : undefined}
            previous={
              offset > 0 ? () => setOffset(Math.max(0, offset - 20)) : undefined
            }
            next={
              people.data?.nextOffset != null
                ? () => setOffset(people.data!.nextOffset!)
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
    </AdminPage>
  );
}
