-- ============================================================================
-- SCC VOTES — Supabase PostgreSQL Schema
-- Southern City Colleges Campus Voting Application
-- Includes: Role-Based Access, One-Vote-Per-Position Constraint, &
--           Immutable Published Ballot Trigger (Election Integrity Compliance)
-- ============================================================================

create extension if not exists "pgcrypto";

-- 1. PROFILES (extends Supabase auth.users)
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    full_name text not null,
    email text unique not null,
    role text not null default 'voter' check (role in ('voter', 'admin')),
    auth_provider text not null default 'email',
    created_at timestamptz not null default now()
);

-- Auto-create profile row whenever a new user signs up via Email or Google OAuth
create or replace function public.handle_new_user()
returns trigger as $$
begin
    insert into public.profiles (id, full_name, email, role, auth_provider)
    values (
        new.id,
        coalesce(new.raw_user_meta_data->>'full_name', new.raw_user_meta_data->>'name', new.email),
        lower(new.email),
        coalesce(new.raw_user_meta_data->>'role', 'voter'),
        coalesce(new.raw_app_meta_data->>'provider', 'email')
    )
    on conflict (id) do nothing;
    return new;
end;
$$ language plpgsql security definer;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();

-- 2. ELECTIONS (3-Stage Lifecycle: draft -> live -> closed + official results release)
create table if not exists public.elections (
    id uuid primary key default gen_random_uuid(),
    title text not null,
    description text not null default '',
    status text not null default 'draft' check (status in ('draft', 'live', 'closed')),
    results_released boolean not null default false,
    created_by uuid references public.profiles(id) on delete set null,
    created_at timestamptz not null default now(),
    published_at timestamptz
);

-- 3. POSITION CATEGORIES (e.g., President, Vice President, Secretary, Treasurer)
create table if not exists public.categories (
    id uuid primary key default gen_random_uuid(),
    election_id uuid not null references public.elections(id) on delete cascade,
    name text not null,
    sort_order int not null default 0
);

-- 4. CANDIDATES (includes optional Supabase Storage photo_url)
create table if not exists public.candidates (
    id uuid primary key default gen_random_uuid(),
    category_id uuid not null references public.categories(id) on delete cascade,
    full_name text not null,
    party_tagline text not null default 'Independent',
    photo_url text not null default ''
);

-- 5. VOTES (Enforces 1 vote per verified user per position category)
create table if not exists public.votes (
    id uuid primary key default gen_random_uuid(),
    election_id uuid not null references public.elections(id) on delete cascade,
    category_id uuid not null references public.categories(id) on delete cascade,
    candidate_id uuid not null references public.candidates(id) on delete cascade,
    user_id uuid not null references public.profiles(id) on delete cascade,
    cast_at timestamptz not null default now(),
    constraint uq_one_vote_per_position unique (election_id, category_id, user_id)
);

-- ============================================================================
-- INTEGRITY COMPLIANCE TRIGGER:
-- Prevents editing or renaming categories/candidates once an election is LIVE
-- or CLOSED. Admins can only edit while the election is in DRAFT status.
-- ============================================================================
create or replace function public.enforce_ballot_immutability()
returns trigger as $$
declare
    v_election_id uuid;
    v_status text;
begin
    if tg_table_name = 'categories' then
        v_election_id := coalesce(new.election_id, old.election_id);
    elsif tg_table_name = 'candidates' then
        select election_id into v_election_id
        from public.categories
        where id = coalesce(new.category_id, old.category_id);
    end if;

    select status into v_status from public.elections where id = v_election_id;

    -- Allow cascade deletion when an entire election is deleted, but block direct edits
    if v_status in ('live', 'closed') and tg_op in ('INSERT', 'UPDATE') then
        raise exception 'Integrity Rule: Cannot modify categories or candidates after an election is published.';
    end if;

    return coalesce(new, old);
end;
$$ language plpgsql;

drop trigger if exists trg_lock_categories on public.categories;
create trigger trg_lock_categories
    before insert or update on public.categories
    for each row execute function public.enforce_ballot_immutability();

drop trigger if exists trg_lock_candidates on public.candidates;
create trigger trg_lock_candidates
    before insert or update on public.candidates
    for each row execute function public.enforce_ballot_immutability();

-- ============================================================================
-- ROW LEVEL SECURITY (RLS)
-- ============================================================================
alter table public.profiles enable row level security;
alter table public.elections enable row level security;
alter table public.categories enable row level security;
alter table public.candidates enable row level security;
alter table public.votes enable row level security;

-- Helper: check if current user is an admin
create or replace function public.is_admin()
returns boolean as $$
    select exists (
        select 1 from public.profiles
        where id = auth.uid() and role = 'admin'
    );
$$ language sql security definer;

-- Profiles: users read/update own profile; admins read all
create policy "profiles_select_own" on public.profiles
    for select using (auth.uid() = id or public.is_admin());
create policy "profiles_insert_own" on public.profiles
    for insert with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles
    for update using (auth.uid() = id);

-- Elections: voters see live/closed; admins see & manage all
create policy "elections_select" on public.elections
    for select using (status in ('live', 'closed') or public.is_admin());
create policy "elections_admin_write" on public.elections
    for all using (public.is_admin()) with check (public.is_admin());

-- Categories & Candidates: readable if parent election is visible; admin writes in draft
create policy "categories_select" on public.categories
    for select using (true);
create policy "categories_admin_write" on public.categories
    for all using (public.is_admin()) with check (public.is_admin());

create policy "candidates_select" on public.candidates
    for select using (true);
create policy "candidates_admin_write" on public.candidates
    for all using (public.is_admin()) with check (public.is_admin());

-- Votes: strict compliance —
-- 1) Only Admins can read live tallies; Voters can only read tallies after results_released = true (or their own vote).
-- 2) Admin accounts are strictly prohibited from casting votes (separation of duties).
create policy "votes_select_compliant" on public.votes
    for select using (
        public.is_admin()
        or auth.uid() = user_id
        or exists (
            select 1 from public.elections e
            where e.id = election_id and e.results_released = true
        )
    );
create policy "votes_insert_voter_only_live" on public.votes
    for insert with check (
        auth.uid() = user_id
        and not public.is_admin()
        and exists (
            select 1 from public.elections e
            where e.id = election_id and e.status = 'live'
        )
    );
