'use client';

import { useState } from 'react';
import { useQuery, useMutation } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { Lock, AlertCircle, CheckCircle2, Loader2, Trash2, Eye } from 'lucide-react';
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

interface Authorization {
  id: string;
  movieTitle?: string;
  scope: 'single' | 'all';
  copyrightOwner: string;
  authorizedDate: string;
  status: 'active' | 'expired' | 'revoked';
}

const DMCA_AUTHORIZATION_TEXT = `DESIGNATION OF AGENT TO RECEIVE NOTIFICATION OF CLAIMED INFRINGEMENT

I, [COPYRIGHT OWNER NAME], hereby authorize MOPO Platform ("MOPO") to act as my designated agent for the purpose of receiving notices of claimed copyright infringement and to file DMCA takedown notices on my behalf with service providers, internet search engines, and other third parties for the purpose of removing or disabling access to materials that I represent in good faith constitute copyright infringement.

This authorization grants MOPO the right to:

1. Receive notifications from service providers regarding alleged copyright infringement of my works
2. Evaluate claims of copyright infringement
3. Send DMCA takedown notices (17 U.S.C. § 512(c)(3)) in my name
4. File counter-notices if required
5. Monitor and track removal status of infringing content
6. Submit removal requests to search engines and other platforms

I certify that:

- I am the copyright owner or authorized representative
- The information provided is accurate
- I have the legal right to authorize MOPO to act as my agent
- This authorization applies to the content specified

This authorization shall remain in effect until revoked by written notice to MOPO.

I understand that I am liable for damages, including costs and attorney's fees, if I knowingly materially misrepresent that material is infringing.

Effective Date: [DATE]
Authorized By: [SIGNATURE]
Copyright Owner: [LEGAL NAME]`;

export default function AuthorizePage() {
  const [formData, setFormData] = useState({
    selectedMovieId: '',
    useAllContent: true,
    copyrightOwnerName: '',
    copyrightOwnerEmail: '',
    copyrightRegistrationNumber: '',
  });
  const [showAuthText, setShowAuthText] = useState(false);
  const [hasAgreed, setHasAgreed] = useState(false);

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

  // Fetch active authorizations
  const { data: authsData, isLoading: authsLoading, refetch: refetchAuths } = useQuery({
    queryKey: ['piracy-protection-authorizations'],
    queryFn: async () => {
      try {
        const response = await api.get<ApiResponse<Authorization[]>>(
          '/api/v1/piracy-protection/authorizations'
        );
        return response.data || [];
      } catch {
        // Return mock data
        return [
          {
            id: '1',
            scope: 'all' as const,
            copyrightOwner: 'Acme Studios',
            authorizedDate: new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString(),
            status: 'active' as const,
          },
        ];
      }
    },
  });

  // Authorize mutation
  const { mutate: authorize, isPending } = useMutation({
    mutationFn: async () => {
      const response = await api.post<ApiResponse<{ id: string }>>(
        '/api/v1/piracy-protection/authorize',
        {
          movieId: formData.useAllContent ? undefined : formData.selectedMovieId,
          copyrightOwnerName: formData.copyrightOwnerName,
          copyrightOwnerEmail: formData.copyrightOwnerEmail,
          copyrightRegistrationNumber: formData.copyrightRegistrationNumber || undefined,
        }
      );
      return response.data;
    },
    onSuccess: () => {
      setFormData({
        selectedMovieId: '',
        useAllContent: true,
        copyrightOwnerName: '',
        copyrightOwnerEmail: '',
        copyrightRegistrationNumber: '',
      });
      setHasAgreed(false);
      refetchAuths();
    },
  });

  // Revoke mutation
  const { mutate: revoke } = useMutation({
    mutationFn: async (authId: string) => {
      await api.post(`/api/v1/piracy-protection/authorizations/${authId}/revoke`);
    },
    onSuccess: () => {
      refetchAuths();
    },
  });

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (
      hasAgreed &&
      formData.copyrightOwnerName &&
      formData.copyrightOwnerEmail &&
      (formData.useAllContent || formData.selectedMovieId)
    ) {
      authorize();
    }
  };

  const canSubmit =
    hasAgreed &&
    formData.copyrightOwnerName &&
    formData.copyrightOwnerEmail &&
    (formData.useAllContent || formData.selectedMovieId);

  const formatDate = (dateStr: string) => {
    return new Date(dateStr).toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
    });
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-[var(--mopo-bg-primary)] to-[var(--mopo-bg-secondary)] p-6">
      <motion.div
        className="max-w-6xl mx-auto"
        variants={container}
        initial="hidden"
        animate="show"
      >
        {/* Feature Guide */}
        <FeatureGuide
          featureId="piracy-protection-authorize"
          title="DMCA Authorization"
          description="Authorize MOPO to send DMCA takedown notices on your behalf. This legal authorization allows us to act as your designated agent for copyright enforcement."
        />

        {/* Header */}
        <motion.div variants={item} className="mb-8">
          <h1 className="text-3xl font-bold text-[var(--mopo-text-primary)] mb-2">
            DMCA Authorization
          </h1>
          <p className="text-[var(--mopo-text-secondary)]">
            Set up legal authorization for MOPO to send takedown notices on your behalf
          </p>
        </motion.div>

        <div className="grid lg:grid-cols-3 gap-6">
          {/* Form */}
          <motion.div variants={item} className="lg:col-span-2">
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <Lock className="w-5 h-5 text-purple-400" />
                  New Authorization
                </CardTitle>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleSubmit} className="space-y-6">
                  {/* Scope Selection */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-3">
                      Content Scope
                    </label>
                    <div className="space-y-3">
                      <label className="flex items-start gap-3 p-3 rounded-lg border border-[var(--mopo-border)] cursor-pointer hover:bg-white/5 transition-colors"
                        style={{
                          backgroundColor: formData.useAllContent
                            ? 'rgba(var(--mopo-primary-rgb), 0.1)'
                            : 'transparent',
                          borderColor: formData.useAllContent
                            ? 'rgba(var(--mopo-primary-rgb), 0.3)'
                            : undefined,
                        }}
                      >
                        <input
                          type="radio"
                          name="scope"
                          checked={formData.useAllContent}
                          onChange={() => {
                            setFormData({ ...formData, useAllContent: true });
                          }}
                          className="mt-1"
                        />
                        <div>
                          <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                            All My Content
                          </p>
                          <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                            Authorize for all current and future films in your catalog
                          </p>
                        </div>
                      </label>

                      <label className="flex items-start gap-3 p-3 rounded-lg border border-[var(--mopo-border)] cursor-pointer hover:bg-white/5 transition-colors"
                        style={{
                          backgroundColor: !formData.useAllContent
                            ? 'rgba(var(--mopo-primary-rgb), 0.1)'
                            : 'transparent',
                          borderColor: !formData.useAllContent
                            ? 'rgba(var(--mopo-primary-rgb), 0.3)'
                            : undefined,
                        }}
                      >
                        <input
                          type="radio"
                          name="scope"
                          checked={!formData.useAllContent}
                          onChange={() => {
                            setFormData({ ...formData, useAllContent: false });
                          }}
                          className="mt-1"
                        />
                        <div className="flex-1">
                          <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                            Specific Film
                          </p>
                          <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                            Choose one film to authorize
                          </p>
                        </div>
                      </label>
                    </div>

                    {!formData.useAllContent && (
                      <div className="mt-4">
                        <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                          Select Film
                        </label>
                        {moviesLoading ? (
                          <Skeleton className="h-10 w-full" />
                        ) : (
                          <select
                            value={formData.selectedMovieId}
                            onChange={(e) =>
                              setFormData({ ...formData, selectedMovieId: e.target.value })
                            }
                            className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                          >
                            <option value="">Select a film...</option>
                            {moviesData?.map((movie) => (
                              <option key={movie.id} value={movie.id}>
                                {movie.title}
                              </option>
                            ))}
                          </select>
                        )}
                      </div>
                    )}
                  </div>

                  {/* Legal Information */}
                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Copyright Owner Legal Name
                    </label>
                    <input
                      type="text"
                      placeholder="Your company or full legal name"
                      value={formData.copyrightOwnerName}
                      onChange={(e) =>
                        setFormData({ ...formData, copyrightOwnerName: e.target.value })
                      }
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    />
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Copyright Owner Email
                    </label>
                    <input
                      type="email"
                      placeholder="your@email.com"
                      value={formData.copyrightOwnerEmail}
                      onChange={(e) =>
                        setFormData({ ...formData, copyrightOwnerEmail: e.target.value })
                      }
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    />
                  </div>

                  <div>
                    <label className="block text-sm font-medium text-[var(--mopo-text-primary)] mb-2">
                      Copyright Registration Number (Optional)
                    </label>
                    <input
                      type="text"
                      placeholder="TXu 1-234-567-890"
                      value={formData.copyrightRegistrationNumber}
                      onChange={(e) =>
                        setFormData({
                          ...formData,
                          copyrightRegistrationNumber: e.target.value,
                        })
                      }
                      className="w-full px-3 py-2 border border-[var(--mopo-border)] rounded-lg bg-[var(--mopo-input-bg)] text-[var(--mopo-text-primary)]"
                    />
                    <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                      From the U.S. Copyright Office registration
                    </p>
                  </div>

                  {/* Authorization Text */}
                  <div>
                    <div className="flex items-center justify-between mb-2">
                      <label className="block text-sm font-medium text-[var(--mopo-text-primary)]">
                        DMCA Authorization Agreement
                      </label>
                      <button
                        type="button"
                        onClick={() => setShowAuthText(!showAuthText)}
                        className="text-xs text-[var(--mopo-primary)] hover:text-[var(--mopo-primary)]/80 flex items-center gap-1"
                      >
                        <Eye className="w-3 h-3" />
                        {showAuthText ? 'Hide' : 'View'} Text
                      </button>
                    </div>
                    {showAuthText && (
                      <div className="bg-[var(--mopo-bg-primary)] border border-[var(--mopo-border)] rounded-lg p-4 mb-4 max-h-48 overflow-y-auto">
                        <p className="text-xs text-[var(--mopo-text-secondary)] whitespace-pre-wrap font-mono">
                          {DMCA_AUTHORIZATION_TEXT}
                        </p>
                      </div>
                    )}
                    <label className="flex items-start gap-3 p-4 rounded-lg border border-[var(--mopo-border)] bg-blue-500/5 hover:bg-blue-500/10 transition-colors cursor-pointer">
                      <input
                        type="checkbox"
                        checked={hasAgreed}
                        onChange={(e) => setHasAgreed(e.target.checked)}
                        className="mt-1"
                      />
                      <span className="text-sm text-[var(--mopo-text-primary)]">
                        I have read and agree to the DMCA Authorization Agreement above
                      </span>
                    </label>
                  </div>

                  <Button
                    type="submit"
                    disabled={!canSubmit || isPending}
                    className="w-full bg-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/90 text-white h-11"
                  >
                    {isPending ? (
                      <>
                        <Loader2 className="w-4 h-4 mr-2 animate-spin" />
                        Signing Authorization...
                      </>
                    ) : (
                      <>
                        <CheckCircle2 className="w-4 h-4 mr-2" />
                        Sign & Authorize
                      </>
                    )}
                  </Button>
                </form>
              </CardContent>
            </Card>
          </motion.div>

          {/* Active Authorizations */}
          <motion.div variants={item}>
            <Card className="border-[var(--mopo-border)] bg-[var(--mopo-card-bg)]">
              <CardHeader>
                <CardTitle>Active Authorizations</CardTitle>
              </CardHeader>
              <CardContent>
                {authsLoading ? (
                  <div className="space-y-3">
                    {Array.from({ length: 2 }).map((_, i) => (
                      <Skeleton key={i} className="h-24 w-full" />
                    ))}
                  </div>
                ) : (
                  <>
                    {(!authsData || authsData.length === 0) ? (
                      <div className="text-center py-12">
                        <Lock className="w-12 h-12 text-[var(--mopo-text-secondary)] mx-auto mb-3 opacity-50" />
                        <p className="text-sm text-[var(--mopo-text-secondary)]">
                          No active authorizations
                        </p>
                      </div>
                    ) : (
                      <div className="space-y-3">
                        {authsData.map((auth) => (
                          <div
                            key={auth.id}
                            className="p-4 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-bg-primary)]"
                          >
                            <div className="flex items-start justify-between mb-2">
                              <div>
                                <p className="text-sm font-medium text-[var(--mopo-text-primary)]">
                                  {auth.movieTitle || 'All Content'}
                                </p>
                                <p className="text-xs text-[var(--mopo-text-secondary)] mt-1">
                                  {auth.copyrightOwner}
                                </p>
                              </div>
                              <Badge
                                className={
                                  auth.status === 'active'
                                    ? 'bg-green-500/20 text-green-400'
                                    : auth.status === 'revoked'
                                      ? 'bg-red-500/20 text-red-400'
                                      : 'bg-yellow-500/20 text-yellow-400'
                                }
                              >
                                {auth.status}
                              </Badge>
                            </div>
                            <p className="text-xs text-[var(--mopo-text-secondary)] mb-3">
                              Authorized: {formatDate(auth.authorizedDate)}
                            </p>
                            {auth.status === 'active' && (
                              <Button
                                size="sm"
                                variant="ghost"
                                onClick={() => revoke(auth.id)}
                                className="w-full text-red-400 hover:text-red-300 hover:bg-red-500/10 text-xs"
                              >
                                <Trash2 className="w-3 h-3 mr-1" />
                                Revoke
                              </Button>
                            )}
                          </div>
                        ))}
                      </div>
                    )}
                  </>
                )}
              </CardContent>
            </Card>
          </motion.div>
        </div>
      </motion.div>
    </div>
  );
}
