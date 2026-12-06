"use client";

import { useEffect, useState } from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { motion } from "framer-motion";
import {
  Trophy, Clock, Gift, Users, Ticket, Share2,
  Link2, Twitter, Facebook, Copy, CheckCircle2,
  Film, Star, Heart, MessageCircle, Eye,
} from "lucide-react";
import { useParams } from "next/navigation";
import Link from "next/link";
import { api, publicGet } from "@/lib/api";
import type { ApiResponse, Campaign } from "@/lib/types";
import { useAuthStore } from "@/stores/auth-store";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { Input } from "@/components/ui/input";

interface CampaignDetail extends Campaign {
  entryActions?: EntryAction[];
  userEntryCount?: number;
  referralCode?: string;
}

interface EntryAction {
  id: string;
  type: string;
  label: string;
  entriesAwarded: number;
  completed: boolean;
}

// BU-7 — quiz questions are public (no correct answers in the response);
// answering needs a signed-in user. The section renders ONLY when the
// campaign actually has questions — no questions, no quiz UI.
interface QuizQuestion {
  id: number;
  question: string;
  options: string[];
  points: number;
}

interface QuizAnswerResult {
  correct: boolean;
  pointsEarned: number;
  totalPoints: number;
  correctAnswers: number;
  answeredCount: number;
  questionCount: number;
  quizCompleted: boolean;
  entriesEarned?: number;
}

// Backend GET /api/v1/campaigns/{id} returns data: { campaign, enabledActions,
// completedActions, userEntryCount, hasEntered, totalParticipants } — the
// campaign is NESTED, not the data itself.
interface CampaignDetailResponse {
  campaign: CampaignDetail;
  enabledActions?: { actionType: string; entriesAwarded: number }[];
  completedActions?: string[];
  userEntryCount?: number;
  hasEntered?: boolean;
  totalParticipants?: number;
}

function humanizeActionType(actionType: string): string {
  return actionType
    .split("_")
    .map((w) => w.charAt(0) + w.slice(1).toLowerCase())
    .join(" ");
}

const actionIcons: Record<string, typeof Film> = {
  WATCH_TRAILER: Film,
  RATE_MOVIE: Star,
  FAVORITE: Heart,
  COMMENT: MessageCircle,
  SHARE: Share2,
  VIEW: Eye,
  REFER: Link2,
};

function ProgressRing({ current, max, size = 120 }: { current: number; max: number; size?: number }) {
  const strokeWidth = 8;
  const radius = (size - strokeWidth) / 2;
  const circumference = radius * 2 * Math.PI;
  const progress = max > 0 ? Math.min(current / max, 1) : 0;
  const offset = circumference - progress * circumference;

  return (
    <div className="relative" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90">
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="transparent"
          stroke="var(--mopo-border)"
          strokeWidth={strokeWidth}
        />
        <motion.circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="transparent"
          stroke="var(--mopo-primary)"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          initial={{ strokeDashoffset: circumference }}
          animate={{ strokeDashoffset: offset }}
          transition={{ duration: 1.5, ease: "easeOut" }}
          strokeDasharray={circumference}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-2xl font-extrabold">{current}</span>
        <span className="text-xs text-[var(--mopo-muted)]">entries</span>
      </div>
    </div>
  );
}

function CountdownDisplay({ endDate }: { endDate: string }) {
  const [time, setTime] = useState({ days: 0, hours: 0, minutes: 0, seconds: 0 });

  useEffect(() => {
    const calc = () => {
      const diff = Math.max(0, new Date(endDate).getTime() - Date.now());
      setTime({
        days: Math.floor(diff / 86400000),
        hours: Math.floor((diff % 86400000) / 3600000),
        minutes: Math.floor((diff % 3600000) / 60000),
        seconds: Math.floor((diff % 60000) / 1000),
      });
    };
    calc();
    const interval = setInterval(calc, 1000);
    return () => clearInterval(interval);
  }, [endDate]);

  const units = [
    { label: "Days", value: time.days },
    { label: "Hours", value: time.hours },
    { label: "Min", value: time.minutes },
    { label: "Sec", value: time.seconds },
  ];

  return (
    <div className="flex gap-3">
      {units.map((u) => (
        <div key={u.label} className="text-center">
          <div className="w-14 h-14 rounded-[var(--radius-md)] bg-[var(--mopo-input-bg)] border border-[var(--mopo-border)] flex items-center justify-center text-xl font-extrabold">
            {String(u.value).padStart(2, "0")}
          </div>
          <p className="text-[10px] text-[var(--mopo-muted)] mt-1">{u.label}</p>
        </div>
      ))}
    </div>
  );
}

export default function CampaignDetailPage() {
  const { id } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [copied, setCopied] = useState(false);
  const user = useAuthStore((s) => s.user);
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated);
  const hydrated = useAuthStore((s) => s.hydrated);
  // BU-7 quiz state: one selected option + one result per question.
  const [quizSelections, setQuizSelections] = useState<Record<number, number>>({});
  const [quizResults, setQuizResults] = useState<Record<number, QuizAnswerResult>>({});
  const [quizError, setQuizError] = useState<string | null>(null);
  const [quizAuthNote, setQuizAuthNote] = useState(false);

  const { data, isLoading } = useQuery({
    queryKey: ["campaign", id],
    queryFn: () => api.get<ApiResponse<CampaignDetailResponse>>(`/api/v1/campaigns/${id}`),
  });

  // Referral code lives on a separate auth-required endpoint. The old code
  // fired it for everyone with retry: false — on a cold backend the single
  // attempt failed and the card silently never appeared (the R4 finding).
  // Now: only fire once the session is known and signed in, retry on
  // failure, and show a loading/error state instead of hiding the card.
  const {
    data: referralData,
    isPending: referralPending,
    isError: referralError,
  } = useQuery({
    queryKey: ["campaign-referral", id],
    queryFn: () =>
      api.get<ApiResponse<{ referralCode: string; referralCount: number }>>(
        `/api/v1/campaigns/${id}/referral-code`
      ),
    enabled: hydrated && isAuthenticated,
  });

  const enterMutation = useMutation({
    mutationFn: (actionType: string) =>
      api.post(`/api/v1/campaigns/${id}/enter`, { actionType }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["campaign", id] }),
  });

  // BU-7 — quiz questions (public read, so an anonymous visitor is never
  // bounced to login by this fetch; answering still needs sign-in).
  const { data: quizData } = useQuery({
    queryKey: ["campaign-quiz", id],
    queryFn: () =>
      publicGet<ApiResponse<QuizQuestion[]>>(`/api/v1/campaigns/${id}/quiz/questions`),
    retry: false,
  });
  const quizQuestions: QuizQuestion[] = Array.isArray(quizData?.data)
    ? quizData.data
    : [];

  const answerQuizMutation = useMutation({
    mutationFn: ({ questionId, selectedIndex }: { questionId: number; selectedIndex: number }) =>
      api.post<ApiResponse<QuizAnswerResult>>(`/api/v1/campaigns/${id}/quiz/answer`, {
        questionId,
        selectedIndex,
      }),
    onSuccess: (res, { questionId }) => {
      const result = res.data;
      if (!result) return;
      setQuizResults((prev) => ({ ...prev, [questionId]: result }));
      setQuizError(null);
      // Answering every question completes the COMPLETE_QUIZ entry action
      // server-side (entriesEarned comes back on the final answer).
      if (result.quizCompleted) {
        queryClient.invalidateQueries({ queryKey: ["campaign", id] });
      }
    },
    onError: (e: Error) => setQuizError(e.message || "Could not submit your answer."),
  });

  const quizCompletedCount = Object.keys(quizResults).length;
  // The backend reports the running total on every answer, so the latest
  // result's total is the score — don't sum across answers.
  const quizScore = Object.values(quizResults).reduce((max, r) => Math.max(max, r.totalPoints ?? 0), 0);
  const quizDone = quizQuestions.length > 0 && quizCompletedCount >= quizQuestions.length;
  const quizEntriesEarned = Object.values(quizResults).find((r) => r.quizCompleted)?.entriesEarned ?? 0;

  // Unwrap the nested campaign and map the backend's enabledActions
  // ({actionType, entriesAwarded}) to the entry-action rows this page renders.
  const campaign = data?.data?.campaign;
  const completedActions = new Set(data?.data?.completedActions ?? []);
  const entryActions: EntryAction[] = (data?.data?.enabledActions ?? []).map((a) => ({
    id: a.actionType,
    type: a.actionType,
    label: humanizeActionType(a.actionType),
    entriesAwarded: a.entriesAwarded,
    completed: completedActions.has(a.actionType),
  }));
  const userEntryCount = data?.data?.userEntryCount ?? campaign?.userEntryCount ?? 0;
  const referralCode = referralData?.data?.referralCode;

  const copyReferral = () => {
    if (referralCode) {
      navigator.clipboard.writeText(`${window.location.origin}/b2c/campaigns/${id}?ref=${referralCode}`);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    }
  };

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-[300px] w-full rounded-[var(--radius-xl)]" />
        <Skeleton className="h-[200px] w-full" />
        <Skeleton className="h-[200px] w-full" />
      </div>
    );
  }

  if (!campaign) {
    return (
      <div className="flex flex-col items-center justify-center py-24">
        <Trophy className="h-16 w-16 text-[var(--mopo-muted)] mb-4" />
        <h2 className="text-xl font-bold">Campaign not found</h2>
      </div>
    );
  }

  const statusVariant: Record<string, "success" | "warning" | "danger" | "secondary"> = {
    ACTIVE: "success",
    UPCOMING: "warning",
    ENDED: "danger",
  };

  return (
    <motion.div initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="space-y-6">
      {/* Header */}
      <div className="relative rounded-[var(--radius-xl)] overflow-hidden">
        <div className="h-[280px] bg-gradient-to-br from-[var(--mopo-primary)]/20 to-[var(--mopo-accent)]/10">
          {campaign.imageUrl ? (
            <img
              src={campaign.imageUrl}
              alt={campaign.title}
              className="h-full w-full object-cover"
            />
          ) : (
            <div className="flex h-full items-center justify-center">
              <Trophy className="h-24 w-24 text-[var(--mopo-accent)]/20" />
            </div>
          )}
          <div className="absolute inset-0 bg-gradient-to-t from-[var(--mopo-bg-start)] via-black/40 to-transparent" />
        </div>
        <div className="absolute bottom-0 left-0 right-0 p-6 md:p-8">
          <Badge variant={statusVariant[campaign.status] ?? "secondary"} className="mb-3">
            {campaign.status}
          </Badge>
          <h1 className="text-2xl md:text-4xl font-extrabold text-white">{campaign.title}</h1>
          {campaign.description && (
            <p className="mt-2 text-white/70 max-w-2xl">{campaign.description}</p>
          )}
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Main Content */}
        <div className="lg:col-span-2 space-y-6">
          {/* Countdown */}
          {campaign.endDate && campaign.status === "ACTIVE" && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Clock className="h-5 w-5 text-[var(--mopo-accent)]" /> Time Remaining
                </CardTitle>
              </CardHeader>
              <CardContent>
                <CountdownDisplay endDate={campaign.endDate} />
              </CardContent>
            </Card>
          )}

          {/* Entry Actions */}
          {entryActions.length > 0 && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Ticket className="h-5 w-5 text-[var(--mopo-primary)]" /> Earn Entries
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3">
                {entryActions.map((action) => {
                  const Icon = actionIcons[action.type] ?? Ticket;
                  return (
                    <div
                      key={action.id}
                      className={`flex items-center gap-4 p-4 rounded-[var(--radius-md)] border transition-colors ${
                        action.completed
                          ? "border-emerald-500/30 bg-emerald-500/5"
                          : "border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/40"
                      }`}
                    >
                      <div
                        className="flex h-10 w-10 items-center justify-center rounded-[var(--radius-md)]"
                        style={{
                          backgroundColor: action.completed
                            ? "rgb(16 185 129 / 0.15)"
                            : "color-mix(in srgb, var(--mopo-primary) 15%, transparent)",
                        }}
                      >
                        {action.completed ? (
                          <CheckCircle2 className="h-5 w-5 text-emerald-400" />
                        ) : (
                          <Icon className="h-5 w-5 text-[var(--mopo-primary)]" />
                        )}
                      </div>
                      <div className="flex-1">
                        <p className="text-sm font-semibold">{action.label}</p>
                        <p className="text-xs text-[var(--mopo-accent)]">
                          +{action.entriesAwarded} {action.entriesAwarded === 1 ? "entry" : "entries"}
                        </p>
                      </div>
                      {!action.completed && (
                        <Button
                          size="sm"
                          onClick={() => {
                            // BU-7: COMPLETE_QUIZ is earned by answering the
                            // quiz, not by a one-click "Complete" — send the
                            // fan to the quiz section instead.
                            if (action.type === "COMPLETE_QUIZ" && quizQuestions.length > 0) {
                              document.getElementById("campaign-quiz")?.scrollIntoView({ behavior: "smooth" });
                              return;
                            }
                            enterMutation.mutate(action.type);
                          }}
                          loading={enterMutation.isPending}
                        >
                          {action.type === "COMPLETE_QUIZ" && quizQuestions.length > 0
                            ? "Take the quiz"
                            : "Complete"}
                        </Button>
                      )}
                    </div>
                  );
                })}
              </CardContent>
            </Card>
          )}

          {/* BU-7 — Quiz. Renders ONLY when the campaign has quiz
              questions; a campaign with none shows nothing here. */}
          {quizQuestions.length > 0 && (
            <Card id="campaign-quiz">
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Star className="h-5 w-5 text-[var(--mopo-accent)]" /> Campaign Quiz
                </CardTitle>
                <p className="text-sm text-[var(--mopo-text-secondary)]">
                  Answer all {quizQuestions.length} {quizQuestions.length === 1 ? "question" : "questions"} to earn your quiz entries.
                  {quizCompletedCount > 0 && (
                    <> Score so far: {quizScore} pts · {quizCompletedCount}/{quizQuestions.length} answered</>
                  )}
                </p>
              </CardHeader>
              <CardContent className="space-y-5">
                {quizQuestions.map((q, qIdx) => {
                  const result = quizResults[q.id];
                  const selected = quizSelections[q.id];
                  const answered = Boolean(result);
                  return (
                    <div key={q.id} className="rounded-[var(--radius-md)] border border-[var(--mopo-border)] p-4">
                      <p className="text-sm font-semibold">
                        {qIdx + 1}. {q.question}
                        <span className="ml-2 text-xs font-normal text-[var(--mopo-accent)]">
                          {q.points} pts
                        </span>
                      </p>
                      <div className="mt-3 grid gap-2">
                        {(q.options ?? []).map((option, optIdx) => {
                          const isSelected = selected === optIdx;
                          const isCorrectAnswer = answered && result.correct && isSelected;
                          const isWrongPick = answered && !result.correct && isSelected;
                          return (
                            <button
                              key={optIdx}
                              type="button"
                              disabled={answered || answerQuizMutation.isPending}
                              onClick={() => {
                                if (!user) {
                                  setQuizAuthNote(true);
                                  return;
                                }
                                setQuizAuthNote(false);
                                setQuizSelections((prev) => ({ ...prev, [q.id]: optIdx }));
                                answerQuizMutation.mutate({ questionId: q.id, selectedIndex: optIdx });
                              }}
                              className={`rounded-[var(--radius-md)] border px-3 py-2 text-left text-sm transition-colors disabled:cursor-default ${
                                isCorrectAnswer
                                  ? "border-emerald-500/50 bg-emerald-500/10 text-emerald-300"
                                  : isWrongPick
                                    ? "border-red-500/50 bg-red-500/10 text-red-300"
                                    : isSelected
                                      ? "border-[var(--mopo-primary)] bg-[var(--mopo-primary)]/10"
                                      : "border-[var(--mopo-border)] hover:border-[var(--mopo-primary)]/50"
                              }`}
                            >
                              {option}
                              {isCorrectAnswer && " ✓"}
                              {isWrongPick && " ✗"}
                            </button>
                          );
                        })}
                      </div>
                      {answered && (
                        <p className="mt-2 text-xs font-medium text-[var(--mopo-text-secondary)]">
                          {result.correct
                            ? `Correct! +${result.pointsEarned} pts`
                            : "Not quite — no points for this one."}
                        </p>
                      )}
                    </div>
                  );
                })}
                {quizDone && (
                  <p className="rounded-[var(--radius-md)] border border-emerald-500/30 bg-emerald-500/5 px-3 py-2 text-sm font-medium text-emerald-300">
                    Quiz complete — {quizScore} pts
                    {quizEntriesEarned > 0
                      ? ` · +${quizEntriesEarned} ${quizEntriesEarned === 1 ? "entry" : "entries"} earned!`
                      : " · the quiz entries will show in your entry count."}
                  </p>
                )}
                {quizAuthNote && (
                  <p className="text-sm text-[var(--mopo-text-secondary)]">
                    Sign in to answer the quiz and earn entries.{" "}
                    <Link href="/auth/login" className="font-semibold text-[var(--mopo-primary)] hover:underline">
                      Sign in
                    </Link>
                  </p>
                )}
                {quizError && (
                  <p className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300">
                    {quizError}
                  </p>
                )}
              </CardContent>
            </Card>
          )}

          {/* Referral — shown to every signed-in visitor: the code while it
              loads, the link once fetched, and an honest error if the
              fetch fails after retries (never silently absent). */}
          {hydrated && isAuthenticated && (
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Link2 className="h-5 w-5 text-[var(--mopo-primary)]" /> Refer Friends
                </CardTitle>
              </CardHeader>
              <CardContent>
                <p className="text-sm text-[var(--mopo-text-secondary)] mb-4">
                  Share your referral link to earn bonus entries for each friend who joins!
                </p>
                {referralCode ? (
                  <div className="flex gap-2">
                    <Input
                      readOnly
                      value={`${typeof window !== "undefined" ? window.location.origin : ""}/b2c/campaigns/${id}?ref=${referralCode}`}
                      className="text-xs"
                    />
                    <Button variant="secondary" onClick={copyReferral}>
                      {copied ? <CheckCircle2 className="h-4 w-4 text-emerald-400" /> : <Copy className="h-4 w-4" />}
                    </Button>
                  </div>
                ) : referralPending ? (
                  <p className="text-sm text-[var(--mopo-muted)]">Loading your referral link…</p>
                ) : referralError ? (
                  <p className="text-sm text-red-300">
                    Couldn&apos;t load your referral link just now — please reload the page.
                  </p>
                ) : null}
              </CardContent>
            </Card>
          )}
        </div>

        {/* Sidebar */}
        <div className="space-y-6">
          {/* Progress */}
          <Card>
            <CardContent className="pt-6 flex flex-col items-center">
              <ProgressRing
                current={userEntryCount}
                max={campaign.maxEntries ?? 100}
              />
              <p className="mt-4 text-sm text-[var(--mopo-text-secondary)]">Your Entries</p>
              {campaign.maxEntries && (
                <p className="text-xs text-[var(--mopo-muted)]">Max: {campaign.maxEntries}</p>
              )}
            </CardContent>
          </Card>

          {/* Campaign Info */}
          <Card>
            <CardContent className="pt-6 space-y-4">
              {campaign.prizeDescription && (
                <div className="flex items-start gap-3">
                  <Gift className="h-5 w-5 text-[var(--mopo-accent)] flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-[var(--mopo-muted)]">Prize</p>
                    <p className="text-sm font-semibold">{campaign.prizeDescription}</p>
                  </div>
                </div>
              )}
              {campaign.winnerCount && (
                <div className="flex items-start gap-3">
                  <Trophy className="h-5 w-5 text-[var(--mopo-accent)] flex-shrink-0 mt-0.5" />
                  <div>
                    <p className="text-xs text-[var(--mopo-muted)]">Winners</p>
                    <p className="text-sm font-semibold">{campaign.winnerCount}</p>
                  </div>
                </div>
              )}
              <div className="flex items-start gap-3">
                <Users className="h-5 w-5 text-[var(--mopo-primary)] flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-[var(--mopo-muted)]">Participants</p>
                  <p className="text-sm font-semibold">{campaign.uniqueParticipants ?? 0}</p>
                </div>
              </div>
              <div className="flex items-start gap-3">
                <Ticket className="h-5 w-5 text-[var(--mopo-primary)] flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-[var(--mopo-muted)]">Total Entries</p>
                  <p className="text-sm font-semibold">{campaign.totalEntries ?? 0}</p>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Share */}
          <Card>
            <CardHeader>
              <CardTitle className="text-sm flex items-center gap-2">
                <Share2 className="h-4 w-4" /> Share Campaign
              </CardTitle>
            </CardHeader>
            <CardContent className="flex gap-2">
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => window.open(`https://twitter.com/intent/tweet?url=${encodeURIComponent(window.location.href)}&text=${encodeURIComponent(campaign.title)}`, "_blank")}>
                <Twitter className="h-4 w-4" />
              </Button>
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => window.open(`https://www.facebook.com/sharer/sharer.php?u=${encodeURIComponent(window.location.href)}`, "_blank")}>
                <Facebook className="h-4 w-4" />
              </Button>
              <Button variant="secondary" size="icon" className="flex-1" onClick={() => { navigator.clipboard.writeText(window.location.href); }}>
                <Copy className="h-4 w-4" />
              </Button>
            </CardContent>
          </Card>
        </div>
      </div>
    </motion.div>
  );
}
