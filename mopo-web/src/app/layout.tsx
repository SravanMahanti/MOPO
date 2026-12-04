import type { Metadata, Viewport } from "next";
import { Providers } from "./providers";
import "./globals.css";

export const metadata: Metadata = {
  title: "MOPO — Track Telugu films. See what's running.",
  description:
    "Track Telugu films. See what's running. Tell your friends what's good. MOPO is where Movie Lovers follow Telugu cinema — and where studios promote their movies.",
  manifest: "/manifest.json",
  appleWebApp: {
    capable: true,
    statusBarStyle: "black-translucent",
    title: "MOPO",
  },
  openGraph: {
    title: "MOPO — Track Telugu films. See what's running.",
    description:
      "Track Telugu films. See what's running. Tell your friends what's good.",
    type: "website",
    siteName: "MOPO",
  },
};

export const viewport: Viewport = {
  themeColor: "#E50914",
  width: "device-width",
  initialScale: 1,
  maximumScale: 5,
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" data-theme="dark-red" suppressHydrationWarning>
      <body className="font-sans antialiased">
        <a
          href="#main-content"
          className="sr-only focus:not-sr-only focus:fixed focus:top-4 focus:left-4 focus:z-[9999] focus:rounded-lg focus:bg-[var(--mopo-primary)] focus:px-4 focus:py-2 focus:text-white focus:outline-none"
        >
          Skip to content
        </a>
        <Providers>
          <div id="main-content">{children}</div>
        </Providers>
      </body>
    </html>
  );
}
