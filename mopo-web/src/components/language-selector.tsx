"use client";

import { useEffect, useState } from "react";
import { setLocale, getLocale, type Locale } from "@/lib/i18n";
import { Globe } from "lucide-react";

const languages: Array<{ code: Locale; label: string; flag: string }> = [
  { code: 'en', label: 'English', flag: '🇺🇸' },
  { code: 'te', label: 'తెలుగు', flag: '🇮🇳' },
  { code: 'hi', label: 'हिंदी', flag: '🇮🇳' },
];

export function LanguageSelector() {
  const [currentLocale, setCurrentLocale] = useState<Locale>('en');
  const [isOpen, setIsOpen] = useState(false);

  useEffect(() => {
    setCurrentLocale(getLocale());
  }, []);

  const handleLanguageChange = (locale: Locale) => {
    setLocale(locale);
    setCurrentLocale(locale);
    setIsOpen(false);

    // Trigger a page re-render by dispatching a custom event
    window.dispatchEvent(new CustomEvent('locale-changed', { detail: locale }));
  };

  const selectedLanguage = languages.find(l => l.code === currentLocale);

  return (
    <div className="relative">
      <button
        onClick={() => setIsOpen(!isOpen)}
        className="flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition-colors text-[var(--mopo-text-secondary)] hover:text-[var(--mopo-text-primary)] hover:bg-white/5"
        title="Change language"
      >
        <Globe className="h-4 w-4" />
        <span className="hidden sm:inline">{selectedLanguage?.flag}</span>
      </button>

      {isOpen && (
        <div className="absolute bottom-full left-0 mb-2 rounded-lg border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] shadow-lg min-w-max overflow-hidden z-50">
          {languages.map((lang) => (
            <button
              key={lang.code}
              onClick={() => handleLanguageChange(lang.code)}
              className={cn(
                "w-full flex items-center gap-3 px-4 py-3 text-sm font-medium transition-colors",
                currentLocale === lang.code
                  ? "bg-[var(--mopo-primary)]/10 text-[var(--mopo-primary)]"
                  : "text-[var(--mopo-text-secondary)] hover:bg-white/5 hover:text-[var(--mopo-text-primary)]"
              )}
            >
              <span>{lang.flag}</span>
              <span>{lang.label}</span>
              {currentLocale === lang.code && (
                <span className="ml-auto text-[var(--mopo-primary)]">✓</span>
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

function cn(...classes: (string | undefined | false)[]) {
  return classes.filter(Boolean).join(' ');
}
