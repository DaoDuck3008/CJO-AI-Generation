export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly problem: unknown,
  ) {
    super(`API trả về HTTP ${status}`);
    this.name = "ApiError";
  }
}

/** Gọi Spring Boot qua Next.js từ trình duyệt. Đặt Content-Type JSON ở nơi tạo request. */
export async function apiRequest<T>(
  path: `/api/${string}`,
  options?: RequestInit,
): Promise<T | undefined> {
  const response = await fetch(path, options);

  if (!response.ok) {
    const problem: unknown = await response.json().catch(() => null);
    throw new ApiError(response.status, problem);
  }

  if (response.status === 204 || response.status === 205) return undefined;

  return response.json() as Promise<T>;
}
