/** Khung chờ cho bảng và panel trong lúc tải dữ liệu. */
export function Skeleton({
  label,
  rows = 4,
}: {
  label: string;
  rows?: number;
}) {
  return (
    <div role="status" className="space-y-3 p-4">
      <span className="sr-only">{label}</span>
      {Array.from({ length: rows }, (_, index) => (
        <div
          key={index}
          aria-hidden="true"
          className="h-5 animate-pulse rounded bg-neutral-soft motion-reduce:animate-none"
        />
      ))}
    </div>
  );
}
