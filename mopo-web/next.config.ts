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
  // Backend moved to the US (Oregon) Dec 5, 2026: Google's Gemini API
  // rejects calls from Render's Singapore egress IPs, so the backend now
  // runs at mopo-backend-us.onrender.com. Old Singapore service kept as-is.
  async rewrites() {
    if (process.env.VERCEL !== "1") return [];
    return [
      {
        source: "/api/:path*",
        destination: "https://mopo-backend-us.onrender.com/api/:path*",
      },
    ];
  },
};

export default nextConfig;
