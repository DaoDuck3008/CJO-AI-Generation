import type { Metadata } from "next";
import type { ReactNode } from "react";
import { QueryProvider } from "@/components/providers/QueryProvider";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "CJO", template: "%s | CJO" },
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    // Extensions can change attributes on html before hydration.
    <html lang="vi" suppressHydrationWarning>
      <body>
        <QueryProvider>{children}</QueryProvider>
      </body>
    </html>
  );
}
