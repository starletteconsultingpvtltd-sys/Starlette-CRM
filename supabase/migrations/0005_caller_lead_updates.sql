-- Allow a Caller to update only lead rows currently assigned to their authenticated profile.
-- Caller Android updates status, notes, callback_at and converted_at.
drop policy if exists "leads_caller_update_own" on public.leads;
create policy "leads_caller_update_own" on public.leads
for update to authenticated
using (assigned_to = (select auth.uid()))
with check (assigned_to = (select auth.uid()));

grant update on public.leads to authenticated;
