"use client";

import { useQuery } from "@tanstack/react-query";
import { motion } from "framer-motion";
import { Trophy, Medal, Crown, Zap, Star, TrendingUp } from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";

interface LeaderboardEntry {
  rank: number;
  userId: number;
  /** API returns `name`; UI historically used userName */
  name?: string;
  userName?: string;
  totalPoints: number;
  fanLevel: string;
  avatarUrl?: string;
}

function entryDisplayName(e: LeaderboardEntry) {
  return e.userName ?? e.name ?? "Movie Lover";
}

const podiumColors = ["#ffd700", "#c0c0c0", "#cd7f32"];
const podiumIcons = [Crown, Medal, Medal];
const podiumHeights = ["h-28", "h-20", "h-16"];
const podiumOrder = [1, 0, 2]; // display: silver, gold, bronze

export default function LeaderboardPage() {
  const user = useAuthStore((s) => s.user);

  const { data, isLoading } = useQuery({
    queryKey: ["leaderboard"],
    queryFn: () => api.get<ApiResponse<LeaderboardEntry[]>>("/api/v1/gamification/leaderboard"),
  });

  const entries = data?.data ?? [];
  const topThree = entries.slice(0, 3);
  const rest = entries.slice(3);
  const currentUserEntry = entries.find((e) => e.userId === user?.id);

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div>
        <h1 className="text-3xl md:text-4xl font-extrabold flex items-center gap-3 tracking-tight">
          <Trophy className="h-8 w-8 text-[var(--mopo-accent)]" />
          Leaderboard
        </h1>
        <p className="text-[var(--mopo-text-secondary)] mt-2 text-lg">
          Top Movie Lovers ranked by points and engagement
        </p>
      </div>

      {isLoading ? (
        <div className="space-y-4">
          <Skeleton className="h-[320px] w-full rounded-[var(--radius-xl)]" />
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-16 w-full rounded-[var(--radius-lg)]" />
          ))}
        </div>
      ) : (
        <>
          {/* Top 3 Podium */}
          {topThree.length >= 3 && (
            <Card className="overflow-hidden border border-[var(--mopo-border)]">
              <CardContent className="pt-10 pb-8">
                <div className="flex items-end justify-center gap-4 md:gap-6">
                  {podiumOrder.map((idx) => {
                    const entry = topThree[idx];
                    if (!entry) return null;
                    const PodiumIcon = podiumIcons[idx];
                    const isGold = idx === 0;
                    return (
                      <motion.div
                        key={entry.userId}
                        initial={{ opacity: 0, y: 40 }}
                        animate={{ opacity: 1, y: 0 }}
                        transition={{ delay: idx * 0.15 + 0.1, duration: 0.6, type: "spring", bounce: 0.4 }}
                        className="flex flex-col items-center"
                      >
                        <div className="relative mb-4">
                          <motion.div whileHover={{ scale: 1.08 }} className="relative">
                            <Avatar name={entryDisplayName(entry)} src={entry.avatarUrl} size="lg" className={isGold ? "h-24 w-24 text-2xl" : "h-16 w-16"} />
                            <motion.div
                              initial={{ scale: 0 }}
                              animate={{ scale: 1 }}
                              transition={{ delay: idx * 0.15 + 0.4, type: "spring" }}
                              className="absolute -top-2 -right-2 flex h-8 w-8 items-center justify-center rounded-full text-xs font-extrabold text-black shadow-lg"
                              style={{ backgroundColor: podiumColors[idx] }}
                            >
                              {entry.rank}
                            </motion.div>
                          </motion.div>
                        </div>
                        <p className={`font-bold text-center ${isGold ? "text-lg" : "text-base"} truncate max-w-[110px] leading-tight`}>
                          {entryDisplayName(entry)}
                        </p>
                        <div className="flex items-center gap-1.5 mt-2 mb-2">
                          <Zap className="h-4 w-4" style={{ color: podiumColors[idx] }} />
                          <span className="text-sm font-bold" style={{ color: podiumColors[idx] }}>
                            {entry.totalPoints.toLocaleString()}
                          </span>
                        </div>
                        <Badge variant="secondary" className="text-[10px] py-1 mb-3">{entry.fanLevel}</Badge>
                        <div
                          className={`w-28 ${podiumHeights[idx]} rounded-t-[var(--radius-lg)] flex items-center justify-center shadow-lg`}
                          style={{
                            background: `linear-gradient(180deg, ${podiumColors[idx]}40 0%, ${podiumColors[idx]}15 100%)`,
                            border: `2px solid ${podiumColors[idx]}`,
                            borderBottom: 'none',
                          }}
                        >
                          <PodiumIcon className="h-8 w-8" style={{ color: podiumColors[idx] }} />
                        </div>
                      </motion.div>
                    );
                  })}
                </div>
              </CardContent>
            </Card>
          )}

          {/* Current User Rank */}
          {currentUserEntry && currentUserEntry.rank > 3 && (
            <motion.div
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
            >
              <Card className="border-[var(--mopo-primary)]/30 bg-[var(--mopo-primary)]/5">
                <CardContent className="py-4">
                  <div className="flex items-center gap-4">
                    <div className="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--mopo-primary)]/20 text-sm font-extrabold text-[var(--mopo-primary)]">
                      #{currentUserEntry.rank}
                    </div>
                    <Avatar name={entryDisplayName(currentUserEntry)} size="sm" />
                    <div className="flex-1">
                      <p className="text-sm font-bold">
                        {entryDisplayName(currentUserEntry)}
                        <span className="ml-2 text-xs text-[var(--mopo-primary)]">(You)</span>
                      </p>
                      <Badge variant="secondary" className="text-[10px]">{currentUserEntry.fanLevel}</Badge>
                    </div>
                    <div className="text-right">
                      <div className="flex items-center gap-1 text-[var(--mopo-accent)]">
                        <Zap className="h-4 w-4" />
                        <span className="font-extrabold">{currentUserEntry.totalPoints.toLocaleString()}</span>
                      </div>
                      <span className="text-xs text-[var(--mopo-muted)]">points</span>
                    </div>
                  </div>
                </CardContent>
              </Card>
            </motion.div>
          )}

          {/* Full Leaderboard */}
          {rest.length > 0 && (
            <Card>
              <CardHeader className="border-b border-[var(--mopo-border)]">
                <CardTitle className="flex items-center gap-2">
                  <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" /> Top Rankings
                </CardTitle>
              </CardHeader>
              <CardContent className="pt-6">
                <div className="space-y-2">
                  {rest.map((entry, idx) => {
                    const isCurrentUser = entry.userId === user?.id;
                    return (
                      <motion.div
                        key={entry.userId}
                        initial={{ opacity: 0, x: -10 }}
                        animate={{ opacity: 1, x: 0 }}
                        transition={{ delay: idx * 0.04 }}
                        whileHover={{ x: 4 }}
                        className={`flex items-center gap-4 rounded-[var(--radius-md)] px-4 py-3 transition-all ${
                          isCurrentUser
                            ? "bg-[var(--mopo-primary)]/15 border border-[var(--mopo-primary)]/40 shadow-sm"
                            : "hover:bg-[var(--mopo-input-bg)]/40 border border-transparent"
                        }`}
                      >
                        <div className="w-10 h-10 flex items-center justify-center rounded-lg bg-[var(--mopo-input-bg)] font-bold text-[var(--mopo-muted)]">
                          #{entry.rank}
                        </div>
                        <Avatar name={entryDisplayName(entry)} src={entry.avatarUrl} size="sm" />
                        <div className="flex-1 min-w-0">
                          <p className="text-sm font-semibold truncate">
                            {entryDisplayName(entry)}
                            {isCurrentUser && (
                              <span className="ml-1 text-xs text-[var(--mopo-primary)] font-medium">(You)</span>
                            )}
                          </p>
                          <Badge variant="secondary" className="text-[10px] py-0.5 mt-1">{entry.fanLevel}</Badge>
                        </div>
                        <motion.div whileHover={{ scale: 1.1 }} className="flex items-center gap-1.5 text-[var(--mopo-accent)] flex-shrink-0">
                          <Zap className="h-4 w-4" />
                          <span className="text-sm font-bold">{entry.totalPoints.toLocaleString()}</span>
                        </motion.div>
                      </motion.div>
                    );
                  })}
                </div>
              </CardContent>
            </Card>
          )}
        </>
      )}
    </motion.div>
  );
}
