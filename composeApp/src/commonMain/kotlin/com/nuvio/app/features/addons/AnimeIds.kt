package com.nuvio.app.features.addons

/**
 * Tabela (em memória) que liga os IDs do mesmo anime em catálogos diferentes: AniList, Kitsu, MyAnimeList e IMDb.
 * É preenchida quando a tela de detalhes de um anime é aberta ([HamuraAnimeAddon]).
 *
 * Serve para o Hamura aceitar QUALQUER addon de anime: cada addon declara os prefixos de ID que entende
 * (`kitsu:`, `anilist:`, `mal:` ou `tt`) e o app pede o stream no formato que ele aceita.
 */
internal object AnimeIds {
    data class Entry(val anilist: String?, val kitsu: String?, val mal: String?, val imdb: String?)

    private val byAnilist = HashMap<String, Entry>()
    private val byKitsu = HashMap<String, Entry>()
    private val byMal = HashMap<String, Entry>()

    fun put(entry: Entry) {
        entry.anilist?.let { byAnilist[it] = entry }
        entry.kitsu?.let { byKitsu[it] = entry }
        entry.mal?.let { byMal[it] = entry }
    }

    private class Parsed(val kind: String, val id: String, val rest: String)

    /** `kitsu:123:5` -> (kitsu, 123, ":5"). Devolve null se não for um ID de anime conhecido. */
    private fun parse(videoId: String): Parsed? {
        val parts = videoId.split(':')
        if (parts.size < 2) return null
        val kind = parts[0]
        if (kind != "kitsu" && kind != "anilist" && kind != "mal") return null
        val rest = parts.drop(2).joinToString("") { ":$it" }
        return Parsed(kind, parts[1], rest)
    }

    private fun entryFor(p: Parsed): Entry? = when (p.kind) {
        "kitsu" -> byKitsu[p.id]
        "anilist" -> byAnilist[p.id]
        else -> byMal[p.id]
    }

    /** Todas as formas de pedir este episódio, da mais direta para as convertidas. */
    fun candidates(videoId: String): List<String> {
        val p = parse(videoId) ?: return listOf(videoId)
        val e = entryFor(p)
        val ep = p.rest // ":EP" ou vazio
        return buildList {
            add(videoId)
            e?.kitsu?.let { add("kitsu:$it$ep") }
            e?.anilist?.let { add("anilist:$it$ep") }
            e?.mal?.let { add("mal:$it$ep") }
            // IMDb: assume temporada 1 (o mapeamento público não informa a temporada).
            e?.imdb?.let { add(if (ep.isEmpty()) it else "$it:1$ep") }
        }.distinct()
    }

    /** (tipo, ID) no formato que este addon aceita para stream, ou null. Aceita addons que declaram o tipo "anime". */
    fun streamRequest(manifest: AddonManifest, type: String, videoId: String): Pair<String, String>? {
        val types = listOf(type, "anime").distinct()
        for (id in candidates(videoId)) for (t in types) {
            if (manifest.supportsResource("stream", t, id)) return t to id
        }
        return null
    }
}
