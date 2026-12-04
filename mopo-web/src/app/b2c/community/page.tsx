"use client";

import { useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion, AnimatePresence } from "framer-motion";
import {
  BarChart3, MessageSquare, Lightbulb, Plus, ThumbsUp,
  Lock, Pin, Eye, EyeOff, X, Send, ChevronRight,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse, PagedResponse, Poll, Discussion, Theory } from "@/lib/types";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Avatar } from "@/components/ui/avatar";
import { EmptyState } from "@/components/ui/empty-state";

type Tab = "polls" | "discussions" | "theories";

/** Backend returns a bare array in ApiResponse.data; older UI expected PagedResponse.items */
function apiList<T>(data: unknown): T[] {
  if (Array.isArray(data)) return data as T[];
  if (data && typeof data === "object" && "items" in data && Array.isArray((data as { items: T[] }).items)) {
    return (data as { items: T[] }).items;
  }
  return [];
}

const tabs: { id: Tab; label: string; icon: typeof BarChart3 }[] = [
  { id: "polls", label: "Polls", icon: BarChart3 },
  { id: "discussions", label: "Discussions", icon: MessageSquare },
  { id: "theories", label: "Movie Lover Theories", icon: Lightbulb },
];

function CreateModal({
  open,
  onClose,
  title,
  children,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
}) {
  if (!open) return null;
  return (
    <AnimatePresence>
      <motion.div
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0 }}
        className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm"
        onClick={onClose}
      >
        <motion.div
          initial={{ opacity: 0, scale: 0.95 }}
          animate={{ opacity: 1, scale: 1 }}
          exit={{ opacity: 0, scale: 0.95 }}
          onClick={(e) => e.stopPropagation()}
          className="w-full max-w-lg rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-[var(--mopo-modal-bg)] p-6 shadow-2xl"
        >
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-lg font-bold">{title}</h2>
            <button onClick={onClose} className="text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)]">
              <X className="h-5 w-5" />
            </button>
          </div>
          {children}
        </motion.div>
      </motion.div>
    </AnimatePresence>
  );
}

function PollVoteBar({ option, totalVotes, voted }: { option: { id: number; optionText: string; voteCount: number; percentage: number }; totalVotes: number; voted: boolean }) {
  return (
    <div className="relative rounded-[var(--radius-md)] overflow-hidden border border-[var(--mopo-border)] p-3">
      <motion.div
        initial={{ width: 0 }}
        animate={{ width: `${option.percentage}%` }}
        transition={{ duration: 0.8, ease: "easeOut" }}
        className="absolute inset-y-0 left-0 bg-[var(--mopo-primary)]/15"
      />
      <div className="relative flex items-center justify-between">
        <span className="text-sm font-medium">{option.optionText}</span>
        <span className="text-xs font-bold text-[var(--mopo-muted)]">
          {option.percentage.toFixed(0)}% ({option.voteCount})
        </span>
      </div>
    </div>
  );
}

export default function CommunityPage() {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<Tab>("polls");
  const [showCreatePoll, setShowCreatePoll] = useState(false);
  const [showCreateDiscussion, setShowCreateDiscussion] = useState(false);
  const [showCreateTheory, setShowCreateTheory] = useState(false);

  const [pollQuestion, setPollQuestion] = useState("");
  const [pollOptions, setPollOptions] = useState(["", ""]);
  const [discTitle, setDiscTitle] = useState("");
  const [discBody, setDiscBody] = useState("");
  const [discCategory, setDiscCategory] = useState("General");
  const [theoryTitle, setTheoryTitle] = useState("");
  const [theoryBody, setTheoryBody] = useState("");
  const [theorySpoiler, setTheorySpoiler] = useState(false);

  const { data: pollsData, isLoading: pollsLoading } = useQuery({
    queryKey: ["community-polls"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Poll>>>("/api/v1/community/polls", {
        params: { page: 0, size: 20 },
      }),
    enabled: activeTab === "polls",
  });

  const { data: discussionsData, isLoading: discussionsLoading } = useQuery({
    queryKey: ["community-discussions"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Discussion>>>("/api/v1/community/discussions", {
        params: { page: 0, size: 20 },
      }),
    enabled: activeTab === "discussions",
  });

  const { data: theoriesData, isLoading: theoriesLoading } = useQuery({
    queryKey: ["community-theories"],
    queryFn: () =>
      api.get<ApiResponse<PagedResponse<Theory>>>("/api/v1/community/theories", {
        params: { page: 0, size: 20 },
      }),
    enabled: activeTab === "theories",
  });

  const voteMutation = useMutation({
    mutationFn: ({ pollId, optionId }: { pollId: number; optionId: number }) =>
      api.post(`/api/v1/community/polls/${pollId}/vote`, { optionId }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["community-polls"] }),
  });

  const createPollMutation = useMutation({
    mutationFn: () =>
      api.post("/api/v1/community/polls", {
        question: pollQuestion,
        options: pollOptions.filter(Boolean),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["community-polls"] });
      setShowCreatePoll(false);
      setPollQuestion("");
      setPollOptions(["", ""]);
    },
  });

  const createDiscussionMutation = useMutation({
    mutationFn: () =>
      api.post("/api/v1/community/discussions", {
        title: discTitle,
        body: discBody,
        category: discCategory,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["community-discussions"] });
      setShowCreateDiscussion(false);
      setDiscTitle("");
      setDiscBody("");
    },
  });

  const createTheoryMutation = useMutation({
    mutationFn: () =>
      api.post("/api/v1/community/theories", {
        title: theoryTitle,
        body: theoryBody,
        spoilerWarning: theorySpoiler,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["community-theories"] });
      setShowCreateTheory(false);
      setTheoryTitle("");
      setTheoryBody("");
      setTheorySpoiler(false);
    },
  });

  const likeTheoryMutation = useMutation({
    mutationFn: (theoryId: number) => api.post(`/api/v1/community/theories/${theoryId}/like`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["community-theories"] }),
  });

  const polls = apiList<Poll>(pollsData?.data);
  const discussions = apiList<Discussion>(discussionsData?.data);
  const theories = apiList<Theory>(theoriesData?.data);

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4">
        <div>
          <h1 className="text-3xl md:text-4xl font-extrabold tracking-tight">Community</h1>
          <p className="text-[var(--mopo-text-secondary)] mt-2">
            Share opinions, discuss films, and explore Movie Lover theories
          </p>
        </div>
        <Button
          size="lg"
          onClick={() => {
            if (activeTab === "polls") setShowCreatePoll(true);
            else if (activeTab === "discussions") setShowCreateDiscussion(true);
            else setShowCreateTheory(true);
          }}
          className="gap-2"
        >
          <Plus className="h-4 w-4" />
          <span className="hidden sm:inline">
            Create {activeTab === "polls" ? "Poll" : activeTab === "discussions" ? "Discussion" : "Theory"}
          </span>
          <span className="sm:hidden">Create</span>
        </Button>
      </div>

      {/* Tabs */}
      <div className="flex gap-2 border-b border-[var(--mopo-border)]">
        {tabs.map((tab) => {
          const Icon = tab.icon;
          return (
            <motion.button
              key={tab.id}
              whileHover={{ y: -2 }}
              onClick={() => setActiveTab(tab.id)}
              className={`flex items-center justify-center gap-2 pb-4 px-1 text-sm font-semibold transition-all relative ${
                activeTab === tab.id
                  ? "text-[var(--mopo-primary)]"
                  : "text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)]"
              }`}
            >
              <Icon className="h-4 w-4" />
              <span className="hidden sm:inline">{tab.label}</span>
              {activeTab === tab.id && (
                <motion.div
                  layoutId="activeTab"
                  className="absolute bottom-0 left-0 right-0 h-0.5 bg-[var(--mopo-primary)]"
                  initial={false}
                  transition={{ duration: 0.3 }}
                />
              )}
            </motion.button>
          );
        })}
      </div>

      {/* Polls Tab */}
      {activeTab === "polls" && (
        <motion.div key="polls" initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} className="space-y-4">
          {pollsLoading ? (
            Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-56 w-full rounded-[var(--radius-lg)]" />)
          ) : polls.length === 0 ? (
            <EmptyState icon={BarChart3} title="No polls yet" description="Start a poll to gather community opinions!" />
          ) : (
            polls.map((poll, idx) => (
              <motion.div key={poll.id} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: idx * 0.05 }}>
                <Card className="border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/30 transition-colors">
                  <CardHeader className="border-b border-[var(--mopo-border)]">
                    <div className="flex items-start justify-between gap-4">
                      <div className="flex-1 min-w-0">
                        <CardTitle className="text-base leading-tight">{poll.question}</CardTitle>
                        <div className="flex items-center gap-2 mt-2 text-xs text-[var(--mopo-muted)]">
                          <span className="font-medium">{poll.creatorName}</span>
                          <span>·</span>
                          <span>{poll.totalVotes} {poll.totalVotes === 1 ? 'vote' : 'votes'}</span>
                          {poll.movieTitle && <Badge variant="secondary" className="text-[10px] py-0.5">{poll.movieTitle}</Badge>}
                        </div>
                      </div>
                      {poll.isActive && <Badge variant="success" className="flex-shrink-0">Active</Badge>}
                    </div>
                  </CardHeader>
                  <CardContent className="pt-6 space-y-2">
                    {poll.options.map((option) =>
                      poll.userVotedOptionId ? (
                        <PollVoteBar
                          key={option.id}
                          option={option}
                          totalVotes={poll.totalVotes}
                          voted={option.id === poll.userVotedOptionId}
                        />
                      ) : (
                        <motion.button
                          key={option.id}
                          whileHover={{ scale: 1.02 }}
                          whileTap={{ scale: 0.98 }}
                          onClick={() => voteMutation.mutate({ pollId: poll.id, optionId: option.id })}
                          className="w-full text-left rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-3 text-sm font-medium hover:border-[var(--mopo-primary)]/50 hover:bg-[var(--mopo-primary)]/8 transition-all"
                        >
                          {option.optionText}
                        </motion.button>
                      )
                    )}
                  </CardContent>
                </Card>
              </motion.div>
            ))
          )}
        </motion.div>
      )}

      {/* Discussions Tab */}
      {activeTab === "discussions" && (
        <motion.div key="discussions" initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} className="space-y-4">
          {discussionsLoading ? (
            Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-32 w-full rounded-[var(--radius-lg)]" />)
          ) : discussions.length === 0 ? (
            <EmptyState icon={MessageSquare} title="No discussions yet" description="Start a conversation about your favorite films!" />
          ) : (
            discussions.map((disc, idx) => (
              <motion.div key={disc.id} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: idx * 0.05 }}>
                <Card className="cursor-pointer hover:border-[var(--mopo-primary)]/30 transition-colors">
                  <CardContent className="pt-6">
                    <div className="flex items-start gap-3">
                      <Avatar name={disc.creatorName} size="sm" />
                      <div className="flex-1 min-w-0">
                        <div className="flex items-center gap-2 flex-wrap">
                          <h3 className="text-sm font-bold">{disc.title}</h3>
                          <div className="flex gap-1">
                            {disc.isPinned && (
                              <span title="Pinned" className="inline-flex">
                                <Pin className="h-3 w-3 text-[var(--mopo-accent)] flex-shrink-0" aria-hidden />
                              </span>
                            )}
                            {disc.isLocked && (
                              <span title="Locked" className="inline-flex">
                                <Lock className="h-3 w-3 text-[var(--mopo-muted)] flex-shrink-0" aria-hidden />
                              </span>
                            )}
                          </div>
                        </div>
                        <p className="text-sm text-[var(--mopo-text-secondary)] line-clamp-2 mt-2">{disc.body}</p>
                        <div className="flex items-center gap-3 mt-3 text-xs text-[var(--mopo-muted)] flex-wrap">
                          <span className="font-medium">{disc.creatorName}</span>
                          <Badge variant="secondary" className="text-[10px] py-0.5">{disc.category}</Badge>
                          <span className="flex items-center gap-1">
                            <MessageSquare className="h-3 w-3" /> {disc.replyCount}
                          </span>
                          {disc.movieTitle && <span className="text-[var(--mopo-accent)] font-medium">{disc.movieTitle}</span>}
                          <span className="ml-auto">{new Date(disc.createdAt).toLocaleDateString()}</span>
                        </div>
                      </div>
                      <ChevronRight className="h-4 w-4 text-[var(--mopo-muted)] flex-shrink-0 mt-1" />
                    </div>
                  </CardContent>
                </Card>
              </motion.div>
            ))
          )}
        </motion.div>
      )}

      {/* Theories Tab */}
      {activeTab === "theories" && (
        <motion.div key="theories" initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} className="space-y-4">
          {theoriesLoading ? (
            Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-40 w-full rounded-[var(--radius-lg)]" />)
          ) : theories.length === 0 ? (
            <EmptyState icon={Lightbulb} title="No theories yet" description="Share your wildest movie theories with the community!" />
          ) : (
            theories.map((theory, idx) => (
              <motion.div key={theory.id} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: idx * 0.05 }}>
                <TheoryCard
                  theory={theory}
                  onLike={() => likeTheoryMutation.mutate(theory.id)}
                />
              </motion.div>
            ))
          )}
        </motion.div>
      )}

      {/* Create Poll Modal */}
      <CreateModal open={showCreatePoll} onClose={() => setShowCreatePoll(false)} title="Create Poll">
        <div className="space-y-4">
          <Input
            placeholder="Ask a question..."
            value={pollQuestion}
            onChange={(e) => setPollQuestion(e.target.value)}
          />
          <div className="space-y-2">
            {pollOptions.map((opt, idx) => (
              <div key={idx} className="flex gap-2">
                <Input
                  placeholder={`Option ${idx + 1}`}
                  value={opt}
                  onChange={(e) => {
                    const updated = [...pollOptions];
                    updated[idx] = e.target.value;
                    setPollOptions(updated);
                  }}
                />
                {pollOptions.length > 2 && (
                  <Button variant="ghost" size="icon" onClick={() => setPollOptions(pollOptions.filter((_, i) => i !== idx))}>
                    <X className="h-4 w-4" />
                  </Button>
                )}
              </div>
            ))}
            {pollOptions.length < 6 && (
              <Button variant="ghost" size="sm" onClick={() => setPollOptions([...pollOptions, ""])}>
                <Plus className="h-3 w-3" /> Add Option
              </Button>
            )}
          </div>
          <Button
            className="w-full"
            onClick={() => createPollMutation.mutate()}
            disabled={!pollQuestion.trim() || pollOptions.filter(Boolean).length < 2}
            loading={createPollMutation.isPending}
          >
            <Send className="h-4 w-4" /> Create Poll
          </Button>
        </div>
      </CreateModal>

      {/* Create Discussion Modal */}
      <CreateModal open={showCreateDiscussion} onClose={() => setShowCreateDiscussion(false)} title="Start Discussion">
        <div className="space-y-4">
          <Input
            placeholder="Discussion title..."
            value={discTitle}
            onChange={(e) => setDiscTitle(e.target.value)}
          />
          <select
            value={discCategory}
            onChange={(e) => setDiscCategory(e.target.value)}
            className="w-full h-10 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 text-sm text-[var(--mopo-text-primary)]"
          >
            <option>General</option>
            <option>Reviews</option>
            <option>Recommendations</option>
            <option>Industry News</option>
          </select>
          <textarea
            placeholder="What's on your mind?"
            value={discBody}
            onChange={(e) => setDiscBody(e.target.value)}
            className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 min-h-[120px] resize-none"
          />
          <Button
            className="w-full"
            onClick={() => createDiscussionMutation.mutate()}
            disabled={!discTitle.trim() || !discBody.trim()}
            loading={createDiscussionMutation.isPending}
          >
            <Send className="h-4 w-4" /> Post Discussion
          </Button>
        </div>
      </CreateModal>

      {/* Create Theory Modal */}
      <CreateModal open={showCreateTheory} onClose={() => setShowCreateTheory(false)} title="Share a Theory">
        <div className="space-y-4">
          <Input
            placeholder="Theory title..."
            value={theoryTitle}
            onChange={(e) => setTheoryTitle(e.target.value)}
          />
          <textarea
            placeholder="Explain your theory..."
            value={theoryBody}
            onChange={(e) => setTheoryBody(e.target.value)}
            className="w-full rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] p-3 text-sm text-[var(--mopo-text-primary)] placeholder:text-[var(--mopo-muted)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)]/20 min-h-[120px] resize-none"
          />
          <label className="flex items-center gap-2 text-sm cursor-pointer">
            <input
              type="checkbox"
              checked={theorySpoiler}
              onChange={(e) => setTheorySpoiler(e.target.checked)}
              className="rounded"
            />
            Contains spoilers
          </label>
          <Button
            className="w-full"
            onClick={() => createTheoryMutation.mutate()}
            disabled={!theoryTitle.trim() || !theoryBody.trim()}
            loading={createTheoryMutation.isPending}
          >
            <Send className="h-4 w-4" /> Share Theory
          </Button>
        </div>
      </CreateModal>
    </motion.div>
  );
}

function TheoryCard({ theory, onLike }: { theory: Theory; onLike: () => void }) {
  const [revealed, setRevealed] = useState(!theory.spoilerWarning);

  return (
    <Card className="hover:border-[var(--mopo-primary)]/30 transition-colors">
      <CardContent className="pt-6">
        <div className="flex items-start justify-between gap-4">
          <div className="flex-1 min-w-0">
            <div className="flex items-center gap-2 mb-1 flex-wrap">
              <h3 className="text-sm font-bold">{theory.title}</h3>
              {theory.spoilerWarning && (
                <Badge variant="warning" className="text-[10px] py-0.5">Spoiler</Badge>
              )}
            </div>
            <div className="flex items-center gap-2 text-xs text-[var(--mopo-muted)] mb-3 flex-wrap">
              <span className="font-medium">{theory.userName}</span>
              <span>·</span>
              <span className="text-[var(--mopo-accent)]">{theory.movieTitle}</span>
              <span>·</span>
              <span>{new Date(theory.createdAt).toLocaleDateString()}</span>
            </div>
            {theory.spoilerWarning && !revealed ? (
              <motion.button
                whileHover={{ x: 4 }}
                onClick={() => setRevealed(true)}
                className="flex items-center gap-2 text-sm text-[var(--mopo-primary)] hover:gap-3 transition-all"
              >
                <Eye className="h-4 w-4" /> Click to reveal spoiler
              </motion.button>
            ) : (
              <div>
                <p className="text-sm text-[var(--mopo-text-secondary)] leading-relaxed">{theory.body}</p>
                {theory.spoilerWarning && revealed && (
                  <motion.button
                    initial={{ opacity: 0 }}
                    animate={{ opacity: 1 }}
                    onClick={() => setRevealed(false)}
                    className="flex items-center gap-1 mt-2 text-xs text-[var(--mopo-muted)] hover:text-[var(--mopo-primary)] transition-colors"
                  >
                    <EyeOff className="h-3 w-3" /> Hide spoiler
                  </motion.button>
                )}
              </div>
            )}
          </div>
        </div>
        <motion.button
          whileHover={{ scale: 1.05 }}
          onClick={onLike}
          className={`flex items-center gap-1 mt-4 pt-3 border-t border-[var(--mopo-border)] text-xs font-semibold transition-colors ${
            theory.likedByCurrentUser
              ? "text-[var(--mopo-primary)]"
              : "text-[var(--mopo-muted)] hover:text-[var(--mopo-primary)]"
          }`}
        >
          <ThumbsUp className={`h-3.5 w-3.5 ${theory.likedByCurrentUser ? "fill-current" : ""}`} />
          {theory.likeCount}
        </motion.button>
      </CardContent>
    </Card>
  );
}
