"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Heart, Plus, Search, Film, User, Eye, MessageCircle,
  ChevronRight
} from "lucide-react";
import Link from "next/link";
import { api } from "@/lib/api";
import type { ApiResponse, PagedResponse } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { EmptyState } from "@/components/ui/empty-state";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

interface ListItem {
  id: number;
  title: string;
  description?: string;
  coverImageUrl?: string;
  authorName: string;
  movieCount: number;
  likeCount: number;
  viewCount: number;
  isPublic: boolean;
  likedByCurrentUser?: boolean;
  createdAt?: string;
}

// The lists endpoints return a bare array in ApiResponse.data, not a
// PagedResponse — reading `.items` always yielded [], so "My Lists" (and
// Trending) looked empty even when lists existed. Unwrap either shape
// (same helper as the community page).
function apiList<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[];
  if (data && typeof data === "object" && "items" in data && Array.isArray((data as { items: T[] }).items)) {
    return (data as { items: T[] }).items;
  }
  return [];
}

const container = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.05 },
  },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

function ListCard({ list, onLikeToggle }: { list: ListItem; onLikeToggle: (id: number) => void }) {
  return (
    <motion.div variants={item}>
      <Link href={`/b2c/lists/${list.id}`}>
        <Card className="border-[var(--mopo-border)] overflow-hidden hover:border-[var(--mopo-primary)]/50 transition-all group cursor-pointer h-full">
          {/* Cover Image */}
          <div className="relative aspect-video overflow-hidden bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/20 flex items-center justify-center">
            {list.coverImageUrl ? (
              <img
                src={list.coverImageUrl}
                alt={list.title}
                className="w-full h-full object-cover transition-transform duration-300 group-hover:scale-110"
              />
            ) : (
              <Film className="h-12 w-12 text-[var(--mopo-muted)]/50" />
            )}
            <div className="absolute inset-0 bg-gradient-to-t from-black/70 via-transparent to-transparent" />
            <div className="absolute bottom-0 left-0 right-0 p-3">
              <h3 className="text-lg font-bold text-white line-clamp-2">
                {list.title}
              </h3>
            </div>
          </div>

          {/* Content */}
          <CardContent className="pt-4 pb-4 space-y-3">
            {/* Description */}
            {list.description && (
              <p className="text-xs text-[var(--mopo-text-secondary)] line-clamp-2">
                {list.description}
              </p>
            )}

            {/* Author & Meta */}
            <div className="flex items-center gap-2 text-xs text-[var(--mopo-text-secondary)]">
              <User className="h-3 w-3" />
              <span className="truncate">{list.authorName}</span>
            </div>

            {/* Stats */}
            <div className="flex items-center gap-3 text-xs">
              <div className="flex items-center gap-1 text-[var(--mopo-text-secondary)]">
                <Film className="h-3 w-3" />
                <span>{list.movieCount}</span>
              </div>
              <div className="flex items-center gap-1 text-[var(--mopo-text-secondary)]">
                <Eye className="h-3 w-3" />
                <span>{list.viewCount}</span>
              </div>
              <div className="flex items-center gap-1 text-[var(--mopo-text-secondary)]">
                <MessageCircle className="h-3 w-3" />
                <span>0</span>
              </div>
            </div>

            {/* Like Button */}
            <button
              onClick={(e) => {
                e.preventDefault();
                onLikeToggle(list.id);
              }}
              className="flex items-center gap-2 text-sm font-medium text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-primary)] transition-colors w-full justify-center py-2 rounded-lg hover:bg-[var(--mopo-input-bg)]/50"
            >
              <Heart
                className={cn(
                  "h-4 w-4 transition-all",
                  list.likedByCurrentUser && "fill-red-500 text-red-500"
                )}
              />
              <span>{list.likeCount}</span>
            </button>
          </CardContent>
        </Card>
      </Link>
    </motion.div>
  );
}

export default function ListsPage() {
  const [searchQuery, setSearchQuery] = useState("");
  const user = useAuthStore((s) => s.user);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [listTitle, setListTitle] = useState("");
  const [listDescription, setListDescription] = useState("");
  const [listPublic, setListPublic] = useState(true);
  const queryClient = useQueryClient();

  // Fetch trending lists
  const { data: trendingData, isLoading: trendingLoading } = useQuery({
    queryKey: ["lists-trending"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<ListItem>>>(
        "/api/v1/lists/trending",
        { params: { page: 0, size: 20 } }
      ),
  });

  // Fetch my lists
  const { data: myListsData, isLoading: myListsLoading } = useQuery({
    queryKey: ["lists-my"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<ListItem>>>(
        "/api/v1/lists/my",
        { params: { page: 0, size: 20 } }
      ),
  });

  // Search lists
  const { data: searchData, isLoading: searchLoading } = useQuery({
    queryKey: ["lists-search", searchQuery],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<ListItem>>>(
        "/api/v1/lists/search",
        { params: { q: searchQuery, page: 0, size: 20 } }
      ),
    enabled: searchQuery.length > 0,
  });

  // Like mutation
  const likeMutation = useMutation({
    mutationFn: (listId: number) =>
      api.post(`/api/v1/lists/${listId}/like`, {}),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["lists-trending"] });
      queryClient.invalidateQueries({ queryKey: ["lists-my"] });
      queryClient.invalidateQueries({ queryKey: ["lists-search"] });
    },
  });

  // Create list mutation
  const createMutation = useMutation({
    mutationFn: () =>
      api.post("/api/v1/lists", {
        title: listTitle,
        description: listDescription,
        isPublic: listPublic,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["lists-my"] });
      setShowCreateModal(false);
      setListTitle("");
      setListDescription("");
      setListPublic(true);
    },
  });

  const trendingLists = apiList<ListItem>(trendingData?.data);
  const myLists = apiList<ListItem>(myListsData?.data);
  const searchResults = apiList<ListItem>(searchData?.data);

  const displayLists = searchQuery ? searchResults : trendingLists;
  const isLoading = searchQuery ? searchLoading : trendingLoading;

  return (
    <motion.div
      initial={{ opacity: 0 }}
      animate={{ opacity: 1 }}
      className="space-y-8 pb-12"
    >
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4 mb-8">
        <div>
          <h1 className="text-3xl font-bold text-white flex items-center gap-3">
            <Film className="h-8 w-8 text-[var(--mopo-primary)]" />
            Curated Lists
          </h1>
          <p className="text-[var(--mopo-text-secondary)] mt-1">
            Discover and create movie lists from the community
          </p>
        </div>
        <Button
          onClick={() => setShowCreateModal(true)}
          className="bg-gradient-to-r from-[var(--mopo-primary)] to-[var(--mopo-accent)] hover:from-[var(--mopo-primary)]/80 hover:to-[var(--mopo-accent)]/80 w-full md:w-auto"
        >
          <Plus className="h-4 w-4 mr-2" />
          Create New List
        </Button>
      </div>

      {/* Search Bar */}
      <div className="relative">
        <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--mopo-muted)]" />
        <Input
          type="text"
          placeholder="Search lists..."
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          className="pl-9 h-11"
        />
      </div>

      {/* Trending Lists */}
      {!searchQuery && (
        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
        >
          <h2 className="text-xl font-bold text-white mb-4 flex items-center gap-2">
            <ChevronRight className="h-5 w-5 text-[var(--mopo-primary)]" />
            Trending Lists
          </h2>
          {trendingLoading ? (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
              {[1, 2, 3].map((i) => (
                <Skeleton key={i} className="aspect-video rounded-lg" />
              ))}
            </div>
          ) : (
            <motion.div
              variants={container}
              initial="hidden"
              animate="show"
              className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6"
            >
              {trendingLists.map((list) => (
                <ListCard
                  key={list.id}
                  list={list}
                  onLikeToggle={() => likeMutation.mutate(list.id)}
                />
              ))}
            </motion.div>
          )}
        </motion.div>
      )}

      {/* My Lists — CO-7: previously the whole section was hidden when the
          user had no lists (`myLists.length > 0 && ...`), so a new user saw
          a blank gap with no way forward. It now always renders, with a
          proper empty state and a create-list CTA. */}
      {!searchQuery && (
        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
        >
          <h2 className="text-xl font-bold text-white mb-4 flex items-center gap-2">
            <ChevronRight className="h-5 w-5 text-[var(--mopo-primary)]" />
            My Lists
          </h2>
          {myListsLoading ? (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
              {[1, 2, 3].map((i) => (
                <Skeleton key={i} className="aspect-video rounded-lg" />
              ))}
            </div>
          ) : myLists.length === 0 ? (
            <EmptyState
              icon={Film}
              title="You haven't created any lists yet"
              description="Gather your favourite movies into a list and share it with the community."
              action={
                user
                  ? { label: "Create your first list", onClick: () => setShowCreateModal(true) }
                  : undefined
              }
            />
          ) : (
            <motion.div
              variants={container}
              initial="hidden"
              animate="show"
              className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6"
            >
              {myLists.map((list) => (
                <ListCard
                  key={list.id}
                  list={list}
                  onLikeToggle={() => likeMutation.mutate(list.id)}
                />
              ))}
            </motion.div>
          )}
          {!user && !myListsLoading && (
            <p className="mt-4 text-center text-sm text-[var(--mopo-text-secondary)]">
              <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
                Sign in
              </Link>{" "}
              to create and save your own lists.
            </p>
          )}
        </motion.div>
      )}

      {/* Search Results */}
      {searchQuery && (
        <motion.div
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
        >
          <h2 className="text-xl font-bold text-white mb-4">
            Search Results for "{searchQuery}"
          </h2>
          {isLoading ? (
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
              {[1, 2, 3].map((i) => (
                <Skeleton key={i} className="aspect-video rounded-lg" />
              ))}
            </div>
          ) : searchResults.length === 0 ? (
            <Card className="border-[var(--mopo-border)]">
              <CardContent className="flex flex-col items-center justify-center py-12">
                <Film className="h-12 w-12 text-[var(--mopo-muted)]/30 mb-3" />
                <p className="text-[var(--mopo-text-secondary)]">
                  No lists found matching your search
                </p>
              </CardContent>
            </Card>
          ) : (
            <motion.div
              variants={container}
              initial="hidden"
              animate="show"
              className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6"
            >
              {searchResults.map((list) => (
                <ListCard
                  key={list.id}
                  list={list}
                  onLikeToggle={() => likeMutation.mutate(list.id)}
                />
              ))}
            </motion.div>
          )}
        </motion.div>
      )}

      {/* Create List Modal */}
      {showCreateModal && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4"
          onClick={() => setShowCreateModal(false)}
        >
          <motion.div
            initial={{ scale: 0.95, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-md rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] p-6 space-y-4"
          >
            <h2 className="text-2xl font-bold text-white">Create New List</h2>

            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">
                List Title
              </label>
              <Input
                value={listTitle}
                onChange={(e) => setListTitle(e.target.value)}
                placeholder="e.g., Best Sci-Fi Films"
                autoFocus
              />
            </div>

            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-secondary)]">
                Description (optional)
              </label>
              <textarea
                value={listDescription}
                onChange={(e) => setListDescription(e.target.value)}
                placeholder="What's this list about?"
                className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-1 focus:ring-[var(--mopo-primary)] resize-none h-24"
              />
            </div>

            <div className="flex items-center gap-2">
              <input
                type="checkbox"
                id="public"
                checked={listPublic}
                onChange={(e) => setListPublic(e.target.checked)}
                className="rounded border border-[var(--mopo-border)]"
              />
              <label htmlFor="public" className="text-sm text-[var(--mopo-text-secondary)]">
                Make this list public
              </label>
            </div>

            <div className="flex gap-3">
              <Button
                onClick={() => createMutation.mutate()}
                disabled={!listTitle.trim() || createMutation.isPending}
                loading={createMutation.isPending}
                className="flex-1"
              >
                Create List
              </Button>
              <Button
                onClick={() => setShowCreateModal(false)}
                variant="ghost"
                className="flex-1"
              >
                Cancel
              </Button>
            </div>
          </motion.div>
        </motion.div>
      )}
    </motion.div>
  );
}
