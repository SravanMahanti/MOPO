import type { Metadata } from "next";
import Link from "next/link";

export const metadata: Metadata = {
  title: "Privacy Policy — MOPO",
  description: "How MOPO collects, uses, and protects your information.",
};

export default function PrivacyPage() {
  return (
    <main className="mx-auto min-h-screen max-w-3xl px-4 py-16 sm:py-24">
      <h1 className="text-3xl font-extrabold tracking-tight text-[var(--mopo-text-primary)] sm:text-4xl">
        Privacy Policy
      </h1>
      <p className="mt-3 text-sm text-[var(--mopo-text-secondary)]">
        Last updated: December 3, 2026
      </p>

      <p className="mt-6 leading-relaxed text-[var(--mopo-text-secondary)]">
        MOPO is a film intelligence platform for film studios and movie Movie Lovers.
        This policy explains, in plain language, what information we collect,
        why we collect it, and what we do with it. We only collect what the
        site needs to work.
      </p>

      <div className="mt-10 space-y-10">
        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            1. Your account
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            When you create an account, we ask for your name, your email
            address, and a password. Film studios can also add a company name.
            Your password is stored as a secure one-way hash — we never store
            it in plain text, and we cannot see it.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            2. Sign in with Google
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            If you choose to sign in with Google, Google shares your name,
            email address, and profile picture with us. We use that only to
            create and log you in to your MOPO account. We do not read your
            emails, your contacts, or anything else from your Google account.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            3. Things you create on MOPO
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            We store the things you do on MOPO so those features work:
            watchlists, favorites, reviews, comments, lists, theories, poll
            votes, and campaign participation. Reviews, comments, and public
            lists are visible to other users, as you would expect; your
            watchlist and favorites are yours.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            4. Movie information
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            Movie titles, posters, cast, and ratings come from TMDB, a public
            movie database. That is public movie data, not your personal
            information.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            5. Payments
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            Paid plans are processed by Stripe. Your card details go directly
            to Stripe — MOPO never sees or stores them. Free accounts involve
            no payment information at all.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            6. Cookies
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            We use cookies only to keep you signed in and to protect forms
            against forgery: a login session cookie and a security token
            cookie. We do not use advertising cookies or third-party tracking
            cookies.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            7. Who we share your data with
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            Only the services needed to run MOPO: Google (for sign-in),
            Stripe (for payments), and TMDB (for movie data). We do not sell
            your personal information to anyone, and we do not share it with
            advertisers.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            8. Your choices
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            You can ask us for a copy of your account data, or ask us to
            delete your account and its data, by emailing{" "}
            <a
              href="mailto:sravan.mahanti73@gmail.com"
              className="font-medium text-[var(--mopo-primary)] underline"
            >
              sravan.mahanti73@gmail.com
            </a>
            . We will confirm once it is done.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            9. Children
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            MOPO is not intended for children under 13. If you are under 13,
            please do not create an account.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            10. Changes to this policy
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            If we change how we handle your data, we will update this page
            and the &ldquo;Last updated&rdquo; date above.
          </p>
        </section>

        <section>
          <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
            11. Contact
          </h2>
          <p className="mt-2 leading-relaxed text-[var(--mopo-text-secondary)]">
            Questions about this policy? Email{" "}
            <a
              href="mailto:sravan.mahanti73@gmail.com"
              className="font-medium text-[var(--mopo-primary)] underline"
            >
              sravan.mahanti73@gmail.com
            </a>
            .
          </p>
        </section>
      </div>

      <p className="mt-12 text-sm text-[var(--mopo-text-secondary)]">
        <Link href="/" className="font-medium text-[var(--mopo-primary)] underline">
          ← Back to MOPO
        </Link>
      </p>
    </main>
  );
}
