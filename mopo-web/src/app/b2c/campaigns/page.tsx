"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Trophy, Clock, Users, Gift, ChevronRight, Ticket,
} from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import type { ApiResponse, Campaign } from "@/lib/types";
import { Card, CardContent } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

function CountdownTimer({ endDate }: { endDate: string }) {
  const [timeLeft, setTimeLeft] = useState("");

  useEffect(() => {
    const calc = () => {
      const diff = new Date(endDate).getTime() - Date.now();
      if (diff <= 0) {
        setTimeLeft("Ended");
        return;
      }
      const d = Math.floor(diff / 86400000);
      const h = Math.floor((diff % 86400000) / 3600000);
      const m = Math.floor((diff % 3600000) / 60000);
      if (d > 0) setTimeLeft(`${d}d ${h}h`);
      else if (h > 0) setTimeLeft(`${h}h ${m}m`);
      else setTimeLeft(`${m}m`);
    };
    calc();
    const interval = setInterval(calc, 60000);
    return () => clearInterval(interval);
  }, [endDate]);

  return (
    <div className="flex items-center gap-1 text-xs font-semibold">
      <Clock className="h-3 w-3" />
      <span>{timeLeft}</span>
    </div>
  );
}

const statusVariant: Record<string, "success" | "warning" | "danger" | "secondary"> = {
  ACTIVE: "success",
  UPCOMING: "warning",
  ENDED: "danger",
  CANCELLED: "danger",
};

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};
const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4 } },
};

type CampaignsApiData = {
  liveCampaigns?: Campaign[];
  allCampaigns?: Campaign[];
};

export default function CampaignsPage() {
  const { data, isLoading } = useQuery({
    queryKey: ["campaigns"],
    queryFn: () => api.get<ApiResponse<CampaignsApiData>>("/api/v1/campaigns"),
  });

  const payload = data?.data;
  const campaigns: Campaign[] = (() => {
    if (!payload) return [];
    const live = payload.liveCampaigns ?? [];
    const all = payload.allCampaigns ?? [];
    const merged = [...live, ...all];
    const seen = new Set<number>();
    return merged.filter((c) => {
      if (seen.has(c.id)) return false;
      seen.add(c.id);
      return true;
    });
  })();

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div>
        <h1 className="text-2xl md:text-3xl font-extrabold flex items-center gap-3">
          <Trophy className="h-7 w-7 text-[var(--mopo-accent)]" />
          Campaigns
        </h1>
        <p className="text-[var(--mopo-text-secondary)] mt-1">
          Enter campaigns, earn entries, and win exciting prizes
        </p>
      </div>

      {isLoading ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-[340px] w-full rounded-[var(--radius-xl)]" />
          ))}
        </div>
      ) : campaigns.length === 0 ? (
        <EmptyState
          icon={Trophy}
          title="No campaigns available"
          description="Check back soon for exciting new campaigns!"
        />
      ) : (
        <motion.div
          variants={container}
          initial="hidden"
          animate="show"
          className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6"
        >
          {campaigns.map((campaign) => (
            <motion.div key={campaign.id} variants={fadeUp}>
              <Link href={`/b2c/campaigns/${campaign.id}`}>
                <Card className="overflow-hidden group cursor-pointer h-full">
                  <div className="relative h-[180px] overflow-hidden bg-gradient-to-br from-[var(--mopo-primary)]/20 to-transparent">
                    {campaign.imageUrl ? (
                      <img
                        src={campaign.imageUrl}
                        alt={campaign.title}
                        className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-110"
                      />
                    ) : (
                      <div className="flex h-full items-center justify-center">
                        <Trophy className="h-16 w-16 text-[var(--mopo-accent)]/30" />
                      </div>
                    )}
                    <div className="absolute inset-0 bg-gradient-to-t from-black/60 to-transparent" />
                    <div className="absolute top-3 left-3">
                      <Badge variant={statusVariant[campaign.status] ?? "secondary"}>
                        {campaign.status}
                      </Badge>
                    </div>
                    {campaign.endDate && campaign.status === "ACTIVE" && (
                      <div className="absolute top-3 right-3 rounded-full bg-black/60 px-2.5 py-1 text-white backdrop-blur-sm">
                        <CountdownTimer endDate={campaign.endDate} />
                      </div>
                    )}
                  </div>
                  <CardContent className="pt-4 space-y-3">
                    <h3 className="text-base font-bold line-clamp-1 group-hover:text-[var(--mopo-primary)] transition-colors">
                      {campaign.title}
                    </h3>
                    {campaign.description && (
                      <p className="text-xs text-[var(--mopo-text-secondary)] line-clamp-2">
                        {campaign.description}
                      </p>
                    )}
                    <div className="flex items-center justify-between text-xs text-[var(--mopo-muted)]">
                      {campaign.prizeDescription && (
                        <div className="flex items-center gap-1">
                          <Gift className="h-3.5 w-3.5 text-[var(--mopo-accent)]" />
                          <span className="truncate max-w-[120px]">{campaign.prizeDescription}</span>
                        </div>
                      )}
                      <div className="flex items-center gap-3">
                        {campaign.totalEntries != null && (
                          <div className="flex items-center gap-1">
                            <Ticket className="h-3.5 w-3.5" />
                            <span>{campaign.totalEntries}</span>
                          </div>
                        )}
                        {campaign.uniqueParticipants != null && (
                          <div className="flex items-center gap-1">
                            <Users className="h-3.5 w-3.5" />
                            <span>{campaign.uniqueParticipants}</span>
                          </div>
                        )}
                      </div>
                    </div>
                    {campaign.movieTitle && (
                      <Badge variant="secondary" className="text-[10px]">{campaign.movieTitle}</Badge>
                    )}
                  </CardContent>
                </Card>
              </Link>
            </motion.div>
          ))}
        </motion.div>
      )}
    </motion.div>
  );
}
