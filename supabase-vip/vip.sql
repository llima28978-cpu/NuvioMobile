-- VIP do NEXOS STREM. Cole tudo no SQL Editor do SEU projeto Supabase e clique em Run.
create table if not exists public.vip_codes (
    code text primary key,
    days integer not null check (days > 0),
    note text,
    device_id text,
    activated_at timestamptz,
    expires_at timestamptz,
    revoked boolean not null default false,
    created_at timestamptz not null default now()
);
-- Sem politicas: o app nao consegue ler nem alterar a tabela diretamente.
alter table public.vip_codes enable row level security;
revoke all on public.vip_codes from anon, authenticated;

-- Usada pelo app. Devolve a validade (milissegundos) ou null se o codigo nao vale.
create or replace function public.activate_vip(p_code text, p_device text)
returns bigint language plpgsql security definer set search_path = public as $$
declare v_expires timestamptz;
begin
    if coalesce(length(p_device), 0) < 16 then return null; end if;
    update vip_codes
       set device_id = p_device,
           activated_at = coalesce(activated_at, now()),
           expires_at = coalesce(expires_at, now() + make_interval(days => days))
     where code = upper(trim(p_code))
       and not revoked
       and (device_id is null or device_id = p_device)
       and (expires_at is null or expires_at > now())
    returning expires_at into v_expires;
    return (extract(epoch from v_expires) * 1000)::bigint;
end $$;
revoke all on function public.activate_vip(text, text) from public;
grant execute on function public.activate_vip(text, text) to anon;

-- So voce (dono) usa, pelo SQL Editor.
create or replace function public.create_vip_code(p_note text default null, p_days integer default 30)
returns text language sql set search_path = public as $$
    insert into vip_codes (code, days, note)
    values (upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12)), p_days, p_note)
    returning code;
$$;
revoke all on function public.create_vip_code(text, integer) from public, anon, authenticated;
