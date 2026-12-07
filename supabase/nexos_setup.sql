-- NEXOS STREM: configuração mínima do Supabase (perfis).
-- Cole tudo no SQL Editor do Supabase e clique em Run.

create table if not exists public.profiles (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  profile_index int not null,
  name text not null default '',
  avatar_color_hex text not null default '#1E88E5',
  avatar_id text,
  avatar_url text,
  profile_background_id text,
  profile_background_url text,
  uses_primary_addons boolean not null default false,
  uses_primary_plugins boolean not null default false,
  pin_enabled boolean not null default false,
  pin_locked_until timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (user_id, profile_index)
);
alter table public.profiles enable row level security;
drop policy if exists "own profiles" on public.profiles;
create policy "own profiles" on public.profiles for all
  using (auth.uid() = user_id) with check (auth.uid() = user_id);

create or replace function public.sync_pull_profiles()
returns setof public.profiles
language sql security definer set search_path = public as $$
  select * from public.profiles where user_id = auth.uid() order by profile_index;
$$;

create or replace function public.sync_push_profiles(
  p_profiles jsonb,
  p_client_max_profiles int default 6,
  p_origin_client_id text default null
) returns void
language plpgsql security definer set search_path = public as $$
declare item jsonb;
begin
  if auth.uid() is null then raise exception 'not authenticated'; end if;
  for item in select * from jsonb_array_elements(p_profiles) loop
    insert into public.profiles as p (
      user_id, profile_index, name, avatar_color_hex, avatar_id, avatar_url,
      profile_background_id, profile_background_url, uses_primary_addons, uses_primary_plugins)
    values (
      auth.uid(), (item->>'profile_index')::int, coalesce(item->>'name',''),
      coalesce(item->>'avatar_color_hex','#1E88E5'), item->>'avatar_id', item->>'avatar_url',
      item->>'profile_background_id', item->>'profile_background_url',
      coalesce((item->>'uses_primary_addons')::boolean,false),
      coalesce((item->>'uses_primary_plugins')::boolean,false))
    on conflict (user_id, profile_index) do update set
      name = excluded.name, avatar_color_hex = excluded.avatar_color_hex,
      avatar_id = excluded.avatar_id, avatar_url = excluded.avatar_url,
      profile_background_id = excluded.profile_background_id,
      profile_background_url = excluded.profile_background_url,
      uses_primary_addons = excluded.uses_primary_addons,
      uses_primary_plugins = excluded.uses_primary_plugins,
      updated_at = now();
  end loop;
end $$;

create or replace function public.sync_delete_profile_data(
  p_profile_id int, p_origin_client_id text default null
) returns void
language sql security definer set search_path = public as $$
  delete from public.profiles where user_id = auth.uid() and profile_index = p_profile_id;
$$;

create or replace function public.sync_pull_profile_locks()
returns table(profile_index int, pin_enabled boolean, pin_locked_until timestamptz)
language sql security definer set search_path = public as $$
  select profile_index, pin_enabled, pin_locked_until from public.profiles where user_id = auth.uid();
$$;

-- Catálogo de avatares vazio (a foto do perfil vem da galeria do celular).
create or replace function public.get_avatar_catalog()
returns table(id text, display_name text, storage_path text, category text,
              sort_order int, is_active boolean, bg_color text)
language sql stable as $$
  select null::text, null::text, null::text, null::text, null::int, null::boolean, null::text where false;
$$;

create or replace function public.register_current_device(
  p_installation_id text, p_client_name text default null, p_client_version text default null,
  p_platform text default null, p_device_name text default null
) returns void language sql as $$ select; $$;

grant execute on all functions in schema public to authenticated;
