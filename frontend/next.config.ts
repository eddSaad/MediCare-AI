import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // Self-contained server for the Docker image (.next/standalone)
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
};

export default nextConfig;
