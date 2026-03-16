import { B2CNavbar } from "@/components/b2c-navbar";

export default function B2CLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="min-h-screen">
      <B2CNavbar />
      <main className="mx-auto max-w-7xl px-4 py-6 pb-24 md:pb-8">
        {children}
      </main>
    </div>
  );
}
