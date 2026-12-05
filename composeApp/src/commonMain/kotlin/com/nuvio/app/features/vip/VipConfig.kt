package com.nuvio.app.features.vip

/** Preencha com os dados do SEU projeto. Veja supabase-vip/COMO-USAR.md. */
internal object VipConfig {
    const val SUPABASE_URL = ""
    const val SUPABASE_ANON_KEY = ""
    const val PIX_KEY = ""
    const val PRICE = "R$ 10 por 30 dias"

    val isConfigured: Boolean
        get() = SUPABASE_URL.isNotBlank() && SUPABASE_ANON_KEY.isNotBlank()
}
