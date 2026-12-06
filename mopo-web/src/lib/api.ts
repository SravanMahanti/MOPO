import { useAuthStore } from "@/stores/auth-store";
import type { ApiResponse, User } from "@/lib/types";

export const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8081";

/**
 * Phase 1 — single auth transport: HttpOnly SameSite=Lax cookies.
 * The backend sets `mopo_token` (access) + `mopo_refresh` (refresh) cookies;
 * the browser sends them automatically (credentials: "include"). No token is
 * ever stored in localStorage and no Authorization header is sent — Bearer
 * auth no longer exists server-side. State-changing requests carry the CSRF
 * token as X-XSRF-TOKEN (fetched from GET /api/v1/auth/csrf when needed).
 */

interface FetchOptions extends RequestInit {
  params?: Record<string, string | number | boolean | undefined>;
}

/** Endpoints that must never trigger a refresh-and-retry (they are the login flow itself). */
const NO_REFRESH_ENDPOINTS = [
  "/api/v1/auth/login",
  "/api/v1/auth/register",
  "/api/v1/auth/google",
  "/api/v1/auth/refresh",
  "/api/v1/auth/csrf",
];

function getXsrfTokenFromCookie(): string | null {
  if (typeof document === "undefined") return null;
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : null;
}

/** Fetch a CSRF token (also sets the XSRF-TOKEN cookie) if we don't have one yet. */
async function ensureCsrfToken(): Promise<string | null> {
  const fromCookie = getXsrfTokenFromCookie();
  if (fromCookie) return fromCookie;
  try {
    const res = await fetch(`${API_BASE}/api/v1/auth/csrf`, { credentials: "include" });
    if (!res.ok) return getXsrfTokenFromCookie();
    const body = (await res.json().catch(() => null)) as ApiResponse<{ csrfToken: string }> | null;
    return body?.data?.csrfToken ?? getXsrfTokenFromCookie();
  } catch {
    return null;
  }
}

/** One shared in-flight refresh so parallel 401s don't rotate the token twice. */
let refreshInFlight: Promise<boolean> | null = null;

async function tryRefresh(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const csrf = await ensureCsrfToken();
        const res = await fetch(`${API_BASE}/api/v1/auth/refresh`, {
          method: "POST",
          credentials: "include",
          headers: {
            "Content-Type": "application/json",
            ...(csrf ? { "X-XSRF-TOKEN": csrf } : {}),
          },
        });
        return res.ok;
      } catch {
        return false;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

function sessionExpired(): Error {
  if (typeof window !== "undefined") {
    // Only bounce to login when there WAS a session that expired. An
    // anonymous visitor hitting a 401 has no session to expire — sending
    // them to /auth/login is the "every button takes me to login" bug.
    // (After a reload the store is empty until rehydrateSession runs, so a
    // signed-in user whose cookie already expired simply stays anonymous
    // here and can sign in from the nav — no hard bounce either way.)
    if (useAuthStore.getState().isAuthenticated) {
      useAuthStore.getState().clearAuth();
      window.location.href = "/auth/login";
    }
  }
  return new Error("Session expired. Please log in again.");
}

class ApiClient {
  private baseUrl: string;

  constructor(baseUrl: string) {
    this.baseUrl = baseUrl;
  }

  private async request<T>(endpoint: string, options: FetchOptions = {}, _retried = false): Promise<T> {
    const { params, ...fetchOptions } = options;

    let url = `${this.baseUrl}${endpoint}`;
    if (params) {
      const searchParams = new URLSearchParams();
      Object.entries(params).forEach(([key, value]) => {
        if (value !== undefined) searchParams.set(key, String(value));
      });
      const qs = searchParams.toString();
      if (qs) url += `?${qs}`;
    }

    const method = (fetchOptions.method ?? "GET").toString().toUpperCase();
    const isMutation = method !== "GET" && method !== "HEAD" && method !== "OPTIONS";
    const headers: Record<string, string> = { "Content-Type": "application/json" };
    if (isMutation) {
      const csrf = await ensureCsrfToken();
      if (csrf) headers["X-XSRF-TOKEN"] = csrf;
    }

    const response = await fetch(url, {
      ...fetchOptions,
      credentials: "include",
      redirect: "follow",
      headers: { ...headers, ...fetchOptions.headers },
    });

    const contentType = response.headers.get("content-type") ?? "";
    const isJson = contentType.includes("application/json");

    if (response.redirected || (!isJson && response.ok)) {
      throw new Error("Session expired. Please log in again.");
    }

    if (!response.ok) {
      const error = isJson
        ? await response.json().catch(() => ({ error: response.statusText }))
        : { error: response.statusText };

      // Expired access token: try one silent refresh, then retry the request once.
      if (
        response.status === 401 &&
        !_retried &&
        !NO_REFRESH_ENDPOINTS.some((p) => endpoint.startsWith(p))
      ) {
        if (await tryRefresh()) {
          return this.request<T>(endpoint, options, true);
        }
        throw sessionExpired();
      }

      if (response.status === 401 || response.status === 403) {
        throw sessionExpired();
      }

      throw new Error(error.error || `API Error: ${response.status}`);
    }

    return response.json();
  }

  get<T>(endpoint: string, options?: FetchOptions) {
    return this.request<T>(endpoint, { ...options, method: "GET" });
  }

  post<T>(endpoint: string, body?: unknown, options?: FetchOptions) {
    return this.request<T>(endpoint, {
      ...options,
      method: "POST",
      body: body ? JSON.stringify(body) : undefined,
    });
  }

  put<T>(endpoint: string, body?: unknown, options?: FetchOptions) {
    return this.request<T>(endpoint, {
      ...options,
      method: "PUT",
      body: body ? JSON.stringify(body) : undefined,
    });
  }

  delete<T>(endpoint: string, options?: FetchOptions) {
    return this.request<T>(endpoint, { ...options, method: "DELETE" });
  }
}

export const api = new ApiClient(API_BASE);

/**
 * Public read: plain fetch with NO login redirect, for public pages only.
 * Returns the parsed JSON body on success, or null on ANY failure
 * (non-2xx, redirect to a login page, non-JSON body, network error,
 * timeout). Never redirects and never throws — public pages treat null as
 * "unavailable / empty" and keep rendering. Anonymous visitors must never
 * be bounced to /auth/login by a public read.
 *
 * Default timeout is generous (240s) because the free backend can take
 * ~2 minutes to wake from a cold start.
 */
export async function publicGet<T>(
  path: string,
  params?: Record<string, string | number | boolean | undefined>,
  timeoutMs = 240_000
): Promise<T | null> {
  let url = `${API_BASE}${path}`;
  if (params) {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined) qs.set(key, String(value));
    });
    const q = qs.toString();
    if (q) url += `?${q}`;
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { credentials: "include", signal: controller.signal });
    // A redirect (e.g. the backend 302-ing an anonymous read to /login)
    // or a non-JSON body (login HTML) means "not available publicly".
    if (!res.ok || res.redirected) return null;
    const ct = res.headers.get("content-type") ?? "";
    if (!ct.includes("application/json")) return null;
    return (await res.json()) as T;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

/**
 * Log out server-side (revokes the refresh token so it can't be reused)
 * and clear the in-memory session. Local state is cleared even if the
 * request fails — a failed logout must never leave the user signed in here.
 */
export async function logout(): Promise<void> {
  try {
    await api.post("/api/v1/auth/logout");
  } catch {
    // Fall through to clearing local state below.
  }
  useAuthStore.getState().clearAuth();
}

/**
 * Re-hydrate the in-memory session after a page reload: the user is null in
 * the store (nothing is persisted), but the HttpOnly cookie may still be
 * valid. Returns true when a session was restored. Never redirects — public
 * pages call this too, and anonymous visitors must stay where they are.
 */
export async function rehydrateSession(): Promise<boolean> {
  if (typeof window === "undefined") return false;
  if (useAuthStore.getState().isAuthenticated) {
    useAuthStore.getState().setHydrated(true);
    return true;
  }
  try {
    let res = await fetch(`${API_BASE}/api/v1/auth/me`, { credentials: "include" });
    if (res.status === 401 && (await tryRefresh())) {
      res = await fetch(`${API_BASE}/api/v1/auth/me`, { credentials: "include" });
    }
    if (!res.ok) return false;
    const body = (await res.json().catch(() => null)) as ApiResponse<User> | null;
    if (body?.success && body.data) {
      useAuthStore.getState().setAuth(body.data);
      return true;
    }
    return false;
  } catch {
    return false;
  } finally {
    // N5: hydration is done either way — the session state is now known
    // (signed in, or anonymous), so navs may render the true state.
    useAuthStore.getState().setHydrated(true);
  }
}
