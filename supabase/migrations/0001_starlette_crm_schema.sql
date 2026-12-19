-- STARLETTE CRM Supabase schema
-- Apply in Supabase SQL Editor. This migration creates tables and RLS policies.
-- It deliberately does NOT create an admin user or expose service-role credentials.

create extension if not exists pgcrypto;

do $$ begin
  create type public.crm_role as enum ('Admin', 'Team Lead', 'Caller');
exception when duplicate_object then null; end $$;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  full_name text not null,
  role public.crm_role not null default 'Caller',
  active boolean not null default true,
  target integer not null default 0 check (target >= 0),
  permissions jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.projects (
  id uuid primary key default gen_random_uuid(),
  name text not null unique,
  client text not null default '',
  status text not null default 'Active',
  owner_team_lead_id uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.teams (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  team_lead_id uuid not null references public.profiles(id) on delete restrict,
  project_id uuid not null references public.projects(id) on delete cascade,
  created_at timestamptz not null default now(),
  unique (name, team_lead_id, project_id)
);

create table if not exists public.leads (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  phone text not null default '',
  project_id uuid not null references public.projects(id) on delete cascade,
  notes text not null default '',
  status text not null default 'New',
  assigned_to uuid references public.profiles(id) on delete set null,
  callback_at timestamptz,
  converted_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.assignments (
  id uuid primary key default gen_random_uuid(),
  caller_id uuid not null references public.profiles(id) on delete cascade,
  team_lead_id uuid not null references public.profiles(id) on delete cascade,
  project_id uuid not null references public.projects(id) on delete cascade,
  team_id uuid references public.teams(id) on delete set null,
  lead_id uuid not null references public.leads(id) on delete cascade,
  created_at timestamptz not null default now(),
  unique (lead_id)
);

create table if not exists public.team_notices (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  message text not null,
  audience text not null default 'All',
  created_by uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.attendance (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  work_date date not null default current_date,
  check_in timestamptz not null default now(),
  check_out timestamptz,
  break_start timestamptz,
  break_ms bigint not null default 0 check (break_ms >= 0),
  created_at timestamptz not null default now(),
  unique (user_id, work_date)
);

create table if not exists public.audit_log (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid references public.profiles(id) on delete set null,
  action text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists idx_projects_owner on public.projects(owner_team_lead_id);
create index if not exists idx_teams_lead_project on public.teams(team_lead_id, project_id);
create index if not exists idx_leads_project_status on public.leads(project_id, status);
create index if not exists idx_leads_assigned_to on public.leads(assigned_to);
create index if not exists idx_leads_callback on public.leads(callback_at) where callback_at is not null;
create index if not exists idx_assignments_caller on public.assignments(caller_id);
create index if not exists idx_assignments_team_lead on public.assignments(team_lead_id);
create index if not exists idx_attendance_user_date on public.attendance(user_id, work_date desc);
create index if not exists idx_audit_created on public.audit_log(created_at desc);

create or replace function public.current_crm_role()
returns public.crm_role
language sql stable security definer
set search_path = ''
as $$
  select p.role from public.profiles p
  where p.id = (select auth.uid()) and p.active = true
$$;

create or replace function public.is_crm_admin()
returns boolean
language sql stable security definer
set search_path = ''
as $$
  select coalesce(public.current_crm_role() = 'Admin'::public.crm_role, false)
$$;

create or replace function public.is_crm_team_lead()
returns boolean
language sql stable security definer
set search_path = ''
as $$
  select coalesce(public.current_crm_role() = 'Team Lead'::public.crm_role, false)
$$;

create or replace function public.can_access_project(project_uuid uuid)
returns boolean
language sql stable security definer
set search_path = ''
as $$
  select public.is_crm_admin()
    or exists (
      select 1 from public.projects p
      where p.id = project_uuid and p.owner_team_lead_id = (select auth.uid())
    )
    or exists (
      select 1 from public.teams t
      where t.project_id = project_uuid and t.team_lead_id = (select auth.uid())
    )
    or exists (
      select 1 from public.assignments a
      where a.project_id = project_uuid and a.caller_id = (select auth.uid())
    )
$$;

create or replace function public.can_manage_team(team_uuid uuid)
returns boolean
language sql stable security definer
set search_path = ''
as $$
  select public.is_crm_admin()
    or exists (
      select 1 from public.teams t
      where t.id = team_uuid and t.team_lead_id = (select auth.uid())
    )
$$;

alter table public.profiles enable row level security;
alter table public.projects enable row level security;
alter table public.teams enable row level security;
alter table public.leads enable row level security;
alter table public.assignments enable row level security;
alter table public.team_notices enable row level security;
alter table public.attendance enable row level security;
alter table public.audit_log enable row level security;

-- Profiles: users may read their own profile; Admin can manage all profiles.
create policy "profiles_read_self_or_admin" on public.profiles
for select to authenticated
using (id = (select auth.uid()) or public.is_crm_admin()
  or (public.is_crm_team_lead() and exists (
    select 1 from public.teams t where t.team_lead_id = (select auth.uid())
      and exists (select 1 from public.assignments a where a.team_id = t.id and a.caller_id = profiles.id)
  )));
create policy "profiles_admin_insert" on public.profiles
for insert to authenticated with check (public.is_crm_admin());
create policy "profiles_admin_update" on public.profiles
for update to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());
create policy "profiles_admin_delete" on public.profiles
for delete to authenticated using (public.is_crm_admin());

create policy "projects_read_scoped" on public.projects
for select to authenticated using (public.can_access_project(id));
create policy "projects_admin_all" on public.projects
for all to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());

create policy "teams_read_scoped" on public.teams
for select to authenticated using (public.is_crm_admin() or team_lead_id = (select auth.uid())
  or exists (select 1 from public.assignments a where a.team_id = teams.id and a.caller_id = (select auth.uid())));
create policy "teams_admin_all" on public.teams
for all to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());

create policy "leads_read_scoped" on public.leads
for select to authenticated using (
  public.is_crm_admin()
  or assigned_to = (select auth.uid())
  or public.can_access_project(project_id)
);
create policy "leads_admin_all" on public.leads
for all to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());
create policy "leads_team_lead_update" on public.leads
for update to authenticated using (public.is_crm_team_lead() and public.can_access_project(project_id))
with check (public.is_crm_team_lead() and public.can_access_project(project_id));

create policy "assignments_read_scoped" on public.assignments
for select to authenticated using (
  public.is_crm_admin() or caller_id = (select auth.uid()) or team_lead_id = (select auth.uid())
);
create policy "assignments_admin_all" on public.assignments
for all to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());

create policy "notices_read_authenticated" on public.team_notices
for select to authenticated using (
  public.is_crm_admin() or audience = 'All'
  or exists (select 1 from public.teams t where t.team_lead_id = (select auth.uid()) and audience = t.id::text)
  or exists (select 1 from public.assignments a where a.caller_id = (select auth.uid()) and audience = a.team_id::text)
);
create policy "notices_admin_all" on public.team_notices
for all to authenticated using (public.is_crm_admin()) with check (public.is_crm_admin());

create policy "attendance_read_scoped" on public.attendance
for select to authenticated using (public.is_crm_admin() or user_id = (select auth.uid())
  or (public.is_crm_team_lead() and exists (
    select 1 from public.assignments a
    where a.caller_id = attendance.user_id and a.team_lead_id = (select auth.uid())
  )));
create policy "attendance_insert_self_or_admin" on public.attendance
for insert to authenticated with check (user_id = (select auth.uid()) or public.is_crm_admin());
create policy "attendance_update_self_or_admin" on public.attendance
for update to authenticated using (user_id = (select auth.uid()) or public.is_crm_admin())
with check (user_id = (select auth.uid()) or public.is_crm_admin());

create policy "audit_admin_read" on public.audit_log
for select to authenticated using (public.is_crm_admin());
create policy "audit_authenticated_insert" on public.audit_log
for insert to authenticated with check (actor_id = (select auth.uid()));

-- Prevent normal authenticated clients from changing role fields through direct profile updates.
revoke all on public.profiles from anon;
revoke all on public.projects, public.teams, public.leads, public.assignments,
  public.team_notices, public.attendance, public.audit_log from anon;
grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.projects, public.teams, public.leads,
  public.assignments, public.team_notices, public.attendance, public.audit_log to authenticated;
