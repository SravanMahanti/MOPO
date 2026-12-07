import { Metadata } from "next";
import { SiteNav } from "@/components/site-nav";
import { fetchOttReleases } from "@/lib/ott-releases";
import { OttReleasesPageClient } from "./ott-releases-client";

export const metadata: Metadata = {
  title: "OTT Releases This Week | MOPO",
  description:
    "This week's Telugu OTT premieres, grouped by platform — Netflix, Prime Video, ZEE5, SonyLIV, aha, Sun NXT, ETV Win and JioHotstar.",
};

/**
 * OTT Releases This Week — public page, no login required.
 * Data is fetched server-side so the page renders with content; if the
 * backend is cold or unreachable the client shows an error with retry.
 *
 * Round 4: this route must be DYNAMIC. A failed server render (backend
 * cold start, 271s > fetch timeout) was statically cached by Vercel and
 * served to everyone as "Couldn't load this week's OTT releases" even
 * after the backend recovered. force-dynamic means every request re-runs
 * the fetch instead of serving a baked-in error.
 */
export const dynamic = "force-dynamic";

export default async function OttReleasesPage() {
  let initialData: Awaited<ReturnType<typeof fetchOttReleases>> | null = null;
  let initialError: string | null = null;
  try {
    initialData = await fetchOttReleases();
  } catch (err) {
    initialError =
      err instanceof Error ? err.message : "Could not load this week's OTT releases.";
  }

  return (
    <div className="min-h-screen bg-[#0A0A0A] text-white">
      <SiteNav />
      <main className="mx-auto max-w-6xl px-4 pb-16 pt-8 sm:px-6">
        <OttReleasesPageClient initialData={initialData} initialError={initialError} />
      </main>
    </div>
  );
}
