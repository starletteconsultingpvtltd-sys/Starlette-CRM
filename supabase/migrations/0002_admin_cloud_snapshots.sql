-- STARLETTE CRM: secure Admin cloud backup snapshots.
-- Apply this migration in Supabase SQL Editor before using Sync Cloud Backup.
create table if not exists public.admin_data_snapshots (
  owner_id uuid primary key references public.profiles(id) on delete cascade,
  snapshot jsonb not null,
  updated_at timestamptz not null default now()
);

alter table public.admin_data_snapshots enable row level security;

drop policy if exists "admin_snapshot_admin_all" on public.admin_data_snapshots;
create policy "admin_snapshot_admin_all"
on public.admin_data_snapshots
for all
to authenticated
using (public.is_crm_admin() and owner_id = (select auth.uid()))
with check (public.is_crm_admin() and owner_id = (select auth.uid()));

grant select, insert, update on public.admin_data_snapshots to authenticated;
