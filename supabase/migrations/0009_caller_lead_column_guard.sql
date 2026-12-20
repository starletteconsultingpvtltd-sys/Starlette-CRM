-- Defense in depth: a Caller may update only their assigned lead's
-- disposition and follow-up fields, never ownership or identifying data.
create or replace function public.crm_guard_caller_lead_update()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if public.current_crm_role() = 'Caller'::public.crm_role then
    if (to_jsonb(new) - array['status','notes','callback_at','converted_at','updated_at'])
       is distinct from
       (to_jsonb(old) - array['status','notes','callback_at','converted_at','updated_at']) then
      raise exception 'Callers may update only lead status, notes, callback time and conversion time.';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_crm_guard_caller_lead_update on public.leads;
create trigger trg_crm_guard_caller_lead_update
before update on public.leads
for each row execute function public.crm_guard_caller_lead_update();
