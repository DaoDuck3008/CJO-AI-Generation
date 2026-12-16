import type { NextConfig } from "next";

const backendOrigin = process.env.CJO_API_ORIGIN ?? "http://127.0.0.1:8085";

const config: NextConfig = {
  async rewrites() {
    return [
      { source: "/api/:path*", destination: `${backendOrigin}/api/:path*` },
    ];
  },
};

export default config;
