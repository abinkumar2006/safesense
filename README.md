# SAFE SENSE

**Predict. Prevent. Protect. Improve.**
*People report. AI understands. Government acts. SAFE SENSE improves.*

SAFE SENSE is an AI-powered community safety and smart-city platform. Citizens get a Dynamic Safety Score (0–100) for any place and hour — with the reasons behind it — plus SOS, Guardian Circle, live tracking, Voice Guardian and Sleep Protection. Authorities get a prioritised issue queue, automatic high-risk corridor detection with recommendations, and **impact measurement**: after a fix, the place is re-scored at the same night hour, so a corridor going from **38 → 78** is measured, not assumed.

---

## Contents

1. [Architecture](#architecture)
2. [Quick start](#quick-start)
3. [Environment variables](#environment-variables)
4. [Demo accounts](#demo-accounts)
5. [Demo script](#demo-script)
6. [Safety Intelligence Engine — scoring formula](#safety-intelligence-engine--scoring-formula)
7. [Features](#features)
8. [API overview](#api-overview)
9. [Data model (ER diagram)](#data-model)
10. [Project structure](#project-structure)
11. [Guardian alerts (Telegram, email, SMS, WhatsApp)](#guardian-alerts)
12. [Deploy (Render + Neon)](#deploy-render--neon)
13. [Tests](#tests)
14. [Known limitations](#known-limitations)

---

## Architecture

```mermaid
flowchart LR
    subgraph Client["Client — React 18 + Vite + Tailwind"]
      C1[Citizen app<br/>mobile-first]
      C2[Government dashboard]
      C3[Public tracking page<br/>/track/:token]
    end
    subgraph API["Spring Boot 3 REST API"]
      SEC[Spring Security + JWT<br/>role guards]
      CTRL[Controllers + DTOs<br/>validation, error handler]
      SVC[Services<br/>reports, SOS, sharing,<br/>sleep mode, corridors, gov]
      ENG[Safety Intelligence Engine<br/>features → score + explanation]
      NOTIF[NotificationService<br/>in-app · SMS/WhatsApp extension point]
    end
    DB[(PostgreSQL 16<br/>Hibernate / JPA)]
    OSRM[(OSRM public API<br/>route alternatives)]
    OSM[(OpenStreetMap tiles<br/>+ Nominatim search)]

    C1 & C2 & C3 -->|Axios + Bearer JWT| SEC --> CTRL --> SVC
    SVC --> ENG
    SVC --> NOTIF
    SVC --> DB
    ENG --> DB
    SVC -->|alternatives=true| OSRM
    C1 & C2 & C3 --> OSM
```

Layering: **Controller → Service → Repository**, DTOs only (entities are never exposed), one global exception handler with a consistent JSON error body, stateless JWT, CORS for the frontend origin. Proximity queries use a **bounding-box prefilter + Haversine** (plain JPQL/SQL, no PostGIS).

---

## Quick start

**Prerequisites:** Java 17+ (17 or 21 recommended), Node.js 18+ (20/22 recommended), Docker Desktop (or a local PostgreSQL 16). Maven is *not* required — the Maven Wrapper downloads it.

```bash
# 1. Configuration (one file for everything)
cp .env.example .env          # Windows: copy .env.example .env
#    then edit .env: set POSTGRES_PASSWORD and JWT_SECRET

# 2. Database
docker compose up -d          # PostgreSQL 16 with a named volume + healthcheck

# 3. Backend  → http://localhost:8080  (Swagger: http://localhost:8080/swagger-ui.html)
cd backend
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run

# 4. Frontend → http://localhost:5173   (in a second terminal)
cd frontend
npm install
npm run dev
```

On first start the backend creates the tables (`ddl-auto=update`) and seeds the demo city around Chennai Central. Seeding is idempotent — restarting does not duplicate data. To reseed from scratch: `docker compose down -v && docker compose up -d`.

### Using a local PostgreSQL instead of Docker

```sql
-- psql -U postgres
CREATE USER safesense WITH PASSWORD 'your-password';
CREATE DATABASE safesense OWNER safesense;
```

Then set `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_USER`, `POSTGRES_PASSWORD` in `.env` and skip `docker compose`.

### How configuration is loaded

* The backend imports the repository-root `.env` (`spring.config.import: optional:file:../.env[.properties]`) and also reads real environment variables, so it works locally and in containers.
* Vite reads the same `.env` (`envDir: '..'`) and proxies `/api` and `/uploads` to the backend in development, so no CORS setup is needed for local use.
* No secret is hard-coded. If `JWT_SECRET` is empty, a random key is generated at startup (with a warning) and tokens stop working after a restart.

---

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `POSTGRES_HOST` / `POSTGRES_PORT` / `POSTGRES_DB` / `POSTGRES_USER` | `localhost` / `5432` / `safesense` / `safesense` | Database connection |
| `POSTGRES_PASSWORD` | — (required) | Database password (also used by docker-compose) |
| `JWT_SECRET` | random per start | HS256 signing key, ≥ 32 characters |
| `JWT_EXPIRATION_MINUTES` | `720` | Token lifetime |
| `SERVER_PORT` | `8080` | Backend port |
| `CORS_ORIGINS` | `http://localhost:5173` | Comma-separated allowed origins |
| `FRONTEND_URL` | `http://localhost:5173` | Base for public tracking links |
| `UPLOAD_DIR` | `./uploads` | Old photo folder; new photos are stored in PostgreSQL and served at `/uploads/{name}` |
| `APP_TIMEZONE` | `Asia/Kolkata` | Local time used for hour-of-day scoring |
| `OSRM_URL` / `OSRM_ENABLED` / `OSRM_TIMEOUT_MS` | public OSRM / `true` / `6000` | Route alternatives |
| `ROUTE_SAFETY_WEIGHT` | `0.6` | Safety vs time weight when ranking routes |
| `SEED_DATA` | `true` | Seed the demo city |
| `DEMO_CENTER_LAT` / `DEMO_CENTER_LNG` | `13.0827` / `80.2707` | Demo city centre (Chennai) |
| `TELEGRAM_BOT_TOKEN` | empty | Turns on Telegram alerts (token from @BotFather) |
| `TELEGRAM_MODE` | `auto` | `auto` = webhook on a public https URL, polling otherwise; or `webhook`, `polling`, `off` |
| `BREVO_API_KEY` / `MAIL_FROM` / `MAIL_FROM_NAME` | empty / empty / `SAFE SENSE Alerts` | Turns on email alerts through Brevo's HTTPS API |
| `TWILIO_ACCOUNT_SID` / `TWILIO_AUTH_TOKEN` | empty | Optional Twilio account for SMS / WhatsApp |
| `TWILIO_SMS_FROM` / `TWILIO_WHATSAPP_FROM` | empty | Twilio sender number for SMS / WhatsApp (sandbox: `+14155238886`) |
| `DEFAULT_COUNTRY_CODE` | `91` | Added to phone numbers typed without a country code |
| `ALERT_HOURLY_LIMIT` / `ALERT_DAILY_LIMIT` | `40` / `280` | Outside messages per user per hour, and per day for the server |
| `PUBLIC_URL` | `RENDER_EXTERNAL_URL` | Public https address (Telegram webhook, keep-alive) |
| `VITE_API_BASE_URL` | empty | Backend origin for the frontend (empty = use dev proxy) |
| `VITE_PROXY_TARGET` | `http://localhost:8080` | Dev proxy target |
| `VITE_DEMO_CENTER_LAT` / `VITE_DEMO_CENTER_LNG` | Chennai | Fallback map centre when GPS is unavailable |

Engine weights and radii live in `backend/src/main/resources/application.yml` under `safety:`.

---

## Demo accounts

| Role | Email | Password | Notes |
|---|---|---|---|
| Citizen | `citizen@safesense.com` | `Citizen@123` | Priya — has guardians, reports, safe word `pineapple` |
| Government (admin) | `admin@safesense.com` | `Admin@123` | Authority console |
| Citizen / guardian | `arjun@safesense.com` | `Citizen@123` | Arjun — Priya's guardian; receives her SOS alerts in-app |

They are also shown as one-click buttons on the login page.

---

## Demo script

A 10-minute walkthrough that exercises every flow end to end.

1. **Landing → register.** Open http://localhost:5173, read the hero and the 87 / 56 / 31 score explainer, click *Get started* and register a new account (validation messages appear for bad input). Log out.
2. **Citizen home.** Log in as `citizen@safesense.com`. Allow location — or deny it to see the graceful fallback to the demo location. The home card shows the score, band, the *"Poor lighting + low activity → elevated risk"* style explanation, all 8 factors and how safety changes by hour.
3. **Map Explorer.** Toggle layers (risk grid, streetlights, hotspots, isolation zones, infrastructure, facilities). Tap near **Basin Bridge** (north of Central) and drag the hour slider to 22:00 — the score drops and the explanation changes.
4. **AI Safe Route.** From *Chennai Central* to *Royapuram* (or use *My location* for one end). Compare routes: time, distance, average and lowest score, risky stretches, reasons. The recommended route is colour-coded by segment. Click *Start safe journey* to get a live tracking link.
5. **Report an issue.** Choose *Faulty streetlight*, describe it, tap the map near the Basin Bridge corridor (you'll see *Similar reports nearby* with a *Me too* button), add a photo, submit. Open **My Reports** to see the stepper.
6. **Government.** In another browser/incognito window log in as `admin@safesense.com`. Dashboard: KPIs, charts, the **38 → 78 safety improvement** panel. Open the **Issue queue**, filter, open the new report and **Verify → Assign → Mark in progress → Resolve**. Back in the citizen window the report's stepper and notifications update. Tip: resolve the seeded *Vepery* streetlight report to see the asset repaired and a before → after score recorded automatically.
7. **Corridors & impact.** Open *Corridors & AI*: *Basin Bridge night corridor* shows *"High-risk corridor: 7 faulty streetlights, low nighttime activity, multiple reports, historical incidents nearby"* and the AI recommendation. **Assign → Start work → Resolve & measure** — a before → after score is computed live and appears in the **Impact tracker** with charts. *Run detection* re-clusters faulty lights.
8. **SOS + guardian notification.** As Priya, press **SOS** — a 5-second cancel countdown runs, then location is captured, guardians are alerted and a tracking link is created. Log in as `arjun@safesense.com`: the bell shows *"SOS: Priya needs help"*; opening it shows the **live tracking page** (`/track/:token`, no login needed). Priya taps *I'm safe* to end it.
9. **Voice Guardian.** Profile → safe word `pineapple` → *Turn on* (allow the mic, Chrome/Edge). Say "pineapple" → SOS countdown starts.
10. **Sleep Protection.** *Sleep Protection* → pick a destination, check-in *Every 1 min (demo)*, answer within *1 minute*, start. The server-side watchdog asks *"Are you awake and safe?"* (sound + vibration). Ignore it to see SOS raised automatically, or use *Demo controls → Go off-route* to trigger the route-deviation alert.
11. **Nearby help.** Police, hospitals and fire stations sorted by distance, with call and directions buttons.

---

## Safety Intelligence Engine — scoring formula

A transparent weighted-rule model in `backend/src/main/java/com/safesense/engine`. It consumes a plain feature vector (`SafetyFeatures`), so a trained model can replace it later without touching data access (`FeatureExtractor`).

```
score     = Σ wᵢ · sᵢ / Σ wᵢ                    sᵢ ∈ [0,100], higher = safer
impactᵢ   = (wᵢ / Σ w) · (sᵢ − 60)              points added (+) or removed (−) vs a neutral baseline
nf(hour)  ∈ [0,1]                               night factor: 0 daytime (07–16), ramps through dusk/dawn, 1 at 21–03
```

| Signal (weight) | Sub-score sᵢ |
|---|---|
| **Location context** (0.10) | Area type: commercial 80, transit 76, residential 70, park 55, industrial 45, isolated 30; −12·nf for park/industrial/isolated; +12 near a main road |
| **Time of day** (0.10) | `100 − 70·nf` |
| **Lighting** (0.18) | Daylight 92 blended with night value `15 + 85·min(1, working/3)·(working/total)` (15 if no lights) by nf; radius 150 m |
| **Crowd activity** (0.14) | `20 + 0.8·activity`; isolation penalty −20 when nf ≥ 0.5 and activity < 30 |
| **Historical incidents** (0.18) | `100·e^(−D/2.5)`, D = Σ (severity/3) · e^(−ln2·age/180 d) · (1 − 0.5·d/400 m) · (1.3 if incident and query are both night/day, else 0.8) |
| **Infrastructure** (0.08) | `100·e^(−S/8)`, S = Σ severity of open issues within 250 m |
| **Emergency access** (0.10) | 0.5·police + 0.35·hospital + 0.15·fire; each 100 within 500 m, falling linearly to 20 at 5 km |
| **Community reports** (0.12) | `100·e^(−W/3)`, W = Σ category weight · (1 verified / 0.5 unverified) · (1 + 0.08·min(upvotes,10)), open reports within 300 m |

**Bands:** 70–100 *Relatively Safe* (green), 40–69 *Exercise Caution* (amber), 0–39 *High Risk* (red).
**Explanation:** factors are ranked by |impact|; the headline joins the strongest negative signals (e.g. *"Poor lighting + low activity + higher historical incident density → high risk"*), or the strongest positives for safe places.

**Routes:** each alternative is cut into ~175 m segments; each segment is scored at its midpoint at the hour you'd reach it. `safety = 0.7·avg + 0.3·min`, `time = 100·fastest/duration`, `combined = w·safety + (1−w)·time` (w = `ROUTE_SAFETY_WEIGHT`, adjustable per request). The highest combined score is recommended.

**Report priority:** `12·severity + 6·duplicates(≤100 m) + 3·min(upvotes,20) + 2·min(incidents ≤300 m in 12 mo,10) + 0.35·(100 − night score)`.

**Corridor detection:** DBSCAN-style clustering of faulty streetlights (ε = 220 m, ≥ 3 lights); a cluster becomes a corridor when its 22:00 score is < 55. Reports and road defects within the corridor are linked; the recommendation is generated from its factors.

**Impact:** on resolution the corridor's lights/defects are repaired, linked reports closed, and the score at the corridor centre is recomputed at 22:00 before and after — stored as an `ImpactMeasurement` plus score snapshots for the trend chart.

---

## Features

**Personal safety (citizen):** always-visible SOS (5 s cancel countdown, live location, guardian alerts, tracking link) · Guardian Circle (registered guardians get instant in-app alerts) · Live location sharing (`/track/:token`, polling every 4 s, auto-expiry) · Voice Guardian (Web Speech API safe word, mic-permission handling and unsupported-browser fallback) · Sleep Protection (server-side check-in watchdog, response timeout, route-deviation check, arrival detection, automatic SOS) · Nearby police / hospitals / fire stations with tap-to-call.

**Environmental intelligence:** layer toggles (streetlights working/faulty, incident hotspots, crowd/isolation zones, infrastructure issues, emergency facilities, risk grid, reports, corridors) · tap-anywhere score with explanation · hour slider and 24-hour risk chart.

**Community reporting:** categories, description, auto/map-picked location, photo upload (JPEG/PNG/WebP ≤ 5 MB, content checked) · lifecycle REPORTED → VERIFIED → ASSIGNED → IN_PROGRESS → RESOLVED with time-stamped history and actor · duplicates clustered and counted · "Me too" upvotes raise priority · reporters are notified of every status change.

**Government dashboard:** KPIs (open reports, high-risk zones, average city score, resolved this month, average resolution time, open corridors, active SOS, faulty lights) · prioritised issue queue with category / status / area / date filters and pagination · workflow actions with notes · corridor detection with AI recommendations · impact tracker (before/after bars, corridor score history) · city map · charts by category, 30-day trend, resolution time, day-vs-night score by area.

---

## API overview

Base path `/api`. Interactive docs: **http://localhost:8080/swagger-ui.html** (click *Authorize* and paste the token from `/auth/login`). Errors always look like:

```json
{ "timestamp": "…", "status": 400, "error": "Bad Request", "message": "Validation failed: description must be 10-2000 characters", "path": "/api/reports", "fieldErrors": { "description": "must be 10-2000 characters" } }
```

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/register` · `POST /auth/login` · `GET /auth/me` · `PUT /auth/me` (profile, safe word, Voice Guardian) |
| Safety | `GET /safety/score?lat&lng&hour\|time` · `GET /safety/timeline?lat&lng` · `GET /safety/area?minLat&minLng&maxLat&maxLng&hour` · `GET /safety/heatmap?…&hour&grid` |
| Routes | `POST /routes/safe` `{origin, destination, departureTime, safetyWeight?, mode?}` |
| Reports | `POST /reports` · `POST /reports/{id}/photos` (multipart `file`) · `GET /reports?lat&lng&radiusM&category&status&page&size` · `GET /reports/mine` · `GET /reports/{id}` · `POST /reports/{id}/upvote` (toggle) · `PATCH /reports/{id}/status` (GOVERNMENT) |
| SOS | `POST /sos` (returns per-guardian, per-channel delivery) · `POST /sos/{id}/resolve` · `GET /sos/mine` |
| Guardians | `GET /guardians` · `POST /guardians` · `DELETE /guardians/{id}` · `GET /guardians/channels` · `GET /guardians/{id}/telegram-invite` · `POST /guardians/{id}/test` |
| Alert channels | `POST /public/telegram/webhook` (Telegram, secret header) · `GET /public/notify-status` (public) |
| Sharing | `POST /share/start` · `POST /share/{id}/location` · `POST /share/{id}/stop` · `GET /share/active` · `GET /share/public/{token}` (public) |
| Sleep mode | `POST /journey/sleep/start` · `POST /journey/sleep/{id}/checkin` · `POST /journey/sleep/{id}/location` · `POST /journey/sleep/{id}/end` · `GET /journey/sleep/active` |
| Facilities | `GET /facilities/nearby?lat&lng&type=POLICE\|HOSPITAL\|FIRE\|ALL&limit` |
| Notifications | `GET /notifications` · `PATCH /notifications/{id}/read` · `PATCH /notifications/read-all` |
| Government | `GET /gov/dashboard` · `GET /gov/issues?category&status&area&from&to&page&size` · `GET /gov/filters` · `GET /gov/corridors` · `POST /gov/corridors/detect` · `POST /gov/corridors/{id}/assign` · `POST /gov/corridors/{id}/start` · `POST /gov/corridors/{id}/resolve` · `GET /gov/impact` |
| Health | `GET /health` (public) |

List endpoints return `{content, page, size, totalElements, totalPages}`.

---

## Data model

```mermaid
erDiagram
    APP_USER ||--o{ GUARDIAN_CONTACT : "owns"
    APP_USER |o--o{ GUARDIAN_CONTACT : "is linked as"
    APP_USER ||--o{ SOS_ALERT : raises
    APP_USER ||--o{ LOCATION_SHARE_SESSION : shares
    LOCATION_SHARE_SESSION ||--o{ LOCATION_POINT : trail
    SOS_ALERT }o--o| LOCATION_SHARE_SESSION : "tracked by"
    APP_USER ||--o{ NOTIFICATION : receives
    APP_USER ||--o{ SLEEP_JOURNEY : travels
    APP_USER ||--o{ REPORT : files
    REPORT ||--o{ REPORT_STATUS_HISTORY : history
    REPORT ||--o{ REPORT_PHOTO : photos
    REPORT ||--o{ REPORT_UPVOTE : "me too"
    APP_USER ||--o{ REPORT_UPVOTE : gives
    CORRIDOR |o--o{ REPORT : groups
    CORRIDOR |o--o{ STREETLIGHT : groups
    CORRIDOR |o--o{ INFRASTRUCTURE_ISSUE : groups
    CORRIDOR |o--o{ IMPACT_MEASUREMENT : "measured by"
    REPORT |o--o{ IMPACT_MEASUREMENT : "measured by"

    APP_USER {
        bigint id PK
        string email UK
        string password_hash
        string role
        string safe_word
        boolean voice_guardian_enabled
    }
    REPORT {
        bigint id PK
        string category
        string status
        float8 lat
        float8 lng
        int severity
        float8 priority_score
        int night_score
        int upvote_count
        bigint corridor_id
        timestamptz created_at
    }
    STREETLIGHT {
        bigint id PK
        float8 lat
        float8 lng
        string status
        bigint corridor_id
    }
    INCIDENT_RECORD {
        bigint id PK
        string type
        int severity
        float8 lat
        float8 lng
        timestamptz occurred_at
    }
    INFRASTRUCTURE_ISSUE {
        bigint id PK
        string type
        int severity
        string status
        float8 lat
        float8 lng
    }
    EMERGENCY_FACILITY {
        bigint id PK
        string name
        string type
        float8 lat
        float8 lng
        string phone
    }
    CROWD_ACTIVITY_ZONE {
        bigint id PK
        string name
        string area_type
        boolean near_main_road
        string hourly_activity
    }
    CORRIDOR {
        bigint id PK
        string name
        string status
        float8 center_lat
        float8 center_lng
        int current_score
        string recommendation
    }
    IMPACT_MEASUREMENT {
        bigint id PK
        int before_score
        int after_score
        int score_hour
        timestamptz measured_at
    }
    SAFETY_SCORE_SNAPSHOT {
        bigint id PK
        string label
        int score
        int score_hour
        timestamptz computed_at
    }
    SLEEP_JOURNEY {
        bigint id PK
        string status
        timestamptz expected_arrival
        int check_in_interval_sec
        int response_timeout_sec
        int deviation_threshold_m
    }
```

`Role` is an enum on `app_user` (CITIZEN, GOVERNMENT). Timestamps are `timestamptz` (`Instant`), coordinates `double precision`. Indexes on lat/lng, status and created_at. The table is `app_user` because `user` is reserved in PostgreSQL.

---

## Project structure

```
safesense/
├── backend/                       Spring Boot 3 (Maven, Java 17+)
│   ├── pom.xml, mvnw, mvnw.cmd, .mvn/wrapper/
│   └── src/main/java/com/safesense/
│       ├── config/       AppProperties, SecurityConfig, WebConfig, OpenApiConfig, DataSeeder
│       ├── security/     JwtService, JwtAuthFilter, UserPrincipal, RestAuthHandlers
│       ├── controller/   Auth, Safety, Route, Report, PersonalSafety, Notification, Gov, Health
│       ├── service/      Safety, Route, Report, Impact, Corridor, Gov, Sos, Share, SleepJourney,
│       │                 Guardian, Facility, FileStorage, NotificationFeed, notification/*
│       ├── engine/       SafetyEngine, FeatureExtractor, SafetyFeatures, ScoreResult, GeoUtils, …
│       ├── repository/   Spring Data JPA repositories (bounding-box + Haversine queries)
│       ├── model/        JPA entities + enums
│       ├── dto/          request/response records
│       └── exception/    ApiError, ApiException, GlobalExceptionHandler
├── frontend/                      React 18 + Vite + Tailwind
│   ├── tailwind.config.js (design tokens), postcss.config.js, vite.config.js
│   └── src/  api/ context/ hooks/ utils/ components/(ui, map, layout) pages/(public, citizen, gov)
├── docker-compose.yml             PostgreSQL 16
├── .env.example
└── README.md
```

---

## Guardian alerts

When someone raises an SOS (button, voice safe word, or a missed Sleep Protection check-in), every guardian is alerted **at once on every channel that can reach them**, and the SOS screen shows what happened on each one: sent ✓, failed ✗ with the reason, or skipped – with the reason. Guardians also hear when the SOS ends, when a live share starts and when a night journey starts and ends.

| Channel | Cost | Setup | Who it reaches |
|---|---|---|---|
| SAFE SENSE app | free | none | Guardians with an account (same email). A full-screen alarm opens if the app is open. |
| **Telegram** | free | `TELEGRAM_BOT_TOKEN` | Guardians who open their invite link and press **Start**. Message, map pin and *Open live location* button. |
| **Email** | free (300/day) | `BREVO_API_KEY`, `MAIL_FROM` | Any guardian with an email address. |
| WhatsApp / SMS | paid (Twilio) | `TWILIO_*` | Any guardian with a phone number. Twilio trial accounts only reach numbers verified in Twilio. |
| From your phone | free | none | The SOS screen has one-tap **WhatsApp / SMS / Call** buttons for every guardian with a phone, pre-filled with the live-location link. They also work when the server can't be reached. |

Each channel switches on as soon as its variables are set: no code change. **Guardian Circle → Send test alert** shows exactly what reaches each person.

### Telegram (recommended, about 2 minutes)

1. In Telegram, open **@BotFather**, send `/newbot`, choose a name (e.g. *SAFE SENSE Alerts*) and a username ending in `bot`.
2. Copy the token it gives you into `TELEGRAM_BOT_TOKEN` (Render → your service → **Environment**), then save. The app connects at startup and logs `Telegram bot @… connected (webhook)`.
3. In the app: **Guardian Circle → Connect Telegram** on a guardian → *Send on WhatsApp* (or SMS / copy). They open the link, press **Start**, and the card turns green.

On Render the bot uses a webhook (`/api/public/telegram/webhook`, verified with a secret header). Locally it polls, so it also works on `localhost`. Use a separate bot for local runs: polling turns the webhook off.

### Email with Brevo (about 5 minutes)

Render's free plan blocks SMTP ports, so email goes through Brevo's HTTPS API instead.

1. Create a free account at [brevo.com](https://www.brevo.com).
2. **Senders, domains & dedicated IPs → Senders → Add a sender**: your email address, then confirm the code Brevo emails you.
3. **SMTP & API → API keys → Generate a new API key**.
4. Set `BREVO_API_KEY` to the key and `MAIL_FROM` to the verified sender address.

Mail from a free address (Gmail etc.) without your own domain can land in spam the first time; ask guardians to mark it *Not spam*.

### SMS and WhatsApp with Twilio (optional)

Set `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, and `TWILIO_SMS_FROM` (a Twilio number) and/or `TWILIO_WHATSAPP_FROM`. For the free WhatsApp sandbox use `+14155238886`; each guardian first sends the sandbox's `join <code>` message to that number.

### Safety rules built in

* The **shared demo accounts** never send outside messages (anyone can log in to them); alerts stay in-app there. Register your own account to alert real people.
* Abuse limits: 40 outside messages per user per hour, 280 per day for the server, and 3 test alerts per guardian per hour (`ALERT_HOURLY_LIMIT`, `ALERT_DAILY_LIMIT`).
* Placeholder addresses (`example.com`, `.test`) are never emailed. Phone numbers are stored in international format (`+919840012345`).
* `GET /api/public/notify-status` shows which channels are on, without revealing any secrets.

---

## Deploy (Render + Neon)

The root `Dockerfile` builds the React app and bundles it into the Spring Boot jar, so one Render web service serves both the website and `/api` from the same URL.

1. Create a free PostgreSQL database on [Neon](https://neon.com) (direct connection, not pooled).
2. On [Render](https://render.com): **New → Web Service** → this repo → **Language: Docker** (Dockerfile at the repo root) → **Free**.
3. Environment variables:

| Key | Value |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<neon-host>/neondb?sslmode=require` |
| `POSTGRES_USER` / `POSTGRES_PASSWORD` | Neon role and password |
| `JWT_SECRET` | output of `openssl rand -base64 48` |
| `TELEGRAM_BOT_TOKEN`, `BREVO_API_KEY`, `MAIL_FROM` | see [Guardian alerts](#guardian-alerts) |

Render's `RENDER_EXTERNAL_URL` is picked up automatically for CORS, tracking links and the Telegram webhook. Free instances sleep after 15 idle minutes and take about a minute to wake. While an SOS, a night journey or a live share is running, the app keeps itself awake so the Sleep Protection watchdog never pauses. Report photos are stored in PostgreSQL, so they survive restarts.

## Tests

```bash
cd backend
./mvnw test
```

* `SafetyEngineTest` — unit tests: night vs day, lit vs unlit, isolated vs crowded, high-risk explanation, bands, weight normalisation, Haversine.
* `AuthIntegrationTest` — register / duplicate / login / `me` / 401 / validation / role-based 403 / score endpoint.
* `ReportIntegrationTest` — full lifecycle with history and notifications, validation errors, upvote toggle, photo type validation, prioritised queue order.
* `GuardianAlertsIntegrationTest` — phone normalisation, channel status, test alerts, SOS delivery report per guardian and channel, guardian in-app SOS and "safe" notifications, rate limit, demo-account flag, webhook protection.
* `ExternalChannelsIntegrationTest` — Telegram invite → *Start* via the webhook → SOS sent through Telegram (message + map pin), Brevo email and Twilio SMS / WhatsApp, checked against a local fake of each provider's API; `/stop` unlinks.
* `PhoneNumbersTest` — Indian and international phone formats to E.164.

GitHub Actions (`.github/workflows/ci.yml`) runs the backend tests and the frontend build on every push.

Integration tests run against an in-memory H2 database in PostgreSQL mode (profile `test`), so they need no running database; the app itself always uses PostgreSQL. The test profile clears every provider credential, so tests never send real messages.

Frontend: `npm run build` produces a production bundle in `frontend/dist`.

---

## Known limitations

* **Outside alerts need provider accounts.** Telegram and Brevo email are free but need a bot token and an API key ([Guardian alerts](#guardian-alerts)); SMS and WhatsApp need a paid Twilio account (trial: verified numbers only). Without them, alerts reach registered guardians in-app and the SOS screen offers one-tap WhatsApp / SMS / Call from the user's own phone.
* **Background push to the app** (when the guardian's browser is closed) is not implemented; Telegram covers that case.
* **The scoring model is rule-based**, with documented weights in `application.yml`. It is designed so a trained model can replace `SafetyEngine` using the same `SafetyFeatures` input.
* **Seed data is synthetic.** Facility names are approximate demo locations; phone buttons use India's national emergency numbers (100 police, 108 ambulance, 101 fire, 112 emergency). Incidents, lights and reports are generated around the demo centre.
* **Public OSRM** is a shared demo server with rate limits; when it is unreachable, routes are estimated through seeded waypoints (marked *estimated* in the UI). Its public instance routes by car, so walking times are derived from distance.
* **Live tracking uses polling** (every 4–5 s) rather than WebSockets.
* **Voice Guardian** depends on the browser's Web Speech API (Chrome, Edge, Safari); it only listens while the app is open and the mic is allowed. Location features need HTTPS or `localhost` in browsers.
* `ddl-auto=update` manages the schema for the demo; use Flyway/Liquibase migrations for production.
