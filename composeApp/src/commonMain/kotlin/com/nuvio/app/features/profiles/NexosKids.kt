package com.nuvio.app.features.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview

/** Perfil infantil: guardado no aparelho por número de perfil; esconde conteúdo adulto. */
object NexosKids {
    private const val KEY = "kids_profiles"
    private const val DEFAULT_NAME = "Infantil"

    /** Perfil infantil = marcado no aparelho OU chamado "Infantil" (vale após sair e entrar de novo). */
    fun isKidsProfile(profile: NuvioProfile?): Boolean =
        profile != null && (isKids(profile.profileIndex) || profile.name.trim().equals(DEFAULT_NAME, ignoreCase = true))

    private fun load(): Set<Int> =
        (NexosPrefs.get(KEY) ?: "").split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun isKids(profileIndex: Int?): Boolean = profileIndex != null && profileIndex in load()

    fun setKids(profileIndex: Int, kids: Boolean) {
        val next = if (kids) load() + profileIndex else load() - profileIndex
        NexosPrefs.put(KEY, next.joinToString(","))
    }

    /** Próximo número que um perfil novo vai receber (mesma regra do createProfile). */
    fun nextNewIndex(existing: List<NuvioProfile>): Int? =
        ((1..MAX_PROFILES).toSet() - existing.map { it.profileIndex }.toSet()).minOrNull()

    private const val KIDS_AVATAR_URL =
        "https://raw.githubusercontent.com/llima28978-cpu/NuvioMobile/nexos-strem/assets/kids-avatar.png"

    /** Cria uma vez o perfil "Infantil" já pronto (com foto de criança) se a conta ainda não tem um. */
    suspend fun ensureDefaultProfile() {
        val state = ProfileRepository.state.value
        if (!state.isLoaded || state.profiles.isEmpty()) return
        val userKey = "kids_default_created_" + (state.profiles.firstOrNull()?.userId ?: return)
        if (NexosPrefs.get(userKey) == "1") return
        // Já existe um perfil infantil (marcado aqui ou chamado "Infantil" no servidor): não cria outro.
        val existing = state.profiles.firstOrNull { isKids(it.profileIndex) || it.name.trim().equals(DEFAULT_NAME, ignoreCase = true) }
        if (existing != null) {
            setKids(existing.profileIndex, true)
            NexosPrefs.put(userKey, "1")
            return
        }
        val index = nextNewIndex(state.profiles) ?: return
        NexosPrefs.put(userKey, "1")
        setKids(index, true)
        ProfileRepository.createProfile(
            name = DEFAULT_NAME,
            avatarColorHex = "#FFC43D",
            avatarUrl = KIDS_AVATAR_URL,
        )
    }

    private val okRatings = setOf("G", "PG", "TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG", "L", "10", "0", "ALL")
    private val badGenres = setOf(
        "horror", "terror", "thriller", "crime", "war", "adult", "erotic", "erótico", "guerra",
        "suspense", "mystery", "documentary", "news", "reality", "talk",
    )
    private val goodGenres = setOf(
        "animation", "animação", "family", "família", "kids", "children", "infantil", "anime", "fantasy",
    )

    fun allow(item: MetaPreview): Boolean {
        if (item.type.equals("tv", ignoreCase = true)) return false
        val genres = item.genres.map { it.trim().lowercase() }
        if (genres.any { it in badGenres }) return false
        val rating = item.ageRating?.trim()?.uppercase()
        if (rating != null && rating.isNotEmpty()) return rating in okRatings
        return genres.any { it in goodGenres }
    }

    fun filter(items: List<MetaPreview>): List<MetaPreview> = items.filter(::allow)

    fun filterSections(sections: List<HomeCatalogSection>): List<HomeCatalogSection> =
        sections.mapNotNull { sec ->
            val kept = sec.items.filter(::allow)
            if (kept.isEmpty()) null else sec.copy(items = kept, availableItemCount = kept.size)
        }
}

@Composable
fun rememberKidsMode(): Boolean {
    val state by ProfileRepository.state.collectAsStateWithLifecycle()
    val profile = state.activeProfile
    return remember(profile?.profileIndex, profile?.name) { NexosKids.isKidsProfile(profile) }
}
