-- TypePaste central licensing schema. Only service_role can access this table.
create table if not exists public.licenses (
  id uuid primary key default gen_random_uuid(),
  code_hash text not null unique,
  code_hint text not null,
  device_id text not null,
  issued_to text not null default '',
  duration text not null check (duration in ('day','month','year','lifetime')),
  status text not null default 'issued' check (status in ('issued','active','expired','revoked')),
  allowed_packages text[] not null default array['*']::text[],
  modes text[] not null default array['FAST','HUMAN','SLOW']::text[],
  allow_clipboard boolean not null default true,
  max_chars integer not null default 50000 check (max_chars between 1 and 1000000),
  issued_at timestamptz not null default now(),
  activated_at timestamptz,
  expires_at timestamptz,
  issued_by uuid not null,
  revoked_at timestamptz,
  updated_at timestamptz not null default now()
);
create index if not exists licenses_device_issued_idx on public.licenses(device_id, issued_at desc);
create index if not exists licenses_status_idx on public.licenses(status, expires_at);
create unique index if not exists one_active_license_per_device on public.licenses(device_id) where status='active';

alter table public.licenses enable row level security;
revoke all on public.licenses from public, anon, authenticated;
grant all on public.licenses to service_role;

-- Atomic activation. A device-bound code can activate only once; same device may re-check it.
create or replace function public.activate_license(p_code_hash text, p_device_id text)
returns table (
  id uuid, issued_to text, expires_at timestamptz, allowed_packages text[], modes text[],
  allow_clipboard boolean, max_chars integer, status text
)
language plpgsql
security definer
set search_path = public
as $$
declare
  item public.licenses%rowtype;
begin
  select * into item from public.licenses l where l.code_hash=p_code_hash for update;
  if not found then raise exception 'INVALID_CODE'; end if;
  if item.device_id <> p_device_id then raise exception 'DEVICE_MISMATCH'; end if;
  if item.status = 'revoked' then raise exception 'LICENSE_REVOKED'; end if;
  if item.status = 'expired' then raise exception 'LICENSE_EXPIRED'; end if;

  if item.status = 'issued' then
    update public.licenses set status='expired',updated_at=now()
      where device_id=p_device_id and status='active';
    update public.licenses l set
      status='active', activated_at=now(),
      expires_at=case l.duration
        when 'day' then now()+interval '24 hours'
        when 'month' then now()+interval '1 month'
        when 'year' then now()+interval '1 year'
        when 'lifetime' then null
      end,
      updated_at=now()
      where l.id=item.id returning * into item;
  elsif item.status='active' and item.expires_at is not null and item.expires_at<=now() then
    update public.licenses l set status='expired',updated_at=now()
      where l.id=item.id returning * into item;
    raise exception 'LICENSE_EXPIRED';
  end if;

  return query select item.id,item.issued_to,item.expires_at,item.allowed_packages,item.modes,
    item.allow_clipboard,item.max_chars,item.status;
end;
$$;
revoke all on function public.activate_license(text,text) from public, anon, authenticated;
grant execute on function public.activate_license(text,text) to service_role;
