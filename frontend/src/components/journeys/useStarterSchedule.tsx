"use client";

import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { Calendar, Check } from "lucide-react";
import {
  JourneyScheduleFields,
  resolveScheduleConfiguration,
  starterNodeToScheduleValue,
  type JourneyScheduleValue,
} from "@/components/journeys/JourneyScheduleFields";
import { Notice } from "@/components/ui/Notice";
import { primary, secondary } from "@/components/ui/styles";
import { apiRequest } from "@/lib/api/client";
import type { JourneyGraph } from "@/lib/api/journeyGraph";
import { readJourneyProblem } from "@/lib/api/journeys";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

export function findStarter(graph: JourneyGraph | null) {
  return graph?.nodes.find(
    (node) => node.type === "SCHEDULED" || node.type === "RECURRING",
  );
}

/** Giá trị form lịch ứng với bước bắt đầu đang có trên sơ đồ. */
export function scheduleOf(graph: JourneyGraph) {
  return starterNodeToScheduleValue(findStarter(graph), graph.timeZone);
}

/** Ghi lịch vào bước bắt đầu của sơ đồ, hoặc trả lỗi theo từng ô nhập. */
export async function applySchedule(
  graph: JourneyGraph,
  value: JourneyScheduleValue,
) {
  const resolved = await resolveScheduleConfiguration(value);
  if (!resolved.ok) {
    const errors: Record<string, string> = {};
    const offsetOptions: Record<string, string[]> = {};
    for (const error of resolved.errors) {
      errors[error.field] = error.message;
      if (error.availableOffsets)
        offsetOptions[error.field] = error.availableOffsets;
    }
    return { graph: null, errors, offsetOptions };
  }

  // Giữ nguyên ID, vị trí và cạnh NEXT của Starter khi đổi kiểu lịch.
  const existing = findStarter(graph);
  const base = {
    id: existing?.id ?? crypto.randomUUID(),
    position: existing?.position ?? { x: 160, y: 120 },
  };
  const starter =
    resolved.configuration.type === "SCHEDULED"
      ? {
          ...base,
          type: "SCHEDULED" as const,
          label: existing?.label ?? "Bắt đầu theo lịch",
          configuration: resolved.configuration.configuration,
        }
      : {
          ...base,
          type: "RECURRING" as const,
          label: existing?.label ?? "Bắt đầu định kỳ",
          configuration: resolved.configuration.configuration,
        };
  const next: JourneyGraph = {
    ...graph,
    timeZone: value.timeZone,
    nodes: existing
      ? graph.nodes.map((node) => (node.id === existing.id ? starter : node))
      : [starter, ...graph.nodes],
  };
  return { graph: next, errors: {}, offsetOptions: {} };
}

/** Form lịch của bước bắt đầu, dùng chung cho bản nháp và đề xuất AI. */
export function useStarterSchedule({
  graph,
  value,
  onChange,
  onApply,
  disabled = false,
}: {
  graph: JourneyGraph | null;
  value: JourneyScheduleValue;
  onChange: (value: JourneyScheduleValue) => void;
  /** Nhận sơ đồ đã ghi lịch khi người dùng bấm áp dụng ngay trong form. */
  onApply: (graph: JourneyGraph, value: JourneyScheduleValue) => void;
  disabled?: boolean;
}) {
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [offsetOptions, setOffsetOptions] = useState<Record<string, string[]>>(
    {},
  );
  const preview = useMutation({
    mutationFn: async () => {
      const resolved = await resolveScheduleConfiguration(value);
      if (!resolved.ok) {
        throw new Error(
          resolved.errors.map((issue) => issue.message).join(" "),
        );
      }
      return apiRequest<{ utcIso: string; offset: string }[]>(
        "/api/v1/journey-graphs/schedule-preview",
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            timeZone: value.timeZone,
            starter: resolved.configuration,
          }),
        },
      );
    },
  });
  const changed =
    graph !== null &&
    JSON.stringify(value) !== JSON.stringify(scheduleOf(graph));

  /** Ghi lịch đang nhập vào sơ đồ. Trả null khi lịch còn lỗi. */
  async function resolve(): Promise<JourneyGraph | null> {
    if (!graph || !changed) return graph;
    setErrors({});
    setOffsetOptions({});
    const result = await applySchedule(graph, value);
    if (result.graph) return result.graph;
    setErrors(result.errors);
    setOffsetOptions(result.offsetOptions);
    return null;
  }

  async function applyToGraph() {
    const next = await resolve();
    if (next) onApply(next, scheduleOf(next));
  }

  const fields = (
    <>
      <JourneyScheduleFields
        value={value}
        onChange={(next) => {
          onChange(next);
          preview.reset();
        }}
        errors={errors}
        offsetOptions={offsetOptions}
        disabled={disabled}
      />

      <div className="flex flex-wrap gap-2">
        <button
          type="button"
          className={secondary}
          disabled={preview.isPending}
          onClick={() => preview.mutate()}
        >
          <Calendar size={15} aria-hidden="true" />
          {preview.isPending ? "Đang tính lịch…" : "Xem các kỳ sắp tới"}
        </button>
        <button
          type="button"
          className={primary}
          disabled={!changed || disabled}
          onClick={() => void applyToGraph()}
        >
          <Check size={15} aria-hidden="true" />
          Áp dụng lịch vào sơ đồ
        </button>
      </div>

      {preview.error && (
        <Notice>{readJourneyProblem(preview.error).message}</Notice>
      )}
      {preview.data && (
        <ul
          className="space-y-1.5 rounded-panel border border-line bg-surface-subtle p-3 text-xs"
          aria-label="Các kỳ sắp tới"
        >
          {preview.data.length === 0 && (
            <li className="text-muted">Không còn kỳ sắp tới.</li>
          )}
          {preview.data.map((occurrence) => (
            <li
              key={occurrence.utcIso}
              className="flex items-center justify-between gap-2"
            >
              <span className="inline-flex items-center gap-1.5 font-medium">
                <Calendar
                  size={13}
                  className="text-primary"
                  aria-hidden="true"
                />
                {formatInstantInTimeZone(occurrence.utcIso, value.timeZone)}
              </span>
              <span className="rounded bg-neutral-soft px-1.5 py-0.5 text-neutral">
                {occurrence.offset}
              </span>
            </li>
          ))}
        </ul>
      )}
    </>
  );

  return { changed, resolve, fields };
}
