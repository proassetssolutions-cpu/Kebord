-- رمزا تفعيل جهاز 86bac784-dd81-4f0d-b097-559f63664c8d (ينفَّذ مرة واحدة)
-- 1) رمز تجريبي لمدة شهر: TP-3815-7204
insert into public.licenses
  (code_hash, code_hint, device_id, issued_to, duration, status,
   allowed_packages, modes, allow_clipboard, max_chars, issued_by)
values
  ('4f16212b6130f572ad002189031f9df89b67b6e9e55babf99385e3554756007e', 'TP-3815…7204', '86bac784-dd81-4f0d-b097-559f63664c8d',
   'أبو علي الرازحي — تجريبي', 'month', 'issued',
   array['*']::text[], array['FAST','HUMAN','SLOW']::text[], true, 50000,
   gen_random_uuid());

-- 2) رمز دائم مدى الحياة: TP-JB0YF5THXHJH2NMQ6ZLZWRKJFA6HF7OXPUKZBYWPKQO
insert into public.licenses
  (code_hash, code_hint, device_id, issued_to, duration, status,
   allowed_packages, modes, allow_clipboard, max_chars, issued_by)
values
  ('392c04df3ac29e4431013d3e10a208d57603b9bee0716326b6c1ecf13492db93', 'TP-JB0YF…PKQO', '86bac784-dd81-4f0d-b097-559f63664c8d',
   'أبو علي الرازحي', 'lifetime', 'issued',
   array['*']::text[], array['FAST','HUMAN','SLOW']::text[], true, 50000,
   gen_random_uuid());
