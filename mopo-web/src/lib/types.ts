export interface ApiResponse<T> {
  success: boolean;
  data: T;
  error?: string;
  message?: string;
  timestamp: string;
}

export interface PagedResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export interface User {
  id: number;
  name: string;
  email: string;
  role: "B2B_USER" | "B2C_USER" | "ADMIN";
  companyName?: string;
  bio?: string;
  avatarUrl?: string;
  favoriteGenres?: string;
  totalPoints?: number;
  fanLevel?: string;
}

export interface AuthResponse {
  /** Phase 1: tokens are no longer returned in the body (HttpOnly cookies instead). */
  token?: string;
  refreshToken?: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export interface Movie {
  id: number;
  title: string;
  description?: string;
  posterUrl?: string;
  trailerUrl?: string;
  genre?: string;
  language?: string;
  director?: string;
  cast?: string;
  releaseDate?: string;
  runtimeMinutes?: number;
  certification?: string;
  bannerUrl?: string;
  tagline?: string;
  tmdbRating?: number;
  tmdbVoteCount?: number;
  popularity?: number;
  isFavorited?: boolean;
  isInWatchlist?: boolean;
}

export interface Campaign {
  id: number;
  title: string;
  description?: string;
  imageUrl?: string;
  campaignType: string;
  status: string;
  prizeDescription?: string;
  winnerSelectionMethod?: string;
  winnerCount?: number;
  maxEntries?: number;
  startDate?: string;
  endDate?: string;
  createdAt?: string;
  movieTitle?: string;
  movieId?: number;
  totalEntries?: number;
  uniqueParticipants?: number;
}

export interface Notification {
  id: number;
  type: string;
  title: string;
  message: string;
  link?: string;
  icon?: string;
  read: boolean;
  createdAt: string;
}

export interface Supercut {
  id: number;
  title: string;
  sourceVideoUrl?: string;
  processedVideoUrl?: string;
  startTimeSeconds?: number;
  endTimeSeconds?: number;
  durationSeconds?: number;
  status: string;
  errorMessage?: string;
  createdAt?: string;
  publishedAt?: string;
  promotionId?: number;
  promotionTitle?: string;
}

export interface Promotion {
  id: number;
  title: string;
  description?: string;
  imageUrl?: string;
  videoUrl?: string;
  viewCount: number;
  ownerId?: number;
  ownerName?: string;
  /** P3: promotion fields (live Dec 4, 2026). */
  movieId?: number | null;
  movieTitle?: string | null;
  /** Reuses MovieContentType + ANNOUNCEMENT. */
  type?: string | null;
  published?: boolean;
}

export interface LiveEvent {
  id: number;
  movieId?: number | null;
  movieTitle?: string | null;
  title: string;
  kind: string;
  platform?: string | null;
  url?: string | null;
  youtubeKey?: string | null;
  venue?: string | null;
  scheduledAt?: string | null;
  status: string;
  replayUrl?: string | null;
  createdByName?: string | null;
  createdAt?: string;
}

export interface MovieTrivia {
  id: number;
  movieId: number;
  fact: string;
  submittedByName?: string | null;
  approved?: boolean;
  createdAt?: string;
}

export interface MovieQuote {
  id: number;
  movieId: number;
  quote: string;
  character?: string | null;
  submittedByName?: string | null;
  approved?: boolean;
  createdAt?: string;
}

export interface BoxOffice {
  movieId?: number;
  budget?: number | null;
  openingGross?: number | null;
  worldwideGross?: number | null;
  awardsLine?: string | null;
  source: "TMDB" | "PRODUCER";
}

export interface MovieRating {
  average: number;
  voteCount: number;
  myRating?: number | null;
}

export interface GamificationStats {
  totalPoints: number;
  fanLevel: string;
  loginStreak: number;
  badges: Badge[];
}

export interface Badge {
  id: number;
  badgeType: string;
  badgeName: string;
  badgeDescription?: string;
  badgeIcon?: string;
  earnedAt: string;
}

export interface Poll {
  id: number;
  question: string;
  pollType: string;
  isActive: boolean;
  createdAt: string;
  endsAt?: string;
  creatorName: string;
  movieTitle?: string;
  options: PollOption[];
  totalVotes: number;
  userVotedOptionId?: number;
}

export interface PollOption {
  id: number;
  optionText: string;
  voteCount: number;
  percentage: number;
}

export interface Discussion {
  id: number;
  title: string;
  body: string;
  category: string;
  isPinned: boolean;
  isLocked: boolean;
  replyCount: number;
  createdAt: string;
  creatorName: string;
  movieTitle?: string;
}

export interface Theory {
  id: number;
  title: string;
  body: string;
  spoilerWarning: boolean;
  likeCount: number;
  createdAt: string;
  userName: string;
  movieTitle: string;
  likedByCurrentUser: boolean;
}
