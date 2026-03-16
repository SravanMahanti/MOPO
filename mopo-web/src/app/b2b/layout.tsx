import { B2BSidebar } from "@/components/b2b-sidebar";

export default function B2BLayout({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex min-h-screen">
      <B2BSidebar />
      <main className="flex-1 overflow-x-hidden">
        <div className="mx-auto max-w-7xl px-4 py-6 md:px-8 md:py-8 md:pl-8 pl-16">
          {children}
        </div>
      </main>
    </div>
  );
}
