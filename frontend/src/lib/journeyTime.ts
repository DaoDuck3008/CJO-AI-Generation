import { journeysApi, readJourneyProblem } from "@/lib/api/journeys";

export const DEFAULT_JOURNEY_TIME_ZONE = "Asia/Ho_Chi_Minh";

const FALLBACK_TIME_ZONES = [
  "Asia/Ho_Chi_Minh",
  "Asia/Bangkok",
  "Asia/Singapore",
  "Asia/Tokyo",
  "Asia/Seoul",
  "UTC",
  "Europe/London",
  "America/New_York",
];

export function listJourneyTimeZones(): string[] {
  const supported =
    typeof Intl !== "undefined" && "supportedValuesOf" in Intl
      ? (Intl.supportedValuesOf("timeZone") as string[])
      : FALLBACK_TIME_ZONES;
  const set = new Set([DEFAULT_JOURNEY_TIME_ZONE, ...supported]);
  return [...set];
}

function partsInTimeZone(iso: string, timeZone: string) {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return null;
  const formatter = new Intl.DateTimeFormat("en-CA", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hourCycle: "h23",
  });
  const map: Record<string, string> = {};
  for (const part of formatter.formatToParts(date)) {
    if (part.type !== "literal") {
      map[part.type] = part.value;
    }
  }
  return map;
}

/** Hiển thị thời điểm UTC theo múi giờ của Journey bằng `Intl.DateTimeFormat`. */
export function formatInstantInTimeZone(
  iso: string | null | undefined,
  timeZone: string,
): string {
  if (!iso) return "—";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat("vi-VN", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).format(date);
}

/** Chuyển thời điểm UTC sang chuỗi `YYYY-MM-DDTHH:mm` theo múi giờ Journey cho `<input type="datetime-local">`. */
export function toJourneyLocalInput(
  iso: string | null | undefined,
  timeZone: string,
): string {
  if (!iso) return "";
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(iso.trim())) {
    return iso.trim().slice(0, 16);
  }
  const parts = partsInTimeZone(iso, timeZone);
  if (!parts) return "";
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}`;
}

export type ResolvedJourneyTime =
  | { ok: true; utcIso: string }
  | { ok: false; message: string; availableOffsets?: string[] };

/** Đổi thời điểm địa phương theo múi giờ Journey sang ISO UTC qua API backend. */
export async function resolveJourneyLocalTime(params: {
  timeZone: string;
  localDateTime: string;
  offset?: string;
}): Promise<ResolvedJourneyTime> {
  const normalized =
    params.localDateTime.length === 16
      ? `${params.localDateTime}:00`
      : params.localDateTime;
  try {
    const resolved = await journeysApi.resolveTime({
      timeZone: params.timeZone,
      localDateTime: normalized,
      offset: params.offset,
    });
    return { ok: true, utcIso: resolved.utcIso };
  } catch (error) {
    const issue = readJourneyProblem(error);
    return {
      ok: false,
      message: issue.message,
      availableOffsets: issue.availableOffsets,
    };
  }
}
