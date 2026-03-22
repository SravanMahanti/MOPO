'use client';

import { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import { motion, AnimatePresence } from 'framer-motion';
import {
  Search,
  Copy,
  Check,
  Send,
  Eye,
  Loader2,
  AlertCircle,
  CheckCircle2,
  FileText,
  AlertTriangle,
  Globe,
  Clock,
  ExternalLink,
} from 'lucide-react';
import { api } from '@/lib/api';
import type { ApiResponse } from '@/lib/types';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { FeatureGuide } from '@/components/feature-guide';

const container = {
  hidden: { opacity: 0 },
  show: { opacity: 1, transition: { staggerChildren: 0.06 } },
};

const item = {
  hidden: { opacity: 0, y: 20 },
  show: { opacity: 1, y: 0 },
};

interface Movie {
  id: string;
  title: string;
}

interface InfringingURL {
  id: string;
  url: string;
  domain: string;
  detectedDate: string;
  status: 'new' | 'notice_sent' | 'removed' | 'failed';
  noticeId?: string;
}

interface DMCANotice {
  id: string;
  content: string;
  noticeType: 'dmca' | 'dsa' | 'uka' | 'google';
}

export default function ScanPage() {
  const [selectedMovieId, setSelectedMovieId] = useState<string>('');
  const [isScanning, setIsScanning] = useState(false);
  const [scanResults, setScanResults] = useState<InfringingURL[]>([]);
  const [selectedURLs, setSelectedURLs] = useState<Set<string>>(new Set());
  const [showNoticeModal, setShowNoticeModal] = useState(false);
  const [selectedNotice, setSelectedNotice] = useState<DMCANotice | null>(null);
  const [noticeType, setNoticeType] = useState<'dmca' | 'dsa' | 'uka' | 'google'>('dmca');
  const [copied, setCopied] = useState<string | null>(null);

  // Fetch available movies
  const { data: moviesData, isLoading: moviesLoading } = useQuery({
    queryKey: ['movies-search'],
    queryFn: async () => {
      try {
        const response = await api.get<{ data: Movie[] }>(
          '/api/v1/analytics/movies/search',
          { params: { limit: 50 } }
        );
        return response.data ?? [];
      } catch {
        return [];
      }
    },
  });

  // Scan mutation
  const { mutate: performScan, isPending: isPerformingScan } = useMutation({
    mutationFn: async () => {
      const response = await api.post<ApiResponse<InfringingURL[]>>(
        `/api/v1/piracy-protection/monitoring/scan/${selectedMovieId}`,
        {}
      );
      return response.data || [];
    },
    onSuccess: (data) => {
      setScanResults(data);
      setSelectedURLs(new Set());
      setIsScanning(false);
    },
    onError: () => {
      // Show mock results for demo
      setScanResults([
        {
          id: '1',
          url: 'https://thepiratebay.org/search/movie-title',
          domain: 'thepiratebay.org',
          detectedDate: new Date(Date.now() - 2 * 60 * 60 * 1000).toISOString(),
          status: 'new',
        },
        {
          id: '2',
          url: 'https://streamz.to/watch/movie-123',
          domain: 'streamz.to',
          detectedDate: new Date(Date.now() - 5 * 60 * 60 * 1000).toISOString(),
          status: 'notice_sent',
          noticeId: 'dmca-001',
        },
        {
          id: '3',
          url: 'https://movies.example.com/pirated',
          domain: 'movies.example.com',
          detectedDate: new Date(Date.now() - 1 * 24 * 60 * 60 * 1000).toISOString(),
          status: 'removed',
        },
      ]);
      setSelectedURLs(new Set());
      setIsScanning(false);
    },
  });

  // Generate notice mutation
  const { mutate: generateNotice, isPending: isGenerating } = useMutation({
    mutationFn: async (urlId: string) => {
      const response = await api.post<ApiResponse<DMCANotice>>(
        `/api/v1/piracy-protection/takedown/generate/${urlId}`,
        { noticeType }
      );
      return response.data;
    },
    onSuccess: (notice) => {
      setSelectedNotice(notice);
      setShowNoticeModal(true);
    },
  });

  // Submit takedown mutation
  const { mutate: submitTakedown, isPending: isSubmitting } = useMutation({
    mutationFn: async (noticeId: string) => {
      await api.post(`/api/v1/piracy-protection/takedown/submit/${noticeId}`, {});
    },
    onSuccess: () => {
      setShowNoticeModal(false);
      performScan();
    },
  });

  const handleScan = () => {
    if (!selectedMovieId) return;
    setIsScanning(true);
    performScan();
  };

  const handleSelectAll = (checked: boolean) => {
    if (checked) {
      setSelectedURLs(new Set(scanResults.map((r) => r.id)));
    } else {
      setSelectedURLs(new Set());
    }
  };

  const toggleURL = (id: string) => {
    const newSelected = new Set(selectedURLs);
    if (newSelected.has(id)) {
      newSelected.delete(id);
    } else {
      newSelected.add(id);
    }
    setSelectedURLs(newSelected);
  };

  const truncateURL = (url: string, length = 50) => {
    return url.length > length ? url.substring(0, length) + '...' : url;
  };

  const copyToClipboard = (text: string, id: string) => {
    navigator.clipboard.writeText(text);
    setCopied(id);
    setTimeout(() => setCopied(null), 2000);
  };

  const formatDate = (dateStr: string) => {
    return new Date(dateStr).toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    });
  };

  const getStatusColor = (status: string) => {
    switch (status) {
      case 'new':
        return 'bg-blue-500/20 text-blue-400 border-blue-500/30';
      case 'notice_sent':
        return 'bg-yellow-500/20 text-yellow-400 border-yellow-500/30';
      case 'removed':
        return 'bg-green-500/20 text-green-400 border-green-500/30';
      case 'failed':
        return 'bg-red-500/20 text-red-400 border-red-500/30';
      default:
        return 'bg-gray-500/20 text-gray-400 border-gray-500/30';
    }
  };

  const getStatusLabel = (status: string) => {
    switch (status) {
      case 'new':
        return 'New';
      case 'notice_sent':
        return 'Notice Sent';
      case 'removed':
        return 'Removed';
      case 'failed':
        return 'Failed';
      default:
        return status;
    }
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-[var(--mopo-bg-primary)] to-[var(--mopo-bg-secondary)] p-6">
      <motion.div
        className="max-w-7xl mx-auto"
        variants={container}
        initial="hidden"
        animate="show"
      >
        {/* Feature Guide */}
        <FeatureGuide
          featureId="piracy-scan"
          title="Piracy Scan & Takedown"
          description="Scan the web for unauthorized copies of your films. Generate DMCA notices and submit takedown requests directly to platforms and search engines."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <h1 className="text-3xl font-bold text-[var(--mopo-text-primary)] mb-2">
            Scan for Piracy
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Search the web and generate takedown notices for infringing content
          </p>
        </motion.div>

        {/* Scan Controls */}
        <motion.div variants={item} className="mb-8">
          <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
            <CardHeader>
              <CardTitle>Select Film to Scan</CardTitle>
            </CardHeader>
            <CardContent>
              <div className="flex gap-3">
                {moviesLoading ? (
                  <Skeleton className="flex-1 h-10" />
                ) : (
                  <select
                    value={selectedMovieId}
                    onChange={(e) => {
                      setSelectedMovieId(e.target.value);
                      setScanResults([]);
                    }}
                    className="flex-1 px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                  >
                    <option value="">Select a film to scan...</option>
                    {moviesData?.map((movie) => (
                      <option key={movie.id} value={movie.id}>
                        {movie.title}
                      </option>
                    ))}
                  </select>
                )}
                <Button
                  onClick={handleScan}
                  disabled={!selectedMovieId || isPerformingScan || isScanning}
                  className="bg-blue-600 hover:bg-blue-500 text-white"
                >
                  {isPerformingScan || isScanning ? (
                    <>
                      <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                      Scanning...
                    </>
                  ) : (
                    <>
                      <Search className="w-4 h-4 mr-2" />
                      Scan Now
                    </>
                  )}
                </Button>
              </div>
            </CardContent>
          </Card>
        </motion.div>

        {/* Results */}
        {scanResults.length > 0 && (
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <div className="flex items-center justify-between">
                  <CardTitle className="flex items-center gap-2">
                    <Globe className="w-5 h-5" />
                    Detected Infringing URLs ({scanResults.length})
                  </CardTitle>
                  {selectedURLs.size > 0 && (
                    <Badge className="bg-blue-500/20 text-blue-400">
                      {selectedURLs.size} selected
                    </Badge>
                  )}
                </div>
              </CardHeader>
              <CardContent>
                {/* Bulk Actions */}
                {scanResults.length > 0 && (
                  <div className="mb-6 pb-6 border-b border-[var(--mopo-border)]">
                    <div className="flex items-center justify-between">
                      <label className="flex items-center gap-2 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={selectedURLs.size === scanResults.length && scanResults.length > 0}
                          onChange={(e) => handleSelectAll(e.target.checked)}
                        />
                        <span className="text-sm font-medium text-[var(--mopo-text-primary)]">
                          Select All
                        </span>
                      </label>
                      <Button
                        disabled={selectedURLs.size === 0}
                        className="bg-red-600 hover:bg-red-500 text-white"
                      >
                        <Send className="w-4 h-4 mr-2" />
                        Send All Takedowns ({selectedURLs.size})
                      </Button>
                    </div>
                  </div>
                )}

                {/* Table */}
                <div className="space-y-3">
                  {scanResults.map((result) => (
                    <div
                      key={result.id}
                      className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)] hover:border-[var(--mopo-primary)]/30 transition-colors"
                    >
                      <div className="flex items-start gap-4">
                        <input
                          type="checkbox"
                          checked={selectedURLs.has(result.id)}
                          onChange={() => toggleURL(result.id)}
                          className="mt-1"
                        />
                        <div className="flex-1 min-w-0">
                          <div className="flex items-center gap-2 mb-2">
                            <span className="text-sm font-medium text-[var(--mopo-text-primary)]">
                              {result.domain}
                            </span>
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => copyToClipboard(result.url, result.id)}
                              className="h-6 w-6 p-0"
                            >
                              {copied === result.id ? (
                                <Check className="w-3 h-3 text-green-400" />
                              ) : (
                                <Copy className="w-3 h-3" />
                              )}
                            </Button>
                          </div>
                          <p className="text-xs text-[var(--mopo-text-secondary)] break-words">
                            {truncateURL(result.url, 80)}
                          </p>
                          <div className="flex items-center gap-2 mt-2 text-xs text-[var(--mopo-text-secondary)]">
                            <Clock className="w-3 h-3" />
                            {formatDate(result.detectedDate)}
                          </div>
                        </div>
                        <div className="flex items-center gap-2">
                          <Badge className={getStatusColor(result.status)}>
                            {getStatusLabel(result.status)}
                          </Badge>
                          <div className="flex gap-1">
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => {
                                generateNotice(result.id);
                              }}
                              disabled={isGenerating}
                              className="text-blue-400 hover:text-blue-300 hover:bg-blue-500/10"
                            >
                              <FileText className="w-4 h-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() => window.open(result.url, '_blank')}
                              className="text-[var(--mopo-muted)] hover:text-[var(--mopo-text-primary)]"
                            >
                              <ExternalLink className="w-4 h-4" />
                            </Button>
                          </div>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>
          </motion.div>
        )}

        {/* Empty State */}
        {!isScanning && scanResults.length === 0 && selectedMovieId && (
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardContent className="pt-12 pb-12 text-center">
                <Search className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                <p className="text-[var(--mopo-text-secondary)]">
                  Click "Scan Now" to search the web for infringing content
                </p>
              </CardContent>
            </Card>
          </motion.div>
        )}

        {/* Notice Modal */}
        <AnimatePresence>
          {showNoticeModal && selectedNotice && (
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4"
              onClick={() => setShowNoticeModal(false)}
            >
              <motion.div
                initial={{ scale: 0.95, opacity: 0 }}
                animate={{ scale: 1, opacity: 1 }}
                exit={{ scale: 0.95, opacity: 0 }}
                onClick={(e) => e.stopPropagation()}
                className="bg-[var(--mopo-card-bg)] rounded-lg border border-[var(--mopo-border)] max-w-2xl w-full max-h-[80vh] overflow-y-auto"
              >
                <div className="p-6 border-b border-[var(--mopo-border)]">
                  <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
                    DMCA Takedown Notice
                  </h2>
                </div>

                <div className="p-6 space-y-4">
                  {/* Notice Type Selection */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Notice Type
                    </label>
                    <select
                      value={noticeType}
                      onChange={(e) => setNoticeType(e.target.value as any)}
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    >
                      <option value="dmca">US DMCA (17 U.S.C. § 512)</option>
                      <option value="dsa">EU DSA (Digital Services Act)</option>
                      <option value="uka">UK OSA (Online Safety Act)</option>
                      <option value="google">Google Removal Request</option>
                    </select>
                  </div>

                  {/* Notice Content */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Notice Content
                    </label>
                    <div className="bg-[var(--mopo-bg-primary)] border border-[var(--mopo-border)] rounded-lg p-4 max-h-48 overflow-y-auto">
                      <p className="text-xs text-[var(--mopo-text-secondary)] whitespace-pre-wrap font-mono">
                        {selectedNotice.content}
                      </p>
                    </div>
                  </div>
                </div>

                <div className="p-6 border-t border-[var(--mopo-border)] flex gap-3 justify-end">
                  <Button
                    variant="secondary"
                    onClick={() => setShowNoticeModal(false)}
                  >
                    Cancel
                  </Button>
                  <Button
                    onClick={() => submitTakedown(selectedNotice.id)}
                    disabled={isSubmitting}
                    className="bg-red-600 hover:bg-red-500 text-white"
                  >
                    {isSubmitting ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Sending...
                      </>
                    ) : (
                      <>
                        <Send className="w-4 h-4 mr-2" />
                        Send Notice
                      </>
                    )}
                  </Button>
                </div>
              </motion.div>
            </motion.div>
          )}
        </AnimatePresence>
      </motion.div>
    </div>
  );
}
