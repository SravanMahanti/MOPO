import Link from "next/link";
import { Clapperboard } from "lucide-react";

export function SiteFooter() {
  return (
    <footer className="border-t border-[#2A2A2A] bg-[#0A0A0A]">
      <div className="mx-auto max-w-7xl px-4 py-10">
        <div className="flex flex-col gap-6 md:flex-row md:items-start md:justify-between">
          <div className="max-w-sm">
            <Link href="/" className="flex items-center gap-2">
              <Clapperboard className="h-6 w-6 text-[#E50914]" />
              <span className="font-display text-2xl font-black tracking-tight text-[#F5F1E8]">
                MO<span className="text-[#E50914]">PO</span>
              </span>
            </Link>
            <p className="mt-3 text-sm leading-relaxed text-[#A8A29A]">
              Track Telugu films. See what&apos;s running. Tell your friends
              what&apos;s good. Made for Movie Lovers — and for the studios who
              promote the movies they love.
            </p>
          </div>
          <nav className="flex flex-col gap-2 text-sm" aria-label="Footer">
            <Link href="/#movies" className="text-[#A8A29A] transition-colors hover:text-[#F5F1E8]">
              Movies
            </Link>
            <Link href="/#promotions" className="text-[#A8A29A] transition-colors hover:text-[#F5F1E8]">
              Promotions
            </Link>
            <Link href="/#reviews" className="text-[#A8A29A] transition-colors hover:text-[#F5F1E8]">
              Reviews
            </Link>
            <Link href="/b2c/discover" className="text-[#A8A29A] transition-colors hover:text-[#F5F1E8]">
              Browse all movies
            </Link>
            <Link href="/privacy" className="text-[#A8A29A] transition-colors hover:text-[#F5F1E8]">
              Privacy
            </Link>
          </nav>
          <div className="text-sm">
            <p className="font-semibold text-[#F5F1E8]">For studios</p>
            <p className="mt-2 leading-relaxed text-[#A8A29A]">
              Promote your movie to Movie Lovers.
              <br />
              <Link href="/b2b/dashboard" className="font-medium text-[#E50914] hover:underline">
                Open For Studios →
              </Link>
            </p>
          </div>
        </div>
        <p className="mt-8 border-t border-[#2A2A2A] pt-4 text-xs text-[#A8A29A]">
          © {new Date().getFullYear()} MOPO. Movie data and artwork from TMDB.
        </p>
      </div>
    </footer>
  );
}
