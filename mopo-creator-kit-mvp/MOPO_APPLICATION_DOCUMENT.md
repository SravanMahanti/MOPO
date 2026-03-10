# MOPO Creator Kit MVP — Complete Application Document

**Version:** 1.0  
**Date:** March 9, 2026  
**Stack:** Java 17+ · Spring Boot · Spring Security · H2 (In-Memory DB) · Thymeleaf · Maven  
**Port:** `http://localhost:8081`

---

## Table of Contents

1. [Application Overview](#1-application-overview)
2. [Architecture Summary](#2-architecture-summary)
3. [Authentication & Authorization](#3-authentication--authorization)
4. [Demo Login Credentials](#4-demo-login-credentials)
5. [B2B (Studio) Dashboard — Features](#5-b2b-studio-dashboard--features)
6. [B2C (Fan) Dashboard — Features](#6-b2c-fan-dashboard--features)
7. [Public / Unauthenticated Endpoints](#7-public--unauthenticated-endpoints)
8. [REST API Endpoints (JSON)](#8-rest-api-endpoints-json)
9. [Data Model (Entity Relationship)](#9-data-model-entity-relationship)
10. [Services Layer Summary](#10-services-layer-summary)
11. [Seed / Demo Data](#11-seed--demo-data)
12. [Third-Party Integrations](#12-third-party-integrations)
13. [Configuration Reference](#13-configuration-reference)
14. [Complete Endpoint Reference](#14-complete-endpoint-reference)

---

## 1. Application Overview

**MOPO Creator Kit MVP** is a dual-portal movie promotion & analytics platform built for the entertainment industry. It serves two distinct user personas through a single codebase:

| Persona | Role | Purpose |
|---------|------|---------|
| **Studio / Business (B2B)** | `B2B_USER` | Create promotions, manage campaigns, generate supercuts, run box office analytics, detect piracy, monitor movie ratings, calculate film valuations, and grade distribution deals |
| **Fan / Consumer (B2C)** | `B2C_USER` | Browse movie promotions, view promotion details, and engage with movie content |

---

## 2. Architecture Summary

```
┌───────────────────────────────────────────────────────────┐
│                    MOPO Creator Kit MVP                     │
├───────────────────────────────────────────────────────────┤
│  Controllers Layer                                         │
│  ├── AuthController          (Login / Register)            │
│  ├── B2BController           (Studio Dashboard + Promos)   │
│  ├── B2CController           (Fan Dashboard + Browse)      │
│  ├── AnalyticsController     (Box Office / Piracy / Talk)  │
│  ├── SupercutController      (Video Clip Generation)       │
│  ├── InstagramAuthController (Instagram OAuth)             │
│  ├── ValuationController     (Film Valuation Engine)       │
│  ├── RoyaltyStatementController (Royalty PDF Upload)       │
│  ├── MopoController          (Campaign REST API)           │
│  └── WebController           (Campaign UI)                 │
├───────────────────────────────────────────────────────────┤
│  Services Layer                                            │
│  ├── CustomUserDetailsService (Spring Security Auth)       │
│  ├── BoxOfficeService         (Revenue Analytics)          │
│  ├── PiracyDetectionService   (Piracy Scanning + Excel)    │
│  ├── MovieTalkService         (Ratings Aggregation)        │
│  ├── SupercutService          (FFmpeg Video Processing)    │
│  ├── InstagramService         (Instagram Graph API)        │
│  ├── ValuationService         (AVOD/SVOD Valuation)        │
│  └── DealGraderService        (Deal Quality Scoring)       │
├───────────────────────────────────────────────────────────┤
│  Data Layer                                                │
│  ├── 14 JPA Repositories                                   │
│  ├── 16 Entity Classes                                     │
│  └── H2 In-Memory Database (jdbc:h2:mem:mopod)            │
├───────────────────────────────────────────────────────────┤
│  Security                                                  │
│  ├── Spring Security + BCrypt Password Encoding            │
│  ├── Role-Based Access Control (RBAC)                      │
│  └── Form-Based Login with Role-Based Redirect             │
└───────────────────────────────────────────────────────────┘
```

---

## 3. Authentication & Authorization

### Security Configuration

| Route Pattern | Access |
|---------------|--------|
| `/`, `/css/**`, `/img/**`, `/js/**`, `/login/**`, `/register/**`, `/h2-console/**` | **Public** — No authentication required |
| `/b2b/**` | **B2B Users Only** — Requires `ROLE_B2B_USER` |
| `/b2c/**` | **B2C Users Only** — Requires `ROLE_B2C_USER` |
| All other routes | **Authenticated** — Any logged-in user |

### Login Flow

1. User navigates to `/login` (or `/login/b2b` / `/login/b2c`)
2. Spring Security authenticates via email + BCrypt-hashed password
3. On success, the `AuthenticationSuccessHandler` checks the user's role:
   - `ROLE_B2B_USER` → redirected to `/b2b/dashboard`
   - `ROLE_B2C_USER` → redirected to `/b2c/dashboard`
4. Logout via `/logout` redirects to `/login?logout`

### Registration Flow

1. User navigates to `/register` (with optional `?type=b2b` or `?type=b2c`)
2. Submits: name, email, password, type, and optionally companyName (required for B2B)
3. Password is BCrypt-encoded and stored
4. User is assigned `B2B_USER` or `B2C_USER` role based on the `type` parameter

---

## 4. Demo Login Credentials

| Role | Email | Password | Company |
|------|-------|----------|---------|
| **B2B (Studio)** | `studio@mopo.com` | `studio123` | Mythri Movie Makers |
| **B2C (Fan)** | `fan@mopo.com` | `pass123` | — |

These accounts are auto-created on application startup via `CommandLineRunner`.

---

## 5. B2B (Studio) Dashboard — Features

> **Access:** Login as `studio@mopo.com` / `studio123`  
> **Base URL:** `/b2b/`

### 5.1 Studio Dashboard (`/b2b/dashboard`)
- **Welcome panel** showing logged-in user's name and company
- **Total promotions count**
- **Create new promotion** form (title, description, image URL, video URL)
- **Promotions list** with edit and delete actions
- **Template:** `b2b/dashboard.html`

### 5.2 Promotion Management
| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Create | POST | `/b2b/promotions` | Create a new movie promotion |
| Edit Page | GET | `/b2b/promotions/{id}/edit` | Load promotion edit form |
| Update | POST | `/b2b/promotions/{id}/edit` | Save promotion edits |
| Delete | POST | `/b2b/promotions/{id}/delete` | Remove a promotion |

### 5.3 Supercut Video Studio (`/b2b/supercuts`)
Create short video clips (3–90 seconds) from source videos for Instagram Reels.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| List All | GET | `/b2b/supercuts` | View all supercuts with status |
| Create Page | GET | `/b2b/supercuts/create` | Form to create a new supercut |
| Create | POST | `/b2b/supercuts` | Submit new supercut (title, video URL, start/end time, linked promotion) |
| View Detail | GET | `/b2b/supercuts/{id}` | View supercut details + publish options |
| Publish to IG | POST | `/b2b/supercuts/{id}/publish` | Publish supercut to Instagram as Reel |
| Reprocess | POST | `/b2b/supercuts/{id}/reprocess` | Re-run FFmpeg processing |
| Delete | POST | `/b2b/supercuts/{id}/delete` | Delete a supercut |

**Processing Pipeline:**
1. User provides a video URL (direct link or YouTube URL)
2. If YouTube → downloads via `yt-dlp`
3. Clips the video segment using `FFmpeg`
4. Stores processed file locally
5. Status: `PENDING` → `PROCESSING` → `READY` / `FAILED`

### 5.4 Instagram Integration (`/b2b/instagram/`)
Connect your Instagram Business account to publish supercuts directly as Reels.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Connect | GET | `/b2b/instagram/connect` | Initiate Instagram OAuth2 flow |
| Callback | GET | `/b2b/instagram/callback` | Handle Instagram OAuth callback |
| Disconnect | POST | `/b2b/instagram/disconnect` | Revoke Instagram connection |
| Status | GET | `/b2b/instagram/status` | View connection status + token expiry |

**OAuth Flow:**
1. Redirects to Instagram authorization URL
2. User grants permission
3. Callback exchanges code for short-lived token → long-lived token (60 days)
4. Token stored in `InstagramToken` entity linked to user

### 5.5 Analytics Hub (`/b2b/analytics/`)

#### 5.5.1 Unified Analytics Dashboard (`/b2b/analytics`)
- Aggregated view of all analytics modules
- Quick stats for the first movie in the database
- Box office summary, piracy stats, and movie talk overview

#### 5.5.2 Box Office Analytics (`/b2b/analytics/box-office`)
Deep-dive into ticket sales and revenue data for each movie.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Movie List | GET | `/b2b/analytics/box-office` | List all movies with analytics |
| Movie Detail | GET | `/b2b/analytics/box-office/{movieId}` | Full box office breakdown |

**Metrics Available:**
- Total tickets sold
- Total gross revenue & net revenue (55% producer share)
- Average occupancy percentage
- Number of theatres showing
- Daily sales trend (chart data: dates, tickets, revenue)
- City-wise breakdown (tickets + revenue per city)
- Top 10 theatres ranked by performance
- Days since release & average revenue per day
- Indian currency formatting (₹ Cr, ₹ L, ₹ K)

#### 5.5.3 Piracy Detection (`/b2b/analytics/piracy`)
Detect and track pirated movie content across the web.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Movie List | GET | `/b2b/analytics/piracy` | Select a movie to scan |
| Movie Detail | GET | `/b2b/analytics/piracy/{movieId}` | View all piracy reports |
| Run Scan | POST | `/b2b/analytics/piracy/{movieId}/scan` | Trigger a new piracy scan |
| Export Excel | GET | `/b2b/analytics/piracy/{movieId}/export` | Download `.xlsx` report |

**Piracy Report Data:**
- Website name, URL, page title
- Content type: `TORRENT`, `STREAMING`, `DOWNLOAD`, `CAM_PRINT`
- Risk level: `HIGH`, `MEDIUM`, `LOW`
- Detection source
- Active/Inactive status
- Statistics: totals, breakdown by content type, breakdown by risk level

**Excel Export:** Two sheets — "Piracy Report" (detailed rows) + "Summary" (aggregate stats)

#### 5.5.4 Movie Talk / Ratings (`/b2b/analytics/movie-talk`)
Aggregate movie ratings from multiple platforms.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Movie List | GET | `/b2b/analytics/movie-talk` | Select a movie |
| Movie Detail | GET | `/b2b/analytics/movie-talk/{movieId}` | View all ratings |
| Refresh | POST | `/b2b/analytics/movie-talk/{movieId}/refresh` | Re-fetch ratings (simulated) |

**Rating Sources Tracked:**
| Source | Rating Scale | Data Points |
|--------|-------------|-------------|
| IMDb | X.X/10 | Rating, total ratings, total reviews, summary |
| Rotten Tomatoes | XX% | Tomatometer, critic count, reviews |
| BookMyShow | X.X/10 | User rating, review count |
| Google Users | X.X/5 | User rating, total ratings |
| Twitter/X | N/A | Social mentions, sentiment %, trending status, trending rank |
| Letterboxd | X.X/5 | Rating, review count, film community sentiment |

**Aggregated Metrics:**
- Average rating across all sources
- Overall sentiment: POSITIVE / MIXED / NEGATIVE
- Total social mentions
- Positive sentiment percentage

### 5.6 Film Valuation Engine (`/b2b/valuation/`)

#### 5.6.1 Valuation Dashboard (`/b2b/valuation`)
Interactive tool to calculate how much a film is worth across streaming platforms.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Dashboard | GET | `/b2b/valuation` | Valuation tool UI |
| Calculate | POST | `/b2b/valuation/calculate` | Calculate valuations (AJAX, returns JSON) |
| Get Results | GET | `/b2b/valuation/results?movieId=X` | Retrieve saved valuations (AJAX) |

**Platforms Evaluated:**

| Platform | Type | Territory | Calculation Method |
|----------|------|-----------|-------------------|
| Tubi | AVOD | US | CPM × Views ÷ 1000 × Revenue Share × Ad Load |
| Pluto TV | AVOD | US | CPM × Views ÷ 1000 × Revenue Share × Ad Load |
| The Roku Channel | AVOD | US | CPM × Views ÷ 1000 × Revenue Share × Ad Load |
| Amazon Prime | SVOD | DE | Flat Fee × Runtime Multiplier × Genre Multiplier |
| Netflix | SVOD | UK | Flat Fee × Runtime Multiplier × Genre Multiplier |
| Hulu | SVOD | US | Flat Fee × Runtime Multiplier × Genre Multiplier |

**Valuation Factors:**
- Genre (Horror/Thriller get 1.3x boost on AVOD)
- Runtime (shorter films get more estimated views)
- Platform-specific CPM rates, revenue shares, and ad load factors
- FAST Channel suitability scoring
- Confidence score per valuation
- Min/Max value range (±15–20% variance)

#### 5.6.2 Deal Grader (`/b2b/valuation/grade-deal`)
Compare a real distribution deal offer against MOPO's calculated market rates.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Grade Deal | POST | `/b2b/valuation/grade-deal` | Grade a deal offer (AJAX, returns JSON) |
| Deal History | GET | `/b2b/valuation/deals` | Get user's past deal evaluations (AJAX) |

**Deal Grades:**

| Grade | Variance vs. Market | Color | Recommendation |
|-------|-------------------|-------|----------------|
| EXCELLENT | ≥ +20% above market | 🟢 Green | Sign immediately! |
| GOOD | +5% to +20% above | 🟢 Teal | Above market rate |
| FAIR | -5% to +5% | 🟡 Yellow | Close to market rate |
| BAD | -5% to -30% | 🟠 Orange | Below market, negotiate |
| VERY_BAD | < -30% | 🔴 Red | Walk away |

#### 5.6.3 Royalty Statement Upload (`/b2b/valuation/royalty/upload`)
Upload royalty statement PDFs for processing.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Upload PDF | POST | `/b2b/valuation/royalty/upload` | Upload a royalty statement (multipart file + platform) |

> **Note:** OCR processing is not yet implemented. Currently accepts the file and returns a success acknowledgment.

### 5.7 Campaign Management (Legacy API)
Original campaign and asset generation system.

| Action | Method | URL | Description |
|--------|--------|-----|-------------|
| Create Campaign (UI) | POST | `/campaigns` | Create via form (name + client) |
| Campaign Detail (UI) | GET | `/campaigns/{id}` | View campaign with assets |
| Generate Assets (UI) | POST | `/generate/{campaignId}` | Auto-generate 4 marketing assets |

---

## 6. B2C (Fan) Dashboard — Features

> **Access:** Login as `fan@mopo.com` / `pass123`  
> **Base URL:** `/b2c/`

### 6.1 Fan Dashboard (`/b2c/dashboard`)
- **Welcome panel** with user's name
- **Browse all active promotions** (movies, contests, offers)
- Each promotion shows title, description, and image
- Click-through to detailed promotion view

### 6.2 Promotion Details (`/b2c/promotions/{id}`)
- Full promotion detail page
- Movie poster/image
- Promotion description
- Video embed (if available)

### Features Summary

| Feature | Description |
|---------|-------------|
| Browse Promotions | View all movie promotions created by studios |
| View Details | Click into any promotion for full details |
| Responsive UI | Themed fan-oriented interface |

---

## 7. Public / Unauthenticated Endpoints

| Method | URL | Description |
|--------|-----|-------------|
| GET | `/` | Landing page / Home |
| GET | `/login` | Login page (default B2C) |
| GET | `/login?type=b2b` | Login page (B2B mode) |
| GET | `/login?type=b2c` | Login page (B2C mode) |
| GET | `/login/b2b` | Login page (B2B shortcut) |
| GET | `/login/b2c` | Login page (B2C shortcut) |
| GET | `/register` | Registration page |
| GET | `/register?type=b2b` | Registration page (B2B mode) |
| GET | `/register?type=b2c` | Registration page (B2C mode) |
| GET | `/register/b2b` | Registration page (B2B shortcut) |
| GET | `/register/b2c` | Registration page (B2C shortcut) |
| POST | `/register` | Submit registration form |
| POST | `/logout` | Log out current user |
| GET | `/h2-console/**` | H2 database console |
| GET | `/css/**`, `/img/**`, `/js/**` | Static resources |

---

## 8. REST API Endpoints (JSON)

### 8.1 Campaign API

| Method | URL | Request Body | Response |
|--------|-----|-------------|----------|
| POST | `/api/campaigns` | `{ "name": "...", "client": "..." }` | Campaign object |
| GET | `/api/campaigns/{id}` | — | Campaign object with assets |
| POST | `/api/generate/{campaignId}` | — | Updated campaign (4 new assets auto-generated) |

**Asset Types Generated:**
1. Vertical Video Ad (Instagram Reels, TikTok)
2. Square Feed Ad (Facebook/Instagram In-Feed)
3. Bumper Ad 6sec clip (YouTube Pre-Roll)
4. Quote Card Image (Twitter, Instagram)

**Tier Limit:** Max 10 assets per campaign (Pro Tier).

### 8.2 Analytics API (AJAX Endpoints)

| Method | URL | Response |
|--------|-----|----------|
| GET | `/b2b/analytics/api/box-office/{movieId}` | Box office analytics map (JSON) |
| GET | `/b2b/analytics/api/piracy/{movieId}` | Piracy statistics map (JSON) |
| GET | `/b2b/analytics/api/movie-talk/{movieId}` | Movie talk summary map (JSON) |

### 8.3 Valuation API (AJAX Endpoints)

| Method | URL | Parameters | Response |
|--------|-----|-----------|----------|
| POST | `/b2b/valuation/calculate` | `movieId`, `genre`, `runtimeMinutes`, `releaseYear?`, `imdbId?` | `ValuationResponse` with results array |
| GET | `/b2b/valuation/results` | `movieId` | `ValuationResponse` with saved results |
| POST | `/b2b/valuation/grade-deal` | `filmMetadataId`, `platform`, `offerAmount`, `termYears`, `territory` | `DealGradeResponse` with grade + color |
| GET | `/b2b/valuation/deals` | — | Array of user's `DealOffer` objects |

### 8.4 Royalty Upload API

| Method | URL | Parameters | Response |
|--------|-----|-----------|----------|
| POST | `/b2b/valuation/royalty/upload` | `file` (multipart), `platform` | `UploadResponse` |

---

## 9. Data Model (Entity Relationship)

### Core Entities

```
┌──────────┐     ┌─────────────┐     ┌───────────┐
│   User   │     │  Promotion  │     │  Campaign  │
├──────────┤     ├─────────────┤     ├───────────┤
│ id       │     │ id          │     │ id        │
│ name     │     │ title       │     │ name      │
│ email    │     │ description │     │ client    │
│ password │     │ imageUrl    │     │ imageUrl  │
│ role     │     │ videoUrl    │     └─────┬─────┘
│ company  │     └──────┬──────┘           │
└──────────┘            │            ┌─────┴─────┐
                        │            │   Asset    │
                  ┌─────┴──────┐     ├───────────┤
                  │  Supercut   │     │ id        │
                  ├────────────┤     │ format    │
                  │ id          │     │ platform  │
                  │ title       │     │ imageUrl  │
                  │ sourceVideo │     │ campaignId│
                  │ processed   │     └───────────┘
                  │ start/end   │
                  │ status      │
                  │ instagramId │
                  │ promotionId │
                  └────────────┘
```

### Analytics Entities

```
┌──────────┐     ┌────────────┐     ┌─────────────┐
│  Movie   │──┬──│TicketSales │     │   Theatre   │
├──────────┤  │  ├────────────┤     ├─────────────┤
│ id       │  │  │ movieId    │──── │ id          │
│ title    │  │  │ theatreId  │     │ name        │
│ genre    │  │  │ salesDate  │     │ city/state  │
│ director │  │  │ tickets*   │     │ screens     │
│ cast     │  │  │ revenue*   │     │ seats       │
│ release  │  │  │ occupancy  │     └─────────────┘
│ budget   │  │  └────────────┘
│ runtime  │  │
└──────────┘  ├──┌──────────────┐
              │  │ MovieRating  │
              │  ├──────────────┤
              │  │ source       │   (IMDb, RT, BMS, Google, Twitter, Letterboxd)
              │  │ rating       │
              │  │ totalRatings │
              │  │ sentiment    │
              │  │ socialData   │
              │  └──────────────┘
              │
              └──┌───────────────┐
                 │ PiracyReport  │
                 ├───────────────┤
                 │ websiteUrl    │
                 │ contentType   │   (TORRENT, STREAMING, DOWNLOAD, CAM_PRINT)
                 │ riskLevel     │   (HIGH, MEDIUM, LOW)
                 │ isActive      │
                 │ detectedAt    │
                 └───────────────┘
```

### Valuation Entities

```
┌──────────┐     ┌───────────────┐     ┌─────────────────┐
│  Movie   │────│ FilmMetadata  │────│ ValuationResult │
└──────────┘     ├───────────────┤     ├─────────────────┤
                 │ imdbId        │     │ platform        │
                 │ castSocial    │     │ valuationType   │  (AVOD, SVOD)
                 │ visualTone    │     │ min/maxValue    │
                 │ letterboxd    │     │ territory       │
                 │ genreHeat     │     │ confidence      │
                 └───────────────┘     │ estimatedViews  │
                                       │ fastChannel     │
                 ┌──────────┐          └─────────────────┘
                 │DealOffer │
                 ├──────────┤     ┌──────────────┐     ┌──────────────────┐
                 │ userId   │     │ PlatformRate │     │ RoyaltyStatement │
                 │ filmId   │     ├──────────────┤     ├──────────────────┤
                 │ platform │     │ platform     │     │ userId           │
                 │ offer    │     │ territory    │     │ platform         │
                 │ grade    │     │ genre        │     │ revenue          │
                 │ variance │     │ rateType     │     │ views            │
                 └──────────┘     │ rateValue    │     │ cpm              │
                                  └──────────────┘     │ ocrText          │
                                                       └──────────────────┘
```

### Other Entities

```
┌────────────────┐
│ InstagramToken │
├────────────────┤
│ accessToken    │
│ instagramUserId│
│ username       │
│ userId (FK)    │
│ expiresAt      │
└────────────────┘
```

### Full Entity Count: 16
`User`, `Promotion`, `Supercut`, `Movie`, `Theatre`, `TicketSales`, `MovieRating`, `PiracyReport`, `FilmMetadata`, `ValuationResult`, `PlatformRate`, `DealOffer`, `RoyaltyStatement`, `InstagramToken`, `Campaign`, `Asset`

---

## 10. Services Layer Summary

| Service | Responsibility |
|---------|---------------|
| `CustomUserDetailsService` | Loads user by email for Spring Security authentication |
| `BoxOfficeService` | Movie CRUD, theatre management, ticket sales recording, comprehensive analytics calculations (daily trends, city breakdown, top theatres, Indian currency formatting) |
| `PiracyDetectionService` | Simulated web scanning for pirated content, piracy report management, statistics aggregation, Excel report generation (Apache POI) |
| `MovieTalkService` | Aggregates ratings from 6 platforms (IMDb, RT, BMS, Google, Twitter, Letterboxd), calculates sentiment analysis, social mentions tracking |
| `SupercutService` | YouTube video download (yt-dlp), FFmpeg video clipping, file management, video processing pipeline |
| `InstagramService` | Instagram OAuth2 flow (short-lived → long-lived token), media container creation, Reel publishing via Instagram Graph API |
| `ValuationService` | Film valuation calculations (AVOD CPM-based, SVOD flat-fee-based), platform rate management, genre/runtime multipliers, FAST channel suitability |
| `DealGraderService` | Compares deal offers against market valuations, calculates market variance, assigns letter grades (EXCELLENT to VERY_BAD) |

---

## 11. Seed / Demo Data

On application startup, the following demo data is automatically created:

### Users
- B2B Studio: `studio@mopo.com` (Mythri Movie Makers)
- B2C Fan: `fan@mopo.com`

### Promotions (3)
1. **Pushpa 2: The Rule** — Premiere ticket offer
2. **Sci-Fi Adventure** — Merchandise contest
3. **Indra** — 2-for-1 ticket offer

### Movies (1)
- **Pushpa 2: The Rule** — Full metadata including director (Sukumar), cast (Allu Arjun, Rashmika Mandanna, Fahadh Faasil), budget (₹500 Cr), runtime (200 min), release date (Dec 5, 2024)

### Theatres (10)
PVR ICON (Hyderabad), INOX Megaplex (Mumbai), Prasads IMAX (Hyderabad), AMB Cinemas (Hyderabad), PVR Phoenix (Bangalore), Cinepolis (Chennai), Raj Mandir (Jaipur), Fun Cinemas (Delhi), SPI Sathyam (Chennai), PVR Nexus (Kolkata)

### Ticket Sales
- **150 records** (10 theatres × 15 days)
- Simulates declining sales with weekend spikes
- Ticket categories: Regular (250₹), Premium (450₹), VIP (750₹), Child (150₹), Senior (200₹)
- Net revenue calculated at 55% producer share

### Movie Ratings (5)
- IMDb: 8.4/10 (125K ratings)
- Rotten Tomatoes: 85%
- BookMyShow: 9.2/10 (85K ratings)
- Google Users: 4.7/5 (45K ratings)
- Twitter/X: 250K mentions, 92% positive, Trending #1

### Piracy Reports (8)
- Sites: 1337x.to, tamilrockers.ws, movierulz.com, filmyzilla.com, mp4moviez.net
- Content types: TORRENT, STREAMING, DOWNLOAD, CAM_PRINT
- Risk levels: HIGH, MEDIUM

---

## 12. Third-Party Integrations

| Integration | Status | Requirements |
|-------------|--------|-------------|
| **Instagram Graph API** | Optional | Set `INSTAGRAM_CLIENT_ID`, `INSTAGRAM_CLIENT_SECRET` env vars. Register app at Facebook Developers. |
| **FFmpeg** | Optional | Must be installed on system PATH for video processing (supercuts) |
| **yt-dlp** | Optional | Must be installed on system PATH for YouTube video downloading |
| **Apache POI** | Included | Used for Excel (.xlsx) piracy report generation |
| **H2 Database** | Included | In-memory database, auto-configured, console at `/h2-console` |

---

## 13. Configuration Reference

**File:** `src/main/resources/application.properties`

```properties
# Server
server.port=8081

# H2 Database
spring.h2.console.enabled=true
spring.datasource.url=jdbc:h2:mem:mopod
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=
spring.jpa.database-platform=org.hibernate.dialect.H2Dialect
spring.jpa.hibernate.ddl-auto=update

# Instagram API (Optional — set via environment variables)
instagram.client-id=${INSTAGRAM_CLIENT_ID:}
instagram.client-secret=${INSTAGRAM_CLIENT_SECRET:}
instagram.redirect-uri=${INSTAGRAM_REDIRECT_URI:http://localhost:8081/b2b/instagram/callback}
```

**H2 Console Access:**
- URL: `http://localhost:8081/h2-console`
- JDBC URL: `jdbc:h2:mem:mopod`
- Username: `sa`
- Password: *(empty)*

---

## 14. Complete Endpoint Reference

### Public Endpoints

| # | Method | URL | Type | Description |
|---|--------|-----|------|-------------|
| 1 | GET | `/` | Page | Home / Landing page |
| 2 | GET | `/login` | Page | Login page |
| 3 | GET | `/login/b2b` | Page | B2B login page |
| 4 | GET | `/login/b2c` | Page | B2C login page |
| 5 | GET | `/register` | Page | Registration page |
| 6 | GET | `/register/b2b` | Page | B2B registration |
| 7 | GET | `/register/b2c` | Page | B2C registration |
| 8 | POST | `/register` | Action | Submit registration |
| 9 | POST | `/logout` | Action | Log out |

### B2B Endpoints (Requires ROLE_B2B_USER)

| # | Method | URL | Type | Description |
|---|--------|-----|------|-------------|
| 10 | GET | `/b2b/dashboard` | Page | Studio dashboard |
| 11 | POST | `/b2b/promotions` | Action | Create promotion |
| 12 | GET | `/b2b/promotions/{id}/edit` | Page | Edit promotion form |
| 13 | POST | `/b2b/promotions/{id}/edit` | Action | Update promotion |
| 14 | POST | `/b2b/promotions/{id}/delete` | Action | Delete promotion |
| 15 | GET | `/b2b/supercuts` | Page | List supercuts |
| 16 | GET | `/b2b/supercuts/create` | Page | Create supercut form |
| 17 | POST | `/b2b/supercuts` | Action | Create supercut |
| 18 | GET | `/b2b/supercuts/{id}` | Page | View supercut |
| 19 | POST | `/b2b/supercuts/{id}/publish` | Action | Publish to Instagram |
| 20 | POST | `/b2b/supercuts/{id}/reprocess` | Action | Reprocess video |
| 21 | POST | `/b2b/supercuts/{id}/delete` | Action | Delete supercut |
| 22 | GET | `/b2b/instagram/connect` | Redirect | Start Instagram OAuth |
| 23 | GET | `/b2b/instagram/callback` | Callback | Instagram OAuth callback |
| 24 | POST | `/b2b/instagram/disconnect` | Action | Disconnect Instagram |
| 25 | GET | `/b2b/instagram/status` | Page | Instagram connection status |
| 26 | GET | `/b2b/analytics` | Page | Unified analytics dashboard |
| 27 | GET | `/b2b/analytics/box-office` | Page | Box office movie list |
| 28 | GET | `/b2b/analytics/box-office/{movieId}` | Page | Box office detail |
| 29 | GET | `/b2b/analytics/piracy` | Page | Piracy movie list |
| 30 | GET | `/b2b/analytics/piracy/{movieId}` | Page | Piracy reports detail |
| 31 | POST | `/b2b/analytics/piracy/{movieId}/scan` | Action | Run piracy scan |
| 32 | GET | `/b2b/analytics/piracy/{movieId}/export` | Download | Export Excel report |
| 33 | GET | `/b2b/analytics/movie-talk` | Page | Movie talk movie list |
| 34 | GET | `/b2b/analytics/movie-talk/{movieId}` | Page | Ratings detail |
| 35 | POST | `/b2b/analytics/movie-talk/{movieId}/refresh` | Action | Refresh ratings |
| 36 | GET | `/b2b/analytics/api/box-office/{movieId}` | JSON | Box office data API |
| 37 | GET | `/b2b/analytics/api/piracy/{movieId}` | JSON | Piracy stats API |
| 38 | GET | `/b2b/analytics/api/movie-talk/{movieId}` | JSON | Movie talk data API |
| 39 | GET | `/b2b/valuation` | Page | Valuation dashboard |
| 40 | POST | `/b2b/valuation/calculate` | JSON | Calculate film valuation |
| 41 | GET | `/b2b/valuation/results?movieId=X` | JSON | Get valuation results |
| 42 | POST | `/b2b/valuation/grade-deal` | JSON | Grade a distribution deal |
| 43 | GET | `/b2b/valuation/deals` | JSON | Get user's deal history |
| 44 | POST | `/b2b/valuation/royalty/upload` | JSON | Upload royalty PDF |

### B2C Endpoints (Requires ROLE_B2C_USER)

| # | Method | URL | Type | Description |
|---|--------|-----|------|-------------|
| 45 | GET | `/b2c/dashboard` | Page | Fan dashboard |
| 46 | GET | `/b2c/promotions/{id}` | Page | View promotion detail |

### Legacy Campaign API

| # | Method | URL | Type | Description |
|---|--------|-----|------|-------------|
| 47 | POST | `/api/campaigns` | JSON | Create campaign |
| 48 | GET | `/api/campaigns/{id}` | JSON | Get campaign |
| 49 | POST | `/api/generate/{campaignId}` | JSON | Generate marketing assets |
| 50 | POST | `/campaigns` | Action | Create campaign (UI form) |
| 51 | GET | `/campaigns/{id}` | Page | Campaign detail page |
| 52 | POST | `/generate/{campaignId}` | Action | Generate assets (UI) |

---

## Template Files

| File | Path | Used By |
|------|------|---------|
| `login.html` | `/templates/login.html` | Auth - Login page |
| `register.html` | `/templates/register.html` | Auth - Registration page |
| `index.html` | `/templates/index.html` | Home / Landing page |
| `campaign-details.html` | `/templates/campaign-details.html` | Legacy campaign view |
| `b2b/dashboard.html` | `/templates/b2b/dashboard.html` | B2B main dashboard |
| `b2b/edit-promotion.html` | `/templates/b2b/edit-promotion.html` | Edit promotion form |
| `b2b/supercuts.html` | `/templates/b2b/supercuts.html` | Supercuts listing |
| `b2b/create-supercut.html` | `/templates/b2b/create-supercut.html` | Create supercut form |
| `b2b/view-supercut.html` | `/templates/b2b/view-supercut.html` | Supercut detail + publish |
| `b2b/instagram-status.html` | `/templates/b2b/instagram-status.html` | Instagram connection status |
| `b2b/analytics/dashboard.html` | `/templates/b2b/analytics/dashboard.html` | Unified analytics |
| `b2b/analytics/box-office.html` | `/templates/b2b/analytics/box-office.html` | Box office movie list |
| `b2b/analytics/box-office-detail.html` | `/templates/b2b/analytics/box-office-detail.html` | Box office deep-dive |
| `b2b/analytics/piracy.html` | `/templates/b2b/analytics/piracy.html` | Piracy movie list |
| `b2b/analytics/piracy-detail.html` | `/templates/b2b/analytics/piracy-detail.html` | Piracy reports |
| `b2b/analytics/movie-talk.html` | `/templates/b2b/analytics/movie-talk.html` | Movie talk movie list |
| `b2b/analytics/movie-talk-detail.html` | `/templates/b2b/analytics/movie-talk-detail.html` | Ratings aggregation |
| `b2b/valuation/dashboard.html` | `/templates/b2b/valuation/dashboard.html` | Valuation engine |
| `b2c/dashboard.html` | `/templates/b2c/dashboard.html` | Fan dashboard |
| `b2c/promotion-details.html` | `/templates/b2c/promotion-details.html` | Fan promotion detail |

---

## Static Assets

| File | Path |
|------|------|
| `style.css` | `/static/css/style.css` |
| `themes.css` | `/static/css/themes.css` |
| `theme.js` | `/static/js/theme.js` |
| `mopo-logo.svg` | `/static/img/mopo-logo.svg` |
| Various movie images | `/static/img/` |

---

## Quick Start

```bash
# 1. Navigate to project
cd /path/to/mopo-creator-kit-mvp

# 2. Build
mvn clean package -DskipTests

# 3. Run
java -jar target/mopo-creator-kit-mvp-0.0.1-SNAPSHOT.jar

# 4. Open browser
# B2B Login: http://localhost:8081/login/b2b  (studio@mopo.com / studio123)
# B2C Login: http://localhost:8081/login/b2c  (fan@mopo.com / pass123)
# H2 Console: http://localhost:8081/h2-console
```

---

*End of Document*

