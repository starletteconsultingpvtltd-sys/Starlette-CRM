-- Admin-only targeted deletes for records removed from the Android CRM.
-- Never reconcile by absence from a snapshot: callers must provide exact source IDs.
create or replace function public.admin_delete_legacy_records(p_kind text, p_keys text[])
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  removed integer := 0;
  key_count integer := 0;
begin
  if auth.uid() is null or not public.is_crm_admin() then
    raise exception 'Only an active CRM Admin can delete CRM records.';
  end if;
  if p_kind is null or p_kind not in ('project','team','lead') then
    raise exception 'Unsupported CRM record type.';
  end if;
  if p_keys is null or cardinality(p_keys) = 0 then
    return jsonb_build_object('kind',p_kind,'deleted',0);
  end if;
  if cardinality(p_keys) > 500 or exists (
    select 1 from unnest(p_keys) as x(key) where x.key is null or btrim(x.key) = ''
  ) then
    raise exception 'Invalid or excessive CRM delete key list.';
  end if;
  select count(distinct x.key) into key_count from unnest(p_keys) as x(key);

  if p_kind = 'lead' then
    delete from public.leads
    where legacy_key = any(p_keys) or client_id = any(p_keys);
  elsif p_kind = 'team' then
    -- Assignment.team_id uses ON DELETE SET NULL; the caller's project-level
    -- assignment remains intact.
    delete from public.teams where legacy_key = any(p_keys);
  elsif p_kind = 'project' then
    -- Local UI checks for leads, but enforce the same rule against cloud state:
    -- never let a stale local snapshot cascade-delete remote leads.
    if exists (
      select 1 from public.leads l
      join public.projects p on p.id = l.project_id
      where p.legacy_key = any(array(select 'project:' || x.key from unnest(p_keys) as x(key)))
    ) then
      raise exception 'Project still has cloud leads. Remove or reassign those leads before deleting the project.';
    end if;
    -- With no cloud leads, project FKs safely cascade through its teams and assignments.
    delete from public.projects where legacy_key = any(
      array(select 'project:' || x.key from unnest(p_keys) as x(key))
    );
  end if;
  get diagnostics removed = row_count;
  return jsonb_build_object('kind',p_kind,'requested',key_count,'deleted',removed);
end;
$$;

revoke all on function public.admin_delete_legacy_records(text,text[]) from public, anon;
grant execute on function public.admin_delete_legacy_records(text,text[]) to authenticated;
