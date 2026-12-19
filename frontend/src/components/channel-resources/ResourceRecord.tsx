"use client";

import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import Link from "next/link";
import { channelApi, type Resource } from "@/lib/api/channelResources";
import { fieldLabels, problem, profileApi } from "@/lib/api/profiles";
import { Notice } from "@/components/ui/Notice";
import { cell, panel, primary, secondary } from "@/components/ui/styles";
import { ConnectionEditor } from "./ConnectionEditor";
import { ConnectionStatus } from "./ConnectionStatus";
import { TemplateEditor } from "./TemplateEditor";
import { TemplatePreview } from "./TemplatePreview";

export function ResourceRecord({
  resource,
  id,
  editable,
}: {
  resource: Resource;
  id?: number;
  editable: boolean;
}) {
  if (resource === "connections")
    return id === undefined ? (
      <ConnectionEditor />
    ) : (
      <ConnectionRecord id={id} editable={editable} />
    );
  const channel = resource === "email" ? "EMAIL" : "ZNS";
  return id === undefined ? (
    <TemplateEditor channel={channel} />
  ) : (
    <TemplateRecord id={id} resource={resource} editable={editable} />
  );
}

function ConnectionRecord({ id, editable }: { id: number; editable: boolean }) {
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
        <Link
          className={primary}
          href={`/channel-resources/connections/${id}/edit`}
        >
          Chỉnh sửa
        </Link>
      </div>
      <Details
        pairs={[
          ["Mã kết nối", item.code],
          ["Kênh", item.channel],
          ["Nhà cung cấp", item.provider],
          ["Tên biến môi trường", item.secretRef || "—"],
          ["Trạng thái cấu hình", <ConnectionStatus status={item.status} />],
        ]}
      />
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
  const record = useQuery({
    queryKey: ["channel-template", id],
    queryFn: () => channelApi.template(id),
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
        <Link
          className={primary}
          href={`/channel-resources/${resource}/${id}/edit`}
        >
          Chỉnh sửa
        </Link>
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
          ["Phiên bản", item.version],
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
        <TemplatePreview draft={item} />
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
