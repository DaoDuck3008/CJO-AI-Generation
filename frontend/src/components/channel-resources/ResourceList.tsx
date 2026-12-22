"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { Copy, Mail, MessageSquare, Plug, RotateCcw } from "lucide-react";
import { DeleteButton } from "@/components/ui/DeleteButton";
import { Skeleton } from "@/components/ui/Skeleton";
import { useState } from "react";
import { Pagination } from "@/components/admin/Pagination";
import { SearchField } from "@/components/admin/SearchField";
import { Notice } from "@/components/ui/Notice";
import {
  cell,
  input,
  panel,
  secondary,
  squareButton,
} from "@/components/ui/styles";
import {
  channelApi,
  connectionStatus,
  type Resource,
} from "@/lib/api/channelResources";
import { problem } from "@/lib/api/profiles";
import { ConnectionStatus } from "./ConnectionStatus";

const pageSize = 10;

export function ResourceList({ resource }: { resource: Resource }) {
  const isConnection = resource === "connections";
  const channel = resource === "zns" ? "ZNS" : "EMAIL";
  const base = `/channel-resources/${resource}`;
  const cache = useQueryClient();
  const connections = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
  });
  const templates = useQuery({
    queryKey: ["channel-templates", channel],
    queryFn: () => channelApi.templates(channel),
    enabled: !isConnection,
  });
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState("");
  const [status, setStatus] = useState("");
  const [sort, setSort] = useState("newest");
  const [page, setPage] = useState(1);
  const options = isConnection
    ? [
        { code: "EMAIL", name: "Email" },
        { code: "ZNS", name: "ZNS" },
      ]
    : (connections.data ?? [])
        .filter((item) => item.channel === channel)
        .map((item) => ({ code: String(item.id), name: item.name }));

  const connectorById = new Map(
    connections.data?.map((item) => [item.id, item]),
  );
  const rows = isConnection
    ? (connections.data ?? []).map((item) => ({
        id: item.id,
        name: item.name,
        code: item.code,
        group: item.channel,
        description: item.provider,
        status: item.status,
        extraCode: "",
      }))
    : (templates.data ?? []).map((item) => {
        const connector = connectorById.get(item.content.connectorId);
        return {
          id: item.id,
          name: item.content.name,
          code: item.code,
          group: String(item.content.connectorId),
          description: connector?.name ?? "—",
          status: connector?.status,
          extraCode: item.content.providerTemplateCode,
          version: item.version,
        };
      });
  const needle = search.trim().toLocaleLowerCase("vi");
  const matches = rows
    .filter(
      (row) =>
        (!filter || row.group === filter) &&
        (!status || row.status === status) &&
        [row.name, row.code, row.description, row.extraCode].some((value) =>
          value.toLocaleLowerCase("vi").includes(needle),
        ),
    )
    .sort((a, b) => {
      if (sort === "oldest") return a.id - b.id;
      if (sort === "name")
        return a.name.localeCompare(b.name, "vi") || a.id - b.id;
      if (sort === "name-desc")
        return b.name.localeCompare(a.name, "vi") || a.id - b.id;
      return b.id - a.id;
    });
  const lastPage = Math.max(1, Math.ceil(matches.length / pageSize));
  const currentPage = Math.min(page, lastPage);
  const start = (currentPage - 1) * pageSize;
  const error = connections.error ?? templates.error;
  const loading =
    connections.isPending || (!isConnection && templates.isPending);
  return (
    <section className={panel}>
      <div className="flex flex-wrap items-end gap-3 border-b border-line p-4">
        <label className="grid min-w-48 flex-1 gap-1 text-sm">
          Tìm kiếm
          <SearchField
            placeholder="Tên hoặc mã"
            value={search}
            onChange={(value) => {
              setSearch(value);
              setPage(1);
            }}
          />
        </label>
        <label className="grid gap-1 text-sm">
          {isConnection ? "Kênh" : "Kết nối"}
          <select
            className={input}
            value={filter}
            onChange={(e) => {
              setFilter(e.target.value);
              setPage(1);
            }}
          >
            <option value="">Tất cả</option>
            {options.map((item) => (
              <option value={item.code} key={item.code}>
                {item.name}
              </option>
            ))}
          </select>
        </label>
        <label className="grid gap-1 text-sm">
          Trạng thái kết nối
          <select
            className={input}
            value={status}
            onChange={(e) => {
              setStatus(e.target.value);
              setPage(1);
            }}
          >
            <option value="">Tất cả</option>
            {Object.entries(connectionStatus).map(([key, label]) => (
              <option value={key} key={key}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label className="grid gap-1 text-sm">
          Sắp xếp
          <select
            className={input}
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(1);
            }}
          >
            <option value="newest">Mới nhất</option>
            <option value="oldest">Cũ nhất</option>
            <option value="name">Tên A–Z</option>
            <option value="name-desc">Tên Z–A</option>
          </select>
        </label>
        {(search || filter || status || sort !== "newest") && (
          <button
            type="button"
            className={secondary}
            onClick={() => {
              setSearch("");
              setFilter("");
              setStatus("");
              setSort("newest");
              setPage(1);
            }}
          >
            <RotateCcw size={14} aria-hidden="true" />
            Đặt lại
          </button>
        )}
      </div>
      {error ? (
        <div className="space-y-2 p-4">
          <Notice>{problem(error).message}</Notice>
          <button
            className={secondary}
            onClick={() => {
              if (connections.isError) void connections.refetch();
              if (templates.isError) void templates.refetch();
            }}
          >
            Thử lại
          </button>
        </div>
      ) : loading ? (
        <Skeleton label="Đang tải…" />
      ) : matches.length === 0 ? (
        <p className="p-4 text-sm text-muted">Không có kết quả phù hợp.</p>
      ) : (
        <>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr>
                  {[
                    "Tên",
                    "Mã nội bộ",
                    ...(isConnection
                      ? ["Kênh", "Nhà cung cấp"]
                      : [
                          "Kết nối",
                          ...(resource === "zns" ? ["Mã mẫu ZNS"] : []),
                          "Phiên bản",
                        ]),
                    "Trạng thái",
                    "Thao tác",
                  ].map((label) => (
                    <th scope="col" className={cell} key={label}>
                      {label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {matches.slice(start, start + pageSize).map((row) => {
                  const RowIcon = isConnection
                    ? Plug
                    : resource === "zns"
                      ? MessageSquare
                      : Mail;
                  return (
                    <tr key={row.id}>
                      <td className={cell}>
                        <Link
                          className="inline-flex items-center gap-2 font-medium text-primary hover:underline"
                          href={`${base}/${row.id}`}
                        >
                          <RowIcon size={15} aria-hidden="true" />
                          {row.name}
                        </Link>
                      </td>
                      <td className={cell}>
                        <span className="rounded bg-neutral-soft px-2 py-0.5 font-mono text-xs text-neutral">
                          {row.code}
                        </span>
                      </td>
                      {isConnection && <td className={cell}>{row.group}</td>}
                      <td className={cell}>{row.description}</td>
                      {resource === "zns" && (
                        <td className={cell}>{row.extraCode}</td>
                      )}
                      {"version" in row && (
                        <td className={cell}>{row.version}</td>
                      )}
                      <td className={cell}>
                        {row.status ? (
                          <ConnectionStatus status={row.status} />
                        ) : (
                          "—"
                        )}
                      </td>
                      <td className={cell}>
                        <div className="flex gap-2">
                          {!isConnection && (
                            <Link
                              className={squareButton}
                              href={`${base}/new?from=${row.id}`}
                              title="Nhân bản"
                              aria-label={`Nhân bản ${row.name}`}
                            >
                              <Copy size={15} aria-hidden="true" />
                            </Link>
                          )}
                          <DeleteButton
                            name={`“${row.name}”`}
                            remove={() =>
                              isConnection
                                ? channelApi.deleteConnection(row.id)
                                : channelApi.deleteTemplate(row.id)
                            }
                            onRemoved={() =>
                              void cache.invalidateQueries({
                                queryKey: [
                                  isConnection
                                    ? "channel-connections"
                                    : "channel-templates",
                                ],
                              })
                            }
                          />
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </>
      )}
      <Pagination
        page={currentPage}
        totalPages={lastPage}
        totalItems={matches.length}
        pageSize={pageSize}
        onPageChange={setPage}
      />
    </section>
  );
}
