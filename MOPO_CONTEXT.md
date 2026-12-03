# MOPO — Project Context (Auto-generated)

> **Phase 2 scope freeze (2026-11-30): the B2C fan portal and the Flutter app are
> frozen — no new features, compile-only. All product effort goes to B2B
> (supercuts + piracy). Do not add B2C/mobile features in Phase 2.**

## What It Is
MOPO is a dual-portal movie promotion and analytics platform:
- **B2B Portal** — for film studios: AI supercut creation, piracy detection, deal valuation, marketing brief generation, campaign management, box office analytics, revenue waterfall projections
- **B2C Portal** — for movie fans: campaign participation, movie discovery, watchlists, reviews, fan theories, social features, gamification/leaderboards

Core value: AI-driven film marketing and monetization intelligence, combining Google Gemini + Anthropic Claude LLMs with real-time external data.

## Tech Stack

### Backend
- Spring Boot 3.2, Java 17
- Spring Data JPA + Hibernate (`validate` mode — no accidental DDL)
- PostgreSQL 16 (prod), H2 (tests)
- Flyway migrations V1–V35 (V35: PiracyWatch v1 tables, Phase 2 piracy monitoring)
- Dual Spring Security: form login (Thymeleaf) + stateless JWT for `/api/**`
- Maven 3, SpringDoc OpenAPI / Swagger UI

### Frontend
- Next.js 16.1.6 (TypeScript) in `/mopo-web`
- Tailwind CSS 4 + PostCSS
- Radix UI headless primitives
- Zustand (auth state) + TanStack React Query v5
- Framer Motion, Recharts
- Legacy Thymeleaf remains only for login/register/landing, the Instagram
  OAuth status page, and the frozen B2C pages — all B2B Thymeleaf pages
  were deleted in Phase 2, WS3 (Dec 1, 2026); B2B now lives in Next.js

### External Integrations
- **AI**: Google Gemini `gemini-2.0-flash` (primary), Claude `claude-sonnet-4-20250514` (fallback), heuristics (final fallback)
- **Audio/Video**: OpenAI Whisper (transcription), FFmpeg (scene detection, supercut assembly)
- **Piracy**: SerpAPI (Google search); PiracyWatch v1 (Dec 1, 2026) — per-film
  monitoring at `/api/v1/piracy-watch` + Next.js page `/b2b/piracy-protection/watch`:
  register a film (title + alternate titles + identifiers), web re-check via
  SerpAPI with leak keywords, findings with heuristic confidence + review
  workflow (NEW/CONFIRMED/FALSE_POSITIVE/REMOVED), one alert per high-confidence
  finding (EMAIL_STUB — no mail provider yet), manual leak reports, public
  t.me channels stored as sources but NOT read (no Telegram credential exists)
- **Social**: Twitter/X API v2, Instagram Graph API (OAuth + Reel publishing)
- **Movie Data**: TMDB (bulk import 2 AM, delta sync 6 AM), OMDB (fallback)
- **Payments**: Stripe (4-tier subscriptions + webhooks)

## Project Structure
```
/MOPO/                            # Monorepo (github.com/SravanMahanti/MOPO)
├── mopo-creator-kit-mvp/         # Spring Boot backend (PRIMARY)
├── mopo-web/                     # Next.js frontend (desktop)
├── mopo-mobile/                  # Expo/RN scaffold (NOT the real mobile app — see below)
├── shared/                       # Shared utilities / OpenAPI generation
├── scripts/                      # Deployment/build scripts
└── package.json                  # Root monorepo config

/mopo-mobile/                     # SEPARATE REPO (github.com/SravanMahanti/mopo-mobile)
├── lib/                          # Flutter/Dart — THE REAL MOBILE APP
│   ├── core/                     # auth, network (api_client), router, theme
│   ├── features/auth/            # login_screen, register_screen
│   ├── features/b2b/             # 17 screens (dashboard, supercuts, valuation, piracy, etc.)
│   ├── features/b2c/             # 10 screens (feed, discover, community, favorites, etc.)
│   ├── models/                   # user, movie, campaign, supercut, valuation, analytics
│   ├── shared/widgets/           # mopo_card, mopo_button, loading_view, error_view
│   └── main.dart
├── ios/                          # iOS runner (Swift)
├── macos/                        # macOS runner
├── android/                      # Android runner
├── web/                          # Web runner
└── pubspec.lock                  # Dart dependencies
```

> **IMPORTANT:** The `mopo-mobile/` inside the MOPO monorepo is an abandoned Expo/React Native scaffold (mostly empty dirs). The **real mobile app** is the separate Flutter project at `/Users/sravanmahanti/IdeaProjects/mopo-mobile/` (repo: `github.com/SravanMahanti/mopo-mobile`). All mobile work goes there.

### Backend Package Layout (`com.mopo/`)
- `controller/` — 20 web controllers + `api/v1/` with 25 REST controllers
- `entity/` — 54 JPA entities
- `repository/` — 47 Spring Data repositories
- `service/` — 40+ business logic services
- `config/` — SecurityConfig, JwtAuthenticationFilter, InstagramConfig, WebConfig
- `security/` — JwtTokenProvider
- `dto/api/` — ApiResponse, PagedResponse, UserDto, MovieDto, etc.
- `db/migration/` — V1–V17 Flyway SQL migrations

### Frontend Layout (`mopo-web/src/`)
- `app/auth/` — login, register
- `app/b2b/` — studio portal (dashboard, campaigns, supercuts, analytics, valuation, billing)
- `app/b2c/` — fan portal (dashboard, discover, movies, community, watchlist, leaderboard, rewards)
- `components/ui/` — 20+ Radix-based UI primitives
- `lib/api.ts` — ApiClient fetch wrapper
- `lib/types.ts` — TypeScript interfaces
- `stores/auth-store.ts` — Zustand JWT/user state

## Key Features Built

### B2B Studio Portal
| Feature | Status |
|---|---|
| Supercut Creation | ✅ Upload → FFmpeg scenes → Whisper → AI clips → Instagram publish |
| Piracy Detection | ✅ SerpAPI search → AI classification → risk scoring → batch export |
| Deal Valuation | ✅ SVOD/AVOD/FAST models → AI analysis → counter-offer → deal grading |
| Revenue Waterfall | ✅ Multi-platform projections with territory breakdown |
| Marketing Brief | ✅ AI-generated strategy (audience, channels, budget, KPIs, 12-week timeline) |
| Campaign Engine | ✅ Sweepstakes/contests/polls → winner selection → participation tracking |
| Analytics | ✅ Box office, social sentiment, promotion metrics |
| Billing | ✅ Stripe: FREE / STARTER $99 / PRO $299 / ENTERPRISE |
| Movie Data | ✅ TMDB bulk import (2 AM) + delta sync (6 AM) |

### B2C Fan Portal
| Feature | Status |
|---|---|
| Campaign Participation | ✅ Browse → enter → vote |
| Movie Discovery | ✅ Search/filter by genre, language, rating |
| Social Features | ✅ Reviews, comments, fan theories (spoiler-protected), discussions, follows |
| Gamification | ✅ Points → fan levels → badges → leaderboard → rewards |
| Watchlist/Favorites | ✅ Personal movie tracking |
| Notifications | ✅ In-app activity notifications |
| Recommendations | ✅ Genre + rating based |
| **AI Mood Journey** | ✅ Describe mood → AI curates 3-5 film journey with emotional arc (hero B2C feature) |
| **AI Spoiler Shield** | ✅ Paste text → spoiler score 0-100 gauge + AI-generated personalized spoiler-free reviews |
| **AI Scene Vibes** | ✅ React to scenes in real-time → emotion heatmap + AI Director Alignment Score |

## Known Gaps / Active Work Areas
- **Thymeleaf → Next.js migration (B2B) done Dec 1, 2026 (Phase 2, WS3)** — all B2B Thymeleaf controllers/templates deleted; B2B pages are Next.js + `/api/v1/**` JSON. Remaining Thymeleaf: login/register/landing, Instagram OAuth status page, frozen B2C pages. Form-login B2B redirect and Instagram OAuth redirects now point at the Next.js app (`mopo.web.frontend-url`, default https://app.mopo.com).
- **Flutter mobile app exists** at separate repo (`github.com/SravanMahanti/mopo-mobile`) — 49 Dart files, 27 screens, fully scaffolded with API client, auth, routing, theme. Needs sync with latest desktop UI changes.
- **FFmpeg** must be installed server-side (no bundled binary)
- **Instagram publishing** requires Meta Business app approval (dev-only OAuth currently)
- **Admin UI** — `MOPO_ADMIN_EMAIL` env var exists but admin functionality not fully surfaced
- **TODO** in `MovieDataPipelineService` (TMDB delta sync logic)

## Architecture Decisions
- **Dual SecurityFilterChain**: Stateless JWT for `/api/**`, form session for Thymeleaf routes
- **3-Tier AI Model System**: CHEAP (gemini-2.0-flash) → MEDIUM (gemini-2.0-flash) → EXPENSIVE (claude-sonnet-4-20250514), all configurable via `MOPO_AI_TIER_*` env vars. Every AI feature has a keyword/DB-based heuristic fallback when no AI tokens are configured. Managed by `AiProviderService` + `AiTierConfig`.
- **AI Fallback Chain**: Tier-based (expensive→medium→cheap) → heuristics (all AI features degrade gracefully)
- **Flyway-owned schema**: Hibernate in `validate` mode — migrations are source of truth
- **Standard API contract**: All REST responses wrapped in `ApiResponse<T>` with `success/data/error/timestamp`
- **Multi-tenant isolation**: `owner_id` on promotions/campaigns + `UserSubscription` tier gating
- **Demo seeding**: `CommandLineRunner` seeds demo users/movies on startup (env: `MOPO_DEMO_SEED_DATA=true`)

## Scale
65 entities · 58 repositories · 56 services · 25 REST controllers · 26 migrations · 35+ Next.js pages · 31 Flutter screens · 40+ test classes

## Build & Run

### Backend
```bash
cd mopo-creator-kit-mvp
docker-compose up -d        # Start PostgreSQL 16
mvn spring-boot:run         # http://localhost:8081
mvn test                    # Uses H2, no DB needed
```

### Frontend
```bash
cd mopo-web
npm install
npm run dev                 # http://localhost:3000
```

### Required Environment Variables
```
GEMINI_API_KEY, GEMINI_MODEL
CLAUDE_API_KEY, CLAUDE_MODEL
MOPO_AI_TIER_CHEAP_PROVIDER, MOPO_AI_TIER_CHEAP_MODEL    # default: gemini / gemini-2.0-flash
MOPO_AI_TIER_MEDIUM_PROVIDER, MOPO_AI_TIER_MEDIUM_MODEL   # default: gemini / gemini-2.0-flash
MOPO_AI_TIER_EXPENSIVE_PROVIDER, MOPO_AI_TIER_EXPENSIVE_MODEL  # default: claude / claude-sonnet-4-20250514
OPENAI_API_KEY
SERPAPI_API_KEY
TWITTER_BEARER_TOKEN
INSTAGRAM_CLIENT_ID, INSTAGRAM_CLIENT_SECRET, INSTAGRAM_REDIRECT_URI
TMDB_API_KEY, OMDB_API_KEY
STRIPE_API_KEY, STRIPE_WEBHOOK_SECRET
JWT_SECRET, JWT_EXPIRATION_MS
DATABASE_URL, DATABASE_USERNAME, DATABASE_PASSWORD
MOPO_DEMO_SEED_DATA=true    # optional
```

## Development Strategy & Goals

### Project Roles (Confirmed)
| Project | Repo | Role | Tech |
|---|---|---|---|
| **mopo-creator-kit-mvp** | MOPO monorepo | Spring Boot **backend** — REST API (`/api/v1/**`) + Thymeleaf only for auth/Instagram-status/B2C (B2B Thymeleaf deleted Dec 1, 2026) | Java 17 / Spring Boot 3.2 / Port 8081 |
| **mopo-web** | MOPO monorepo | **Desktop frontend** — primary modern UI, consumes backend REST API via JWT | Next.js 16 / React 19 / Port 3000 |
| **mopo-mobile** | **Separate repo** (`github.com/SravanMahanti/mopo-mobile`) | **Mobile app** — fully built Flutter app (49 files, 27 screens), consumes same REST API | Flutter / Dart |
| ~~mopo-mobile (monorepo)~~ | MOPO monorepo | ~~Abandoned Expo/RN scaffold~~ — **DO NOT USE** | — |

### Active Goals
1. ✅ **Consolidate AI Features** — B2B: "AI Studio" sidebar group (9 tools). B2C: "AI Features" navbar dropdown (3 tools). Done across web + mobile.
2. ✅ **Fix Duplicate Tabs & Dashboard Redundancy** — Replaced Quick Actions with AI Studio grid. Analytics trimmed.
3. 🔄 **Modern UI Redesign** — B2B sidebar, dashboard, and AI pages redesigned. B2C AI pages created. More pages to modernize.
4. ✅ **Desktop → Mobile Parity** — All B2B + B2C changes mirrored to Flutter mobile app.
5. ✅ **Patent-Worthy B2B AI Feature** — AI Rights Clearance Engine (chain of title, territorial rights, music licensing, talent contracts). **CONFIDENTIAL.**
6. ✅ **Patent-Worthy B2C AI Features** — AI Mood Journey (hero), AI Spoiler Shield, AI Scene Vibes. All unique, patentable. **CONFIDENTIAL.**
7. ✅ **Unified AI Tier System** — 3-tier (CHEAP/MEDIUM/EXPENSIVE) with heuristic fallback. All AI features use `AiProviderService`.

### Architecture Rules
- Desktop UI work happens in **mopo-web** (Next.js) inside the MOPO monorepo
- Mobile UI work happens in **mopo-mobile** (Flutter) at `/Users/sravanmahanti/IdeaProjects/mopo-mobile/`
- Backend API endpoints added in **mopo-creator-kit-mvp** as needed
- Both frontends consume the same REST API (`/api/v1/**`) via JWT
- Thymeleaf templates are legacy — no new work there; B2B Thymeleaf was deleted in Phase 2, WS3
- The Expo/RN `mopo-mobile/` inside the MOPO monorepo is abandoned — ignore it

---
*Generated by Claude — update this file as major features are added or architecture changes.*
