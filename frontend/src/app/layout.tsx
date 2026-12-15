import type { Metadata } from "next";
import type { ReactNode } from "react";
import { Sidebar } from "@/shared/ui/sidebar";
import { QueryProvider } from "@/shared/api/query-provider";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "CJO", template: "%s | CJO" },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    // Browser extensions can add attributes such as mdl-js before React hydrates.
    // Limit tolerance to the document element so component mismatches remain visible.
    <html lang="vi" suppressHydrationWarning>
      <body>
        <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-30 focus:rounded-lg focus:bg-white focus:px-4 focus:py-2">
          Đến nội dung
        </a>
        <div className="flex min-h-dvh">
          <Sidebar />
          <main id="main" className="min-w-0 flex-1 px-4 py-10 sm:px-8 lg:px-12">
            <div className="mx-auto max-w-6xl"><QueryProvider>{children}</QueryProvider></div>
          </main>
        </div>
      </body>
    </html>
  );
}
