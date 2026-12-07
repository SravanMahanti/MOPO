"use client";

import { useQuery, useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { motion } from "framer-motion";
import {
  CreditCard, Check, Zap, Crown, Building2,
  Sparkles, ArrowRight,
} from "lucide-react";
import { api } from "@/lib/api";
import type { ApiResponse } from "@/lib/types";
import { Card, CardHeader, CardTitle, CardContent, CardDescription } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Skeleton } from "@/components/ui/skeleton";
import { cn } from "@/lib/utils";

const container = { hidden: { opacity: 0 }, show: { opacity: 1, transition: { staggerChildren: 0.08 } } };
const item = { hidden: { opacity: 0, y: 20 }, show: { opacity: 1, y: 0 } };

interface Plan {
  id: string;
  name: string;
  price: number;
  interval: string;
  icon: typeof Zap;
  color: string;
  popular?: boolean;
  features: string[];
}

const plans: Plan[] = [
  {
    id: "free",
    name: "Free",
    price: 0,
    interval: "forever",
    icon: Sparkles,
    color: "#6b7280",
    features: [
      "1 movie tracked",
      "Basic box office data",
      "Community access",
      "Limited piracy scans (5/mo)",
    ],
  },
  {
    id: "starter",
    name: "Starter",
    price: 99,
    interval: "month",
    icon: Zap,
    color: "#3b82f6",
    features: [
      "5 movies tracked",
      "Full box office analytics",
      "Piracy detection (50 scans/mo)",
      "Movie Talk sentiment",
      "Basic supercut creation",
      "Email support",
    ],
  },
  {
    id: "pro",
    name: "Pro",
    price: 299,
    interval: "month",
    icon: Crown,
    color: "var(--mopo-accent)",
    popular: true,
    features: [
      "Unlimited movies",
      "Advanced analytics & reports",
      "Unlimited piracy scans",
      "AI-powered supercuts",
      "Film valuation tool",
      "Deal grader",
      "Campaign management",
      "Priority support",
    ],
  },
  {
    id: "enterprise",
    name: "Enterprise",
    price: 999,
    interval: "month",
    icon: Building2,
    color: "#8b5cf6",
    features: [
      "Everything in Pro",
      "Custom integrations",
      "Dedicated account manager",
      "SLA guarantee",
      "White-label options",
      "API access",
      "Custom reporting",
      "On-premise deployment",
    ],
  },
];

export default function BillingPage() {
  const { data, isLoading } = useQuery({
    queryKey: ["subscription"],
    queryFn: () => api.get<ApiResponse<any>>("/api/v1/billing/subscription"),
  });

  // BU-8: feedback must be visible where the user clicked, not below the
  // fold. The round-2 error/success boxes sat at the bottom of the page,
  // so a failed upgrade looked like a silent no-op.
  const [notice, setNotice] = useState<{ type: "error" | "success"; text: string } | null>(null);

  const upgradeMutation = useMutation({
    mutationFn: (planId: string) => api.post<ApiResponse<any>>("/api/v1/billing/upgrade", { planId }),
    onSuccess: (res: any) => {
      // Backend returns { checkoutUrl, planId }; send the studio to Stripe.
      const url = res?.data?.checkoutUrl;
      if (url) {
        window.location.href = url;
      } else {
        // A 200 without a checkout URL means nothing happened — say so
        // instead of silently staying on the page.
        setNotice({ type: "error", text: "Checkout did not start — no payment link was returned. Please try again or contact support." });
      }
    },
    onError: (err: any) => {
      setNotice({ type: "error", text: err?.message || "Could not start checkout. Please try again or contact support." });
    },
  });

  const subscription = data?.data;
  // Backend returns currentTier ("FREE" | "STARTER" | "PRO" | "ENTERPRISE"), not planId.
  const currentPlan = (subscription?.currentTier as string | undefined)?.toLowerCase() ?? "free";
  // BU-8: the backend reports per-plan availability (a plan is purchasable
  // only when it has a Stripe price id and Stripe is enabled). The live
  // instance has neither, so paid plans show "Not yet available" instead
  // of a dead "Upgrade Now" button.
  const apiPlans: Record<string, { available?: boolean; unavailableReason?: string | null }> = {};
  for (const p of subscription?.plans ?? []) {
    if (p?.tier) apiPlans[String(p.tier).toLowerCase()] = p;
  }
  // BU-8 follow-up (round 4): the per-plan "Not yet available" captions
  // were the only sign paid upgrades are off, and they never said why.
  // When any paid plan is unavailable, say so once at the top, with the
  // backend's reason (Stripe not set up on the live instance) — so a
  // studio sees immediately that nothing can be bought, and why.
  const paidUnavailableReason = ["starter", "pro", "enterprise"]
    .map((id) => apiPlans[id]?.unavailableReason)
    .find((r) => r);

  return (
    <motion.div variants={container} initial="hidden" animate="show" className="space-y-8">
      <motion.div variants={item}>
        <h1 className="text-3xl font-extrabold tracking-tight">
          <CreditCard className="mr-2 inline h-8 w-8 text-[var(--mopo-primary)]" />
          Billing &amp; Subscription
        </h1>
        <p className="mt-1 text-[var(--mopo-text-secondary)]">Manage your plan and subscription details.</p>
      </motion.div>

      {/* Current Plan */}
      {!isLoading && paidUnavailableReason && (
        <div
          role="status"
          className="rounded-[var(--radius-lg)] border border-[#E8B84B]/40 bg-[#E8B84B]/10 p-4"
        >
          <p className="text-sm font-semibold text-[#F5F1E8]">Paid upgrades aren&apos;t available yet</p>
          <p className="mt-1 text-sm text-[var(--mopo-text-secondary)]">
            {paidUnavailableReason}. You&apos;re on the Free plan — nothing will be charged.
          </p>
        </div>
      )}
      {notice && (
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          className={cn(
            "rounded-[var(--radius-lg)] border p-4 text-center",
            notice.type === "error"
              ? "border-red-500/30 bg-red-500/10 text-red-400"
              : "border-emerald-500/30 bg-emerald-500/10 text-emerald-400"
          )}
        >
          <p className="text-sm font-medium">{notice.text}</p>
        </motion.div>
      )}
      {isLoading ? (
        <Skeleton className="h-32 rounded-[var(--radius-lg)]" />
      ) : (
        <motion.div variants={item}>
          <Card className="border-[var(--mopo-primary)]/20">
            <CardContent className="flex items-center gap-6 p-6">
              <div
                className="flex h-16 w-16 shrink-0 items-center justify-center rounded-[var(--radius-lg)]"
                style={{ backgroundColor: `color-mix(in srgb, var(--mopo-primary) 15%, transparent)` }}
              >
                {(() => {
                  const plan = plans.find((p) => p.id === currentPlan);
                  const Icon = plan?.icon ?? Sparkles;
                  return <Icon className="h-8 w-8 text-[var(--mopo-primary)]" />;
                })()}
              </div>
              <div className="flex-1">
                <div className="flex items-center gap-3">
                  <h2 className="text-xl font-bold text-[var(--mopo-text-primary)]">
                    {plans.find((p) => p.id === currentPlan)?.name ?? "Free"} Plan
                  </h2>
                  <Badge variant="success">Active</Badge>
                </div>
                <p className="mt-1 text-sm text-[var(--mopo-text-secondary)]">
                  {subscription?.renewalDate
                    ? `Renews on ${new Date(subscription.renewalDate).toLocaleDateString()}`
                    : "Your current subscription plan."}
                </p>
              </div>
              {currentPlan !== "enterprise" && (
                <Button
                  variant="outline"
                  onClick={() =>
                    document.getElementById("choose-plan")?.scrollIntoView({ behavior: "smooth" })
                  }
                >
                  Manage Subscription
                </Button>
              )}
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Plan Cards — this is the subscription management flow: picking a
          plan starts a Stripe checkout (upgradeMutation). There is no
          Stripe customer-portal endpoint on the backend, so "Manage
          Subscription" above scrolls here instead of being a dead button. */}
      <motion.div variants={item} id="choose-plan" className="scroll-mt-6">
        <div className="mb-8">
          <h2 className="text-2xl font-bold text-[var(--mopo-text-primary)]">Choose Your Plan</h2>
          <p className="mt-2 text-sm text-[var(--mopo-text-secondary)]">Flexible pricing that scales with your needs. All plans include core features.</p>
        </div>
        <div className="grid gap-6 sm:grid-cols-2 lg:grid-cols-4">
          {plans.map((plan) => {
            const isCurrent = currentPlan === plan.id;
            const PlanIcon = plan.icon;
            return (
              <motion.div key={plan.id} variants={item}>
                <Card
                  className={cn(
                    "relative flex flex-col overflow-hidden transition-all duration-300",
                    plan.popular && "border-[var(--mopo-accent)]/50 shadow-xl shadow-[var(--mopo-accent)]/20 scale-105",
                    isCurrent && "border-[var(--mopo-primary)]/50"
                  )}
                >
                  {plan.popular && (
                    <div className="absolute top-0 right-0 rounded-bl-lg bg-gradient-to-r from-[var(--mopo-accent)] to-[var(--mopo-accent)]/80 px-4 py-1.5 text-xs font-bold text-white shadow-lg">
                      MOST POPULAR
                    </div>
                  )}
                  {isCurrent && (
                    <div className="absolute top-0 left-0 rounded-br-lg bg-[var(--mopo-primary)] px-3 py-1 text-xs font-bold text-white">
                      CURRENT
                    </div>
                  )}
                  <CardHeader className="text-center pb-4">
                    <div
                      className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-[var(--radius-md)]"
                      style={{ backgroundColor: `color-mix(in srgb, ${plan.color} 15%, transparent)` }}
                    >
                      <PlanIcon className="h-8 w-8" style={{ color: plan.color }} />
                    </div>
                    <CardTitle className="text-2xl">{plan.name}</CardTitle>
                    <div className="mt-4">
                      {plan.price === 0 ? (
                        <span className="text-3xl font-extrabold text-[var(--mopo-text-primary)]">Free</span>
                      ) : (
                        <div>
                          <div className="flex items-baseline justify-center gap-1">
                            <span className="text-4xl font-extrabold text-[var(--mopo-text-primary)]">${plan.price}</span>
                            <span className="text-sm font-medium text-[var(--mopo-muted)]">/{plan.interval}</span>
                          </div>
                        </div>
                      )}
                    </div>
                  </CardHeader>
                  <CardContent className="flex flex-1 flex-col pt-0">
                    <ul className="flex-1 space-y-3 mb-8 pt-6 border-t border-[var(--mopo-border)]/50">
                      {plan.features.map((feature, i) => (
                        <li key={i} className="flex items-start gap-3 text-sm text-[var(--mopo-text-secondary)]">
                          <Check className="h-5 w-5 shrink-0 mt-0" style={{ color: plan.color }} />
                          <span>{feature}</span>
                        </li>
                      ))}
                    </ul>
                    {isCurrent ? (
                      <Button variant="secondary" disabled className="w-full">
                        Current Plan
                      </Button>
                    ) : apiPlans[plan.id] && apiPlans[plan.id].available === false ? (
                      <div className="w-full">
                        <Button variant="secondary" disabled className="w-full">
                          Not yet available
                        </Button>
                        <p className="mt-2 text-center text-xs text-[var(--mopo-muted)]">
                          {apiPlans[plan.id].unavailableReason || "This plan is not yet available for purchase"}
                        </p>
                      </div>
                    ) : (
                      <Button
                        className="w-full"
                        variant={plan.popular ? "default" : "secondary"}
                        onClick={() => { setNotice(null); upgradeMutation.mutate(plan.id); }}
                        loading={upgradeMutation.isPending && upgradeMutation.variables === plan.id}
                      >
                        {plans.findIndex((p) => p.id === currentPlan) < plans.findIndex((p) => p.id === plan.id)
                          ? "Upgrade Now"
                          : "Switch Plan"}
                      </Button>
                    )}
                  </CardContent>
                </Card>
              </motion.div>
            );
          })}
        </div>
      </motion.div>

    </motion.div>
  );
}
