import type { Metadata } from "next";
import { notFound } from "next/navigation";
import Link from "next/link";
import { ArrowLeft, Plus } from "lucide-react";
import { AdminPage } from "@/components/admin/AdminPage";
import { ChannelTabs } from "@/components/channel-resources/ChannelTabs";
import { ResourceList } from "@/components/channel-resources/ResourceList";
import { ResourceRecord } from "@/components/channel-resources/ResourceRecord";
import { primary, secondary } from "@/components/ui/styles";
import { resourceLabels, type Resource } from "@/lib/api/channelResources";

export const metadata: Metadata = { title: "Tài nguyên gửi" };

export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ resource: string; item?: string[] }>;
  searchParams: Promise<{ from?: string }>;
}) {
  const from = Number((await searchParams).from);
  const { resource: slug, item = [] } = await params;
  if (slug !== "email" && slug !== "zns" && slug !== "connections") notFound();
  const resource: Resource = slug;
  const [key, action] = item;
  const creating = key === "new" && !action;
  const id = key && /^[1-9][0-9]*$/.test(key) ? Number(key) : undefined;
  if (
    item.length > 2 ||
    (key && !creating && !Number.isSafeInteger(id)) ||
    (action && action !== "edit")
  )
    notFound();
  const title =
    resource === "connections" ? "kết nối" : `mẫu ${resourceLabels[resource]}`;
  const base = `/channel-resources/${resource}`;
  return (
    <AdminPage
      title={
        key
          ? `${creating ? "Tạo" : action ? "Chỉnh sửa" : "Chi tiết"} ${title}`
          : "Tài nguyên gửi"
      }
      actions={
        key ? (
          <Link className={secondary} href={base}>
            <ArrowLeft size={16} aria-hidden="true" />
            Về danh sách
          </Link>
        ) : (
          <Link className={primary} href={`${base}/new`}>
            <Plus size={16} aria-hidden="true" />
            Tạo {title}
          </Link>
        )
      }
    >
      <ChannelTabs resource={resource} />
      {key ? (
        <ResourceRecord
          resource={resource}
          id={id}
          editable={creating || action === "edit"}
          copyFrom={
            creating && Number.isSafeInteger(from) && from > 0
              ? from
              : undefined
          }
        />
      ) : (
        <ResourceList resource={resource} />
      )}
    </AdminPage>
  );
}
