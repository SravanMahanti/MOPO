import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Standalone output for the Docker image (mopo-web/Dockerfile).
  // Vercel ignores this and builds normally.
  output: "standalone",

  // Production (Vercel): proxy /api to the Render backend so auth cookies
  // stay first-party (same-site). Without this, the browser treats the
  // Vercel frontend and the Render backend as different sites, the CSRF
  // cookie cannot travel between them, and every login is rejected (403).
  // Local dev is unaffected: frontend and backend share host "localhost",
  // so cookies already work there.
  async rewrites() {
    if (process.env.VERCEL !== "1") return [];
    return [
      {
        source: "/api/:path*",
        destination: "https://mopo-backend.onrender.com/api/:path*",
      },
    ];
  },
};

export default nextConfig;
