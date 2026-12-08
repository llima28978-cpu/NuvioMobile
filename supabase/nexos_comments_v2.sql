alter table public.comments
  add column if not exists parent_id uuid references public.comments(id) on delete cascade,
  add column if not exists avatar_url text;

create table if not exists public.comment_likes (
  comment_id uuid not null references public.comments(id) on delete cascade,
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  primary key (comment_id, user_id)
);
alter table public.comment_likes enable row level security;
drop policy if exists likes_read on public.comment_likes;
create policy likes_read on public.comment_likes for select to authenticated using (true);
drop policy if exists likes_insert on public.comment_likes;
create policy likes_insert on public.comment_likes for insert to authenticated
  with check (user_id = (select auth.uid()));
drop policy if exists likes_delete on public.comment_likes;
create policy likes_delete on public.comment_likes for delete to authenticated
  using (user_id = (select auth.uid()));

create or replace function public.comments_before_insert()
returns trigger language plpgsql security invoker set search_path = public as $$
declare
  jwt jsonb := coalesce(auth.jwt(), '{}'::jsonb);
  em text := lower(coalesce(jwt->>'email',''));
  nm text := nullif(btrim(coalesce(jwt->'user_metadata'->>'display_name', jwt->'user_metadata'->>'name', jwt->'user_metadata'->>'full_name','')), '');
begin
  new.user_id := auth.uid();
  new.body := btrim(new.body);
  new.author_name := left(coalesce(nm, nullif(split_part(em,'@',1),''), 'Usuário'), 40);
  new.avatar_url := nullif(coalesce(jwt->'user_metadata'->>'avatar_url', jwt->'user_metadata'->>'picture',''),'');
  new.is_owner := (em = 'llima28978@gmail.com');
  new.created_at := now();
  return new;
end $$;

create or replace function public.comments_feed(p_type text, p_id text)
returns table(id uuid, parent_id uuid, user_id uuid, author_name text, avatar_url text,
  is_owner boolean, body text, age_seconds bigint, like_count int, liked boolean)
language sql stable security invoker set search_path = public as $$
  select c.id, c.parent_id, c.user_id, c.author_name, c.avatar_url, c.is_owner, c.body,
         extract(epoch from (now() - c.created_at))::bigint,
         (select count(*)::int from public.comment_likes l where l.comment_id = c.id),
         exists (select 1 from public.comment_likes l where l.comment_id = c.id and l.user_id = auth.uid())
  from public.comments c
  where c.content_type = p_type and c.content_id = p_id
  order by c.created_at desc
  limit 300;
$$;
revoke execute on function public.comments_feed(text,text) from anon, public;
grant execute on function public.comments_feed(text,text) to authenticated;
