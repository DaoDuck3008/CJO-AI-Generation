import type { Metadata } from "next";
import type { ReactNode } from "react";
import { Sidebar } from "@/shared/ui/sidebar";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "CJO", template: "%s | CJO" },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="vi">
      <body>
        <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-30 focus:rounded-lg focus:bg-white focus:px-4 focus:py-2">
          Đến nội dung
        </a>
        <div className="flex min-h-dvh">
          <Sidebar />
          <main id="main" className="min-w-0 flex-1 px-4 py-10 sm:px-8 lg:px-12">
            <div className="mx-auto max-w-6xl">{children}</div>
          </main>
        </div>
      </body>
    </html>
  );
}
