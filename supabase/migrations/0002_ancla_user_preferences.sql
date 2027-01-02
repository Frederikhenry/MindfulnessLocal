-- Optional Multi-Device Continuity for Non-Sensitive Habit Preferences
-- Syncs weekly_goal_days (3..7) and show_gratitude_capsule strictly per authenticated user.
-- Zero secrets, tokens, or local notification alarm schedules are stored here.

create table if not exists public.user_preferences (
    user_id uuid primary key default auth.uid() references auth.users(id) on delete cascade,
    weekly_goal_days integer not null default 4 check (weekly_goal_days between 3 and 7),
    show_gratitude_capsule boolean not null default true,
    updated_at timestamptz not null default pg_catalog.timezone('utc', pg_catalog.now())
);

create or replace function public.ancla_touch_user_preferences_updated_at()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
    if new.updated_at is null then
        new.updated_at = pg_catalog.timezone('utc', pg_catalog.now());
    end if;
    return new;
end;
$$;

drop trigger if exists trg_user_preferences_touch on public.user_preferences;
create trigger trg_user_preferences_touch
before insert or update on public.user_preferences
for each row execute function public.ancla_touch_user_preferences_updated_at();

revoke all on public.user_preferences from anon;
grant select, insert, update, delete on public.user_preferences to authenticated;

alter table public.user_preferences enable row level security;

drop policy if exists ancla_owner_user_preferences on public.user_preferences;
create policy ancla_owner_user_preferences on public.user_preferences
for all to authenticated
using ((select auth.uid()) = user_id)
with check ((select auth.uid()) = user_id);

alter table public.user_preferences replica identity full;

do $$
begin
    if not exists (
        select 1
        from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'user_preferences'
    ) then
        execute 'alter publication supabase_realtime add table public.user_preferences';
    end if;
end;
$$;
