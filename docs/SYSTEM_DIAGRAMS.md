# SCC VOTES — System Architecture Documentation (ERD, DFD & Flowcharts)

**Project:** SCC VOTES — Southern City Colleges Campus Voting Application  
**Platform:** Native Android (Java, Material Design 3)  
**Backend & Storage:** Supabase (PostgreSQL + Auth + Storage) & Local SQLite (Offline-First Cache)

---

## 1. Entity-Relationship Diagram (ERD)

The database schema enforces **Role-Based Access Control (Voter vs. Admin)**, **One Vote Per Position** (`UNIQUE (election_id, category_id, user_id)`), **Ballot Immutability** once published, and **Offline-First Sync** (`is_synced` in local SQLite).

```mermaid
erDiagram
    AUTH_USERS ||--|| PROFILES : "triggers handle_new_user"
    PROFILES ||--o{ ELECTIONS : "creates (admin only)"
    PROFILES ||--o{ VOTES : "casts (voter only)"
    ELECTIONS ||--o{ CATEGORIES : "contains"
    CATEGORIES ||--o{ CANDIDATES : "has"
    ELECTIONS ||--o{ VOTES : "receives"
    CATEGORIES ||--o{ VOTES : "records"
    CANDIDATES ||--o{ VOTES : "earns"

    AUTH_USERS {
        uuid id PK
        text email UK
        jsonb raw_user_meta_data
        jsonb raw_app_meta_data
        timestamptz created_at
    }

    PROFILES {
        uuid id PK,FK
        text full_name
        text email UK
        text role "voter | admin"
        text auth_provider "email | google"
        text password_hash "SQLite local cache only"
        timestamptz created_at
    }

    ELECTIONS {
        uuid id PK
        text title
        text description
        text status "draft | live | closed"
        boolean results_released "default false"
        uuid created_by FK
        timestamptz created_at
        timestamptz published_at
    }

    CATEGORIES {
        uuid id PK
        uuid election_id FK
        text name
        int sort_order
    }

    CANDIDATES {
        uuid id PK
        uuid category_id FK
        text full_name
        text party_tagline
        text photo_url
    }

    VOTES {
        uuid id PK
        uuid election_id FK
        uuid category_id FK
        uuid candidate_id FK
        uuid user_id FK
        timestamptz cast_at
        int is_synced "SQLite only: 0=queued, 1=synced"
    }
```

### Key Integrity Rules & Constraints

| Rule | Enforcement Layer | Description |
|---|---|---|
| **One Vote Per Position** | PostgreSQL & SQLite `UNIQUE` Constraint | `UNIQUE (election_id, category_id, user_id)` prevents duplicate votes per position. |
| **Separation of Duties** | UI, Repository & Supabase RLS | Admin accounts (`role = 'admin'`) are strictly prohibited from inserting rows into `votes`. |
| **Ballot Immutability** | PostgreSQL Trigger (`enforce_ballot_immutability`) | Blocks `INSERT` or `UPDATE` on `categories` and `candidates` once an election is `live` or `closed`. |
| **Voter Tally Embargo** | UI & Supabase RLS (`votes_select_compliant`) | Voters can only view tallies after the Admin closes voting and sets `results_released = true`. |
| **Cascade Deletion** | Foreign Keys (`ON DELETE CASCADE`) | Deleting a draft election removes its positions, candidates, and any linked records cleanly. |

---

## 2. Data Flow Diagrams (DFD)

### 2.1 DFD Level 0 (Context Diagram)

```mermaid
flowchart LR
    Voter["Student Voter"]
    Admin["Election Admin"]
    Google["Google Identity Services"]
    System(("0.0\nSCC VOTES\nMobile App"))
    Supabase[("Supabase Cloud\nAuth · PostgreSQL · Storage")]
    SQLite[("Local SQLite\nOffline Cache")]

    Voter -->|"Credentials, Ballot Selections"| System
    System -->|"Live Ballot, Released Results, Status"| Voter

    Admin -->|"Draft Elections, Candidates, Photos, Lifecycle Actions"| System
    System -->|"Live Tallies, Turnout KPIs, Election Status"| Admin

    System -->|"Credential Manager Request"| Google
    Google -->|"Signed Google ID Token"| System

    System -->|"Auth Requests, Votes, Elections, Photos"| Supabase
    Supabase -->|"JWT Session, Cloud Snapshot, Tallies"| System

    System <-->|"Offline Votes Queue & Cached Elections"| SQLite
```

---

### 2.2 DFD Level 1 (Detailed System Processes)

```mermaid
flowchart TD
    Voter["Student Voter"]
    Admin["Election Admin"]
    Google["Google Identity Services"]

    P1(("1.0\nAuthentication &\nSession Mgmt"))
    P2(("2.0\nElection & Ballot\nManagement"))
    P3(("3.0\nBallot Casting &\nOffline Queue"))
    P4(("4.0\nTwo-Way\nSync Engine"))
    P5(("5.0\nTally & Official\nResults Release"))

    D1[("D1: Local SQLite DB")]
    D2[("D2: SessionManager")]
    D3[("D3: Supabase PostgreSQL")]
    D4[("D4: Supabase Storage")]

    %% Process 1.0
    Voter -->|"Email/Password or Google Tap"| P1
    Admin -->|"Admin Credentials"| P1
    P1 <-->|"Google ID Token"| Google
    P1 <-->|"Verify / Register Account"| D3
    P1 -->|"Save Verified User Hash"| D1
    P1 -->|"Store Active Session & JWT"| D2

    %% Process 2.0
    Admin -->|"Create/Edit Draft, Positions, Candidates, Photos"| P2
    P2 -->|"Upload Candidate Photo"| D4
    D4 -->|"Public Photo URL"| P2
    P2 -->|"Save Draft / Publish & Lock / Close"| D1
    P2 -->|"Upsert Election & Status"| D3

    %% Process 3.0
    Voter -->|"Select Candidates & Confirm Ballot"| P3
    D2 -->|"Verify Voter Role & User ID"| P3
    P3 -->|"Save Vote (is_synced = 0)"| D1
    P3 -->|"Trigger Immediate Push if Online"| P4

    %% Process 4.0
    P4 <-->|"Read Pending Votes / Merge Snapshot"| D1
    D2 -->|"Bearer JWT Token"| P4
    P4 <-->|"Push Votes / Fetch Cloud Snapshot"| D3

    %% Process 5.0
    D1 -->|"Election & Vote Records"| P5
    D3 -->|"Live Tallies & Release Flag"| P5
    Admin -->|"Monitor Live Tally / Release Results"| P5
    P5 -->|"Sealed Notice or Official Winners"| Voter
    P5 -->|"Live Tallies & Turnout"| Admin
```

---

## 3. System Flowcharts

### 3.1 Authentication & Role Routing Flowchart

```mermaid
flowchart TD
    Start(["App Launch"]) --> HasSession{"Active Session in\nSessionManager?"}
    HasSession -- "Yes" --> CheckRole{"User Role?"}
    HasSession -- "No" --> LoginScreen["Show Login Screen"]

    LoginScreen --> Choice{"User Action"}

    %% Email Sign-In
    Choice -- "Email Sign-In" --> ValidateLogin{"Valid Email &\nPassword?"}
    ValidateLogin -- "No" --> FieldErr["Show Inline Field Errors"] --> LoginScreen
    ValidateLogin -- "Yes" --> OnlineLogin{"Device Online?"}
    OnlineLogin -- "Yes" --> SupaLogin["Authenticate via Supabase"]
    SupaLogin --> SupaLoginOk{"Success?"}
    SupaLoginOk -- "Yes" --> SaveVerified["Save Verified User Hash\nin SQLite + Save JWT"] --> CheckRole
    SupaLoginOk -- "No" --> LoginErr["Show Floating Error"] --> LoginScreen

    OnlineLogin -- "No" --> LocalLogin["Verify Against Saved\nSQLite Account"]
    LocalLogin --> LocalOk{"Match Found?"}
    LocalOk -- "Yes" --> SaveOfflineSession["Save Offline Session"] --> CheckRole
    LocalOk -- "No" --> OfflineErr["Show Offline Sign-In Error"] --> LoginScreen

    %% Create Account
    Choice -- "Register" --> RegOnline{"Device Online?"}
    RegOnline -- "No" --> PulseReg["Pulse Offline Banner\n(Internet Required)"] --> LoginScreen
    RegOnline -- "Yes" --> SupaSignUp["Create Account via Supabase"]
    SupaSignUp --> RegOk{"Success?"}
    RegOk -- "Yes" --> SaveReg["Save User + JWT"] --> CheckRole
    RegOk -- "No" --> RegErr["Show Floating Error"] --> LoginScreen

    %% Google Sign-In
    Choice -- "Continue with Google" --> GOnline{"Device Online?"}
    GOnline -- "No" --> PulseG["Pulse Offline Banner\n(Internet Required)"] --> LoginScreen
    GOnline -- "Yes" --> CredMan["Android Credential Manager\n(Google Account Picker)"]
    CredMan --> GToken{"ID Token\nReceived?"}
    GToken -- "No" --> GCancel["Show Cancelled Notice"] --> LoginScreen
    GToken -- "Yes" --> SupaGoogle["Exchange ID Token\nwith Supabase Auth"]
    SupaGoogle --> GOk{"Success?"}
    GOk -- "Yes" --> SaveGoogle["Upsert Profile + Save JWT"] --> CheckRole
    GOk -- "No" --> GErr["Show Floating Error"] --> LoginScreen

    %% Role Routing
    CheckRole -- "Admin" --> AdminDash["Open MainActivity\n(Manage · Tallies · Profile)"]
    CheckRole -- "Voter" --> VoterDash["Open MainActivity\n(Ballot · Results · Profile)"]
```

---

### 3.2 Student Voter Ballot Casting & Offline-First Sync Flowchart

```mermaid
flowchart TD
    Start(["Voter Opens Ballot Tab"]) --> HasLive{"Live Election\nAvailable?"}
    HasLive -- "No" --> EmptyState["Show Closed / No Active Ballot"]
    HasLive -- "Yes" --> AlreadyVoted{"Already Voted in\nThis Election?"}

    AlreadyVoted -- "Yes" --> LockedView["Show Locked Ballot Receipt\n(Cannot Vote Twice)"]
    AlreadyVoted -- "No" --> SelectCand["Select 1 Candidate\nPer Position Category"]

    SelectCand --> Review["Tap Review Ballot\n(ReviewBallotActivity)"]
    Review --> Confirm{"Confirm & Cast\nOfficial Ballot?"}
    Confirm -- "Change" --> SelectCand
    Confirm -- "Confirm" --> SaveSQLite["Save Votes to SQLite\n(is_synced = 0)"]

    SaveSQLite --> IsOnline{"Online with\nCloud Session?"}
    IsOnline -- "Yes" --> PushCloud["Push Votes to Supabase"]
    PushCloud --> PushOk{"Upload\nSucceeded?"}
    PushOk -- "Yes" --> MarkSynced["Mark is_synced = 1\nShow 'Official ballot submitted!'"]
    PushOk -- "No" --> KeepQueued["Keep Queued (is_synced = 0)\nShow Offline Saved Notice"]

    IsOnline -- "No" --> KeepQueued
    KeepQueued --> Reconnect(["Internet Reconnects\nor User Taps Sync Now"])
    Reconnect --> AutoSync["Background Auto-Sync\nPushes Queued Votes"]
    AutoSync --> MarkSynced

    MarkSynced --> CheckResults{"Admin Released\nOfficial Results?"}
    CheckResults -- "No" --> Sealed["Results Tab Shows\n'Official Results Are Sealed'"]
    CheckResults -- "Yes" --> ShowWinners["Results Tab Shows Official\nTallies & Category Winners"]
```

---

### 3.3 Admin Election Lifecycle Flowchart

```mermaid
flowchart TD
    Start(["Admin Opens Manage Tab"]) --> Action{"Admin Action"}

    Action -- "Create / Edit Draft" --> DraftScreen["EditDraftActivity\n(Status = DRAFT)"]
    DraftScreen --> EditDetails["Enter Title, Description,\nPositions & Candidates"]
    EditDetails --> PhotoChoice{"Upload Candidate\nPhoto?"}
    PhotoChoice -- "Yes" --> CompressUpload["Compress & Upload to\nSupabase Storage"]
    PhotoChoice -- "No" --> SaveOrPub
    CompressUpload --> SaveOrPub{"Save Draft or\nPublish & Lock?"}

    SaveOrPub -- "Save Draft" --> StayDraft["Save as DRAFT\n(Still Editable & Deletable)"]
    StayDraft --> Start

    SaveOrPub -- "Publish & Lock" --> GoLive["Set status = LIVE\nTrigger Permanently Locks\nPositions & Candidates"]
    GoLive --> LiveMonitor["Voters Can Cast Ballots\nAdmin Monitors Live Tallies\n(Hidden from Voters)"]

    LiveMonitor --> CloseVoting["Admin Taps 'Close Voting'\n(status = CLOSED)"]
    CloseVoting --> FinalReview["Voting Stopped\nAdmin Reviews Final Tallies"]
    FinalReview --> Release["Admin Taps 'Release Results'\n(results_released = true)"]
    Release --> PublicResults(["Official Winners Unlocked\nfor All Student Voters"])
```
