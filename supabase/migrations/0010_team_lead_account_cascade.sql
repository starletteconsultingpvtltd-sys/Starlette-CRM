-- Team Lead account deletion should clean dependent teams in the same
-- database transaction as the profile cascade from auth.users.
alter table public.teams
  drop constraint if exists teams_team_lead_id_fkey;

alter table public.teams
  add constraint teams_team_lead_id_fkey
  foreign key (team_lead_id) references public.profiles(id) on delete cascade;
