"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { Film } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { api } from "@/lib/api";
import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, AuthResponse } from "@/lib/types";
import Link from "next/link";

export default function LoginPage() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const router = useRouter();
  const { setAuth } = useAuthStore();

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const res = await api.post<ApiResponse<AuthResponse>>("/api/v1/auth/login", { email, password });
      if (res.success && res.data) {
        setAuth(res.data.user, res.data.token);
        router.push(res.data.user.role === "B2C_USER" ? "/b2c" : "/b2b/dashboard");
      } else {
        setError(res.error || "Login failed");
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Login failed");
    } finally {
      setLoading(false);
    }
  };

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
          <p className="text-center text-sm text-[var(--mopo-text-secondary)]">
            Don&apos;t have an account?{" "}
            <Link href="/register" className="text-[var(--mopo-primary)] hover:underline font-medium">Sign up</Link>
          </p>
        </form>
      </div>
    </div>
  );
}
