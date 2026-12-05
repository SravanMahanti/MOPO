"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation } from "@tanstack/react-query";
import { Gift, Check } from "lucide-react";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type { Campaign } from "@/lib/types";
import { Button } from "@/components/ui/button";

/**
 * Step 5 — a real campaign card, rendered from GET /api/v1/campaigns
 * (liveCampaigns). Used on the homepage and on movie pages. Entering is
 * an account action: an anonymous visitor gets a gentle inline sign-in
 * note, never a login redirect.
 */
export function CampaignCard({ campaign }: { campaign: Campaign }) {
  const user = useAuthStore((s) => s.user);
  const [entered, setEntered] = useState(false);
  const [authNote, setAuthNote] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const enterMutation = useMutation({
    mutationFn: () =>
      api.post(`/api/v1/campaigns/${campaign.id}/enter`, {
        actionType: "ONE_CLICK_ENTER",
      }),
    onSuccess: () => {
      setEntered(true);
      setError(null);
    },
    onError: (e: Error) => setError(e.message || "Could not enter this giveaway."),
  });

  const onEnter = () => {
    setError(null);
    if (!user) {
      setAuthNote(true);
      return;
    }
    enterMutation.mutate();
  };

  return (
    <article className="flex min-w-0 flex-col overflow-hidden rounded-2xl border border-[#2A2A2A] bg-[#141414] transition-colors hover:border-[#E50914]">
      <Link href={`/b2c/campaigns/${campaign.id}`} className="group block">
        <div className="relative aspect-video w-full overflow-hidden bg-[#1A1A1A]">
          {campaign.imageUrl ? (
            <img
              src={campaign.imageUrl}
              alt={campaign.title}
              loading="lazy"
              className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
            />
          ) : (
            <div className="flex h-full w-full items-center justify-center">
              <Gift className="h-10 w-10 text-[#A8A29A]" />
            </div>
          )}
          <span className="absolute left-3 top-3 rounded-full bg-[#E50914] px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wide text-white">
            Giveaway
          </span>
        </div>
        <div className="p-4">
          <h3 className="font-semibold text-[#F5F1E8] group-hover:text-[#E50914]">
            {campaign.title}
          </h3>
          {campaign.prizeDescription && (
            <p className="mt-1 text-sm text-[#A8A29A]">{campaign.prizeDescription}</p>
          )}
          {campaign.movieTitle && (
            <p className="mt-1 text-xs font-medium uppercase tracking-wide text-[#E8B84B]">
              {campaign.movieTitle}
            </p>
          )}
        </div>
      </Link>
      <div className="mt-auto px-4 pb-4">
        {entered ? (
          <p className="inline-flex items-center gap-1.5 rounded-full bg-[#E8B84B]/15 px-3 py-2 text-sm font-semibold text-[#E8B84B]">
            <Check className="h-4 w-4" /> You&apos;re entered!
          </p>
        ) : (
          <Button
            onClick={onEnter}
            loading={enterMutation.isPending}
            className="w-full justify-center"
          >
            <Gift className="h-4 w-4" /> Enter giveaway
          </Button>
        )}
        {authNote && !user && (
          <p className="mt-2 rounded-lg border border-[#2A2A2A] bg-black/40 px-3 py-2 text-xs leading-relaxed text-[#A8A29A]">
            Sign in to enter this giveaway.{" "}
            <Link href="/auth/login" className="font-semibold text-[#E50914] hover:underline">
              Sign in
            </Link>
          </p>
        )}
        {error && <p className="mt-2 text-xs text-[#E50914]">{error}</p>}
      </div>
    </article>
  );
}
