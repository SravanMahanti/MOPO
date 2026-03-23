"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Gift, Zap, ShoppingBag, CheckCircle2, Clock, Star,
  Ticket, Film, Coffee,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, GamificationStats } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

interface Reward {
  id: number;
  name: string;
  description: string;
  pointCost: number;
  imageUrl?: string;
  category: string;
  stock?: number;
  isAvailable: boolean;
}

/** Backend GamificationApiController GET /gamification/rewards row shape */
interface RawReward {
  id: number;
  name: string;
  description: string;
  pointsCost: number;
  rewardType?: string;
  icon?: string;
}

function mapApiReward(r: RawReward): Reward {
  return {
    id: r.id,
    name: r.name,
    description: r.description,
    pointCost: r.pointsCost,
    category: (r.rewardType ?? "MERCH").toUpperCase(),
    isAvailable: true,
  };
}

interface Redemption {
  id: number;
  rewardName: string;
  pointsSpent: number;
  status: string;
  redeemedAt: string;
}

const categoryIcons: Record<string, typeof Gift> = {
  MERCH: ShoppingBag,
  TICKETS: Ticket,
  STREAMING: Film,
  FOOD: Coffee,
  EXPERIENCE: Star,
};

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};
const fadeUp = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4 } },
};

export default function RewardsPage() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);

  const { data: statsData, isLoading: statsLoading } = useQuery({
    queryKey: ["gamification-stats", user?.id],
    queryFn: () => api.get<ApiResponse<GamificationStats>>("/api/v1/gamification/stats"),
    enabled: !!user,
  });

  const { data: rewardsData, isLoading: rewardsLoading } = useQuery({
    queryKey: ["rewards"],
    queryFn: () => api.get<ApiResponse<RawReward[]>>("/api/v1/gamification/rewards"),
  });

  const { data: historyData, isLoading: historyLoading } = useQuery({
    queryKey: ["redemption-history", user?.id],
    queryFn: () => api.get<ApiResponse<Redemption[]>>("/api/v1/gamification/rewards/history"),
    enabled: !!user,
  });

  const redeemMutation = useMutation({
    mutationFn: (rewardId: number) => api.post(`/api/v1/gamification/rewards/${rewardId}/redeem`),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["rewards"] });
      queryClient.invalidateQueries({ queryKey: ["gamification-stats"] });
      queryClient.invalidateQueries({ queryKey: ["redemption-history"] });
    },
  });

  const points = statsData?.data?.totalPoints ?? 0;
  const rewards = (rewardsData?.data ?? []).map((r) => mapApiReward(r as unknown as RawReward));
  const history = historyData?.data ?? [];

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div>
        <h1 className="text-3xl md:text-4xl font-extrabold flex items-center gap-3 tracking-tight">
          <Gift className="h-8 w-8 text-[var(--mopo-accent)]" />
          Rewards
        </h1>
        <p className="text-[var(--mopo-text-secondary)] mt-2 text-lg">
          Redeem your hard-earned points for awesome rewards
        </p>
      </div>

      {/* Points Balance */}
      <motion.div initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }}>
        <Card className="overflow-hidden border border-[var(--mopo-accent)]/30">
          <div className="relative p-8 md:p-10 text-center">
            <div className="absolute inset-0 bg-gradient-to-br from-[var(--mopo-accent)]/10 via-transparent to-[var(--mopo-accent)]/5" />
            <div className="absolute top-0 right-0 w-64 h-64 bg-[var(--mopo-accent)]/5 rounded-full blur-3xl -mr-16 -mt-16" />
            <div className="relative">
              {statsLoading ? (
                <Skeleton className="h-20 w-48 mx-auto rounded-lg" />
              ) : (
                <>
                  <div className="flex items-center justify-center gap-3 mb-3">
                    <motion.div whileHover={{ scale: 1.1, rotate: 10 }} transition={{ type: "spring" }}>
                      <Zap className="h-10 w-10 text-[var(--mopo-accent)]" />
                    </motion.div>
                    <motion.span
                      key={points}
                      initial={{ scale: 1.3, opacity: 0 }}
                      animate={{ scale: 1, opacity: 1 }}
                      transition={{ type: "spring", bounce: 0.5 }}
                      className="text-6xl font-extrabold tracking-tight"
                    >
                      {points.toLocaleString()}
                    </motion.span>
                  </div>
                  <p className="text-[var(--mopo-text-secondary)] font-medium text-lg">Available Points</p>
                </>
              )}
            </div>
          </div>
        </Card>
      </motion.div>

      {/* Available Rewards */}
      <div>
        <h2 className="text-2xl font-bold mb-6">Available Rewards</h2>
        {rewardsLoading ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {Array.from({ length: 6 }).map((_, i) => (
              <Skeleton key={i} className="h-[260px] w-full rounded-[var(--radius-xl)]" />
            ))}
          </div>
        ) : rewards.length === 0 ? (
          <EmptyState
            icon={Gift}
            title="No rewards available"
            description="Check back soon for new rewards!"
          />
        ) : (
          <motion.div
            variants={container}
            initial="hidden"
            animate="show"
            className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4"
          >
            {rewards.map((reward) => {
              const Icon = categoryIcons[reward.category] ?? Gift;
              const canAfford = points >= reward.pointCost;

              return (
                <motion.div
                  key={reward.id}
                  variants={fadeUp}
                  whileHover={reward.isAvailable ? { y: -4 } : {}}
                  className="h-full"
                >
                  <Card className={`overflow-hidden h-full flex flex-col border transition-all ${
                    !reward.isAvailable
                      ? "opacity-60 border-[var(--mopo-border)]"
                      : "hover:border-[var(--mopo-primary)]/40 hover:shadow-lg hover:shadow-[var(--mopo-primary)]/10"
                  }`}>
                    <div className="relative h-[160px] bg-gradient-to-br from-[var(--mopo-primary)]/15 via-[var(--mopo-accent)]/8 to-transparent flex items-center justify-center overflow-hidden group">
                      {reward.imageUrl ? (
                        <>
                          <img
                            src={reward.imageUrl}
                            alt={reward.name}
                            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-110"
                          />
                          <div className="absolute inset-0 bg-gradient-to-t from-black/10 to-transparent" />
                        </>
                      ) : (
                        <Icon className="h-20 w-20 text-[var(--mopo-accent)]/25" />
                      )}
                      <motion.div className="absolute top-3 right-3" whileHover={{ scale: 1.1 }}>
                        <Badge variant="accent" className="font-extrabold gap-1">
                          <Zap className="h-3 w-3" /> {reward.pointCost.toLocaleString()}
                        </Badge>
                      </motion.div>
                      {!reward.isAvailable && (
                        <div className="absolute inset-0 flex items-center justify-center bg-black/50 backdrop-blur-sm">
                          <Badge variant="danger" className="text-sm">Out of Stock</Badge>
                        </div>
                      )}
                    </div>
                    <CardContent className="pt-5 flex-1 flex flex-col">
                      <Badge variant="secondary" className="text-[10px] py-1 self-start mb-2 capitalize">
                        {reward.category.toLowerCase()}
                      </Badge>
                      <h3 className="text-sm font-bold mb-2 line-clamp-2">{reward.name}</h3>
                      <p className="text-xs text-[var(--mopo-text-secondary)] flex-1 line-clamp-2 mb-3">
                        {reward.description}
                      </p>
                      {reward.stock != null && reward.stock > 0 && (
                        <p className="text-[10px] text-[var(--mopo-muted)] mb-3 font-medium">
                          🔥 {reward.stock} left in stock
                        </p>
                      )}
                      <motion.div whileHover={canAfford && reward.isAvailable ? { scale: 1.02 } : {}}>
                        <Button
                          className="w-full"
                          size="sm"
                          disabled={!reward.isAvailable || !canAfford}
                          onClick={() => redeemMutation.mutate(reward.id)}
                          loading={redeemMutation.isPending}
                        >
                          {!canAfford ? `Need ${(reward.pointCost - points).toLocaleString()}` : "Redeem Now"}
                        </Button>
                      </motion.div>
                    </CardContent>
                  </Card>
                </motion.div>
              );
            })}
          </motion.div>
        )}
      </div>

      {/* Redemption History */}
      <Card>
        <CardHeader className="border-b border-[var(--mopo-border)]">
          <CardTitle className="flex items-center gap-2">
            <Clock className="h-5 w-5 text-[var(--mopo-primary)]" /> Redemption History
          </CardTitle>
        </CardHeader>
        <CardContent>
          {historyLoading ? (
            <div className="space-y-3">
              {Array.from({ length: 3 }).map((_, i) => (
                <Skeleton key={i} className="h-14 w-full" />
              ))}
            </div>
          ) : history.length === 0 ? (
            <p className="text-center py-8 text-[var(--mopo-muted)]">
              No redemptions yet. Start redeeming rewards!
            </p>
          ) : (
            <div className="space-y-3">
              {history.map((item) => {
                const statusColors: Record<string, string> = {
                  COMPLETED: "text-emerald-400",
                  REDEEMED: "text-emerald-400",
                  PENDING: "text-amber-400",
                  CANCELLED: "text-red-400",
                };
                const statusIcons: Record<string, typeof CheckCircle2> = {
                  COMPLETED: CheckCircle2,
                  REDEEMED: CheckCircle2,
                  PENDING: Clock,
                };
                const StatusIcon = statusIcons[item.status] ?? Clock;

                return (
                  <motion.div
                    key={item.id}
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    className="flex items-center gap-4 rounded-[var(--radius-md)] border border-[var(--mopo-border)] px-4 py-3"
                  >
                    <div className="flex h-9 w-9 items-center justify-center rounded-full bg-[var(--mopo-input-bg)]">
                      <Gift className="h-4 w-4 text-[var(--mopo-accent)]" />
                    </div>
                    <div className="flex-1 min-w-0">
                      <p className="text-sm font-semibold truncate">{item.rewardName}</p>
                      <p className="text-xs text-[var(--mopo-muted)]">
                        {new Date(item.redeemedAt).toLocaleDateString()}
                      </p>
                    </div>
                    <div className="text-right flex-shrink-0">
                      <div className="flex items-center gap-1 text-xs font-bold text-[var(--mopo-accent)]">
                        <Zap className="h-3 w-3" /> -{item.pointsSpent.toLocaleString()}
                      </div>
                      <div className={`flex items-center gap-1 text-[10px] font-semibold ${statusColors[item.status] ?? "text-[var(--mopo-muted)]"}`}>
                        <StatusIcon className="h-3 w-3" />
                        {item.status}
                      </div>
                    </div>
                  </motion.div>
                );
              })}
            </div>
          )}
        </CardContent>
      </Card>
    </motion.div>
  );
}
