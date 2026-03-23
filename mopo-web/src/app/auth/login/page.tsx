"use client";

import { Suspense, useState, useCallback } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Film } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { GoogleSignInButton } from "@/components/google-sign-in-button";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, AuthResponse } from "@/lib/types";
import Link from "next/link";

function LoginForm() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const router = useRouter();
  const searchParams = useSearchParams();
  const { setAuth } = useAuthStore();

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const res = await api.post<ApiResponse<AuthResponse>>("/api/v1/auth/login", { email, password });
      if (res.success && res.data) {
        setAuth(res.data.user, res.data.token);
        const type = searchParams.get("type");
        const isB2B = type === "b2b" || res.data.user.role === "B2B_USER";
        const redirect = searchParams.get("redirect");
        if (redirect && redirect.startsWith("/") && !redirect.startsWith("//")) {
          router.push(redirect);
        } else {
          router.push(isB2B ? "/b2b/dashboard" : "/b2c");
        }
      } else {
        setError(res.error || "Login failed");
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Login failed");
    } finally {
      setLoading(false);
    }
  };

  const handleGoogleCredential = useCallback(
    async (idToken: string) => {
      setError("");
      setGoogleLoading(true);
      try {
        const res = await api.post<ApiResponse<AuthResponse>>("/api/v1/auth/google", { idToken });
        if (res.success && res.data) {
          setAuth(res.data.user, res.data.token);
          const type = searchParams.get("type");
          const isB2B = type === "b2b" || res.data.user.role === "B2B_USER";
          const redirect = searchParams.get("redirect");
          if (redirect && redirect.startsWith("/") && !redirect.startsWith("//")) {
            router.push(redirect);
          } else {
            router.push(isB2B ? "/b2b/dashboard" : "/b2c");
          }
        } else {
          setError(res.error || "Google sign-in failed");
        }
      } catch (err) {
        setError(err instanceof Error ? err.message : "Google sign-in failed");
      } finally {
        setGoogleLoading(false);
      }
    },
    [router, searchParams, setAuth]
  );

  return (
    <div className="flex min-h-screen items-center justify-center px-4">
      <div className="w-full max-w-md space-y-8">
        <div className="text-center">
          <div className="flex items-center justify-center gap-3 mb-6">
            <Film className="h-12 w-12 text-[var(--mopo-primary)]" />
            <span className="text-4xl font-extrabold tracking-tight">
              MO<span className="text-[var(--mopo-primary)]">PO</span>
            </span>
          </div>
          <h1 className="text-2xl font-bold text-[var(--mopo-text-primary)]">Welcome back</h1>
          <p className="mt-2 text-sm text-[var(--mopo-text-secondary)]">Sign in to your account</p>
        </div>

        <form onSubmit={handleLogin} className="space-y-4 rounded-[var(--radius-xl)] border border-[var(--mopo-border)] bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] p-8 backdrop-blur-xl">
          {error && (
            <div className="rounded-lg bg-red-500/10 border border-red-500/20 px-4 py-3 text-sm text-red-400">
              {error}
            </div>
          )}
          <div className="space-y-2">
            <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Email</label>
            <Input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com" required />
          </div>
          <div className="space-y-2">
            <label className="text-sm font-medium text-[var(--mopo-text-primary)]">Password</label>
            <Input type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Enter your password" required />
          </div>
          <Button type="submit" loading={loading} className="w-full">Sign in</Button>

          <div className="relative my-6">
            <div className="absolute inset-0 flex items-center">
              <div className="w-full border-t border-[var(--mopo-border)]"></div>
            </div>
            <div className="relative flex justify-center text-xs uppercase">
              <span className="bg-gradient-to-b from-[var(--mopo-card-bg-start)] to-[var(--mopo-card-bg-end)] px-2 text-[var(--mopo-text-secondary)]">
                Or continue with
              </span>
            </div>
          </div>

          <GoogleSignInButton
            uxMode="signin_with"
            onCredential={handleGoogleCredential}
            disabled={googleLoading || loading}
          />
          {googleLoading && (
            <p className="text-center text-xs text-[var(--mopo-text-secondary)]">Completing sign-in…</p>
          )}

          <p className="text-center text-sm text-[var(--mopo-text-secondary)]">
            Don&apos;t have an account?{" "}
            <Link href="/auth/register" className="text-[var(--mopo-primary)] hover:underline font-medium">Sign up</Link>
          </p>
        </form>
      </div>
    </div>
  );
}

export default function LoginPage() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-screen items-center justify-center text-[var(--mopo-text-secondary)]">
          Loading…
        </div>
      }
    >
      <LoginForm />
    </Suspense>
  );
}
