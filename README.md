# SCC VOTES — Southern City Colleges Campus Voting App

A native **Java Android** mobile voting application built with **Material Design 3 (Light Mode)**, styled with Southern City Colleges' official **Forest Green** and **Golden Yellow** identity, backed by **Supabase (PostgreSQL + Google OAuth / Email Auth)** and **SQLite offline-first cache & sync**.

---

## Download Android APK

> **[Download SCC-VOTES-v1.3.0.apk (Direct Download — Google Auth + Live Online Sync)](https://github.com/Ralds-Es6/SCC-VOTING-APP/releases/latest/download/SCC-VOTES-v1.3.0.apk)**

Or browse all releases on the [Releases Page](https://github.com/Ralds-Es6/SCC-VOTING-APP/releases).

### How to Install on Android
1. Tap the **Download APK** link above on your Android phone.
2. Open the downloaded `.apk` file and allow **Install unknown apps** if prompted.
3. Launch **SCC VOTES** and use the built-in quick-fill demo buttons on the Login screen to test both roles immediately!

---

## Demo Accounts (Live Supabase Cloud)
- **Student Voter:** `gerald.quinto@scc.edu.ph` / `voter1234`
- **Election Admin:** `scc.admin@gmail.com` / `admin1234`

---

## Key Features & Election Integrity Compliance

- **Strict Role Separation:** Admin accounts manage elections, upload candidates, monitor live tallies, and release official results—**Admin accounts are strictly prohibited from casting votes** (enforced in UI, Repository, and Supabase RLS).
- **Voter Tally Embargo:** Voters cannot view live vote counts while voting is ongoing. Official tallies and winners unlock only after the Admin closes voting and taps **Release Results**.
- **3-Stage Immutable Election Lifecycle:**
  1. `DRAFT` — Full Admin CRUD (add/edit/delete custom positions like *President, Vice President, Secretary, Treasurer, Muse, Escort*, and attach candidate identity photos from gallery).
  2. `LIVE` — Ballots and candidate names are **permanently locked** against edits.
  3. `CLOSED` — Voting stops; Admin reviews final tally and releases official public results.
- **Modern Grid + Flex UI:** Separated Material Category Tabs, 2-column Candidate Portrait Grid with Glide image caching, 2×2 Admin KPI Stats Grid, and official SCC Crest branding.
- **Offline-First SQLite + Supabase Sync:** Votes cast without internet are queued safely in SQLite (`is_synced = 0`) and synced automatically to Supabase once online, protected by `UNIQUE (election_id, category_id, user_id)`.

---

## Architecture (Layered MVC + Repository Pattern)
```text
app/src/main/java/com/scc/votes/
├── ui/
│   ├── auth/         # LoginActivity, RegisterActivity (Email + Google OAuth)
│   ├── main/         # MainActivity (Role-based Bottom Navigation)
│   ├── ballot/       # BallotFragment (Category Tabs + 2-col Grid), ReviewBallotActivity
│   ├── results/      # ResultsFragment (Sealed Voter Embargo / Released Official Tally)
│   ├── admin/        # AdminDashboardFragment (KPI Grid + Lifecycle), EditDraftActivity
│   └── profile/      # ProfileFragment (Role KPIs + Cloud Sync)
├── model/            # User, Election, PositionCategory, Candidate, VoteRecord
├── data/
│   ├── local/        # SqliteHelper (Offline cache & vote queue)
│   ├── remote/       # SupabaseClient (OkHttp + Gson REST/Auth)
│   └── repository/   # AuthRepository, ElectionRepository
└── utils/            # SessionManager, ValidationUtils, PasswordUtils, CandidatePhotoHelper
```

---

## Build Locally (Without Android Studio)
1. Copy `local.properties.example` to `local.properties` and set `sdk.dir` (and optional Supabase / Google OAuth keys).
2. Run [`supabase/schema.sql`](supabase/schema.sql) in your Supabase SQL Editor when connecting a live cloud database.
3. Build or install directly onto your phone:
   ```bash
   ./gradlew assembleDebug
   ./gradlew installDebug
   ```
