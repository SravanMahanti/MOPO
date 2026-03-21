"use client";

import { useState } from "react";
import { motion, AnimatePresence } from "framer-motion";
import {
  Share2, Copy, Check, Twitter, MessageCircle, X, Download,
  Heart, Film, Award
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

interface ShareCardProps {
  type: "movie" | "list" | "stats";
  title: string;
  subtitle?: string;
  description?: string;
  imageUrl?: string;
  stats?: {
    label: string;
    value: string | number;
  }[];
  rating?: number;
  author?: string;
  movieCount?: number;
}

export function ShareCard({
  type,
  title,
  subtitle,
  description,
  imageUrl,
  stats,
  rating,
  author,
  movieCount,
}: ShareCardProps) {
  const [showMenu, setShowMenu] = useState(false);
  const [copied, setCopied] = useState(false);

  const shareUrl = typeof window !== "undefined" ? window.location.href : "";

  const handleCopyLink = async () => {
    try {
      await navigator.clipboard.writeText(shareUrl);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch (err) {
      console.error("Failed to copy:", err);
    }
  };

  const handleShareTwitter = () => {
    const text = `Check out "${title}" on MOPO! ${subtitle ? subtitle : ""}`;
    const url = `https://twitter.com/intent/tweet?text=${encodeURIComponent(text)}&url=${encodeURIComponent(shareUrl)}`;
    window.open(url, "_blank");
  };

  const handleShareWhatsApp = () => {
    const text = `Check out "${title}" on MOPO! ${subtitle ? subtitle : ""} ${shareUrl}`;
    const url = `https://wa.me/?text=${encodeURIComponent(text)}`;
    window.open(url, "_blank");
  };

  const handleDownloadCard = () => {
    // In a real app, this would generate and download an image
    console.log("Downloading share card...");
  };

  const getBackgroundGradient = () => {
    if (type === "movie") return "from-blue-600 via-purple-600 to-pink-600";
    if (type === "list") return "from-green-600 via-teal-600 to-cyan-600";
    return "from-orange-600 via-red-600 to-pink-600";
  };

  const getIcon = () => {
    if (type === "movie") return <Film className="h-6 w-6" />;
    if (type === "list") return <Award className="h-6 w-6" />;
    return <Heart className="h-6 w-6" />;
  };

  return (
    <div className="space-y-4">
      {/* Preview Card */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        className={cn(
          "relative w-full rounded-xl overflow-hidden border border-[var(--mopo-border)] shadow-2xl",
          "bg-gradient-to-br",
          getBackgroundGradient()
        )}
      >
        {/* Background Image Overlay */}
        {imageUrl && (
          <div
            className="absolute inset-0 opacity-20"
            style={{
              backgroundImage: `url(${imageUrl})`,
              backgroundSize: "cover",
              backgroundPosition: "center",
            }}
          />
        )}

        {/* Gradient Overlay */}
        <div className="absolute inset-0 bg-gradient-to-br from-black/60 via-black/40 to-black/20" />

        {/* Content */}
        <div className="relative p-6 sm:p-8 space-y-4 min-h-[280px] flex flex-col justify-between">
          {/* Header */}
          <div className="space-y-2">
            <div className="flex items-center gap-2 text-white/80 text-sm font-medium">
              {getIcon()}
              <span className="capitalize">{type}</span>
            </div>
            <h2 className="text-2xl sm:text-3xl font-bold text-white break-words">
              {title}
            </h2>
            {subtitle && (
              <p className="text-white/90 text-sm font-medium">{subtitle}</p>
            )}
          </div>

          {/* Stats or Description */}
          {stats && stats.length > 0 ? (
            <div className="grid grid-cols-2 gap-3">
              {stats.map((stat, idx) => (
                <div key={idx} className="bg-white/10 backdrop-blur rounded-lg p-3">
                  <p className="text-white/70 text-xs font-medium">{stat.label}</p>
                  <p className="text-white text-lg font-bold mt-1">{stat.value}</p>
                </div>
              ))}
            </div>
          ) : description ? (
            <p className="text-white/80 text-sm line-clamp-3">{description}</p>
          ) : null}

          {/* Footer Metadata */}
          <div className="flex items-center justify-between text-xs text-white/70">
            <div className="flex items-center gap-2">
              {rating && (
                <>
                  <Heart className="h-3 w-3" />
                  <span>{rating}★</span>
                </>
              )}
              {author && (
                <>
                  <span>•</span>
                  <span>{author}</span>
                </>
              )}
              {movieCount && (
                <>
                  <span>•</span>
                  <span>{movieCount} movies</span>
                </>
              )}
            </div>
            <span>MOPO</span>
          </div>
        </div>
      </motion.div>

      {/* Share Buttons */}
      <div className="flex gap-2">
        <div className="relative flex-1">
          <Button
            onClick={() => setShowMenu(!showMenu)}
            className="w-full bg-gradient-to-r from-[var(--mopo-primary)] to-[var(--mopo-accent)] hover:from-[var(--mopo-primary)]/80 hover:to-[var(--mopo-accent)]/80 gap-2"
          >
            <Share2 className="h-4 w-4" />
            Share
          </Button>

          {/* Share Menu */}
          <AnimatePresence>
            {showMenu && (
              <motion.div
                initial={{ opacity: 0, y: -10 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -10 }}
                className="absolute bottom-full left-0 right-0 mb-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-navbar-start)] shadow-xl overflow-hidden z-50"
              >
                {/* Copy Link */}
                <button
                  onClick={handleCopyLink}
                  className="w-full flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-[var(--mopo-text-secondary)] hover:text-white hover:bg-[var(--mopo-input-bg)] transition-colors border-b border-[var(--mopo-border)]"
                >
                  {copied ? (
                    <>
                      <Check className="h-4 w-4 text-green-400" />
                      <span>Link copied!</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-4 w-4" />
                      <span>Copy Link</span>
                    </>
                  )}
                </button>

                {/* Twitter */}
                <button
                  onClick={handleShareTwitter}
                  className="w-full flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-[var(--mopo-text-secondary)] hover:text-white hover:bg-[var(--mopo-input-bg)] transition-colors border-b border-[var(--mopo-border)]"
                >
                  <Twitter className="h-4 w-4 text-blue-400" />
                  <span>Share on X</span>
                </button>

                {/* WhatsApp */}
                <button
                  onClick={handleShareWhatsApp}
                  className="w-full flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-[var(--mopo-text-secondary)] hover:text-white hover:bg-[var(--mopo-input-bg)] transition-colors"
                >
                  <MessageCircle className="h-4 w-4 text-green-400" />
                  <span>Share on WhatsApp</span>
                </button>
              </motion.div>
            )}
          </AnimatePresence>
        </div>

        {/* Download Button */}
        <Button
          onClick={handleDownloadCard}
          variant="secondary"
          size="icon"
          className="gap-2"
          title="Download as image"
        >
          <Download className="h-4 w-4" />
        </Button>
      </div>
    </div>
  );
}
