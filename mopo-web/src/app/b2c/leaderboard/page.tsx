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
  userName: string;
  totalPoints: number;
  fanLevel: string;
  avatarUrl?: string;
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
        <h1 className="text-2xl md:text-3xl font-extrabold flex items-center gap-3">
          <Trophy className="h-7 w-7 text-[var(--mopo-accent)]" />
          Leaderboard
        </h1>
        <p className="text-[var(--mopo-text-secondary)] mt-1">
          Top fans ranked by points and engagement
        </p>
      </div>

      {isLoading ? (
        <div className="space-y-4">
          <Skeleton className="h-[280px] w-full rounded-[var(--radius-xl)]" />
          {Array.from({ length: 5 }).map((_, i) => (
            <Skeleton key={i} className="h-16 w-full" />
          ))}
        </div>
      ) : (
        <>
          {/* Top 3 Podium */}
          {topThree.length >= 3 && (
            <Card className="overflow-hidden">
              <CardContent className="pt-8 pb-6">
                <div className="flex items-end justify-center gap-4">
                  {podiumOrder.map((idx) => {
                    const entry = topThree[idx];
                    if (!entry) return null;
                    const PodiumIcon = podiumIcons[idx];
                    return (
                      <motion.div
                        key={entry.userId}
                        initial={{ opacity: 0, y: 30 }}
                        animate={{ opacity: 1, y: 0 }}
                        transition={{ delay: idx * 0.15 + 0.1, duration: 0.5 }}
                        className="flex flex-col items-center"
                      >
                        <div className="relative mb-2">
                          <Avatar name={entry.userName} src={entry.avatarUrl} size="lg" className={idx === 0 ? "h-20 w-20 text-xl" : "h-14 w-14"} />
                          <div
                            className="absolute -top-2 -right-2 flex h-6 w-6 items-center justify-center rounded-full text-xs font-extrabold text-black"
                            style={{ backgroundColor: podiumColors[idx] }}
                          >
                            {entry.rank}
                          </div>
                        </div>
                        <p className={`font-bold text-center ${idx === 0 ? "text-base" : "text-sm"} truncate max-w-[100px]`}>
                          {entry.userName}
                        </p>
                        <div className="flex items-center gap-1 mt-1">
                          <Zap className="h-3 w-3" style={{ color: podiumColors[idx] }} />
                          <span className="text-xs font-bold" style={{ color: podiumColors[idx] }}>
                            {entry.totalPoints.toLocaleString()}
                          </span>
                        </div>
                        <Badge variant="secondary" className="text-[10px] mt-1">{entry.fanLevel}</Badge>
                        <div
                          className={`mt-3 w-24 ${podiumHeights[idx]} rounded-t-[var(--radius-md)] flex items-center justify-center`}
                          style={{
                            background: `linear-gradient(180deg, ${podiumColors[idx]}30 0%, ${podiumColors[idx]}10 100%)`,
                            borderTop: `3px solid ${podiumColors[idx]}`,
                          }}
                        >
                          <PodiumIcon className="h-6 w-6" style={{ color: podiumColors[idx] }} />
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
                    <Avatar name={currentUserEntry.userName} size="sm" />
                    <div className="flex-1">
                      <p className="text-sm font-bold">
                        {currentUserEntry.userName}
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
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <TrendingUp className="h-5 w-5 text-[var(--mopo-primary)]" /> Rankings
                </CardTitle>
              </CardHeader>
              <CardContent>
                <div className="space-y-1">
                  {rest.map((entry, idx) => {
                    const isCurrentUser = entry.userId === user?.id;
                    return (
                      <motion.div
                        key={entry.userId}
                        initial={{ opacity: 0, x: -10 }}
                        animate={{ opacity: 1, x: 0 }}
                        transition={{ delay: idx * 0.03 }}
                        className={`flex items-center gap-4 rounded-[var(--radius-md)] px-4 py-3 transition-colors ${
                          isCurrentUser
                            ? "bg-[var(--mopo-primary)]/10 border border-[var(--mopo-primary)]/20"
                            : "hover:bg-[var(--mopo-input-bg)]"
                        }`}
                      >
                        <span className="w-8 text-center text-sm font-bold text-[var(--mopo-muted)]">
                          {entry.rank}
                        </span>
                        <Avatar name={entry.userName} src={entry.avatarUrl} size="sm" />
                        <div className="flex-1 min-w-0">
                          <p className="text-sm font-semibold truncate">
                            {entry.userName}
                            {isCurrentUser && (
                              <span className="ml-1 text-xs text-[var(--mopo-primary)]">(You)</span>
                            )}
                          </p>
                          <Badge variant="secondary" className="text-[10px]">{entry.fanLevel}</Badge>
                        </div>
                        <div className="flex items-center gap-1 text-[var(--mopo-accent)]">
                          <Zap className="h-3.5 w-3.5" />
                          <span className="text-sm font-bold">{entry.totalPoints.toLocaleString()}</span>
                        </div>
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
