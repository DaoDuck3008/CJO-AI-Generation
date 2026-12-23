"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { PlugZap } from "lucide-react";
import { DeleteButton } from "@/components/ui/DeleteButton";
import { useState, type ReactNode } from "react";
import Link from "next/link";
import {
  channelApi,
  type Channel,
  type Resource,
} from "@/lib/api/channelResources";
import { Copy } from "lucide-react";
import { Skeleton } from "@/components/ui/Skeleton";
import { fieldLabels, problem, profileApi } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { cell, input, panel, primary, secondary } from "@/components/ui/styles";
import { ConnectionEditor } from "./ConnectionEditor";
import { ConnectionStatus } from "./ConnectionStatus";
import { TemplateEditor } from "./TemplateEditor";
import { TemplatePreview } from "./TemplatePreview";

export function ResourceRecord({
  resource,
  id,
  editable,
  copyFrom,
}: {
  resource: Resource;
  id?: number;
  editable: boolean;
  copyFrom?: number;
}) {
  if (resource === "connections")
    return id === undefined ? (
      <ConnectionEditor />
    ) : (
      <ConnectionRecord id={id} editable={editable} />
    );
  const channel = resource === "email" ? "EMAIL" : "ZNS";
  if (id === undefined && copyFrom !== undefined)
    return <TemplateCopy id={copyFrom} channel={channel} />;
  return id === undefined ? (
    <TemplateEditor channel={channel} />
  ) : (
    <TemplateRecord id={id} resource={resource} editable={editable} />
  );
}

function TemplateCopy({ id, channel }: { id: number; channel: Channel }) {
  const record = useQuery({
    queryKey: ["channel-template", id],
    queryFn: () => channelApi.template(id),
  });
  if (record.error)
    return (
      <RecordError error={record.error} retry={() => void record.refetch()} />
    );
  const item = record.data;
  if (!item) return <Skeleton label="Đang tải mẫu…" />;
  if (item.channel !== channel)
    return <Notice>Mẫu này thuộc kênh {item.channel}.</Notice>;
  return (
    <TemplateEditor
      key={`copy-${id}`}
      channel={channel}
      initial={{
        channel,
        code: `${item.code}-copy`.slice(0, 64),
        content: { ...item.content, name: `${item.content.name} (bản sao)` },
      }}
    />
  );
}

function ConnectionRecord({ id, editable }: { id: number; editable: boolean }) {
  const cache = useQueryClient();
  const router = useRouter();
  const check = useQuery({
    queryKey: ["channel-connection-check", id],
    queryFn: () => channelApi.check(id),
    enabled: false,
    gcTime: 0,
  });
  const record = useQuery({
    queryKey: ["channel-connection", id],
    queryFn: () => channelApi.connection(id),
  });
  if (record.error)
    return (
      <RecordError error={record.error} retry={() => void record.refetch()} />
    );
  const item = record.data;
  if (!item) return <p className="text-sm text-muted">Đang tải…</p>;
  if (editable) return <ConnectionEditor key={id} item={item} />;
  return (
    <section className={`${panel} space-y-4 p-4 lg:p-6`}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-semibold">{item.name}</h2>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className={secondary}
            disabled={check.isFetching}
            onClick={() => void check.refetch()}
          >
            <PlugZap size={15} aria-hidden="true" />
            {check.isFetching ? "Đang kiểm tra…" : "Kiểm tra cấu hình"}
          </button>
          <Link
            className={primary}
            href={`/channel-resources/connections/${id}/edit`}
          >
            Chỉnh sửa
          </Link>
          <DeleteButton
            name={`kết nối “${item.name}”`}
            remove={() => channelApi.deleteConnection(id)}
            onRemoved={() => {
              void cache.invalidateQueries({
                queryKey: ["channel-connections"],
              });
              router.push("/channel-resources/connections");
            }}
          />
        </div>
      </div>
      <Details
        pairs={[
          ["Mã kết nối", item.code],
          ["Kênh", item.channel],
          ["Nhà cung cấp", item.provider],
          ["Tên khóa trong cấu hình", item.secretRef || "—"],
          ["Trạng thái cấu hình", <ConnectionStatus status={item.status} />],
        ]}
      />
      {check.error && <Notice>{problem(check.error).message}</Notice>}
      {check.data && (
        <div
          role="status"
          className="space-y-2 rounded-control border border-line bg-surface-subtle p-3 text-sm"
        >
          <p className="font-semibold">
            {check.data.ready
              ? "Cấu hình sẵn sàng."
              : "Cấu hình chưa sẵn sàng."}
          </p>
          <ul className="space-y-1">
            {check.data.items.map((entry) => (
              <li key={entry.label} className="flex flex-wrap gap-2">
                <span className={entry.ok ? "text-success" : "text-danger"}>
                  {entry.ok ? "Đạt" : "Chưa đạt"}
                </span>
                <span className="font-medium">{entry.label}</span>
                <span className="text-muted">{entry.detail}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}

function TemplateRecord({
  id,
  resource,
  editable,
}: {
  id: number;
  resource: "email" | "zns";
  editable: boolean;
}) {
  const cache = useQueryClient();
  const router = useRouter();
  const [version, setVersion] = useState<number>();
  const record = useQuery({
    queryKey:
      version === undefined
        ? ["channel-template", id]
        : ["channel-template", id, version],
    queryFn: () => channelApi.template(id, version),
  });
  const versions = useQuery({
    queryKey: ["channel-template-versions", id],
    queryFn: () => channelApi.versions(id),
    enabled: !editable,
  });
  const connections = useQuery({
    queryKey: ["channel-connections"],
    queryFn: channelApi.connections,
    enabled: !editable,
  });
  const fields = useQuery({
    queryKey: ["cdp-fields"],
    queryFn: profileApi.fields,
    enabled: !editable,
  });
  if (record.error)
    return (
      <RecordError error={record.error} retry={() => void record.refetch()} />
    );
  const item = record.data;
  if (!item) return <p className="text-sm text-muted">Đang tải…</p>;
  if (item.channel.toLowerCase() !== resource)
    return <Notice>Mẫu này thuộc kênh {item.channel}.</Notice>;
  if (editable)
    return <TemplateEditor key={id} item={item} channel={item.channel} />;
  const { content } = item;
  const connection = connections.data?.find(
    ({ id }) => id === content.connectorId,
  );
  const error = connections.error ?? fields.error;
  return (
    <section className={`${panel} space-y-4 p-4 lg:p-6`}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-semibold">{content.name}</h2>
        <div className="flex flex-wrap gap-2">
          <Link
            className={secondary}
            href={`/channel-resources/${resource}/new?from=${id}`}
          >
            <Copy size={15} aria-hidden="true" />
            Nhân bản
          </Link>
          <Link
            className={primary}
            href={`/channel-resources/${resource}/${id}/edit`}
          >
            Chỉnh sửa
          </Link>
          <DeleteButton
            name={`mẫu “${content.name}”`}
            remove={() => channelApi.deleteTemplate(id)}
            onRemoved={() => {
              void cache.invalidateQueries({
                queryKey: ["channel-templates"],
              });
              router.push(`/channel-resources/${resource}`);
            }}
          />
        </div>
      </div>
      {error && (
        <RecordError
          error={error}
          retry={() => {
            if (connections.error) void connections.refetch();
            if (fields.error) void fields.refetch();
          }}
        />
      )}
      <Details
        pairs={[
          ["Mã nội bộ", item.code],
          ["Kết nối", connection?.name ?? `#${content.connectorId}`],
          ["Tiêu đề", content.title],
          [
            "Phiên bản",
            <select
              key="version"
              aria-label="Phiên bản"
              className={input}
              value={item.version}
              onChange={(event) => {
                const next = Number(event.target.value);
                setVersion(next === versions.data?.[0] ? undefined : next);
              }}
            >
              {(versions.data ?? [item.version]).map((number, index) => (
                <option key={number} value={number}>
                  {number}
                  {index === 0 ? " (hiện hành)" : ""}
                </option>
              ))}
            </select>,
          ],
          ...(resource === "zns"
            ? [["Mã mẫu ZNS", content.providerTemplateCode] as const]
            : []),
        ]}
      />
      <div className="grid gap-4 xl:grid-cols-2">
        <div className="min-w-0 space-y-2">
          <h3 className="font-semibold">Ánh xạ biến</h3>
          {content.variables.length === 0 ? (
            <p className="text-sm text-muted">Mẫu chưa khai báo biến.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-canvas">
                  <tr>
                    {["Biến", "CDPField", "Kiểu", "Bắt buộc"].map((label) => (
                      <th key={label} scope="col" className={cell}>
                        {label}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {content.variables.map((variable) => (
                    <tr key={variable.name}>
                      <td className={cell}>{variable.name}</td>
                      <td className={cell}>
                        {fields.data?.find(({ id }) => id === variable.fieldId)
                          ?.label ?? `#${variable.fieldId}`}
                      </td>
                      <td className={cell}>{fieldLabels[variable.type]}</td>
                      <td className={cell}>
                        {variable.required ? "Có" : "Không"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
        <TemplatePreview key={item.version} draft={item} />
      </div>
    </section>
  );
}

function Details({
  pairs,
}: {
  pairs: ReadonlyArray<readonly [string, ReactNode]>;
}) {
  return (
    <dl className="grid gap-3 text-sm sm:grid-cols-2 xl:grid-cols-4">
      {pairs.map(([label, value]) => (
        <div key={label} className="min-w-0 break-words">
          <dt className="text-muted">{label}</dt>
          <dd className="font-medium">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

function RecordError({ error, retry }: { error: unknown; retry: () => void }) {
  return (
    <div className="space-y-2">
      <Notice>{problem(error).message}</Notice>
      <button type="button" className={secondary} onClick={retry}>
        Thử lại
      </button>
    </div>
  );
}
