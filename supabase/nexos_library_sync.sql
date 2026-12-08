create table if not exists public.library_items (
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  profile_id int not null,
  content_id text not null,
  content_type text not null,
  name text not null default '',
  poster text, poster_shape text not null default 'POSTER',
  background text, logo text, description text, release_info text,
  imdb_rating real, genres jsonb not null default '[]'::jsonb,
  addon_base_url text, added_at bigint not null default 0,
  primary key (user_id, profile_id, content_id, content_type)
);
create table if not exists public.library_events (
  event_id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  profile_id int not null,
  operation text not null check (operation in ('upsert','delete')),
  content_id text not null, content_type text not null,
  name text not null default '', poster text, poster_shape text not null default 'POSTER',
  background text, logo text, description text, release_info text,
  imdb_rating real, genres jsonb not null default '[]'::jsonb,
  addon_base_url text, added_at bigint not null default 0
);
create index if not exists library_events_idx on public.library_events (user_id, profile_id, event_id);
alter table public.library_items enable row level security;
alter table public.library_events enable row level security;
drop policy if exists own_items on public.library_items;
create policy own_items on public.library_items for all to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists own_events on public.library_events;
create policy own_events on public.library_events for all to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));

create or replace function public.sync_pull_library(p_profile_id int, p_limit int, p_offset int)
returns table (content_id text, content_type text, name text, poster text, poster_shape text,
  background text, logo text, description text, release_info text, imdb_rating real,
  genres jsonb, addon_base_url text, added_at bigint)
language sql security invoker set search_path = public as $$
  select i.content_id, i.content_type, i.name, i.poster, i.poster_shape, i.background, i.logo,
         i.description, i.release_info, i.imdb_rating, i.genres, i.addon_base_url, i.added_at
  from public.library_items i
  where i.user_id = auth.uid() and i.profile_id = p_profile_id
  order by i.added_at desc, i.content_id
  limit p_limit offset p_offset;
$$;

create or replace function public.sync_get_library_delta_cursor(p_profile_id int)
returns bigint language sql security invoker set search_path = public as $$
  select coalesce(max(event_id), 0) from public.library_events
  where user_id = auth.uid() and profile_id = p_profile_id;
$$;

create or replace function public.sync_pull_library_delta(p_profile_id int, p_since_event_id bigint, p_limit int)
returns table (event_id bigint, operation text, content_id text, content_type text, name text,
  poster text, poster_shape text, background text, logo text, description text, release_info text,
  imdb_rating real, genres jsonb, addon_base_url text, added_at bigint)
language sql security invoker set search_path = public as $$
  select e.event_id, e.operation, e.content_id, e.content_type, e.name, e.poster, e.poster_shape,
         e.background, e.logo, e.description, e.release_info, e.imdb_rating, e.genres,
         e.addon_base_url, e.added_at
  from public.library_events e
  where e.user_id = auth.uid() and e.profile_id = p_profile_id and e.event_id > p_since_event_id
  order by e.event_id limit p_limit;
$$;

create or replace function public.sync_push_library_items(p_profile_id int, p_items jsonb, p_origin_client_id text default null)
returns void language plpgsql security invoker set search_path = public as $$
declare it jsonb;
begin
  for it in select * from jsonb_array_elements(coalesce(p_items,'[]'::jsonb)) loop
    insert into public.library_items (user_id, profile_id, content_id, content_type, name, poster,
      poster_shape, background, logo, description, release_info, imdb_rating, genres, addon_base_url, added_at)
    values (auth.uid(), p_profile_id, it->>'content_id', it->>'content_type', coalesce(it->>'name',''),
      it->>'poster', coalesce(it->>'poster_shape','POSTER'), it->>'background', it->>'logo',
      it->>'description', it->>'release_info', nullif(it->>'imdb_rating','')::real,
      coalesce(it->'genres','[]'::jsonb), it->>'addon_base_url', coalesce((it->>'added_at')::bigint,0))
    on conflict (user_id, profile_id, content_id, content_type) do update set
      name=excluded.name, poster=excluded.poster, poster_shape=excluded.poster_shape,
      background=excluded.background, logo=excluded.logo, description=excluded.description,
      release_info=excluded.release_info, imdb_rating=excluded.imdb_rating, genres=excluded.genres,
      addon_base_url=excluded.addon_base_url, added_at=excluded.added_at;
    insert into public.library_events (user_id, profile_id, operation, content_id, content_type, name, poster,
      poster_shape, background, logo, description, release_info, imdb_rating, genres, addon_base_url, added_at)
    select user_id, profile_id, 'upsert', content_id, content_type, name, poster, poster_shape, background,
      logo, description, release_info, imdb_rating, genres, addon_base_url, added_at
    from public.library_items
    where user_id = auth.uid() and profile_id = p_profile_id
      and content_id = it->>'content_id' and content_type = it->>'content_type';
  end loop;
end $$;

create or replace function public.sync_delete_library_items(p_profile_id int, p_keys jsonb, p_origin_client_id text default null)
returns void language plpgsql security invoker set search_path = public as $$
declare k jsonb;
begin
  for k in select * from jsonb_array_elements(coalesce(p_keys,'[]'::jsonb)) loop
    delete from public.library_items
      where user_id = auth.uid() and profile_id = p_profile_id
        and content_id = k->>'content_id' and content_type = k->>'content_type';
    insert into public.library_events (user_id, profile_id, operation, content_id, content_type)
    values (auth.uid(), p_profile_id, 'delete', k->>'content_id', k->>'content_type');
  end loop;
end $$;

revoke execute on all functions in schema public from anon, public;
grant execute on function public.sync_pull_library(int,int,int), public.sync_get_library_delta_cursor(int),
  public.sync_pull_library_delta(int,bigint,int), public.sync_push_library_items(int,jsonb,text),
  public.sync_delete_library_items(int,jsonb,text) to authenticated;
