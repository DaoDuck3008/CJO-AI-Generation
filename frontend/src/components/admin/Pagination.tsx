"use client";

import {
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
} from "lucide-react";

interface PaginationProps {
  page: number;
  totalPages?: number;
  totalItems?: number;
  pageSize?: number;
  onPageChange?: (page: number) => void;
  previous?: () => void;
  next?: () => void;
  first?: () => void;
}

const navBtn =
  "inline-flex size-8 items-center justify-center rounded-control border border-line bg-surface text-foreground hover:border-primary hover:bg-primary-soft hover:text-primary disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:border-line disabled:hover:bg-surface disabled:hover:text-foreground";

function buildPageRange(
  current: number,
  total: number,
): (number | "ellipsis")[] {
  if (total <= 7) {
    return Array.from({ length: total }, (_, i) => i + 1);
  }
  const pages: (number | "ellipsis")[] = [1];
  const left = Math.max(2, current - 1);
  const right = Math.min(total - 1, current + 1);

  if (left > 2) pages.push("ellipsis");
  for (let i = left; i <= right; i++) pages.push(i);
  if (right < total - 1) pages.push("ellipsis");
  pages.push(total);
  return pages;
}

export function Pagination({
  page,
  totalPages,
  totalItems,
  pageSize,
  onPageChange,
  previous,
  next,
  first,
}: PaginationProps) {
  const hasKnownTotal =
    typeof totalPages === "number" &&
    totalPages >= 1 &&
    typeof onPageChange === "function";

  const safePage = hasKnownTotal
    ? Math.min(Math.max(1, page), totalPages)
    : Math.max(1, page);

  const rangeLabel = (() => {
    if (
      hasKnownTotal &&
      typeof totalItems === "number" &&
      typeof pageSize === "number"
    ) {
      if (totalItems === 0) return "0 mục";
      const start = (safePage - 1) * pageSize + 1;
      const end = Math.min(totalItems, safePage * pageSize);
      return `Hiển thị ${start}–${end} / ${totalItems} · Trang ${safePage}/${totalPages}`;
    }
    if (hasKnownTotal) {
      return `Trang ${safePage} / ${totalPages}`;
    }
    return `Trang ${safePage}`;
  })();

  const pageNumbers = hasKnownTotal ? buildPageRange(safePage, totalPages) : [];

  return (
    <nav
      aria-label="Phân trang"
      className="flex flex-wrap items-center justify-between gap-3 border-t border-line px-4 py-2.5"
    >
      <span className="text-xs text-muted">{rangeLabel}</span>
      <div className="flex items-center gap-1">
        <button
          type="button"
          className={navBtn}
          aria-label="Trang đầu"
          title="Trang đầu"
          disabled={hasKnownTotal ? safePage <= 1 : safePage <= 1 || !first}
          onClick={() => (hasKnownTotal ? onPageChange(1) : first?.())}
        >
          <ChevronsLeft size={15} aria-hidden="true" />
        </button>

        <button
          type="button"
          className={navBtn}
          aria-label="Trang trước"
          title="Trang trước"
          disabled={hasKnownTotal ? safePage <= 1 : !previous}
          onClick={() =>
            hasKnownTotal ? onPageChange(safePage - 1) : previous?.()
          }
        >
          <ChevronLeft size={15} aria-hidden="true" />
        </button>

        {hasKnownTotal ? (
          pageNumbers.map((item, idx) =>
            item === "ellipsis" ? (
              <span
                key={`ellipsis-${idx}`}
                className="px-1.5 text-xs text-muted select-none"
                aria-hidden="true"
              >
                …
              </span>
            ) : (
              <button
                key={item}
                type="button"
                aria-label={`Trang ${item}`}
                aria-current={item === safePage ? "page" : undefined}
                onClick={() => onPageChange(item)}
                className={`inline-flex min-w-8 h-8 items-center justify-center rounded-control border px-2 text-xs font-medium transition-colors ${
                  item === safePage
                    ? "border-primary bg-primary text-white"
                    : "border-line bg-surface text-foreground hover:border-primary hover:bg-primary-soft hover:text-primary"
                }`}
              >
                {item}
              </button>
            ),
          )
        ) : (
          <span
            aria-current="page"
            className="inline-flex min-w-8 h-8 items-center justify-center rounded-control border border-primary bg-primary px-2 text-xs font-semibold text-white"
          >
            {safePage}
          </span>
        )}

        <button
          type="button"
          className={navBtn}
          aria-label="Trang sau"
          title="Trang sau"
          disabled={hasKnownTotal ? safePage >= totalPages : !next}
          onClick={() =>
            hasKnownTotal ? onPageChange(safePage + 1) : next?.()
          }
        >
          <ChevronRight size={15} aria-hidden="true" />
        </button>

        {hasKnownTotal && (
          <button
            type="button"
            className={navBtn}
            aria-label="Trang cuối"
            title="Trang cuối"
            disabled={safePage >= totalPages}
            onClick={() => onPageChange(totalPages)}
          >
            <ChevronsRight size={15} aria-hidden="true" />
          </button>
        )}
      </div>
    </nav>
  );
}
