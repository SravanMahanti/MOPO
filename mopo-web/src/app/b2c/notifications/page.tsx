"use client";

import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import {
  Bell, BellOff, Check, CheckCheck, Trophy, Heart,
  MessageCircle, Star, Film, Gift, Zap, Users, Megaphone,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, Notification } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { EmptyState } from "@/components/ui/empty-state";

const typeIcons: Record<string, typeof Bell> = {
  CAMPAIGN: Trophy,
  FAVORITE: Heart,
  COMMENT: MessageCircle,
  REVIEW: Star,
  MOVIE: Film,
  REWARD: Gift,
  POINTS: Zap,
  FOLLOW: Users,
  ANNOUNCEMENT: Megaphone,
};

const typeColors: Record<string, string> = {
  CAMPAIGN: "var(--mopo-accent)",
  FAVORITE: "#ef4444",
  COMMENT: "var(--mopo-primary)",
  REVIEW: "var(--mopo-accent)",
  MOVIE: "var(--mopo-primary)",
  REWARD: "#a855f7",
  POINTS: "var(--mopo-accent)",
  FOLLOW: "#3b82f6",
  ANNOUNCEMENT: "var(--mopo-primary)",
};

function groupByDate(notifications: Notification[]) {
  const groups: Record<string, Notification[]> = {};
  const today = new Date().toDateString();
  const yesterday = new Date(Date.now() - 86400000).toDateString();

  for (const n of notifications) {
    const date = new Date(n.createdAt).toDateString();
    let label: string;
    if (date === today) label = "Today";
    else if (date === yesterday) label = "Yesterday";
    else label = new Date(n.createdAt).toLocaleDateString("en-US", { month: "long", day: "numeric", year: "numeric" });

    if (!groups[label]) groups[label] = [];
    groups[label].push(n);
  }

  return groups;
}

export default function NotificationsPage() {
  const queryClient = useQueryClient();

  const { data, isLoading } = useQuery({
    queryKey: ["notifications"],
    queryFn: async (): Promise<Notification[]> => {
      try {
        const response = await api.get<ApiResponse<Notification[] | { notifications: Notification[] }>>("/api/v1/notifications");
        const payload = response?.data;
        if (Array.isArray(payload)) return payload;
        if (payload && typeof payload === "object" && "notifications" in payload) {
          return Array.isArray(payload.notifications) ? payload.notifications : [];
        }
        return [];
      } catch {
        return [];
      }
    },
  });

  const markReadMutation = useMutation({
    mutationFn: (id: number) => api.post(`/api/v1/notifications/${id}/read`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["notifications"] }),
  });

  const markAllReadMutation = useMutation({
    mutationFn: () => api.post("/api/v1/notifications/read-all"),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["notifications"] }),
  });

  const notifications = data ?? [];
  const unreadCount = notifications.filter((n) => !n.read).length;
  const grouped = groupByDate(notifications);

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl md:text-3xl font-extrabold flex items-center gap-3">
            <Bell className="h-7 w-7 text-[var(--mopo-primary)]" />
            Notifications
          </h1>
          <p className="text-[var(--mopo-text-secondary)] mt-1">
            {unreadCount > 0 ? `${unreadCount} unread` : "All caught up!"}
          </p>
        </div>
        {unreadCount > 0 && (
          <Button
            variant="secondary"
            size="sm"
            onClick={() => markAllReadMutation.mutate()}
            loading={markAllReadMutation.isPending}
          >
            <CheckCheck className="h-4 w-4" /> Mark All Read
          </Button>
        )}
      </div>

      {isLoading ? (
        <div className="space-y-4">
          {Array.from({ length: 6 }).map((_, i) => (
            <div key={i} className="flex gap-3">
              <Skeleton className="h-10 w-10 rounded-full" />
              <div className="flex-1 space-y-2">
                <Skeleton className="h-4 w-3/4" />
                <Skeleton className="h-3 w-1/2" />
              </div>
            </div>
          ))}
        </div>
      ) : notifications.length === 0 ? (
        <EmptyState
          icon={BellOff}
          title="No notifications"
          description="You're all caught up! New notifications will appear here."
        />
      ) : (
        <div className="space-y-8">
          {Object.entries(grouped).map(([dateLabel, items]) => (
            <div key={dateLabel}>
              <h2 className="text-sm font-bold text-[var(--mopo-muted)] mb-3 uppercase tracking-wider">
                {dateLabel}
              </h2>
              <AnimatePresence>
                <div className="space-y-2">
                  {items.map((notification) => {
                    const Icon = typeIcons[notification.type] ?? Bell;
                    const color = typeColors[notification.type] ?? "var(--mopo-primary)";

                    return (
                      <motion.div
                        key={notification.id}
                        initial={{ opacity: 0, x: -10 }}
                        animate={{ opacity: 1, x: 0 }}
                        exit={{ opacity: 0, x: 10 }}
                        onClick={() => {
                          if (!notification.read) markReadMutation.mutate(notification.id);
                        }}
                        className={`flex items-start gap-4 rounded-[var(--radius-lg)] border p-4 transition-all cursor-pointer ${
                          notification.read
                            ? "border-[var(--mopo-border)]/50 bg-transparent opacity-60 hover:opacity-100"
                            : "border-[var(--mopo-primary)]/20 bg-[var(--mopo-primary)]/5 hover:bg-[var(--mopo-primary)]/10"
                        }`}
                      >
                        <div
                          className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-full"
                          style={{ backgroundColor: `color-mix(in srgb, ${color} 15%, transparent)` }}
                        >
                          <Icon className="h-5 w-5" style={{ color }} />
                        </div>
                        <div className="flex-1 min-w-0">
                          <p className="text-sm font-semibold">{notification.title}</p>
                          <p className="text-xs text-[var(--mopo-text-secondary)] mt-0.5 line-clamp-2">
                            {notification.message}
                          </p>
                          <p className="text-[10px] text-[var(--mopo-muted)] mt-1">
                            {new Date(notification.createdAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
                          </p>
                        </div>
                        {!notification.read && (
                          <div className="flex-shrink-0 mt-1">
                            <div className="h-2.5 w-2.5 rounded-full bg-[var(--mopo-primary)]" />
                          </div>
                        )}
                      </motion.div>
                    );
                  })}
                </div>
              </AnimatePresence>
            </div>
          ))}
        </div>
      )}
    </motion.div>
  );
}
