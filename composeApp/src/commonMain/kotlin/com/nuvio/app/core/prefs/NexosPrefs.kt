package com.nuvio.app.core.prefs

interface NexosPrefsBackend {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

/** Pequeno armazenamento chave/valor (a plataforma injeta o backend). */
object NexosPrefs {
    var backend: NexosPrefsBackend? = null
    fun get(key: String): String? = runCatching { backend?.getString(key) }.getOrNull()
    fun put(key: String, value: String) { runCatching { backend?.putString(key, value) } }
}
