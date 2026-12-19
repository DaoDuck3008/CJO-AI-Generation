"use client";
import Link from "next/link";
import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AdminPage } from "@/components/admin/AdminPage";
import { JourneyCanvas } from "@/components/journeys/JourneyCanvas";
import { JourneyEnrollmentDrawer } from "@/components/journeys/JourneyEnrollmentDrawer";
import { panel, secondary } from "@/components/ui/styles";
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
  return (
    <AdminPage
      title={
        run ? `Kỳ chạy ${runtimeTime(run.scheduledAt)}` : "Chi tiết kỳ chạy"
      }
    >
      <div className="space-y-4">
        <Link className={secondary} href={`/journeys/${id}/runs`}>
          Về lịch sử kỳ chạy
        </Link>
        {stats.isPending && <p>Đang tải kỳ chạy…</p>}
        {(stats.error || graph.error) && (
          <p role="alert">
            {readJourneyProblem(stats.error || graph.error).message}
            <button
              className={secondary}
              onClick={() => {
                void stats.refetch();
                void graph.refetch();
              }}
            >
              Thử lại
            </button>
          </p>
        )}
        {run && (
          <section className={panel}>
            <p className="font-semibold">
              {runtimeLabel(run.state)}
              {run.reason && ` · ${runtimeLabel(run.reason)}`}
            </p>
            <dl className="mt-2 grid grid-cols-2 gap-3 sm:grid-cols-4">
              {(
                [
                  ["Hồ sơ khớp", run.matched],
                  ["Ghi danh", run.enrolled],
                  ["Bỏ qua", run.skipped],
                  ["Đang chạy", run.active],
                  ["Hoàn tất", run.completed],
                  ["Lỗi", run.failed],
                  ["Đã dừng", run.stopped],
                  ["Đến hạn chưa chạy", queue?.overdue ?? 0],
                  ["Lease hết hạn", queue?.expiredLeases ?? 0],
                  ["Gửi chờ đối soát", queue?.unknownSends ?? 0],
                ] as const
              ).map(([label, count]) => (
                <div key={label}>
                  <dt className="text-sm">{label}</dt>
                  <dd className="font-semibold">{count}</dd>
                </div>
              ))}
            </dl>
          </section>
        )}
        {graph.data && (
          <section className={panel}>
            <h2 className="mb-2 font-semibold">Sơ đồ của kỳ</h2>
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
              className="mt-3 flex flex-wrap gap-2"
              aria-label="Lọc khách theo node"
            >
              {graph.data.nodes.map((n) => {
                const metric = stats.data?.nodes.find(
                  (item) => item.nodeId === n.id,
                );
                return (
                  <button
                    className={secondary}
                    type="button"
                    key={n.id}
                    aria-pressed={node === n.id}
                    onClick={() => {
                      setNode(node === n.id ? "" : n.id);
                      setOffset(0);
                    }}
                  >
                    {labels[n.id]} · {metric?.active ?? 0} chờ ·{" "}
                    {metric?.completed ?? 0} qua · {metric?.failed ?? 0} lỗi
                  </button>
                );
              })}
            </div>
          </section>
        )}
        <section className={panel}>
          <h2 className="mb-2 font-semibold">Khách trong kỳ</h2>
          <div className="mb-3 flex flex-wrap items-center gap-3 text-sm">
            <label>
              Mã hồ sơ{" "}
              <input
                className="rounded border border-line bg-surface px-2 py-1"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setOffset(0);
                }}
              />
            </label>
            <label>
              Trạng thái{" "}
              <select
                className="rounded border border-line bg-surface px-2 py-1"
                value={state}
                onChange={(e) => {
                  setState(e.target.value);
                  setOffset(0);
                }}
              >
                <option value="">Tất cả</option>
                {["ACTIVE", "COMPLETED", "FAILED", "STOPPED"].map((item) => (
                  <option key={item} value={item}>
                    {runtimeLabel(item)}
                  </option>
                ))}
              </select>
            </label>
            {node && (
              <button
                className={secondary}
                onClick={() => {
                  setNode("");
                  setOffset(0);
                }}
              >
                Bỏ lọc {labels[node]}
              </button>
            )}
          </div>
          {people.isPending && <p>Đang tải khách…</p>}
          {people.error && (
            <p role="alert">
              {readJourneyProblem(people.error).message}{" "}
              <button
                className={secondary}
                onClick={() => void people.refetch()}
              >
                Thử lại
              </button>
            </p>
          )}
          {people.data?.items.length === 0 && (
            <p>Không có khách trong bộ lọc này.</p>
          )}
          {Boolean(people.data?.items.length) && (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-line">
                    {[
                      "Mã hồ sơ",
                      "Trạng thái",
                      "Bước hiện tại",
                      "Đến hạn",
                      "Kết quả",
                    ].map((label) => (
                      <th className="px-2 py-2" key={label}>
                        {label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {people.data?.items.map((person) => (
                    <tr key={person.id} className="border-b border-line">
                      <td className="max-w-xs break-all px-2 py-2">
                        <button
                          type="button"
                          className="text-left underline"
                          onClick={() => setSelected(person.id)}
                        >
                          {person.profileId}
                        </button>
                      </td>
                      <td className="px-2 py-2">
                        {runtimeLabel(person.state)}
                      </td>
                      <td className="px-2 py-2">
                        {labels[person.nodeId ?? ""] || "—"}
                      </td>
                      <td className="px-2 py-2">
                        {person.state === "ACTIVE"
                          ? runtimeTime(person.dueAt)
                          : "—"}
                      </td>
                      <td className="px-2 py-2">
                        {runtimeLabel(person.reason)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <div className="mt-3 flex gap-2">
            <button
              className={secondary}
              disabled={!offset}
              onClick={() => setOffset(Math.max(0, offset - 20))}
            >
              Trang trước
            </button>
            <button
              className={secondary}
              disabled={people.data?.nextOffset == null}
              onClick={() => setOffset(people.data?.nextOffset ?? offset)}
            >
              Trang sau
            </button>
          </div>
        </section>
        {selected && (
          <JourneyEnrollmentDrawer
            key={selected}
            id={id}
            runId={runId}
            enrollmentId={selected}
            close={() => setSelected("")}
            running={
              runtime.data?.executionState === "RUNNING" &&
              runtime.data.publicationId === run?.publicationId
            }
            simulation={Boolean(runtime.data?.simulation)}
            nodeLabels={labels}
          />
        )}
      </div>
    </AdminPage>
  );
}
