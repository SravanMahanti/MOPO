"use client";

import { useState, useCallback } from "react";
import { useRouter } from "next/navigation";
import { Film } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { GoogleSignInButton } from "@/components/google-sign-in-button";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, AuthResponse } from "@/lib/types";
import Link from "next/link";
import { cn } from "@/lib/utils";

export default function RegisterPage() {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [type, setType] = useState<"B2C" | "B2B">("B2C");
  const [companyName, setCompanyName] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const router = useRouter();
  const { setAuth } = useAuthStore();

  const handleGoogleCredential = useCallback(
    async (idToken: string) => {
      setError("");
      setGoogleLoading(true);
      try {
        const res = await api.post<ApiResponse<AuthResponse>>("/api/v1/auth/google", { idToken });
        if (res.success && res.data) {
          setAuth(res.data.user, res.data.token);
          router.push("/b2c");
        } else {
          setError(res.error || "Google sign-up failed");
        }
      } catch (err) {
        setError(err instanceof Error ? err.message : "Google sign-up failed");
      } finally {
        setGoogleLoading(false);
      }
    },
    [router, setAuth]
  );

  const handleRegister = async (e: React.FormEvent) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const res = await api.post<ApiResponse<AuthResponse>>("/api/v1/auth/register", {
        name,
        email,
        password,
        type: type === "B2B" ? "b2b" : "b2c",
        ...(type === "B2B" ? { companyName: companyName.trim() } : {}),
      });
      if (res.success && res.data) {
        setAuth(res.data.user, res.data.token);
        router.push(res.data.user.role === "B2C_USER" ? "/b2c" : "/b2b/dashboard");
      } else {
        setError(res.error || "Registration failed");
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Registration failed");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center px-4 py-12">
      <div className="w-full max-w-md space-y-8">
        <div className="text-center">
          <div className="flex items-center justify-center gap-3 mb-6">
            <Film className="h-12 w-12 text-[var(--mopo-primary)]" />
            <span className="text-4xl font-extrabold tracking-tight">
              MO<span className="text-[var(--mopo-primary)]">PO</span>
            </span>
          </div>
          <h1 className="text-2xl font-bold text-[var(--mopo-text-primary)]">Create your account</h1>
          <p className="mt-2 text-sm text-[var(--mopo-text-secondary)]">Join the Film Intelligence revolution</p>
        </div>

        <form onSubmit={handleRegister} className="space-y-4 rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] p-8 backdrop-blur-xl">
          {error && (
            <div className="rounded-lg bg-red-500/10 border border-red-500/20 px-4 py-3 text-sm text-red-400">{error}</div>
          )}

          {/* Account type selector */}
          <div className="flex gap-2 rounded-lg border border-[var(--mopo-border)] p-1">
            {(["B2C", "B2B"] as const).map((t) => (
              <button
                key={t}
                type="button"
                onClick={() => setType(t)}
                className={cn(
                  "flex-1 rounded-md px-4 py-2 text-sm font-semibold transition-all",
                  type === t ? "bg-[var(--mopo-primary)] text-white" : "text-[var(--mopo-text-secondary)] hover:text-white"
                )}
              >
                {t === "B2C" ? "Fan" : "Studio"}
              </button>
            ))}
          </div>

          <div className="space-y-2">
            <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Full Name</label>
            <Input value={name} onChange={(e) => setName(e.target.value)} placeholder="John Doe" required />
          </div>
          <div className="space-y-2">
            <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Email</label>
            <Input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com" required />
          </div>
          {type === "B2B" && (
            <div className="space-y-2">
              <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Company Name</label>
              <Input
                value={companyName}
                onChange={(e) => setCompanyName(e.target.value)}
                placeholder="Your Studio"
                required
              />
            </div>
          )}
          <div className="space-y-2">
            <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Password</label>
            <Input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Create a password" required />
          </div>
          <Button type="submit" loading={loading} className="w-full">Create account</Button>

          <div className="relative my-6">
            <div className="absolute inset-0 flex items-center">
              <div className="w-full border-t border-[var(--mopo-border)]" />
            </div>
            <div className="relative flex justify-center text-xs uppercase">
              <span className="bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] px-2 text-[var(--mopo-text-secondary)]">
                Or sign up with
              </span>
            </div>
          </div>

          <GoogleSignInButton
            uxMode="signup_with"
            onCredential={handleGoogleCredential}
            disabled={googleLoading || loading}
          />
          <p className="text-center text-xs text-[var(--mopo-text-secondary)]">
            Google creates a <strong>fan (B2C)</strong> account. For a studio account, use email registration above.
          </p>
          {googleLoading && (
            <p className="text-center text-xs text-[var(--mopo-text-secondary)]">Completing sign-up…</p>
          )}

          <p className="text-center text-sm text-[var(--mopo-text-secondary)]">
            Already have an account?{" "}
            <Link href="/auth/login" className="text-[var(--mopo-primary)] hover:underline font-medium">Sign in</Link>
          </p>
        </form>
      </div>
    </div>
  );
}
