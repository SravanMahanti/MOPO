"use client";

/**
 * Mood Journey voice input — Phase 1 (browser Web Speech API).
 *
 * The user speaks their story (e.g. "my mood is bad, I recently had a
 * breakup, but I want a movie that makes me happy") instead of typing.
 * Interim + final transcripts stream into the existing mood text box and
 * stay fully editable before submit; typing always remains available.
 *
 * Browser support (verified Dec 11, 2026 against MDN):
 * - MDN marks SpeechRecognition "Limited availability" (not Baseline), so
 *   runtime feature-detection is mandatory — never assume it exists.
 *   https://developer.mozilla.org/en-US/docs/Web/API/SpeechRecognition
 * - Some browsers expose it only as `webkitSpeechRecognition` (Safari;
 *   older Chrome), so both constructors are checked.
 *   https://developer.mozilla.org/en-US/docs/Web/API/Web_Speech_API/Using_the_Web_Speech_API
 * - Firefox historically did not ship it to web pages; desktop Firefox
 *   only gained it very recently (160, Nov 2026, on-device) and Firefox
 *   for Android still lacks it. Older Firefox / other unsupported
 *   browsers get the typing fallback below.
 * - The browser decides where recognition runs: in Chrome the audio is
 *   sent to a server-based speech service (won't work offline); some
 *   newer browsers can process on-device. MOPO itself receives only the
 *   transcript text and stores no audio in this phase — the UI copy says
 *   exactly that.
 *
 * Phase 2 design (NOT built / not enabled — recorded-audio fallback):
 * For unsupported browsers and better Telugu/English code-switching,
 * record with MediaRecorder and upload to a backend endpoint that sends
 * the clip to Gemini transcription, returning text into the same box.
 * Before enabling, all of these are required:
 * - Explicit consent copy before recording: audio leaves the device, is
 *   sent to Google for transcription, and is deleted immediately after
 *   transcription (no retention, no training use by MOPO; verify the
 *   provider's data terms for the chosen API tier — free tiers may
 *   differ from paid/Vertex terms).
 * - Hard limits: max ~60–90s and ~2–5 MB per clip, one clip in flight,
 *   authenticated users only, per-user daily quota + global daily spend
 *   cap with a kill switch, and server-side duration/size validation
 *   (never trust client-reported values).
 * - Cost guardrails: Gemini billing/quota is currently the blocker
 *   (free-tier daily quota is already exhausted by other AI features);
 *   Phase 2 needs paid billing or a dedicated quota, per-request cost
 *   logging, and alerts before launch.
 * - Quality expectations: Google Cloud's Gemini 3.5 Transcribe docs
 *   (checked Dec 11, 2026) label Telugu (te-IN), Kannada (kn-IN) and
 *   Malayalam (ml-IN) "Experimental", Hindi (hi-IN) and English (India)
 *   (en-IN) "Supported", and do not list Tamil (ta-IN) at all — so do
 *   not promise Tamil or production-grade Telugu quality until tested
 *   with real Telugu/English code-switched speech.
 *   https://cloud.google.com/gemini-enterprise-agent-platform/models/gemini/3-5-transcribe
 * - Deletion: delete the uploaded object in a finally block after
 *   transcription (success or failure), never write it to the DB, and
 *   log only metadata (duration, language, success) — never the audio
 *   or transcript content beyond what the user then submits as mood text.
 */

import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { Mic, MicOff, Square } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export const MOOD_VOICE_LANGUAGES = [
  { code: "te-IN", label: "Telugu (తెలుగు)" },
  { code: "en-IN", label: "English (India)" },
  { code: "hi-IN", label: "Hindi (हिन्दी)" },
  { code: "ta-IN", label: "Tamil (தமிழ்)" },
  { code: "kn-IN", label: "Kannada (ಕನ್ನಡ)" },
  { code: "ml-IN", label: "Malayalam (മലയാളം)" },
] as const;

export type MoodVoiceLanguage = (typeof MOOD_VOICE_LANGUAGES)[number]["code"];

/** Stop a single dictation session after 3 minutes so the mic is never left on. */
const MAX_SESSION_MS = 180_000;
/** Consecutive silent restarts tolerated before giving up with a no-speech note. */
const MAX_EMPTY_RESTARTS = 4;

/* ------------------------------------------------------------------ */
/* Minimal local SpeechRecognition types (no extra dependency).        */
/* The DOM lib does not ship these, and the webkit-prefixed constructor */
/* is what Safari / older Chrome expose.                               */
/* ------------------------------------------------------------------ */

interface SpeechRecognitionAlternativeLike {
  transcript: string;
  confidence: number;
}

interface SpeechRecognitionResultLike {
  isFinal: boolean;
  length: number;
  [index: number]: SpeechRecognitionAlternativeLike;
}

interface SpeechRecognitionResultListLike {
  length: number;
  [index: number]: SpeechRecognitionResultLike;
}

interface SpeechRecognitionEventLike {
  resultIndex: number;
  results: SpeechRecognitionResultListLike;
}

interface SpeechRecognitionErrorEventLike {
  error: string;
  message?: string;
}

interface SpeechRecognitionLike {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  maxAlternatives: number;
  onresult: ((event: SpeechRecognitionEventLike) => void) | null;
  onerror: ((event: SpeechRecognitionErrorEventLike) => void) | null;
  onend: (() => void) | null;
  onstart: (() => void) | null;
  start: () => void;
  stop: () => void;
  abort: () => void;
}

type SpeechRecognitionConstructor = new () => SpeechRecognitionLike;

function getSpeechRecognitionConstructor(): SpeechRecognitionConstructor | null {
  if (typeof window === "undefined") return null;
  const w = window as unknown as {
    SpeechRecognition?: SpeechRecognitionConstructor;
    webkitSpeechRecognition?: SpeechRecognitionConstructor;
  };
  return w.SpeechRecognition ?? w.webkitSpeechRecognition ?? null;
}

type SupportState = "checking" | "supported" | "unsupported" | "insecure";

function getSupportState(): SupportState {
  if (typeof window === "undefined") return "checking";
  if (!window.isSecureContext) return "insecure";
  return getSpeechRecognitionConstructor() ? "supported" : "unsupported";
}

const subscribeNoop = () => () => {};
const getServerSupportState = (): SupportState => "checking";

type VoiceStatus = "idle" | "listening" | "error";

const ERROR_MESSAGES: Record<string, string> = {
  "not-allowed":
    "Microphone permission was denied. Allow microphone access in your browser settings, or type your mood instead.",
  "service-not-allowed":
    "Your browser blocked speech recognition. You can still type your mood instead.",
  "audio-capture":
    "No microphone was found. Check your microphone, or type your mood instead.",
  "language-not-supported":
    "That language isn't available for voice input in this browser. Try another language, or type your mood instead.",
  network:
    "Voice input needs an internet connection and it seems to have dropped. Check your connection, or type your mood instead.",
  "no-speech":
    "I didn't hear anything. Tap the mic and try again, or type your mood instead.",
};

function joinText(parts: string[]): string {
  return parts
    .map((p) => p.trim())
    .filter(Boolean)
    .join(" ");
}

export interface MoodVoiceInputProps {
  /** Current mood text (the textarea value this dictation writes into). */
  value: string;
  /** Called with the full new mood text as interim/final results arrive. */
  onChange: (next: string) => void;
  /** Disable starting dictation (e.g. while a journey is generating). */
  disabled?: boolean;
}

export function MoodVoiceInput({ value, onChange, disabled = false }: MoodVoiceInputProps) {
  const support = useSyncExternalStore(subscribeNoop, getSupportState, getServerSupportState);
  const [language, setLanguage] = useState<MoodVoiceLanguage>("te-IN");
  const [status, setStatus] = useState<VoiceStatus>("idle");
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const valueRef = useRef(value);
  const onChangeRef = useRef(onChange);
  const languageRef = useRef(language);

  const recognitionRef = useRef<SpeechRecognitionLike | null>(null);
  /** True while the user intends to keep dictating (survives browser auto-ends). */
  const shouldListenRef = useRef(false);
  /** Text that was already in the box when dictation started. */
  const baseRef = useRef("");
  /** Final transcript folded in from recognition instances that already ended. */
  const committedRef = useRef("");
  /** Final transcript from the current recognition instance. */
  const instanceFinalRef = useRef("");
  /** Last text we wrote into the box, to detect manual edits mid-dictation. */
  const lastEmittedRef = useRef<string | null>(null);
  const lastSpokenRef = useRef("");
  const emptyRestartsRef = useRef(0);
  const gotResultRef = useRef(false);
  const sessionTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  /** Self-reference so a recognition instance's onend can restart recognition. */
  const beginRecognitionRef = useRef<(lang: MoodVoiceLanguage) => void>(() => {});

  const clearSessionTimer = useCallback(() => {
    if (sessionTimerRef.current) {
      clearTimeout(sessionTimerRef.current);
      sessionTimerRef.current = null;
    }
  }, []);

  const emitTranscript = useCallback((interim: string) => {
    const spoken = joinText([committedRef.current, instanceFinalRef.current, interim]);
    // If the user edited the box by hand since our last write, keep their
    // edit: adopt the edited text as the new base (stripping the spoken
    // suffix we appended when it is still intact) instead of overwriting it.
    if (lastEmittedRef.current !== null && valueRef.current !== lastEmittedRef.current) {
      let edited = valueRef.current;
      if (lastSpokenRef.current && edited.endsWith(lastSpokenRef.current)) {
        edited = edited.slice(0, -lastSpokenRef.current.length).trimEnd();
      }
      baseRef.current = edited;
    }
    const next = joinText([baseRef.current, spoken]);
    lastEmittedRef.current = next;
    lastSpokenRef.current = spoken;
    valueRef.current = next;
    onChangeRef.current(next);
  }, []);

  /** Stop the recognition hardware only (no state) — safe inside effects. */
  const stopRecognitionHardware = useCallback(() => {
    shouldListenRef.current = false;
    clearSessionTimer();
    const rec = recognitionRef.current;
    recognitionRef.current = null;
    if (rec) {
      try {
        rec.stop();
      } catch {
        /* already stopped */
      }
    }
  }, [clearSessionTimer]);

  const finishSession = useCallback(
    (nextStatus: VoiceStatus, message: string | null, isError: boolean) => {
      stopRecognitionHardware();
      setStatus(nextStatus);
      if (isError) {
        setErrorMessage(message);
        setNotice(null);
      } else {
        setErrorMessage(null);
        setNotice(message);
      }
    },
    [stopRecognitionHardware],
  );

  const beginRecognition = useCallback(
    (lang: MoodVoiceLanguage) => {
      const Ctor = getSpeechRecognitionConstructor();
      if (!Ctor) {
        finishSession("error", ERROR_MESSAGES["service-not-allowed"], true);
        return;
      }
      const rec = new Ctor();
      rec.lang = lang;
      rec.continuous = true;
      rec.interimResults = true;
      rec.maxAlternatives = 1;
      gotResultRef.current = false;
      instanceFinalRef.current = "";

      rec.onstart = () => {
        if (recognitionRef.current !== rec) return;
        setStatus("listening");
        setErrorMessage(null);
      };

      rec.onresult = (event) => {
        if (recognitionRef.current !== rec) return;
        gotResultRef.current = true;
        emptyRestartsRef.current = 0;
        let finalText = "";
        let interimText = "";
        for (let i = 0; i < event.results.length; i++) {
          const result = event.results[i];
          const transcript = result[0]?.transcript ?? "";
          if (result.isFinal) finalText += transcript;
          else interimText += transcript;
        }
        instanceFinalRef.current = finalText;
        emitTranscript(interimText);
      };

      rec.onerror = (event) => {
        if (recognitionRef.current !== rec) return;
        const code = event.error;
        // Silence / browser-initiated aborts are not fatal: onend restarts
        // recognition (capped) so a thinking pause doesn't kill dictation.
        if (code === "no-speech" || code === "aborted") return;
        finishSession(
          "error",
          ERROR_MESSAGES[code] ??
            "Voice input hit a problem. Try again, or type your mood instead.",
          true,
        );
      };

      rec.onend = () => {
        if (recognitionRef.current !== rec) return;
        recognitionRef.current = null;
        // Fold this instance's final text in before any restart so the
        // transcript is never lost or duplicated across instances.
        committedRef.current = joinText([committedRef.current, instanceFinalRef.current]);
        instanceFinalRef.current = "";
        if (!shouldListenRef.current) return;
        if (!gotResultRef.current) emptyRestartsRef.current += 1;
        if (emptyRestartsRef.current > MAX_EMPTY_RESTARTS) {
          finishSession("idle", ERROR_MESSAGES["no-speech"], false);
          return;
        }
        beginRecognitionRef.current(languageRef.current);
      };

      recognitionRef.current = rec;
      try {
        rec.start();
      } catch {
        recognitionRef.current = null;
        finishSession(
          "error",
          "Voice input couldn't start. Try again, or type your mood instead.",
          true,
        );
      }
    },
    [emitTranscript, finishSession],
  );
  // Keep the refs recognition callbacks read in sync with the latest render.
  useEffect(() => {
    valueRef.current = value;
    onChangeRef.current = onChange;
    languageRef.current = language;
    beginRecognitionRef.current = beginRecognition;
  }, [value, onChange, language, beginRecognition]);

  const startListening = useCallback(() => {
    if (support !== "supported" || disabled) return;
    baseRef.current = valueRef.current;
    committedRef.current = "";
    instanceFinalRef.current = "";
    lastEmittedRef.current = valueRef.current;
    lastSpokenRef.current = "";
    emptyRestartsRef.current = 0;
    shouldListenRef.current = true;
    setErrorMessage(null);
    setNotice(null);
    setStatus("listening");
    clearSessionTimer();
    sessionTimerRef.current = setTimeout(() => {
      finishSession(
        "idle",
        "Stopped listening after 3 minutes. Your words are in the box — edit them, or tap the mic to add more.",
        false,
      );
    }, MAX_SESSION_MS);
    beginRecognition(languageRef.current);
  }, [beginRecognition, clearSessionTimer, disabled, finishSession, support]);

  const stopListening = useCallback(() => {
    // Keep whatever interim text is already in the box; just stop listening.
    finishSession("idle", "Stopped. Your words are in the box — edit them before generating.", false);
  }, [finishSession]);

  const handleLanguageChange = (next: MoodVoiceLanguage) => {
    setLanguage(next);
    languageRef.current = next;
    if (status !== "listening") return;
    // Restart recognition in the new language, keeping the text so far
    // (including any interim words already shown) as the new base.
    const old = recognitionRef.current;
    recognitionRef.current = null;
    if (old) {
      try {
        old.abort();
      } catch {
        /* already stopped */
      }
    }
    baseRef.current = valueRef.current;
    committedRef.current = "";
    instanceFinalRef.current = "";
    lastEmittedRef.current = valueRef.current;
    lastSpokenRef.current = "";
    emptyRestartsRef.current = 0;
    shouldListenRef.current = true;
    beginRecognition(next);
  };

  // If the page disables input (e.g. generation started), end the session:
  // status is adjusted during render (React's recommended pattern for
  // prop-driven state), the hardware stop happens in the effect below.
  const [prevDisabled, setPrevDisabled] = useState(disabled);
  if (disabled !== prevDisabled) {
    setPrevDisabled(disabled);
    if (disabled && status === "listening") {
      setStatus("idle");
      setNotice("Stopped. Your words are in the box — edit them before generating.");
    }
  }
  useEffect(() => {
    if (disabled && shouldListenRef.current) stopRecognitionHardware();
  }, [disabled, stopRecognitionHardware]);

  useEffect(() => {
    return () => {
      shouldListenRef.current = false;
      clearSessionTimer();
      const rec = recognitionRef.current;
      recognitionRef.current = null;
      if (rec) {
        try {
          rec.abort();
        } catch {
          /* already stopped */
        }
      }
    };
  }, [clearSessionTimer]);

  const isListening = status === "listening";
  const micUnavailable = support === "unsupported" || support === "insecure";

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center gap-2">
        <label htmlFor="mood-voice-language" className="sr-only">
          Voice input language
        </label>
        <select
          id="mood-voice-language"
          data-testid="mood-voice-language"
          value={language}
          onChange={(e) => handleLanguageChange(e.target.value as MoodVoiceLanguage)}
          disabled={micUnavailable || support === "checking" || disabled}
          className="h-10 min-w-0 flex-1 basis-40 rounded-[var(--radius-md)] border border-[var(--mopo-border)] bg-[var(--mopo-input-bg)] px-3 text-sm text-[var(--mopo-text-primary)] focus:outline-none focus:ring-2 focus:ring-[var(--mopo-primary)] disabled:opacity-50"
        >
          {MOOD_VOICE_LANGUAGES.map((lang) => (
            <option key={lang.code} value={lang.code}>
              {lang.label}
            </option>
          ))}
        </select>

        <Button
          type="button"
          data-testid="mood-voice-mic"
          aria-pressed={isListening}
          aria-label={isListening ? "Stop voice input" : "Start voice input"}
          disabled={micUnavailable || support === "checking" || disabled}
          onClick={isListening ? stopListening : startListening}
          variant={isListening ? "destructive" : "outline"}
          className={cn(
            "shrink-0",
            !isListening &&
              "border-[var(--mopo-border)] text-[var(--mopo-text-secondary)] hover:text-white hover:border-[var(--mopo-primary)] hover:bg-[var(--mopo-primary)]/5",
          )}
        >
          {micUnavailable ? (
            <MicOff className="h-4 w-4" aria-hidden="true" />
          ) : isListening ? (
            <Square className="h-4 w-4" aria-hidden="true" />
          ) : (
            <Mic className="h-4 w-4" aria-hidden="true" />
          )}
          {isListening ? "Stop" : "Speak"}
        </Button>
      </div>

      {/* Live status for sighted + screen-reader users. */}
      <div aria-live="polite" role="status" className="min-h-5 text-sm">
        {isListening && (
          <span className="inline-flex items-center gap-2 text-[var(--mopo-text-secondary)]">
            <span
              aria-hidden="true"
              className="h-2 w-2 shrink-0 rounded-full bg-red-500 motion-safe:animate-pulse"
            />
            Listening… speak now. Your words appear in the box above — you can edit them anytime.
          </span>
        )}
        {!isListening && notice && (
          <span className="text-[var(--mopo-text-secondary)]">{notice}</span>
        )}
        {support === "unsupported" && (
          <span className="text-[var(--mopo-text-secondary)]">
            Voice input isn&apos;t supported in this browser — you can still type your mood above.
            (It works in Chrome and Safari.)
          </span>
        )}
        {support === "insecure" && (
          <span className="text-[var(--mopo-text-secondary)]">
            Voice input needs a secure (HTTPS) connection — you can still type your mood above.
          </span>
        )}
      </div>

      {errorMessage && (
        <p
          role="alert"
          className="rounded-[var(--radius-md)] border border-red-500/30 bg-red-500/5 px-3 py-2 text-sm text-red-300"
        >
          {errorMessage}
        </p>
      )}

      <p className="text-xs leading-relaxed text-[var(--mopo-muted)]">
        Pick the language you&apos;ll mostly speak — mixing in some English is okay, but a few
        words may come out wrong, so check the text before generating. Your browser&apos;s speech
        service processes the audio to make the transcript; MOPO stores no audio.
      </p>
    </div>
  );
}
