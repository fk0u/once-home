import type { NextConfig } from "next";

// A static export: nginx serves out/ and proxies /api/ to the control plane (server/), so the site needs no Node
// process in production. /admin is a static shell too; its data comes from the login-protected /api/admin/*.
const nextConfig: NextConfig = {
  output: "export",
  devIndicators: false,
  reactStrictMode: false, // the page scripts wire the server-rendered DOM once
  trailingSlash: false,
  images: { unoptimized: true },
  // `npm run dev` talks to a local control plane (cd server && npm start) for /api/*.
  ...(process.env.NODE_ENV === "development" && {
    async rewrites() {
      return [{ source: "/api/:path*", destination: (process.env.ONCE_API || "http://127.0.0.1:3140") + "/api/:path*" }];
    },
  }),
};
export default nextConfig;
