create extension if not exists pgcrypto with schema extensions;
create table if not exists public.profile_pins (
  user_id uuid not null references auth.users(id) on delete cascade,
  profile_index int not null,
  pin_hash text not null,
  failed_attempts int not null default 0,
  locked_until timestamptz,
  primary key (user_id, profile_index)
);
alter table public.profile_pins enable row level security;
-- sem policies: só as funções abaixo (security definer) acessam a tabela.

create or replace function public.set_profile_pin(p_profile_id int, p_pin text, p_current_pin text default null)
returns void language plpgsql security definer set search_path = public, extensions as $$
declare uid uuid := auth.uid(); h text;
begin
  if uid is null then raise exception 'not authenticated'; end if;
  if p_pin is null or p_pin !~ '^[0-9]{4}$' then raise exception 'invalid pin'; end if;
  select pin_hash into h from public.profile_pins where user_id = uid and profile_index = p_profile_id;
  if h is not null and (p_current_pin is null or crypt(p_current_pin, h) <> h) then raise exception 'wrong current pin'; end if;
  insert into public.profile_pins (user_id, profile_index, pin_hash) values (uid, p_profile_id, crypt(p_pin, gen_salt('bf')))
  on conflict (user_id, profile_index) do update set pin_hash = excluded.pin_hash, failed_attempts = 0, locked_until = null;
  update public.profiles set pin_enabled = true, pin_locked_until = null where user_id = uid and profile_index = p_profile_id;
end $$;

create or replace function public.verify_profile_pin(p_profile_id int, p_pin text)
returns table(unlocked boolean, retry_after_seconds int, message text)
language plpgsql security definer set search_path = public, extensions as $$
declare uid uuid := auth.uid(); r public.profile_pins%rowtype; wait_s int; lu timestamptz;
begin
  if uid is null then return query select false, 0, 'not authenticated'::text; return; end if;
  select * into r from public.profile_pins where user_id = uid and profile_index = p_profile_id;
  if not found then return query select true, 0, null::text; return; end if;
  if r.locked_until is not null and r.locked_until > now() then
    wait_s := ceil(extract(epoch from (r.locked_until - now())))::int;
    return query select false, wait_s, 'Muitas tentativas. Aguarde.'::text; return;
  end if;
  if crypt(coalesce(p_pin,''), r.pin_hash) = r.pin_hash then
    update public.profile_pins set failed_attempts = 0, locked_until = null where user_id = uid and profile_index = p_profile_id;
    update public.profiles set pin_locked_until = null where user_id = uid and profile_index = p_profile_id;
    return query select true, 0, null::text;
  else
    lu := case when r.failed_attempts + 1 >= 5 then now() + interval '60 seconds' else null end;
    update public.profile_pins set failed_attempts = case when lu is not null then 0 else r.failed_attempts + 1 end,
      locked_until = lu where user_id = uid and profile_index = p_profile_id;
    update public.profiles set pin_locked_until = lu where user_id = uid and profile_index = p_profile_id;
    return query select false, case when lu is not null then 60 else 0 end, 'PIN incorreto.'::text;
  end if;
end $$;

create or replace function public.clear_profile_pin(p_profile_id int, p_current_pin text default null)
returns void language plpgsql security definer set search_path = public, extensions as $$
declare uid uuid := auth.uid(); h text;
begin
  if uid is null then raise exception 'not authenticated'; end if;
  select pin_hash into h from public.profile_pins where user_id = uid and profile_index = p_profile_id;
  if h is not null and (p_current_pin is null or crypt(p_current_pin, h) <> h) then raise exception 'wrong current pin'; end if;
  delete from public.profile_pins where user_id = uid and profile_index = p_profile_id;
  update public.profiles set pin_enabled = false, pin_locked_until = null where user_id = uid and profile_index = p_profile_id;
end $$;

create or replace function public.clear_profile_pin_with_account_password(p_profile_id int, p_account_password text)
returns void language plpgsql security definer set search_path = public, auth, extensions as $$
declare uid uuid := auth.uid(); ep text;
begin
  if uid is null then raise exception 'not authenticated'; end if;
  select encrypted_password into ep from auth.users where id = uid;
  if ep is null or crypt(coalesce(p_account_password,''), ep) <> ep then raise exception 'wrong password'; end if;
  delete from public.profile_pins where user_id = uid and profile_index = p_profile_id;
  update public.profiles set pin_enabled = false, pin_locked_until = null where user_id = uid and profile_index = p_profile_id;
end $$;

revoke execute on function public.set_profile_pin(int,text,text), public.verify_profile_pin(int,text),
  public.clear_profile_pin(int,text), public.clear_profile_pin_with_account_password(int,text) from anon, public;
grant execute on function public.set_profile_pin(int,text,text), public.verify_profile_pin(int,text),
  public.clear_profile_pin(int,text), public.clear_profile_pin_with_account_password(int,text) to authenticated;
