"use client";

import { useState, useEffect } from "react";
import { Link2, Plus, Film, Eye, Heart, MessageSquare, Pin, Trash2, Send, BarChart3, Users, Megaphone, Star } from "lucide-react";
import { FeatureGuide } from "@/components/feature-guide";
import { api } from "@/lib/api";

interface BridgePost {
  id: number;
  movieId: number;
  title: string;
  content: string;
  postType: string;
  mediaUrl?: string;
  isExclusive: boolean;
  likesCount: number;
  commentsCount: number;
  viewsCount: number;
  isPinned: boolean;
  createdAt: string;
}

interface Movie {
  id: number;
  title: string;
}

const POST_TYPES = [
  { value: "BTS", label: "Behind the Scenes", icon: Film, color: "bg-purple-100 text-purple-700 dark:bg-purple-500/20 dark:text-purple-400" },
  { value: "ANNOUNCEMENT", label: "Announcement", icon: Megaphone, color: "bg-blue-100 text-blue-700 dark:bg-blue-500/20 dark:text-blue-400" },
  { value: "PREVIEW", label: "Exclusive Preview", icon: Eye, color: "bg-amber-100 text-amber-700 dark:bg-amber-500/20 dark:text-amber-400" },
  { value: "QA", label: "Q&A with Movie Lovers", icon: MessageSquare, color: "bg-green-100 text-green-700 dark:bg-green-500/20 dark:text-green-400" },
  { value: "POLL", label: "Movie Lover Poll", icon: BarChart3, color: "bg-pink-100 text-pink-700 dark:bg-pink-500/20 dark:text-pink-400" },
];

export default function StudioBridgePage() {
  const [posts, setPosts] = useState<BridgePost[]>([]);
  const [movies, setMovies] = useState<Movie[]>([]);
  const [showCreate, setShowCreate] = useState(false);
  const [signalData, setSignalData] = useState<any>(null);
  const [loading, setLoading] = useState(true);

  // Form state
  const [formMovieId, setFormMovieId] = useState("");
  const [formTitle, setFormTitle] = useState("");
  const [formContent, setFormContent] = useState("");
  const [formPostType, setFormPostType] = useState("ANNOUNCEMENT");
  const [formMediaUrl, setFormMediaUrl] = useState("");
  const [formExclusive, setFormExclusive] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    loadData();
  }, []);

  const loadData = async () => {
    setLoading(true);
    try {
      const [postsRes, moviesRes] = await Promise.all([
        api.get<{ data: BridgePost[] }>("/api/v1/studio-bridge/posts/my").catch(() => ({ data: [] as BridgePost[] })),
        api.get<{ data: Movie[] }>("/api/v1/analytics/movies/search?q=").catch(() => ({ data: [] as Movie[] })),
      ]);
      setPosts(postsRes.data || []);
      const movieList = moviesRes.data || [];
      setMovies(movieList);

      // Load Movie Lover signals
      if (movieList.length > 0) {
        const ids = movieList.slice(0, 20).map((m: Movie) => m.id);
        const signalRes = await api.post<{ data: Record<string, unknown> }>("/api/v1/studio-bridge/signals/dashboard", { movieIds: ids }).catch(() => ({ data: null }));
        setSignalData(signalRes.data || null);
      }
    } catch (err) {
      console.error("Failed to load bridge data:", err);
    } finally {
      setLoading(false);
    }
  };

  const createPost = async () => {
    if (!formMovieId || !formTitle || !formContent) return;
    setSubmitting(true);
    try {
      await api.post("/api/v1/studio-bridge/posts", {
        movieId: parseInt(formMovieId),
        title: formTitle,
        content: formContent,
        postType: formPostType,
        mediaUrl: formMediaUrl || null,
        isExclusive: formExclusive,
      });
      setShowCreate(false);
      setFormTitle("");
      setFormContent("");
      setFormMediaUrl("");
      setFormExclusive(false);
      loadData();
    } catch (err) {
      console.error("Failed to create post:", err);
    } finally {
      setSubmitting(false);
    }
  };

  const deletePost = async (postId: number) => {
    try {
      await api.delete(`/api/v1/studio-bridge/posts/${postId}`);
      setPosts(posts.filter(p => p.id !== postId));
    } catch (err) {
      console.error("Failed to delete post:", err);
    }
  };

  const togglePin = async (postId: number) => {
    try {
      await api.post(`/api/v1/studio-bridge/posts/${postId}/pin`);
      loadData();
    } catch (err) {
      console.error("Failed to toggle pin:", err);
    }
  };

  const getPostTypeConfig = (type: string) => POST_TYPES.find(pt => pt.value === type) || POST_TYPES[0];

  const SIGNAL_LABELS: Record<string, { label: string; icon: React.ReactNode; color: string }> = {
    SEQUEL_REQUEST: { label: "Sequel Requests", icon: <Star className="h-4 w-4" />, color: "text-amber-500" },
    HYPE: { label: "Hype Signals", icon: <Heart className="h-4 w-4" />, color: "text-red-500" },
    RECOMMEND: { label: "Recommendations", icon: <Users className="h-4 w-4" />, color: "text-blue-500" },
    MERCHANDISE_INTEREST: { label: "Merchandise Interest", icon: <Megaphone className="h-4 w-4" />, color: "text-green-500" },
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-[var(--mopo-text-primary)]">Studio Bridge</h1>
          <p className="text-[var(--mopo-muted)] mt-1">Connect directly with Movie Lovers — share behind-the-scenes content, announcements, and see Movie Lover signals in real-time.</p>
        </div>
        <button
          onClick={() => setShowCreate(!showCreate)}
          className="flex items-center gap-2 rounded-lg bg-[var(--mopo-primary)] px-4 py-2.5 text-sm font-medium text-white hover:opacity-90 transition-opacity"
        >
          <Plus className="h-4 w-4" />
          New Post
        </button>
      </div>

      <FeatureGuide
        featureId="studio-bridge"
        title="What is Studio Bridge?"
        description="Studio Bridge is MOPO's unique two-way channel between your studio and Movie Lovers. Post behind-the-scenes content, run polls, share exclusive previews — and see real-time Movie Lover signals like sequel requests and hype levels. Movie Lovers who have your film in their watchlist get notified of your posts."
      />

      {/* Movie Lover Signals Dashboard */}
      {signalData && (
        <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-5">
          <h2 className="text-sm font-semibold text-[var(--mopo-text-primary)] mb-4 flex items-center gap-2">
            <Users className="h-5 w-5 text-[var(--mopo-primary)]" />
            Movie Lover Signals Dashboard
            <span className="ml-2 text-xs font-normal text-[var(--mopo-muted)]">What Movie Lovers are telling you</span>
          </h2>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
            {Object.entries(signalData.aggregatedSignals || {}).map(([type, count]) => {
              const config = SIGNAL_LABELS[type] || { label: type, icon: <Star className="h-4 w-4" />, color: "text-gray-500" };
              return (
                <div key={type} className="rounded-lg border border-[var(--mopo-border)] p-3 text-center">
                  <div className={`flex justify-center mb-1 ${config.color}`}>{config.icon}</div>
                  <div className="text-2xl font-bold text-[var(--mopo-text-primary)]">{count as number}</div>
                  <div className="text-xs text-[var(--mopo-muted)]">{config.label}</div>
                </div>
              );
            })}
          </div>
          <div className="mt-3 text-xs text-[var(--mopo-muted)] text-right">
            Total signals: {signalData.totalSignals || 0} across {signalData.movieBreakdown?.length || 0} films
          </div>
        </div>
      )}

      {/* Create Post Form */}
      {showCreate && (
        <div className="rounded-xl border border-[var(--mopo-primary)]/30 bg-[var(--mopo-card-bg)] p-5 space-y-4">
          <h2 className="text-sm font-semibold text-[var(--mopo-text-primary)]">Create Bridge Post</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-medium text-[var(--mopo-muted)] mb-1">Film</label>
              <select
                value={formMovieId}
                onChange={e => setFormMovieId(e.target.value)}
                className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)]"
              >
                <option value="">Select a film...</option>
                {movies.map(m => <option key={m.id} value={m.id}>{m.title}</option>)}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-[var(--mopo-muted)] mb-1">Post Type</label>
              <select
                value={formPostType}
                onChange={e => setFormPostType(e.target.value)}
                className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)]"
              >
                {POST_TYPES.map(pt => <option key={pt.value} value={pt.value}>{pt.label}</option>)}
              </select>
            </div>
          </div>
          <div>
            <label className="block text-xs font-medium text-[var(--mopo-muted)] mb-1">Title</label>
            <input
              value={formTitle}
              onChange={e => setFormTitle(e.target.value)}
              placeholder="Post title..."
              className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)]"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-[var(--mopo-muted)] mb-1">Content</label>
            <textarea
              value={formContent}
              onChange={e => setFormContent(e.target.value)}
              placeholder="Share behind-the-scenes stories, announcements, or exclusive content..."
              rows={4}
              className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)]"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-[var(--mopo-muted)] mb-1">Media URL (optional)</label>
            <input
              value={formMediaUrl}
              onChange={e => setFormMediaUrl(e.target.value)}
              placeholder="https://..."
              className="w-full rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 py-2 text-sm text-[var(--mopo-text-primary)]"
            />
          </div>
          <div className="flex items-center gap-4">
            <label className="flex items-center gap-2 text-sm text-[var(--mopo-text-secondary)]">
              <input type="checkbox" checked={formExclusive} onChange={e => setFormExclusive(e.target.checked)} className="rounded" />
              Exclusive (only Movie Lovers with this film in watchlist)
            </label>
            <div className="flex-1" />
            <button onClick={() => setShowCreate(false)} className="px-4 py-2 text-sm text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)]">Cancel</button>
            <button
              onClick={createPost}
              disabled={!formMovieId || !formTitle || !formContent || submitting}
              className="flex items-center gap-2 rounded-lg bg-[var(--mopo-primary)] px-4 py-2 text-sm font-medium text-white hover:opacity-90 disabled:opacity-50"
            >
              <Send className="h-4 w-4" />
              {submitting ? "Publishing..." : "Publish"}
            </button>
          </div>
        </div>
      )}

      {/* Posts List */}
      {loading ? (
        <div className="text-center py-12">
          <div className="animate-spin h-8 w-8 border-2 border-[var(--mopo-primary)] border-t-transparent rounded-full mx-auto mb-3"></div>
          <p className="text-[var(--mopo-muted)]">Loading bridge posts...</p>
        </div>
      ) : posts.length === 0 ? (
        <div className="rounded-xl border border-[var(--mopo-border)] bg-[var(--mopo-card-bg)] p-12 text-center">
          <Link2 className="h-12 w-12 text-[var(--mopo-muted)] mx-auto mb-3" />
          <h3 className="text-lg font-semibold text-[var(--mopo-text-primary)]">No bridge posts yet</h3>
          <p className="text-sm text-[var(--mopo-muted)] mt-1">Create your first post to start connecting with Movie Lovers directly.</p>
        </div>
      ) : (
        <div className="space-y-3">
          {posts.map(post => {
            const typeConfig = getPostTypeConfig(post.postType);
            return (
              <div key={post.id} className={`rounded-xl border ${post.isPinned ? "border-[var(--mopo-primary)]/30" : "border-[var(--mopo-border)]"} bg-[var(--mopo-card-bg)] p-4`}>
                <div className="flex items-start gap-3">
                  <div className="flex-1">
                    <div className="flex items-center gap-2 mb-1">
                      <span className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-xs font-medium ${typeConfig.color}`}>
                        <typeConfig.icon className="h-3 w-3" />
                        {typeConfig.label}
                      </span>
                      {post.isExclusive && (
                        <span className="rounded-full bg-amber-100 text-amber-700 dark:bg-amber-500/20 dark:text-amber-400 px-2 py-0.5 text-xs font-medium">Exclusive</span>
                      )}
                      {post.isPinned && (
                        <span className="text-[var(--mopo-primary)] text-xs font-medium flex items-center gap-1">
                          <Pin className="h-3 w-3" /> Pinned
                        </span>
                      )}
                    </div>
                    <h3 className="text-sm font-semibold text-[var(--mopo-text-primary)]">{post.title}</h3>
                    <p className="text-sm text-[var(--mopo-text-secondary)] mt-1 line-clamp-2">{post.content}</p>
                  </div>
                  <div className="flex items-center gap-1 shrink-0">
                    <button onClick={() => togglePin(post.id)} className="p-1.5 rounded hover:bg-[var(--mopo-primary)]/10 text-[var(--mopo-muted)] hover:text-[var(--mopo-primary)]" title="Toggle pin">
                      <Pin className="h-4 w-4" />
                    </button>
                    <button onClick={() => deletePost(post.id)} className="p-1.5 rounded hover:bg-red-500/10 text-[var(--mopo-muted)] hover:text-red-500" title="Delete">
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
                <div className="flex items-center gap-4 mt-3 text-xs text-[var(--mopo-muted)]">
                  <span className="flex items-center gap-1"><Eye className="h-3 w-3" /> {post.viewsCount} views</span>
                  <span className="flex items-center gap-1"><Heart className="h-3 w-3" /> {post.likesCount} likes</span>
                  <span className="flex items-center gap-1"><MessageSquare className="h-3 w-3" /> {post.commentsCount} comments</span>
                  <span className="ml-auto">{new Date(post.createdAt).toLocaleDateString()}</span>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
