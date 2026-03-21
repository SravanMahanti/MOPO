"use client";

import { useState, useEffect } from "react";
import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Globe, ExternalLink } from "lucide-react";
import { api } from "@/lib/api";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface WatchProvider {
  providerId: number;
  providerName: string;
  logoUrl?: string;
  displayPriority: number;
}

interface ProviderOffer {
  providers: WatchProvider[];
  type: "stream" | "rent" | "buy";
  isoCountry?: string;
}

interface WatchProvidersData {
  movie: {
    title: string;
  };
  results: Record<string, ProviderOffer>;
}

const COUNTRIES = [
  { code: "US", label: "United States" },
  { code: "GB", label: "United Kingdom" },
  { code: "CA", label: "Canada" },
  { code: "AU", label: "Australia" },
  { code: "IN", label: "India" },
  { code: "DE", label: "Germany" },
  { code: "FR", label: "France" },
  { code: "JP", label: "Japan" },
];

const typeColors: Record<string, string> = {
  stream: "bg-blue-500/20 text-blue-300 border-blue-500/30",
  rent: "bg-orange-500/20 text-orange-300 border-orange-500/30",
  buy: "bg-green-500/20 text-green-300 border-green-500/30",
};

const typeLabels: Record<string, string> = {
  stream: "Stream",
  rent: "Rent",
  buy: "Buy",
};

const container = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.05 },
  },
};

const item = {
  hidden: { opacity: 0, y: 10 },
  show: { opacity: 1, y: 0 },
};

export function WatchProviders({ movieId, className }: { movieId: number | string; className?: string }) {
  const [country, setCountry] = useState("US");

  const { data, isLoading, error } = useQuery({
    queryKey: ["watch-providers", movieId, country],
    queryFn: () =>
      api.get<WatchProvidersData>(
        `/api/v1/watch-providers/movie/${movieId}`,
        { params: { country } }
      ),
  });

  const providers = data?.results?.[country];

  if (error) {
    return (
      <Card className={cn("border-[var(--mopo-border)]", className)}>
        <CardContent className="pt-6">
          <div className="text-center py-8">
            <p className="text-[var(--mopo-text-secondary)]">
              Watch provider information not available
            </p>
          </div>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card className={cn("border-[var(--mopo-border)]", className)}>
      <CardHeader className="border-b border-[var(--mopo-border)]">
        <div className="flex items-center justify-between">
          <CardTitle className="flex items-center gap-2">
            <Globe className="h-5 w-5 text-[var(--mopo-primary)]" />
            Where to Watch
          </CardTitle>
          <div className="flex items-center gap-2">
            <label className="text-xs font-medium text-[var(--mopo-text-secondary)]">Country:</label>
            <select
              value={country}
              onChange={(e) => setCountry(e.target.value)}
              className="px-2 py-1 text-xs rounded-md border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)]"
            >
              {COUNTRIES.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.label}
                </option>
              ))}
            </select>
          </div>
        </div>
      </CardHeader>

      <CardContent className="pt-6 space-y-8">
        {isLoading ? (
          <div className="space-y-6">
            {[1, 2, 3].map((i) => (
              <div key={i}>
                <Skeleton className="h-4 w-20 mb-3" />
                <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3">
                  {[1, 2, 3, 4].map((j) => (
                    <Skeleton key={j} className="aspect-square rounded-lg" />
                  ))}
                </div>
              </div>
            ))}
          </div>
        ) : !providers || (
          !providers.providers ||
          providers.providers.length === 0
        ) ? (
          <div className="text-center py-12">
            <p className="text-[var(--mopo-text-secondary)]">
              No streaming information available for your region
            </p>
          </div>
        ) : (
          <motion.div
            variants={container}
            initial="hidden"
            animate="show"
            className="space-y-6"
          >
            {/* Stream Section */}
            {providers.providers && providers.providers.length > 0 && (
              <motion.div variants={item}>
                <div className="flex items-center gap-2 mb-3">
                  <Badge className={cn("text-xs font-semibold", typeColors["stream"])}>
                    {typeLabels["stream"]}
                  </Badge>
                </div>
                <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-3">
                  {providers.providers
                    .sort((a, b) => a.displayPriority - b.displayPriority)
                    .map((provider) => (
                      <motion.a
                        key={provider.providerId}
                        href="#"
                        variants={item}
                        whileHover={{ scale: 1.05 }}
                        className="group relative"
                      >
                        <div className="relative aspect-square rounded-lg overflow-hidden border-2 border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/50 transition-all bg-[var(--mopo-input-bg)] flex items-center justify-center group-hover:shadow-lg group-hover:shadow-[var(--mopo-primary)]/20">
                          {provider.logoUrl ? (
                            <img
                              src={provider.logoUrl}
                              alt={provider.providerName}
                              className="w-full h-full object-cover p-2"
                            />
                          ) : (
                            <span className="text-[10px] font-semibold text-center px-2 text-[var(--mopo-text-secondary)]">
                              {provider.providerName}
                            </span>
                          )}
                          <div className="absolute inset-0 bg-gradient-to-t from-black/60 to-transparent opacity-0 group-hover:opacity-100 transition-opacity flex items-end p-2">
                            <ExternalLink className="h-4 w-4 text-white" />
                          </div>
                        </div>
                        <p className="mt-2 text-xs font-medium text-[var(--mopo-text-secondary)] text-center group-hover:text-white transition-colors truncate">
                          {provider.providerName}
                        </p>
                      </motion.a>
                    ))}
                </div>
              </motion.div>
            )}
          </motion.div>
        )}

        {/* JustWatch Attribution */}
        <div className="text-center pt-4 border-t border-[var(--mopo-border)]">
          <p className="text-xs text-[var(--mopo-muted)]">
            Watch provider information powered by{" "}
            <a
              href="https://www.justwatch.com"
              target="_blank"
              rel="noopener noreferrer"
              className="text-[var(--mopo-primary)] hover:underline font-medium"
            >
              JustWatch
            </a>
          </p>
        </div>
      </CardContent>
    </Card>
  );
}
