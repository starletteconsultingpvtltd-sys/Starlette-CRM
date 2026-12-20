-- Stable device-side lead IDs let Android records map to database UUIDs safely.
alter table public.leads add column if not exists client_id text;
create unique index if not exists idx_leads_client_id on public.leads(client_id) where client_id is not null;

-- Team Leads may create and update leads only inside projects they own.
drop policy if exists "leads_team_lead_insert" on public.leads;
create policy "leads_team_lead_insert" on public.leads
for insert to authenticated
with check (public.is_crm_team_lead() and public.can_access_project(project_id));

-- Team Leads may maintain caller assignments only for their own projects/teams.
drop policy if exists "assignments_team_lead_manage" on public.assignments;
create policy "assignments_team_lead_manage" on public.assignments
for all to authenticated
using (public.is_crm_team_lead() and team_lead_id = (select auth.uid())
  and public.can_access_project(project_id))
with check (public.is_crm_team_lead() and team_lead_id = (select auth.uid())
  and public.can_access_project(project_id));
