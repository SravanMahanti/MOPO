import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Standalone output for the Docker image (mopo-web/Dockerfile).
  // Vercel ignores this and builds normally.
  output: "standalone",
};

export default nextConfig;
