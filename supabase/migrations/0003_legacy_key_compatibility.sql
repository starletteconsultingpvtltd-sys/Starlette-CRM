-- STARLETTE CRM: compatibility keys for safely migrating the Android app's
-- existing SharedPreferences records into the UUID-based relational schema.
--
-- The Android app currently identifies projects by name and teams/leads by
-- legacy string IDs. Keep the database UUID primary keys and foreign keys;
-- use legacy_key only as an idempotent import/upsert key. Never cast legacy
-- timestamp IDs to UUIDs and never replace auth profile UUIDs.

alter table public.projects
  add column if not exists legacy_key text;

alter table public.teams
  add column if not exists legacy_key text;

alter table public.leads
  add column if not exists legacy_key text;

-- Projects have no separate ID in the current Android model, so their current
-- stable natural key is the exact project name. Prefix the value to avoid
-- collisions with keys used by other entity types.
update public.projects
set legacy_key = 'project:' || name
where legacy_key is null;

-- Partial unique indexes preserve compatibility with existing rows that do
-- not yet have an imported legacy key.
create unique index if not exists uq_projects_legacy_key
  on public.projects (legacy_key)
  where legacy_key is not null;

create unique index if not exists uq_teams_legacy_key
  on public.teams (legacy_key)
  where legacy_key is not null;

create unique index if not exists uq_leads_legacy_key
  on public.leads (legacy_key)
  where legacy_key is not null;

comment on column public.projects.legacy_key is
  'Stable source-app key used for idempotent migration; current Android key is project:<exact name>.';
comment on column public.teams.legacy_key is
  'Original Android Team.id string; retained separately from the database UUID primary key.';
comment on column public.leads.legacy_key is
  'Original Android CrmLead.id string; retained separately from the database UUID primary key.';
