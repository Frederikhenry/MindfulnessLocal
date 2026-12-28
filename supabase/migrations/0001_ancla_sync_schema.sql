-- Ancla Multi-Device Offline-First Sync Schema for Supabase Postgres
-- Strict Row Level Security (RLS), composite per-user keys, server_updated_at cursors, and Realtime.

create or replace function public.ancla_touch_server_updated_at()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
    new.server_updated_at = pg_catalog.timezone('utc', pg_catalog.now());
    return new;
end;
$$;

create table if not exists public.catalog_items (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    category text not null,
    canonical_key text not null,
    display_name text not null,
    description text null,
    is_system boolean not null default false,
    is_active boolean not null default true,
    sort_order integer not null default 0,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    unique (user_id, category, canonical_key)
);

create table if not exists public.tags (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    normalized_name text not null,
    display_name text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    unique (user_id, normalized_name)
);

create table if not exists public.meditation_sessions (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    local_date text not null,
    started_at timestamptz null,
    ended_at timestamptz null,
    time_precision text not null,
    zone_id text not null,
    planned_duration_seconds bigint null,
    actual_duration_seconds bigint null,
    technique_id text null,
    status text not null,
    short_note text null,
    gratitude_text text null,
    source text not null,
    source_reference text null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    deleted_at timestamptz null,
    schema_version text not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    foreign key (user_id, technique_id) references public.catalog_items(user_id, id) on delete set null
);

create table if not exists public.session_assessments (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    session_id text not null,
    moment text not null,
    mood_score integer null check (mood_score is null or (mood_score >= 0 and mood_score <= 10)),
    stress_score integer null check (stress_score is null or (stress_score >= 0 and stress_score <= 10)),
    anxiety_score integer null check (anxiety_score is null or (anxiety_score >= 0 and anxiety_score <= 10)),
    energy_score integer null check (energy_score is null or (energy_score >= 0 and energy_score <= 10)),
    mental_noise_score integer null check (mental_noise_score is null or (mental_noise_score >= 0 and mental_noise_score <= 10)),
    focus_score integer null check (focus_score is null or (focus_score >= 0 and focus_score <= 10)),
    scale_version integer not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    unique (user_id, session_id, moment),
    foreign key (user_id, session_id) references public.meditation_sessions(user_id, id) on delete cascade
);

create table if not exists public.session_observations (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    session_id text not null,
    category text not null,
    catalog_item_id text null,
    raw_text text null,
    is_primary boolean not null,
    intensity integer null check (intensity is null or (intensity >= 0 and intensity <= 10)),
    source text not null,
    created_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    foreign key (user_id, session_id) references public.meditation_sessions(user_id, id) on delete cascade,
    foreign key (user_id, catalog_item_id) references public.catalog_items(user_id, id) on delete set null
);

create table if not exists public.session_tags (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    session_id text not null,
    tag_id text not null,
    created_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, session_id, tag_id),
    foreign key (user_id, session_id) references public.meditation_sessions(user_id, id) on delete cascade,
    foreign key (user_id, tag_id) references public.tags(user_id, id) on delete cascade
);

create table if not exists public.sync_tombstones (
    user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
    id text not null,
    entity_table text not null,
    record_id text not null,
    deleted_at timestamptz not null,
    server_updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now()),
    primary key (user_id, id),
    unique (user_id, entity_table, record_id)
);

-- Indexes for incremental cursor sync & foreign key lookups
create index if not exists idx_catalog_items_sync on public.catalog_items (user_id, server_updated_at);
create index if not exists idx_tags_sync on public.tags (user_id, server_updated_at);
create index if not exists idx_meditation_sessions_sync on public.meditation_sessions (user_id, server_updated_at);
create index if not exists idx_meditation_sessions_technique on public.meditation_sessions (user_id, technique_id) where technique_id is not null;
create index if not exists idx_session_assessments_sync on public.session_assessments (user_id, server_updated_at);
create index if not exists idx_session_observations_sync on public.session_observations (user_id, server_updated_at);
create index if not exists idx_session_observations_session on public.session_observations (user_id, session_id);
create index if not exists idx_session_observations_catalog on public.session_observations (user_id, catalog_item_id) where catalog_item_id is not null;
create index if not exists idx_session_tags_sync on public.session_tags (user_id, server_updated_at);
create index if not exists idx_session_tags_tag on public.session_tags (user_id, tag_id);
create index if not exists idx_sync_tombstones_sync on public.sync_tombstones (user_id, server_updated_at);

-- Server timestamp triggers
drop trigger if exists trg_catalog_items_touch on public.catalog_items;
create trigger trg_catalog_items_touch before insert or update on public.catalog_items
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_tags_touch on public.tags;
create trigger trg_tags_touch before insert or update on public.tags
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_meditation_sessions_touch on public.meditation_sessions;
create trigger trg_meditation_sessions_touch before insert or update on public.meditation_sessions
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_session_assessments_touch on public.session_assessments;
create trigger trg_session_assessments_touch before insert or update on public.session_assessments
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_session_observations_touch on public.session_observations;
create trigger trg_session_observations_touch before insert or update on public.session_observations
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_session_tags_touch on public.session_tags;
create trigger trg_session_tags_touch before insert or update on public.session_tags
for each row execute function public.ancla_touch_server_updated_at();

drop trigger if exists trg_sync_tombstones_touch on public.sync_tombstones;
create trigger trg_sync_tombstones_touch before insert or update on public.sync_tombstones
for each row execute function public.ancla_touch_server_updated_at();

-- Strict least-privilege table grants & Row Level Security (only authenticated owner can read/write own records)
revoke all on public.catalog_items, public.tags, public.meditation_sessions, public.session_assessments, public.session_observations, public.session_tags, public.sync_tombstones from anon;
grant select, insert, update, delete on public.catalog_items, public.tags, public.meditation_sessions, public.session_assessments, public.session_observations, public.session_tags, public.sync_tombstones to authenticated;

alter table public.catalog_items enable row level security;
alter table public.tags enable row level security;
alter table public.meditation_sessions enable row level security;
alter table public.session_assessments enable row level security;
alter table public.session_observations enable row level security;
alter table public.session_tags enable row level security;
alter table public.sync_tombstones enable row level security;

drop policy if exists ancla_owner_catalog_items on public.catalog_items;
create policy ancla_owner_catalog_items on public.catalog_items
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_tags on public.tags;
create policy ancla_owner_tags on public.tags
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_meditation_sessions on public.meditation_sessions;
create policy ancla_owner_meditation_sessions on public.meditation_sessions
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_session_assessments on public.session_assessments;
create policy ancla_owner_session_assessments on public.session_assessments
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_session_observations on public.session_observations;
create policy ancla_owner_session_observations on public.session_observations
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_session_tags on public.session_tags;
create policy ancla_owner_session_tags on public.session_tags
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

drop policy if exists ancla_owner_sync_tombstones on public.sync_tombstones;
create policy ancla_owner_sync_tombstones on public.sync_tombstones
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

-- Realtime replication
alter table public.catalog_items replica identity full;
alter table public.tags replica identity full;
alter table public.meditation_sessions replica identity full;
alter table public.session_assessments replica identity full;
alter table public.session_observations replica identity full;
alter table public.session_tags replica identity full;
alter table public.sync_tombstones replica identity full;

do $$
declare
    tbl text;
begin
    foreach tbl in array array[
        'catalog_items',
        'tags',
        'meditation_sessions',
        'session_assessments',
        'session_observations',
        'session_tags',
        'sync_tombstones'
    ]
    loop
        if not exists (
            select 1
            from pg_publication_tables
            where pubname = 'supabase_realtime'
              and schemaname = 'public'
              and tablename = tbl
        ) then
            execute format('alter publication supabase_realtime add table public.%I', tbl);
        end if;
    end loop;
end;
$$;
