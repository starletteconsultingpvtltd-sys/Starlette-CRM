# Admin account provisioning

This Edge Function creates a Supabase Auth user and its matching public.profiles row. It only accepts a signed-in, active CRM Admin. The service-role key remains on the server.

## Deploy
1. In Supabase Dashboard, open Edge Functions and create a function named admin-create-user.
2. Replace its index.ts with the source in this folder.
3. Deploy with JWT verification enabled.
4. Confirm SUPABASE_URL, SUPABASE_ANON_KEY, and SUPABASE_SERVICE_ROLE_KEY are available to the function (Supabase project defaults).
5. Rebuild the Android app after CI succeeds.

Until deployment, account creation reports that the endpoint is unavailable. Never put the service-role key in Android or GitHub source.
