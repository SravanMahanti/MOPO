"use client";

import { useEffect, useRef } from "react";

declare global {
  interface Window {
    google?: {
      accounts: {
        id: {
          initialize: (config: {
            client_id: string;
            callback: (resp: { credential: string }) => void;
            auto_select?: boolean;
          }) => void;
          renderButton: (
            parent: HTMLElement,
            options: {
              type?: string;
              theme?: string;
              size?: string;
              text?: string;
              width?: string;
              locale?: string;
            }
          ) => void;
        };
      };
    };
  }
}

const GSI_SCRIPT = "https://accounts.google.com/gsi/client";

function loadGsiScript(): Promise<void> {
  if (typeof window === "undefined") return Promise.resolve();
  if (window.google?.accounts?.id) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${GSI_SCRIPT}"]`);
    if (existing) {
      existing.addEventListener("load", () => resolve());
      existing.addEventListener("error", () => reject(new Error("Failed to load Google script")));
      return;
    }
    const script = document.createElement("script");
    script.src = GSI_SCRIPT;
    script.async = true;
    script.defer = true;
    script.onload = () => resolve();
    script.onerror = () => reject(new Error("Failed to load Google script"));
    document.head.appendChild(script);
  });
}

type Props = {
  /** Called with the Google ID token (JWT) */
  onCredential: (idToken: string) => void;
  /** GSI button text (see Google Identity Services docs) */
  uxMode?: "signin_with" | "signup_with" | "continue_with" | "signin";
  disabled?: boolean;
  className?: string;
};

/**
 * Renders the official Google button via Google Identity Services.
 * Set NEXT_PUBLIC_GOOGLE_CLIENT_ID in .env.local (Web client ID from Google Cloud Console).
 */
export function GoogleSignInButton({ onCredential, uxMode = "continue_with", disabled, className }: Props) {
  const containerRef = useRef<HTMLDivElement>(null);
  const callbackRef = useRef(onCredential);
  callbackRef.current = onCredential;

  const clientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID?.trim() ?? "";

  useEffect(() => {
    if (!clientId) return;
    let cancelled = false;

    (async () => {
      try {
        await loadGsiScript();
        if (cancelled || !containerRef.current) return;

        window.google!.accounts.id.initialize({
          client_id: clientId,
          callback: (response) => {
            if (response?.credential) {
              callbackRef.current(response.credential);
            }
          },
        });

        containerRef.current.innerHTML = "";
        window.google!.accounts.id.renderButton(containerRef.current, {
          type: "standard",
          theme: "outline",
          size: "large",
          text: uxMode,
          width: "100%",
        });
      } catch {
        if (containerRef.current) {
          containerRef.current.innerHTML =
            '<p class="text-sm text-red-400 text-center">Could not load Google Sign-In</p>';
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [clientId, uxMode]);

  if (!clientId) {
    return (
      <div
        className={
          className ??
          "rounded-lg border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-center text-sm text-amber-200"
        }
      >
        Google sign-in is not configured. Add{" "}
        <code className="rounded bg-black/30 px-1 py-0.5 text-xs">NEXT_PUBLIC_GOOGLE_CLIENT_ID</code> to{" "}
        <code className="rounded bg-black/30 px-1 py-0.5 text-xs">.env.local</code>, then{" "}
        <strong>restart</strong> <code className="rounded bg-black/30 px-1 py-0.5 text-xs">npm run dev</code>.
        See <code className="rounded bg-black/30 px-1 py-0.5 text-xs">mopo-web/GOOGLE_SIGNIN.md</code> for Google Cloud
        steps. Optionally set the same ID as <code className="rounded bg-black/30 px-1 py-0.5 text-xs">google.web-client-id</code>{" "}
        in backend <code className="rounded bg-black/30 px-1 py-0.5 text-xs">application-local.properties</code> (or{" "}
        <code className="rounded bg-black/30 px-1 py-0.5 text-xs">GOOGLE_WEB_CLIENT_ID</code>) and restart the API.
      </div>
    );
  }

  return (
    <div
      className={disabled ? "pointer-events-none opacity-50" : undefined}
      aria-busy={disabled}
    >
      <div
        ref={containerRef}
        className={className ?? "flex min-h-[44px] w-full items-center justify-center [&>div]:w-full"}
      />
    </div>
  );
}
