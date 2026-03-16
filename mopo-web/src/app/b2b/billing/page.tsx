"use client";

import { useState } from "react";
import { useQuery, useMutation } from "@tanstack/react-query";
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
    price: 49,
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
    price: 199,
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
    price: -1,
    interval: "custom",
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
  const [selectedPlan, setSelectedPlan] = useState<string | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ["subscription"],
    queryFn: () => api.get<ApiResponse<any>>("/api/v1/billing/subscription"),
  });

  const upgradeMutation = useMutation({
    mutationFn: (planId: string) => api.post<ApiResponse<any>>("/api/v1/billing/upgrade", { planId }),
  });

  const subscription = data?.data;
  const currentPlan = subscription?.planId ?? "free";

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
                <Button variant="outline" onClick={() => setSelectedPlan(null)}>
                  Manage Subscription
                </Button>
              )}
            </CardContent>
          </Card>
        </motion.div>
      )}

      {/* Plan Cards */}
      <motion.div variants={item}>
        <h2 className="mb-6 text-lg font-bold text-[var(--mopo-text-primary)]">Choose Your Plan</h2>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {plans.map((plan) => {
            const isCurrent = currentPlan === plan.id;
            const PlanIcon = plan.icon;
            return (
              <motion.div key={plan.id} variants={item}>
                <Card
                  className={cn(
                    "relative flex flex-col overflow-hidden",
                    plan.popular && "border-[var(--mopo-accent)]/40 shadow-lg shadow-[var(--mopo-accent)]/10",
                    isCurrent && "border-[var(--mopo-primary)]/40"
                  )}
                >
                  {plan.popular && (
                    <div className="absolute top-0 right-0 rounded-bl-lg bg-[var(--mopo-accent)] px-3 py-1 text-xs font-bold text-black">
                      POPULAR
                    </div>
                  )}
                  <CardHeader className="text-center">
                    <div
                      className="mx-auto mb-3 flex h-14 w-14 items-center justify-center rounded-[var(--radius-md)]"
                      style={{ backgroundColor: `color-mix(in srgb, ${plan.color} 15%, transparent)` }}
                    >
                      <PlanIcon className="h-7 w-7" style={{ color: plan.color }} />
                    </div>
                    <CardTitle className="text-xl">{plan.name}</CardTitle>
                    <div className="mt-2">
                      {plan.price === -1 ? (
                        <span className="text-2xl font-extrabold text-[var(--mopo-text-primary)]">Custom</span>
                      ) : plan.price === 0 ? (
                        <span className="text-2xl font-extrabold text-[var(--mopo-text-primary)]">Free</span>
                      ) : (
                        <>
                          <span className="text-3xl font-extrabold text-[var(--mopo-text-primary)]">${plan.price}</span>
                          <span className="text-sm text-[var(--mopo-muted)]">/{plan.interval}</span>
                        </>
                      )}
                    </div>
                  </CardHeader>
                  <CardContent className="flex flex-1 flex-col">
                    <ul className="flex-1 space-y-3 mb-6">
                      {plan.features.map((feature, i) => (
                        <li key={i} className="flex items-start gap-2 text-sm text-[var(--mopo-text-secondary)]">
                          <Check className="h-4 w-4 shrink-0 mt-0.5" style={{ color: plan.color }} />
                          {feature}
                        </li>
                      ))}
                    </ul>
                    {isCurrent ? (
                      <Button variant="secondary" disabled className="w-full">
                        Current Plan
                      </Button>
                    ) : plan.price === -1 ? (
                      <Button variant="outline" className="w-full">
                        Contact Sales <ArrowRight className="ml-1 h-4 w-4" />
                      </Button>
                    ) : (
                      <Button
                        className="w-full"
                        variant={plan.popular ? "default" : "secondary"}
                        onClick={() => upgradeMutation.mutate(plan.id)}
                        loading={upgradeMutation.isPending && upgradeMutation.variables === plan.id}
                      >
                        {plans.findIndex((p) => p.id === currentPlan) < plans.findIndex((p) => p.id === plan.id)
                          ? "Upgrade"
                          : "Switch"}
                      </Button>
                    )}
                  </CardContent>
                </Card>
              </motion.div>
            );
          })}
        </div>
      </motion.div>

      {/* Upgrade Success */}
      {upgradeMutation.isSuccess && (
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          className="rounded-[var(--radius-lg)] border border-emerald-500/30 bg-emerald-500/10 p-4 text-center"
        >
          <p className="text-sm font-medium text-emerald-400">
            Plan upgrade initiated! You&apos;ll receive a confirmation email shortly.
          </p>
        </motion.div>
      )}
    </motion.div>
  );
}
