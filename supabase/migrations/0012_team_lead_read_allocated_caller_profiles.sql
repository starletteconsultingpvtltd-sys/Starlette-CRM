-- Let a Team Lead read profiles of Callers allocated to their projects,
-- including project-level allocations where team_id is NULL.
drop policy if exists "profiles_read_self_or_admin" on public.profiles;
create policy "profiles_read_self_or_admin" on public.profiles
for select to authenticated
using (
  id = (select auth.uid())
  or public.is_crm_admin()
  or (
    public.is_crm_team_lead()
    and exists (
      select 1 from public.assignments a
      where a.team_lead_id = (select auth.uid())
        and a.caller_id = profiles.id
    )
  )
);
