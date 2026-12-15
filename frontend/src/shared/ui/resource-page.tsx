import type { ReactNode } from "react";

export function ResourcePage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">{title}</h1>
      <section className="rounded-2xl border border-line bg-white p-6 sm:p-8">
        {children}
      </section>
    </>
  );
}
