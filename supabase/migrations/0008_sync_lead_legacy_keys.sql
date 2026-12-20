-- Keep Android client IDs and legacy keys aligned for every lead source.
-- Team Lead-created leads arrive through client_id; Admin imports use legacy_key.
-- A trigger ensures both paths address the same row and avoids duplicate leads.
create or replace function public.crm_sync_lead_legacy_key()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if new.legacy_key is null and new.client_id is not null then
    new.legacy_key := new.client_id;
  elsif new.client_id is null and new.legacy_key is not null then
    new.client_id := new.legacy_key;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_crm_sync_lead_legacy_key on public.leads;
create trigger trg_crm_sync_lead_legacy_key
before insert or update of client_id, legacy_key on public.leads
for each row execute function public.crm_sync_lead_legacy_key();

-- Backfill any Team Lead-created records that predate this trigger.
update public.leads
set legacy_key = client_id
where legacy_key is null and client_id is not null;
