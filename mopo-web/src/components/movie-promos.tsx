"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { motion } from "framer-motion";
import { Gift, Megaphone, Clapperboard } from "lucide-react";
import { publicGet } from "@/lib/api";
import type { ApiResponse, Campaign, Promotion } from "@/lib/types";
import { CampaignCard } from "@/components/campaign-card";

/**
 * Step 5 — "Giveaways for this movie" and "Promotions for this movie" on
 * the movie detail page. Both are public reads via publicGet; entering a
 * giveaway is handled by CampaignCard (account action with an inline
 * sign-in note, never a login redirect). Both sections hide themselves
 * when there is nothing for this movie — no fake cards.
 */

export function MovieGiveawaysSection({
  movieId,
}: {
  movieId: string | number;
}) {
  const { data } = useQuery({
    queryKey: ["campaigns-live"],
    queryFn: () =>
      publicGet<ApiResponse<{ liveCampaigns: Campaign[]; allCampaigns: Campaign[] }>>(
        "/api/v1/campaigns",
      ),
  });

  const giveaways = (data?.data?.liveCampaigns ?? []).filter(
    (c) => String(c.movieId) === String(movieId),
  );
  if (giveaways.length === 0) return null;

  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: 0.3 }}
      aria-label="Giveaways for this movie"
    >
      <h2 className="mb-4 flex items-center gap-2 text-xl font-bold">
        <Gift className="h-5 w-5 text-[var(--mopo-primary)]" /> Giveaways for this movie
      </h2>
      <div className="grid grid-cols-1 gap-4 min-[480px]:grid-cols-2 lg:grid-cols-3">
        {giveaways.map((c) => (
          <CampaignCard key={c.id} campaign={c} />
        ))}
      </div>
    </motion.section>
  );
}

function typeLabel(raw?: string | null): string {
  if (!raw) return "Promotion";
  const normalized = raw.replace(/_/g, " ").toLowerCase();
  if (normalized === "tv appearance") return "TV";
  if (normalized === "instagram post") return "Post";
  if (normalized === "instagram reel") return "Reel";
  return normalized.replace(/\b\w/g, (c) => c.toUpperCase());
}

export function MoviePromotionsSection({
  movieId,
}: {
  movieId: string | number;
}) {
  const { data } = useQuery({
    queryKey: ["movie-promotions", movieId],
    queryFn: () =>
      publicGet<ApiResponse<Promotion[]>>("/api/v1/promotions/public", { movieId }),
  });

  const promotions = data?.data ?? [];
  if (promotions.length === 0) return null;

  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ delay: 0.32 }}
      aria-label="Promotions for this movie"
    >
      <h2 className="mb-4 flex items-center gap-2 text-xl font-bold">
        <Megaphone className="h-5 w-5 text-[var(--mopo-primary)]" /> Promotions for this movie
      </h2>
      <div className="grid grid-cols-1 gap-4 min-[480px]:grid-cols-2 lg:grid-cols-3">
        {promotions.map((p) => (
          <article
            key={p.id}
            className="flex min-w-0 flex-col overflow-hidden rounded-[var(--radius-lg)] border border-[var(--mopo-border)] bg-[var(--mopo-card-bg-start)]"
          >
            <div className="relative aspect-video w-full overflow-hidden bg-[var(--mopo-input-bg)]">
              {p.imageUrl ? (
                <img
                  src={p.imageUrl}
                  alt={p.title}
                  loading="lazy"
                  className="h-full w-full object-cover object-top"
                />
              ) : (
                <div className="flex h-full w-full items-center justify-center">
                  <Clapperboard className="h-8 w-8 text-[var(--mopo-muted)]" />
                </div>
              )}
              <span className="absolute left-3 top-3 rounded-full bg-black/70 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-[#E8B84B]">
                {typeLabel(p.type)}
              </span>
            </div>
            <div className="p-3">
              <h3 className="text-sm font-semibold leading-snug">{p.title}</h3>
              {p.description && (
                <p className="mt-1 line-clamp-2 text-sm text-[var(--mopo-muted)]">{p.description}</p>
              )}
              {p.ownerName && (
                <p className="mt-1 text-xs text-[var(--mopo-muted)]">by {p.ownerName}</p>
              )}
            </div>
          </article>
        ))}
      </div>
    </motion.section>
  );
}

export function MoviePromotionsLink() {
  return (
    <Link
      href="/#promotions"
      className="text-sm font-semibold text-[var(--mopo-primary)] hover:underline"
    >
      See all promotions →
    </Link>
  );
}
