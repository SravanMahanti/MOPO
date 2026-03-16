"use client";

import Link from "next/link";
import { Film, Building2, Users, ArrowRight } from "lucide-react";
import { Button } from "@/components/ui/button";
import { motion } from "framer-motion";

export default function LandingPage() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center px-4">
      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.6 }}
        className="text-center space-y-8 max-w-2xl"
      >
        <div className="flex items-center justify-center gap-3">
          <Film className="h-16 w-16 text-[var(--mopo-primary)]" />
          <span className="text-6xl font-extrabold tracking-tight">
            MO<span className="text-[var(--mopo-primary)]">PO</span>
          </span>
        </div>

        <p className="text-xl text-[var(--mopo-text-secondary)] max-w-lg mx-auto">
          The ultimate movie promotion platform for film studios and movie fans
        </p>

        <div className="grid gap-4 sm:grid-cols-2 max-w-lg mx-auto pt-4">
          <Link href="/auth/login?type=b2b">
            <motion.div
              whileHover={{ scale: 1.02, y: -4 }}
              className="rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] p-6 backdrop-blur-xl text-center space-y-3 cursor-pointer transition-shadow hover:shadow-lg hover:shadow-[var(--mopo-primary)]/10"
            >
              <Building2 className="h-10 w-10 mx-auto text-[var(--mopo-accent)]" />
              <h2 className="text-lg font-bold text-[var(--mopo-text-primary)]">Film Studios</h2>
              <p className="text-sm text-[var(--mopo-text-secondary)]">
                Analytics, piracy detection, valuations & campaigns
              </p>
              <div className="flex items-center justify-center gap-1 text-sm font-medium text-[var(--mopo-primary)]">
                Enter B2B Portal <ArrowRight className="h-4 w-4" />
              </div>
            </motion.div>
          </Link>

          <Link href="/auth/login?type=b2c">
            <motion.div
              whileHover={{ scale: 1.02, y: -4 }}
              className="rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] p-6 backdrop-blur-xl text-center space-y-3 cursor-pointer transition-shadow hover:shadow-lg hover:shadow-[var(--mopo-primary)]/10"
            >
              <Users className="h-10 w-10 mx-auto text-[var(--mopo-primary)]" />
              <h2 className="text-lg font-bold text-[var(--mopo-text-primary)]">Movie Fans</h2>
              <p className="text-sm text-[var(--mopo-text-secondary)]">
                Discover movies, join campaigns, earn rewards
              </p>
              <div className="flex items-center justify-center gap-1 text-sm font-medium text-[var(--mopo-primary)]">
                Enter B2C Portal <ArrowRight className="h-4 w-4" />
              </div>
            </motion.div>
          </Link>
        </div>

        <div className="flex items-center justify-center gap-4 pt-4">
          <Link href="/auth/login">
            <Button variant="outline" size="lg">Sign in</Button>
          </Link>
          <Link href="/auth/register">
            <Button size="lg">Create Account</Button>
          </Link>
        </div>
      </motion.div>
    </div>
  );
}
