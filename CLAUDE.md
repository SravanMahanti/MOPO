# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run Commands

All commands run from `mopo-creator-kit-mvp/`:

```bash
# Start PostgreSQL (required before running app)
docker-compose up -d

# Run the application
mvn spring-boot:run

# Build (skip tests)
mvn clean package -DskipTests

# Run all tests
mvn test

# Run a specific test class
mvn test -Dtest=ClassName

# Run a specific test method
mvn test -Dtest=ClassName#methodName
```

App runs on **http://localhost:8081**

## Architecture Overview

MOPO is a Spring Boot 3.2 / Java 17 web application with a **dual-portal architecture**:
- **B2B portal** (`/b2b/**`) — for film studios: analytics, supercut creation, piracy detection, valuation
- **B2C portal** (`/b2c/**`) — for fans: movie discovery, social features, watchlists, reviews

### Tech Stack
- **Backend:** Spring Boot 3.2, Spring MVC, Spring Data JPA, Spring Security
- **Frontend:** Thymeleaf templates + Bootstrap 4 (server-side rendering, no SPA)
- **Database:** PostgreSQL 16 (production), H2 (tests)
- **Migrations:** Flyway — migrations in `src/main/resources/db/migration/`, Hibernate in `validate` mode
- **AI/External APIs:** Claude (Anthropic), OpenAI Whisper, SerpAPI, Twitter/X, Instagram, TMDB, OMDB

### Security & Auth
- Form-based login; roles: `ROLE_B2B_USER`, `ROLE_B2C_USER`
- Post-login redirect: B2B → `/b2b/dashboard`, B2C → `/b2c/dashboard`
- Public: `/`, `/css/**`, `/img/**`, `/js/**`, `/login/**`, `/register/**`
- `SecurityConfig.java` owns all authorization rules

### Database
- Connection: `jdbc:postgresql://localhost:5432/mopo` (user: `mopo`, password: `mopo`)
- Schema owned by Flyway (4 migration files: V1–V4)
- Demo data seeded on startup via `CommandLineRunner` in `MopoCreatorKitMvpApplication.java`

### Key Service Relationships
- `AiPiracyAnalysisService` / `PiracyDetectionService` — piracy detection pipeline using SerpAPI + Claude
- `SmartSupercutService` / `SceneDetectionService` / `WhisperService` — AI-powered video supercut creation
- `AiValuationService` / `ValuationService` / `DealGraderService` — film valuation and deal scoring
- `MovieTalkService` / `SocialSentimentService` / `TwitterService` — social buzz and sentiment analysis
- `FanSocialService` — fan social graph (follows, favorites, watchlists, comments)
- `ClaudeService` — shared Anthropic API client used by AI services

### External API Configuration
All external API keys are injected via environment variables (see `application.properties`):
- `CLAUDE_API_KEY` — Anthropic Claude (model: `claude-sonnet-4-20250514`)
- `OPENAI_API_KEY` — Whisper transcription
- `SERPAPI_KEY` — Piracy detection web search
- `TWITTER_BEARER_TOKEN` — Sentiment analysis
- `INSTAGRAM_CLIENT_ID` / `INSTAGRAM_CLIENT_SECRET` / `INSTAGRAM_REDIRECT_URI`
- `TMDB_API_KEY` / `OMDB_API_KEY`

### Testing
- Tests use H2 in-memory DB configured in `src/test/resources/application-test.properties`
- Mix of unit tests (mocked services) and integration tests (Spring context)
