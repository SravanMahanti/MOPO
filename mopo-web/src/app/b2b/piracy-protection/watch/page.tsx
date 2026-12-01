'use client';

import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import Link from 'next/link';
import { AlertTriangle, CheckCircle2, Eye, Loader2, RefreshCw, Shield, XCircle } from 'lucide-react';
import { api } from '@/lib/api';
import type { ApiResponse } from '@/lib/types';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';

interface WatchedFilm {
  id: number;
  title: string;
  alternateTitles: string[];
  language?: string;
  releaseDate?: string;
  runtimeMinutes?: number;
  lastCheckedAt?: string;
  createdAt: string;
}

interface LeakFinding {
  id: number;
  filmId: number;
  source: string;
  sourceUrl: string;
  sourceName?: string;
  title?: string;
  snippet?: string;
  confidence?: number;
  status: 'NEW' | 'CONFIRMED' | 'FALSE_POSITIVE' | 'REMOVED';
  detectedAt: string;
}

const statusBadge: Record<LeakFinding['status'], { label: string; variant: 'default' | 'secondary' | 'success' | 'warning' | 'danger' | 'accent' }> = {
  NEW: { label: 'New', variant: 'warning' },
  CONFIRMED: { label: 'Confirmed leak', variant: 'danger' },
  FALSE_POSITIVE: { label: 'False positive', variant: 'secondary' },
  REMOVED: { label: 'Removed', variant: 'success' },
};

/**
 * PiracyWatch v1 — register a film, re-check the web for leaks, review
 * findings, and report a leak by hand. Telegram channels can be registered
 * as sources, but v1 does not read them yet (no Telegram credential):
 * the API says so on re-check instead of pretending to have checked.
 */
export default function PiracyWatchPage() {
  const [title, setTitle] = useState('');
  const [altTitles, setAltTitles] = useState('');
  const [language, setLanguage] = useState('');
  const [selectedFilmId, setSelectedFilmId] = useState<number | null>(null);
  const [manualUrl, setManualUrl] = useState('');
  const [telegramUrl, setTelegramUrl] = useState('');
  const [notice, setNotice] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const filmsQuery = useQuery({
    queryKey: ['piracy-watch-films'],
    queryFn: () => api.get<ApiResponse<WatchedFilm[]>>('/api/v1/piracy-watch/films'),
  });

  const findingsQuery = useQuery({
    queryKey: ['piracy-watch-findings', selectedFilmId],
    queryFn: () =>
      api.get<ApiResponse<LeakFinding[]>>(`/api/v1/piracy-watch/films/${selectedFilmId}/findings`),
    enabled: selectedFilmId !== null,
  });

  const films = filmsQuery.data?.data ?? [];
  const findings = findingsQuery.data?.data ?? [];
  const selectedFilm = films.find((f) => f.id === selectedFilmId) ?? null;

  async function registerFilm() {
    if (!title.trim()) return;
    setBusy(true);
    setNotice(null);
    try {
      const res = await api.post<ApiResponse<WatchedFilm>>('/api/v1/piracy-watch/films', {
        title: title.trim(),
        alternateTitles: altTitles.split(',').map((t) => t.trim()).filter(Boolean),
        language: language.trim() || undefined,
      });
      setTitle('');
      setAltTitles('');
      setLanguage('');
      setSelectedFilmId(res.data.id);
      setNotice(`Watching "${res.data.title}".`);
      await filmsQuery.refetch();
    } catch (e) {
      setNotice(e instanceof Error ? e.message : 'Could not register the film.');
    } finally {
      setBusy(false);
    }
  }

  async function recheck() {
    if (!selectedFilmId) return;
    setBusy(true);
    setNotice(null);
    try {
      const res = await api.post<
        ApiResponse<{ findingsCreated: number; alertsRaised: number; serpApiConfigured: boolean; warning?: string }>
      >(`/api/v1/piracy-watch/films/${selectedFilmId}/recheck`, {});
      const d = res.data;
      setNotice(
        `Re-check done: ${d.findingsCreated} new finding(s), ${d.alertsRaised} alert(s).` +
          (d.warning ? ` ${d.warning}` : ''),
      );
      await findingsQuery.refetch();
      await filmsQuery.refetch();
    } catch (e) {
      setNotice(e instanceof Error ? e.message : 'Re-check failed.');
    } finally {
      setBusy(false);
    }
  }

  async function markFinding(findingId: number, status: LeakFinding['status']) {
    setNotice(null);
    try {
      await api.post(`/api/v1/piracy-watch/findings/${findingId}/status`, { status });
      await findingsQuery.refetch();
    } catch (e) {
      setNotice(e instanceof Error ? e.message : 'Could not update the finding.');
    }
  }

  async function reportManual() {
    if (!selectedFilmId || !manualUrl.trim()) return;
    setBusy(true);
    setNotice(null);
    try {
      await api.post(`/api/v1/piracy-watch/films/${selectedFilmId}/manual-finding`, {
        sourceUrl: manualUrl.trim(),
      });
      setManualUrl('');
      setNotice('Leak report recorded.');
      await findingsQuery.refetch();
    } catch (e) {
      setNotice(e instanceof Error ? e.message : 'Could not record the leak report.');
    } finally {
      setBusy(false);
    }
  }

  async function addTelegramChannel() {
    if (!selectedFilmId || !telegramUrl.trim()) return;
    setBusy(true);
    setNotice(null);
    try {
      await api.post(`/api/v1/piracy-watch/films/${selectedFilmId}/sources`, {
        sourceType: 'TELEGRAM_CHANNEL',
        identifier: telegramUrl.trim(),
      });
      setTelegramUrl('');
      setNotice('Telegram channel registered. It cannot be read yet — no Telegram credential is configured.');
    } catch (e) {
      setNotice(e instanceof Error ? e.message : 'Could not add the channel.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <Shield className="h-6 w-6" /> Piracy Watch
          </h1>
          <p className="text-sm text-muted-foreground">
            Register a film, scan the web for leaks, and review what turns up. Scores are a
            keyword heuristic, not proof — confirm each finding before acting on it.
          </p>
        </div>
        <Link href="/b2b/piracy-protection">
          <Button variant="outline">Back to Piracy Protection</Button>
        </Link>
      </div>

      {notice && (
        <Card>
          <CardContent className="pt-4 text-sm">{notice}</CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle>Register a film to watch</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col gap-3 sm:flex-row">
          <Input placeholder="Film title" value={title} onChange={(e) => setTitle(e.target.value)} />
          <Input
            placeholder="Alternate titles, comma-separated (optional)"
            value={altTitles}
            onChange={(e) => setAltTitles(e.target.value)}
          />
          <Input placeholder="Language (optional)" value={language} onChange={(e) => setLanguage(e.target.value)} />
          <Button onClick={registerFilm} disabled={busy || !title.trim()}>
            {busy ? <Loader2 className="h-4 w-4 animate-spin" /> : 'Watch film'}
          </Button>
        </CardContent>
      </Card>

      <div className="grid gap-6 lg:grid-cols-3">
        <Card>
          <CardHeader>
            <CardTitle>Watched films</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2">
            {filmsQuery.isLoading && <Skeleton className="h-10 w-full" />}
            {films.length === 0 && !filmsQuery.isLoading && (
              <p className="text-sm text-muted-foreground">No films registered yet.</p>
            )}
            {films.map((film) => (
              <button
                key={film.id}
                onClick={() => setSelectedFilmId(film.id)}
                className={`w-full rounded-md border p-3 text-left text-sm ${
                  film.id === selectedFilmId ? 'border-primary bg-accent' : ''
                }`}
              >
                <span className="font-medium">{film.title}</span>
                {film.language && <span className="text-muted-foreground"> · {film.language}</span>}
                <span className="block text-xs text-muted-foreground">
                  Last checked: {film.lastCheckedAt ? new Date(film.lastCheckedAt).toLocaleString() : 'never'}
                </span>
              </button>
            ))}
          </CardContent>
        </Card>

        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>
              {selectedFilm ? `Findings — ${selectedFilm.title}` : 'Findings'}
            </CardTitle>
            {selectedFilm && (
              <Button onClick={recheck} disabled={busy} size="sm">
                <RefreshCw className="mr-1 h-4 w-4" /> Re-check now
              </Button>
            )}
          </CardHeader>
          <CardContent className="space-y-3">
            {!selectedFilm && <p className="text-sm text-muted-foreground">Select a film to see its findings.</p>}
            {selectedFilm && findingsQuery.isLoading && <Skeleton className="h-16 w-full" />}
            {selectedFilm && !findingsQuery.isLoading && findings.length === 0 && (
              <p className="text-sm text-muted-foreground">
                No leaks found yet. Use Re-check now to scan the web, or report a link by hand below.
              </p>
            )}
            {findings.map((finding) => (
              <div key={finding.id} className="rounded-md border p-3">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <a
                      href={finding.sourceUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="break-all text-sm font-medium text-primary hover:underline"
                    >
                      {finding.sourceUrl}
                    </a>
                    <p className="text-sm text-muted-foreground">
                      {finding.title ?? finding.sourceName ?? finding.source}
                      {finding.confidence !== undefined && (
                        <> · confidence {Math.round(finding.confidence * 100)}%</>
                      )}
                    </p>
                    {finding.snippet && <p className="text-xs text-muted-foreground">{finding.snippet}</p>}
                  </div>
                  <Badge variant={statusBadge[finding.status].variant}>{statusBadge[finding.status].label}</Badge>
                </div>
                {finding.status === 'NEW' && (
                  <div className="mt-2 flex gap-2">
                    <Button size="sm" variant="destructive" onClick={() => markFinding(finding.id, 'CONFIRMED')}>
                      <CheckCircle2 className="mr-1 h-4 w-4" /> Confirm leak
                    </Button>
                    <Button size="sm" variant="outline" onClick={() => markFinding(finding.id, 'FALSE_POSITIVE')}>
                      <XCircle className="mr-1 h-4 w-4" /> False positive
                    </Button>
                    <Button size="sm" variant="outline" onClick={() => markFinding(finding.id, 'REMOVED')}>
                      <Eye className="mr-1 h-4 w-4" /> Removed
                    </Button>
                  </div>
                )}
              </div>
            ))}

            {selectedFilm && (
              <div className="space-y-3 border-t pt-3">
                <div className="flex gap-2">
                  <Input
                    placeholder="Report a leak URL by hand (e.g. a link someone sent you)"
                    value={manualUrl}
                    onChange={(e) => setManualUrl(e.target.value)}
                  />
                  <Button onClick={reportManual} disabled={busy || !manualUrl.trim()} variant="outline">
                    Report leak
                  </Button>
                </div>
                <div className="flex gap-2">
                  <Input
                    placeholder="Public Telegram channel URL, e.g. https://t.me/channelname"
                    value={telegramUrl}
                    onChange={(e) => setTelegramUrl(e.target.value)}
                  />
                  <Button onClick={addTelegramChannel} disabled={busy || !telegramUrl.trim()} variant="outline">
                    Add channel
                  </Button>
                </div>
                <p className="flex items-start gap-1 text-xs text-muted-foreground">
                  <AlertTriangle className="mt-0.5 h-3 w-3 shrink-0" />
                  Telegram channels are registered but not read in v1 — no Telegram credential exists yet.
                  Web monitoring needs SerpAPI (SERPAPI_API_KEY + SERPAPI_ENABLED=true); without it a
                  re-check finds nothing and says so.
                </p>
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
