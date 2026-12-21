"use client";

import { CalendarClock, Globe, Plus, Repeat, Trash2 } from "lucide-react";
import { useMemo } from "react";
import {
  recurringFrequencies,
  type JourneyNode,
  type RecurringFrequency,
} from "@/lib/api/journeyGraph";
import {
  DEFAULT_JOURNEY_TIME_ZONE,
  listJourneyTimeZones,
  resolveJourneyLocalTime,
  toJourneyLocalInput,
} from "@/lib/journeyTime";
import { input, secondary } from "@/components/ui/styles";

export type RecurringScheduleDraft = {
  startAt: string;
  frequency: RecurringFrequency;
  offset?: string;
};

export type JourneyScheduleValue = {
  starterType: "SCHEDULED" | "RECURRING";
  timeZone: string;
  scheduledStartAt: string;
  scheduledOffset?: string;
  recurringSchedules: RecurringScheduleDraft[];
  recurringEndAt: string;
  recurringEndOffset?: string;
};

const frequencyLabels: Record<RecurringFrequency, string> = {
  DAILY: "Hằng ngày",
  WEEKLY: "Hằng tuần",
  MONTHLY: "Hằng tháng",
};

export function defaultScheduleValue(): JourneyScheduleValue {
  return {
    starterType: "SCHEDULED",
    timeZone: DEFAULT_JOURNEY_TIME_ZONE,
    scheduledStartAt: "",
    recurringSchedules: [{ startAt: "", frequency: "DAILY" }],
    recurringEndAt: "",
  };
}

export function starterNodeToScheduleValue(
  node: JourneyNode | undefined,
  timeZone: string,
): JourneyScheduleValue {
  const tz = timeZone || DEFAULT_JOURNEY_TIME_ZONE;
  if (!node || (node.type !== "SCHEDULED" && node.type !== "RECURRING")) {
    return { ...defaultScheduleValue(), timeZone: tz };
  }
  if (node.type === "SCHEDULED") {
    return {
      starterType: "SCHEDULED",
      timeZone: tz,
      scheduledStartAt: toJourneyLocalInput(node.configuration.startAt, tz),
      recurringSchedules: [{ startAt: "", frequency: "DAILY" }],
      recurringEndAt: "",
    };
  }
  return {
    starterType: "RECURRING",
    timeZone: tz,
    scheduledStartAt: "",
    recurringSchedules:
      node.configuration.schedules.length > 0
        ? node.configuration.schedules.map((item) => ({
            startAt: toJourneyLocalInput(item.startAt, tz),
            frequency: item.frequency,
          }))
        : [{ startAt: "", frequency: "DAILY" }],
    recurringEndAt: toJourneyLocalInput(node.configuration.endAt, tz),
  };
}

export type ScheduleResolutionError = {
  field: string;
  message: string;
  availableOffsets?: string[];
};

export async function resolveScheduleConfiguration(
  value: JourneyScheduleValue,
): Promise<
  | {
      ok: true;
      configuration:
        | { type: "SCHEDULED"; configuration: { startAt: string } }
        | {
            type: "RECURRING";
            configuration: {
              schedules: Array<{
                startAt: string;
                frequency: RecurringFrequency;
              }>;
              endAt: string | null;
            };
          };
    }
  | { ok: false; errors: ScheduleResolutionError[] }
> {
  const errors: ScheduleResolutionError[] = [];

  if (value.starterType === "SCHEDULED") {
    if (!value.scheduledStartAt.trim()) {
      return {
        ok: false,
        errors: [
          { field: "scheduledStartAt", message: "Chọn thời điểm bắt đầu." },
        ],
      };
    }
    const resolved = await resolveJourneyLocalTime({
      timeZone: value.timeZone,
      localDateTime: value.scheduledStartAt,
      offset: value.scheduledOffset,
    });
    if (!resolved.ok) {
      return {
        ok: false,
        errors: [
          {
            field: "scheduledStartAt",
            message: resolved.message,
            availableOffsets: resolved.availableOffsets,
          },
        ],
      };
    }
    return {
      ok: true,
      configuration: {
        type: "SCHEDULED",
        configuration: { startAt: resolved.utcIso },
      },
    };
  }

  if (value.recurringSchedules.length === 0) {
    return {
      ok: false,
      errors: [
        {
          field: "recurringSchedules",
          message: "Thêm ít nhất một mốc lịch lặp.",
        },
      ],
    };
  }

  const resolvedSchedules: Array<{
    startAt: string;
    frequency: RecurringFrequency;
  }> = [];

  for (let i = 0; i < value.recurringSchedules.length; i++) {
    const row = value.recurringSchedules[i];
    if (!row.startAt.trim()) {
      errors.push({
        field: `recurringSchedules.${i}.startAt`,
        message: "Chọn thời điểm bắt đầu.",
      });
      continue;
    }
    const resolved = await resolveJourneyLocalTime({
      timeZone: value.timeZone,
      localDateTime: row.startAt,
      offset: row.offset,
    });
    if (!resolved.ok) {
      errors.push({
        field: `recurringSchedules.${i}.startAt`,
        message: resolved.message,
        availableOffsets: resolved.availableOffsets,
      });
    } else {
      resolvedSchedules.push({
        startAt: resolved.utcIso,
        frequency: row.frequency,
      });
    }
  }

  let resolvedEndAt: string | null = null;
  if (value.recurringEndAt.trim()) {
    const endResolved = await resolveJourneyLocalTime({
      timeZone: value.timeZone,
      localDateTime: value.recurringEndAt,
      offset: value.recurringEndOffset,
    });
    if (!endResolved.ok) {
      errors.push({
        field: "recurringEndAt",
        message: endResolved.message,
        availableOffsets: endResolved.availableOffsets,
      });
    } else {
      resolvedEndAt = endResolved.utcIso;
      const latestStart = resolvedSchedules.reduce(
        (max, item) => (item.startAt > max ? item.startAt : max),
        "",
      );
      if (latestStart && endResolved.utcIso <= latestStart) {
        errors.push({
          field: "recurringEndAt",
          message: "Mốc kết thúc phải sau các mốc bắt đầu.",
        });
      }
    }
  }

  if (errors.length > 0) {
    return { ok: false, errors };
  }

  return {
    ok: true,
    configuration: {
      type: "RECURRING",
      configuration: {
        schedules: resolvedSchedules,
        endAt: resolvedEndAt,
      },
    },
  };
}

export function JourneyScheduleFields({
  value,
  onChange,
  errors = {},
  offsetOptions = {},
  disabled = false,
}: {
  value: JourneyScheduleValue;
  onChange: (next: JourneyScheduleValue) => void;
  errors?: Record<string, string>;
  offsetOptions?: Record<string, string[]>;
  disabled?: boolean;
}) {
  const timeZones = useMemo(() => listJourneyTimeZones(), []);

  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2">
        {(
          [
            {
              type: "SCHEDULED",
              title: "Chạy một lần theo lịch",
              desc: "Khởi chạy hành trình tại một thời điểm cụ thể.",
              icon: CalendarClock,
            },
            {
              type: "RECURRING",
              title: "Chạy định kỳ",
              desc: "Lặp lại theo ngày, tuần hoặc tháng với một hay nhiều mốc.",
              icon: Repeat,
            },
          ] as const
        ).map((option) => {
          const selected = value.starterType === option.type;
          const Icon = option.icon;
          return (
            <button
              key={option.type}
              type="button"
              disabled={disabled}
              aria-pressed={selected}
              onClick={() => onChange({ ...value, starterType: option.type })}
              className={`flex items-start gap-3 rounded-panel border p-4 text-left transition-colors ${
                selected
                  ? "border-primary bg-primary-soft"
                  : "border-line bg-surface hover:bg-canvas"
              }`}
            >
              <span
                className={`grid size-9 shrink-0 place-items-center rounded-control ${
                  selected
                    ? "bg-primary text-white"
                    : "bg-neutral-soft text-neutral"
                }`}
              >
                <Icon size={18} aria-hidden="true" />
              </span>
              <span className="min-w-0">
                <span className="block text-sm font-semibold text-foreground">
                  {option.title}
                </span>
                <span className="mt-1 block text-xs text-muted">
                  {option.desc}
                </span>
              </span>
            </button>
          );
        })}
      </div>

      <label className="grid gap-1 text-sm font-medium">
        <span className="flex items-center gap-1.5">
          <Globe size={15} className="text-muted" aria-hidden="true" />
          Múi giờ Journey (IANA)
        </span>
        <select
          className={input}
          disabled={disabled}
          value={value.timeZone}
          onChange={(event) =>
            onChange({
              ...value,
              timeZone: event.target.value,
              scheduledOffset: undefined,
              recurringEndOffset: undefined,
              recurringSchedules: value.recurringSchedules.map((item) => ({
                ...item,
                offset: undefined,
              })),
            })
          }
        >
          {timeZones.map((tz) => (
            <option key={tz} value={tz}>
              {tz}
            </option>
          ))}
        </select>
        <span className="text-xs font-normal text-muted">
          Mọi thời điểm nhập bên dưới được hiểu theo múi giờ{" "}
          <strong>{value.timeZone}</strong> (không phụ thuộc múi giờ máy tính).
        </span>
      </label>

      {value.starterType === "SCHEDULED" ? (
        <div className="space-y-2">
          <label className="grid gap-1 text-sm font-medium">
            Thời điểm bắt đầu *
            <input
              type="datetime-local"
              className={input}
              disabled={disabled}
              aria-invalid={!!errors.scheduledStartAt}
              value={value.scheduledStartAt}
              onChange={(event) =>
                onChange({
                  ...value,
                  scheduledStartAt: event.target.value,
                  scheduledOffset: undefined,
                })
              }
            />
          </label>
          {offsetOptions.scheduledStartAt &&
            offsetOptions.scheduledStartAt.length > 1 && (
              <label className="grid gap-1 text-xs font-medium text-warning">
                Thời điểm có hai độ lệch UTC (chuyển giờ mùa), chọn độ lệch:
                <select
                  className={input}
                  value={value.scheduledOffset ?? ""}
                  onChange={(event) =>
                    onChange({ ...value, scheduledOffset: event.target.value })
                  }
                >
                  <option value="">Chọn độ lệch UTC</option>
                  {offsetOptions.scheduledStartAt.map((offset) => (
                    <option key={offset} value={offset}>
                      {offset}
                    </option>
                  ))}
                </select>
              </label>
            )}
          {errors.scheduledStartAt && (
            <p role="alert" className="text-sm text-danger">
              {errors.scheduledStartAt}
            </p>
          )}
        </div>
      ) : (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="text-sm font-medium">Danh sách mốc lặp *</span>
            <button
              type="button"
              className={secondary}
              disabled={disabled}
              onClick={() =>
                onChange({
                  ...value,
                  recurringSchedules: [
                    ...value.recurringSchedules,
                    { startAt: "", frequency: "DAILY" },
                  ],
                })
              }
            >
              <Plus size={15} aria-hidden="true" />
              Thêm mốc lặp
            </button>
          </div>
          {errors.recurringSchedules && (
            <p role="alert" className="text-sm text-danger">
              {errors.recurringSchedules}
            </p>
          )}
          {value.recurringSchedules.map((row, index) => {
            const fieldKey = `recurringSchedules.${index}.startAt`;
            const rowOffsets = offsetOptions[fieldKey];
            return (
              <div
                key={index}
                className="space-y-2 rounded-panel border border-line bg-canvas p-3"
              >
                <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_180px_auto] sm:items-end">
                  <label className="grid gap-1 text-sm font-medium">
                    Mốc bắt đầu #{index + 1}
                    <input
                      type="datetime-local"
                      className={input}
                      disabled={disabled}
                      aria-invalid={!!errors[fieldKey]}
                      value={row.startAt}
                      onChange={(event) => {
                        const next = value.recurringSchedules.map((item, i) =>
                          i === index
                            ? {
                                ...item,
                                startAt: event.target.value,
                                offset: undefined,
                              }
                            : item,
                        );
                        onChange({ ...value, recurringSchedules: next });
                      }}
                    />
                  </label>
                  <label className="grid gap-1 text-sm font-medium">
                    Tần suất
                    <select
                      className={input}
                      disabled={disabled}
                      value={row.frequency}
                      onChange={(event) => {
                        const next = value.recurringSchedules.map((item, i) =>
                          i === index
                            ? {
                                ...item,
                                frequency: event.target
                                  .value as RecurringFrequency,
                              }
                            : item,
                        );
                        onChange({ ...value, recurringSchedules: next });
                      }}
                    >
                      {recurringFrequencies.map((freq) => (
                        <option key={freq} value={freq}>
                          {frequencyLabels[freq]}
                        </option>
                      ))}
                    </select>
                  </label>
                  <button
                    type="button"
                    className={`${secondary} hover:border-danger hover:text-danger`}
                    disabled={disabled || value.recurringSchedules.length <= 1}
                    aria-label={`Xóa mốc lặp ${index + 1}`}
                    onClick={() =>
                      onChange({
                        ...value,
                        recurringSchedules: value.recurringSchedules.filter(
                          (_, i) => i !== index,
                        ),
                      })
                    }
                  >
                    <Trash2 size={15} aria-hidden="true" />
                  </button>
                </div>
                {rowOffsets && rowOffsets.length > 1 && (
                  <label className="grid gap-1 text-xs font-medium text-warning">
                    Chọn độ lệch UTC:
                    <select
                      className={input}
                      value={row.offset ?? ""}
                      onChange={(event) => {
                        const next = value.recurringSchedules.map((item, i) =>
                          i === index
                            ? { ...item, offset: event.target.value }
                            : item,
                        );
                        onChange({ ...value, recurringSchedules: next });
                      }}
                    >
                      <option value="">Chọn độ lệch UTC</option>
                      {rowOffsets.map((offset) => (
                        <option key={offset} value={offset}>
                          {offset}
                        </option>
                      ))}
                    </select>
                  </label>
                )}
                {errors[fieldKey] && (
                  <p role="alert" className="text-sm text-danger">
                    {errors[fieldKey]}
                  </p>
                )}
              </div>
            );
          })}

          <label className="grid gap-1 text-sm font-medium">
            Mốc kết thúc chung (tùy chọn)
            <input
              type="datetime-local"
              className={input}
              disabled={disabled}
              aria-invalid={!!errors.recurringEndAt}
              value={value.recurringEndAt}
              onChange={(event) =>
                onChange({
                  ...value,
                  recurringEndAt: event.target.value,
                  recurringEndOffset: undefined,
                })
              }
            />
            <span className="text-xs font-normal text-muted">
              Để trống nếu lịch lặp không giới hạn ngày kết thúc.
            </span>
          </label>
          {offsetOptions.recurringEndAt &&
            offsetOptions.recurringEndAt.length > 1 && (
              <label className="grid gap-1 text-xs font-medium text-warning">
                Chọn độ lệch UTC cho mốc kết thúc:
                <select
                  className={input}
                  value={value.recurringEndOffset ?? ""}
                  onChange={(event) =>
                    onChange({
                      ...value,
                      recurringEndOffset: event.target.value,
                    })
                  }
                >
                  <option value="">Chọn độ lệch UTC</option>
                  {offsetOptions.recurringEndAt.map((offset) => (
                    <option key={offset} value={offset}>
                      {offset}
                    </option>
                  ))}
                </select>
              </label>
            )}
          {errors.recurringEndAt && (
            <p role="alert" className="text-sm text-danger">
              {errors.recurringEndAt}
            </p>
          )}
        </div>
      )}
    </div>
  );
}
