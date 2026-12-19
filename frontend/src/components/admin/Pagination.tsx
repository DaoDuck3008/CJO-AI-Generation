"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { secondary } from "@/components/ui/styles";

interface PaginationProps {
  page: number;
  previous?: () => void;
  next?: () => void;
}

export function Pagination({ page, previous, next }: PaginationProps) {
  return (
    <nav
      aria-label="Phân trang"
      className="flex flex-wrap items-center justify-between gap-3 border-t border-line px-4 py-2.5"
    >
      <span className="text-xs text-muted">Trang {page}</span>
      <div className="flex gap-1.5">
        <button
          type="button"
          className={secondary}
          onClick={previous}
          disabled={!previous}
        >
          <ChevronLeft size={15} aria-hidden="true" />
          Trang trước
        </button>
        <button
          type="button"
          className={secondary}
          onClick={next}
          disabled={!next}
        >
          Trang sau
          <ChevronRight size={15} aria-hidden="true" />
        </button>
      </div>
    </nav>
  );
}
