# VIP do NEXOS STREM (R$ 10 por 30 dias, Pix manual)

## Configurar (uma vez)
1. Crie um projeto gratuito em https://supabase.com
2. Abra **SQL Editor**, cole o conteúdo de `vip.sql` e clique em **Run**.
3. Em **Project Settings > API**, copie a *Project URL* e a chave *anon / publishable*.
4. Preencha `composeApp/src/commonMain/kotlin/com/nuvio/app/features/vip/VipConfig.kt`
   (nunca use a chave `service_role`). Use uma chave Pix **aleatória**, pois o repositório é público.
5. Compile o app.

## Vender
1. A pessoa paga o Pix e envia o comprovante. Confira o valor no seu banco.
2. No SQL Editor: `select create_vip_code('nome do cliente');`
3. Envie o código. A pessoa digita em **Configurações > Aparência**.

## Administrar
- Ver todos: `select * from vip_codes order by created_at desc;`
- Cancelar: `update vip_codes set revoked = true where code = 'CODIGO';`
- Trocar de aparelho: `update vip_codes set device_id = null where code = 'CODIGO';`

O código vale para um aparelho. Para renovar, gere um novo.
