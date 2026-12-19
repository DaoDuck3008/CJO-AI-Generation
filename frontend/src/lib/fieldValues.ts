import type { Field, FieldType } from "@/lib/api/profiles";

export const fieldInputNotes: Record<FieldType, string> = {
  TEXT: "Chuỗi ký tự bất kỳ. VD: VIP",
  INTEGER: "Số nguyên, không dùng dấu chấm/phẩy. VD: 10, -5",
  DECIMAL: "Số thập phân dùng dấu chấm (.), tối đa 6 số lẻ. VD: 125000.5",
  BOOLEAN: "Chọn Đúng hoặc Sai",
  DATE: "Chọn ngày hoặc nhập Ngày-Tháng-Năm. VD: 30-12-2026",
  DATETIME:
    "Chọn ngày giờ theo múi giờ máy tính (hoặc nhập DD-MM-YYYY HH:mm). VD: 15-01-2027 09:00",
};

const pad2 = (n: number) => String(n).padStart(2, "0");

/** Định dạng độ lệch UTC của máy tính người dùng tại thời điểm `date`, ví dụ `+07:00`. */
function formatLocalOffset(date: Date): string {
  const totalMinutes = -date.getTimezoneOffset();
  const sign = totalMinutes >= 0 ? "+" : "-";
  const abs = Math.abs(totalMinutes);
  return `${sign}${pad2(Math.floor(abs / 60))}:${pad2(abs % 60)}`;
}

function isValidCalendarDate(
  year: number,
  month: number,
  day: number,
): boolean {
  const probe = new Date(year, month - 1, day);
  return (
    probe.getFullYear() === year &&
    probe.getMonth() === month - 1 &&
    probe.getDate() === day
  );
}

/** Chuyển chuỗi ngày kiểu VN (`DD-MM-YYYY` hoặc `DD/MM/YYYY`) sang `YYYY-MM-DD`. */
export function normalizeDateInput(raw: string): string {
  const value = raw.trim();
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return value;
  }
  const vnMatch = /^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$/.exec(value);
  if (!vnMatch) {
    return raw;
  }
  const day = Number(vnMatch[1]);
  const month = Number(vnMatch[2]);
  const year = Number(vnMatch[3]);
  if (!isValidCalendarDate(year, month, day)) {
    return raw;
  }
  return `${String(year).padStart(4, "0")}-${pad2(month)}-${pad2(day)}`;
}

/** Chuyển giá trị ngày sang định dạng `YYYY-MM-DD` cho `<input type="date">`. */
export function toDateInputValue(stored: string): string {
  const normalized = normalizeDateInput(stored);
  return /^\d{4}-\d{2}-\d{2}$/.test(normalized) ? normalized : stored;
}

/**
 * Chuyển chuỗi ngày giờ từ `<input type="datetime-local">` hoặc kiểu VN (`DD-MM-YYYY HH:mm[:ss]`)
 * sang chuẩn ISO-8601 kèm múi giờ máy tính người dùng (ví dụ `2027-01-15T09:00:00+07:00`).
 */
export function normalizeDateTimeInput(raw: string): string {
  const value = raw.trim();
  if (!value) {
    return raw;
  }
  if (/(?:Z|[+-]\d{2}:\d{2}|\[[^\]]+\])$/i.test(value)) {
    return value;
  }

  let year: number;
  let month: number;
  let day: number;
  let hour: number;
  let minute: number;
  let second: number;

  const isoLocal =
    /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?$/.exec(value);
  const vnLocal =
    /^(\d{1,2})[-/](\d{1,2})[-/](\d{4})[T ](\d{1,2}):(\d{2})(?::(\d{2}))?$/.exec(
      value,
    );

  if (isoLocal) {
    year = Number(isoLocal[1]);
    month = Number(isoLocal[2]);
    day = Number(isoLocal[3]);
    hour = Number(isoLocal[4]);
    minute = Number(isoLocal[5]);
    second = isoLocal[6] ? Number(isoLocal[6]) : 0;
  } else if (vnLocal) {
    day = Number(vnLocal[1]);
    month = Number(vnLocal[2]);
    year = Number(vnLocal[3]);
    hour = Number(vnLocal[4]);
    minute = Number(vnLocal[5]);
    second = vnLocal[6] ? Number(vnLocal[6]) : 0;
  } else {
    return raw;
  }

  if (
    !isValidCalendarDate(year, month, day) ||
    hour > 23 ||
    minute > 59 ||
    second > 59
  ) {
    return raw;
  }

  const localDate = new Date(year, month - 1, day, hour, minute, second);
  const offset = formatLocalOffset(localDate);
  return `${String(year).padStart(4, "0")}-${pad2(month)}-${pad2(day)}T${pad2(hour)}:${pad2(minute)}:${pad2(second)}${offset}`;
}

/** Chuyển chuỗi ISO-8601 từ API sang giá trị local cho `<input type="datetime-local">`. */
export function toDateTimeLocalInputValue(stored: string): string {
  const value = stored.trim();
  if (!value) {
    return "";
  }
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(value)) {
    return value;
  }
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) {
    return stored;
  }
  const base = `${parsed.getFullYear()}-${pad2(parsed.getMonth() + 1)}-${pad2(parsed.getDate())}T${pad2(parsed.getHours())}:${pad2(parsed.getMinutes())}`;
  return parsed.getSeconds() > 0
    ? `${base}:${pad2(parsed.getSeconds())}`
    : base;
}

/** Chuẩn hóa giá trị nhập theo kiểu `CDPField` trước khi gửi lên backend. */
export function normalizeFieldValue(type: FieldType, raw: string): string {
  switch (type) {
    case "DATE":
      return normalizeDateInput(raw);
    case "DATETIME":
      return normalizeDateTimeInput(raw);
    default:
      return raw;
  }
}

export function normalizeAttributes(
  attributes: Record<string, string>,
  fields: Field[],
): Record<string, string> {
  const byCode = new Map(fields.map((field) => [field.code, field]));
  const result: Record<string, string> = {};
  for (const [code, value] of Object.entries(attributes)) {
    const field = byCode.get(code);
    result[code] = field ? normalizeFieldValue(field.type, value) : value;
  }
  return result;
}
