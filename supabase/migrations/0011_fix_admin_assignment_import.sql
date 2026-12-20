-- Correct Admin legacy import mapping for caller-to-project/team assignments.
-- Local Assignment.leadId is a Team Lead profile ID; cloud assignments are lead-level.
-- STARLETTE CRM: Admin-only, transactional import from the app's local backup.
-- Keeps existing UUID primary keys and uses legacy_key to make repeat imports safe.

create or replace function public.crm_try_uuid(value text)
returns uuid
language plpgsql
immutable
set search_path = ''
as $$
begin
  if value is null or value !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' then
    return null;
  end if;
  return value::uuid;
exception when others then
  return null;
end;
$$;

create or replace function public.crm_try_timestamptz(value text)
returns timestamptz
language plpgsql
immutable
set search_path = ''
as $$
begin
  if value is null or btrim(value) = '' then return null; end if;
  return value::timestamptz;
exception when others then
  return null;
end;
$$;

create or replace function public.admin_import_legacy_snapshot(p_snapshot jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  item jsonb;
  project_row public.projects%rowtype;
  team_row public.teams%rowtype;
  lead_row public.leads%rowtype;
  project_uuid uuid;
  team_uuid uuid;
  lead_uuid uuid;
  caller_uuid uuid;
  lead_owner_uuid uuid;
  imported_projects integer := 0;
  imported_teams integer := 0;
  imported_leads integer := 0;
  imported_assignments integer := 0;
  skipped integer := 0;
  legacy text;
begin
  if auth.uid() is null or not public.is_crm_admin() then
    raise exception 'Only an active CRM Admin can import local backup data.';
  end if;
  if jsonb_typeof(p_snapshot) <> 'object'
     or p_snapshot->>'app' <> 'STARLETTE_CRM'
     or coalesce((p_snapshot->>'version')::integer, 0) <> 1 then
    raise exception 'Invalid STARLETTE CRM backup format.';
  end if;

  -- Projects are keyed by exact name in the current Android model.
  for item in select value from jsonb_array_elements(coalesce(p_snapshot->'projects','[]'::jsonb))
  loop
    legacy := 'project:' || coalesce(item->>'name','');
    if legacy = 'project:' then skipped := skipped + 1; continue; end if;
    lead_owner_uuid := public.crm_try_uuid(item->>'leadId');
    if lead_owner_uuid is not null and not exists (
      select 1 from public.profiles p where p.id=lead_owner_uuid and p.role='Team Lead' and p.active
    ) then lead_owner_uuid := null; end if;
    insert into public.projects(name,client,status,owner_team_lead_id,legacy_key)
    values (item->>'name',coalesce(item->>'client',''),coalesce(item->>'status','Active'),lead_owner_uuid,legacy)
    on conflict (name) do update set
      client=excluded.client,status=excluded.status,
      owner_team_lead_id=coalesce(excluded.owner_team_lead_id,public.projects.owner_team_lead_id),
      legacy_key=coalesce(public.projects.legacy_key,excluded.legacy_key),
      updated_at=now()
    returning id into project_uuid;
    imported_projects := imported_projects + 1;
  end loop;

  -- Teams retain their original app string ID in legacy_key.
  for item in select value from jsonb_array_elements(coalesce(p_snapshot->'teams','[]'::jsonb))
  loop
    legacy := nullif(item->>'id','');
    project_uuid := null;
    select id into project_uuid from public.projects where name=item->>'projectName';
    lead_owner_uuid := public.crm_try_uuid(item->>'leadId');
    if legacy is null or project_uuid is null or lead_owner_uuid is null
       or not exists(select 1 from public.profiles p where p.id=lead_owner_uuid and p.role='Team Lead' and p.active) then
      skipped := skipped + 1; continue;
    end if;
    insert into public.teams(name,team_lead_id,project_id,legacy_key)
    values(coalesce(item->>'name','Team'),lead_owner_uuid,project_uuid,legacy)
    on conflict (legacy_key) where legacy_key is not null
    do update set name=excluded.name,team_lead_id=excluded.team_lead_id,project_id=excluded.project_id
    returning * into team_row;
    imported_teams := imported_teams + 1;
  end loop;

  -- Leads use the legacy app ID; unresolved assignees remain unassigned.
  for item in select value from jsonb_array_elements(coalesce(p_snapshot->'leads','[]'::jsonb))
  loop
    legacy := nullif(item->>'id','');
    project_uuid := null;
    select id into project_uuid from public.projects where name=item->>'projectName';
    caller_uuid := public.crm_try_uuid(item->>'assignedTo');
    if caller_uuid is not null and not exists(select 1 from public.profiles p where p.id=caller_uuid and p.active) then caller_uuid := null; end if;
    if legacy is null or project_uuid is null then skipped := skipped + 1; continue; end if;
    insert into public.leads(name,phone,project_id,notes,status,assigned_to,callback_at,converted_at,legacy_key)
    values(coalesce(item->>'name',''),coalesce(item->>'phone',''),project_uuid,
      coalesce(item->>'notes',''),coalesce(item->>'status','New'),caller_uuid,
      public.crm_try_timestamptz(item->>'callbackAt'),
      public.crm_try_timestamptz(item->>'convertedAt'),legacy)
    on conflict (legacy_key) where legacy_key is not null
    do update set name=excluded.name,phone=excluded.phone,project_id=excluded.project_id,
      notes=excluded.notes,status=excluded.status,assigned_to=excluded.assigned_to,
      callback_at=excluded.callback_at,converted_at=excluded.converted_at,updated_at=now()
    returning id into lead_uuid;
    imported_leads := imported_leads + 1;
  end loop;

  -- Local assignment rows link a Caller to a Team Lead/project/team.
  -- The cloud table is lead-level, so expand each local assignment across
  -- that Caller’s leads in the selected project instead of treating the
  -- Team Lead profile ID as a lead legacy key.
  for item in select value from jsonb_array_elements(coalesce(p_snapshot->'assignments','[]'::jsonb))
  loop
    caller_uuid := public.crm_try_uuid(item->>'userId');
    lead_owner_uuid := public.crm_try_uuid(item->>'leadId');
    project_uuid := null;
    select id into project_uuid from public.projects where name=item->>'projectName';
    team_uuid := null;
    select id into team_uuid from public.teams where legacy_key=nullif(item->>'teamId','');

    if caller_uuid is null or project_uuid is null or lead_owner_uuid is null
       or not exists(select 1 from public.profiles p where p.id=caller_uuid and p.role='Caller' and p.active)
       or not exists(select 1 from public.profiles p where p.id=lead_owner_uuid and p.role='Team Lead' and p.active)
       or not exists(select 1 from public.projects p where p.id=project_uuid and p.owner_team_lead_id=lead_owner_uuid)
       or (team_uuid is not null and not exists(
         select 1 from public.teams t where t.id=team_uuid and t.project_id=project_uuid and t.team_lead_id=lead_owner_uuid
       )) then
      skipped := skipped + 1; continue;
    end if;

    for lead_row in
      select l.* from public.leads l
      where l.project_id=project_uuid and l.assigned_to=caller_uuid
    loop
      insert into public.assignments(caller_id,team_lead_id,project_id,team_id,lead_id)
      values(caller_uuid,lead_owner_uuid,project_uuid,team_uuid,lead_row.id)
      on conflict (lead_id) do update set caller_id=excluded.caller_id,
        team_lead_id=excluded.team_lead_id,project_id=excluded.project_id,team_id=excluded.team_id;
      imported_assignments := imported_assignments + 1;
    end loop;
  end loop;

  return jsonb_build_object(
    'projects',imported_projects,'teams',imported_teams,'leads',imported_leads,
    'assignments',imported_assignments,'skipped',skipped
  );
end;
$$;

revoke all on function public.admin_import_legacy_snapshot(jsonb) from public, anon;
grant execute on function public.admin_import_legacy_snapshot(jsonb) to authenticated;
