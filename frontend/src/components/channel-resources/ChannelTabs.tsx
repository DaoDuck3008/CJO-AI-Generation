import Link from "next/link";
import { Mail, MessageSquare, Plug } from "lucide-react";
import { resourceLabels, type Resource } from "@/lib/api/channelResources";
import { panel } from "@/components/ui/styles";

const icons = { email: Mail, zns: MessageSquare, connections: Plug };

export function ChannelTabs({ resource }: { resource: Resource }) {
  return (
    <nav
      aria-label="Loại tài nguyên"
      className={`${panel} flex flex-wrap gap-1.5 p-1.5`}
    >
      {(Object.keys(icons) as Resource[]).map((key) => {
        const Icon = icons[key];
        const active = resource === key;
        return (
          <Link
            key={key}
            href={`/channel-resources/${key}`}
            aria-current={active ? "page" : undefined}
            className={`inline-flex min-h-9 items-center gap-2 rounded-control border px-3 text-sm font-medium ${active ? "border-primary bg-primary-soft text-primary" : "border-transparent text-muted hover:bg-surface-subtle hover:text-foreground"}`}
          >
            <Icon size={16} aria-hidden="true" />
            {resourceLabels[key]}
          </Link>
        );
      })}
    </nav>
  );
}
