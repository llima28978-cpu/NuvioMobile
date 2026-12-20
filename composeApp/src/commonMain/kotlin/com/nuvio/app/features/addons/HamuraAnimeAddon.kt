package com.nuvio.app.features.addons

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Addon embutido "Hamura Animes": responde, no formato de addon do Stremio, com o catálogo de animes do AniList.
 * Não há servidor: o endereço abaixo é virtual e as chamadas são atendidas aqui mesmo (veja [fetchAddonResponseText]).
 *
 * - catálogo: em alta, temporada atual, populares, mais bem avaliados, próxima temporada, filmes e busca;
 * - meta: sinopse, capa, banner, gêneros, nota, trailer e lista de episódios;
 * - os IDs dos episódios usam o ID do Kitsu (`kitsu:ID:EP`) quando o mapeamento está disponível, que é o
 *   formato que os addons de stream de anime entendem; senão, `anilist:ID:EP`.
 *
 * Os vídeos em si continuam vindo dos addons que o usuário instalar (o Hamura não inclui nenhum).
 */
internal object HamuraAnimeAddon {
    const val MANIFEST_URL = "https://hamura.local/anilist/manifest.json"
    private const val BASE = "https://hamura.local/anilist"
    private const val ANILIST = "https://graphql.anilist.co"
    private const val PAGE = 20

    private val json = Json { ignoreUnknownKeys = true }
    private val kitsuCache = HashMap<String, String>()

    fun handles(url: String): Boolean = url.startsWith("$BASE/")

    suspend fun respond(url: String): String {
        val path = url.substringBefore('?').removePrefix("$BASE/").removeSuffix(".json")
        val parts = path.split('/')
        return when {
            path == "manifest" -> manifest().toString()
            parts.size >= 3 && parts[0] == "catalog" -> catalog(parts[2], parts.getOrNull(3).orEmpty()).toString()
            parts.size >= 3 && parts[0] == "meta" -> meta(decode(parts[2])).toString()
            else -> buildJsonObject { putJsonArray("metas") {} }.toString()
        }
    }

    // ---------------- manifest ----------------

    private val genres = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
        "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
    )

    private class Cat(val id: String, val name: String)

    private val catalogs = listOf(
        Cat("hamura-trending", "Em alta"),
        Cat("hamura-airing", "Saindo esta semana"),
        Cat("hamura-season", "Temporada atual"),
        Cat("hamura-popular", "Populares"),
        Cat("hamura-top", "Mais bem avaliados"),
        Cat("hamura-next", "Próxima temporada"),
        Cat("hamura-movies", "Filmes de anime"),
    )

    private fun manifest(): JsonObject = buildJsonObject {
        put("id", "app.hamura.anilist")
        put("name", "Hamura Animes")
        put("version", "1.0.0")
        put("description", "Catálogo de animes do AniList, embutido no Hamura.")
        putJsonArray("types") { add(JsonPrimitive("series")) }
        putJsonArray("idPrefixes") { add(JsonPrimitive("anilist:")) }
        putJsonArray("resources") {
            add(buildJsonObject { put("name", "catalog"); putJsonArray("types") { add(JsonPrimitive("series")) } })
            add(buildJsonObject {
                put("name", "meta")
                putJsonArray("types") { add(JsonPrimitive("series")) }
                putJsonArray("idPrefixes") { add(JsonPrimitive("anilist:")) }
            })
        }
        putJsonArray("catalogs") {
            for (c in catalogs) add(buildJsonObject {
                put("type", "series"); put("id", c.id); put("name", c.name)
                putJsonArray("extra") {
                    add(buildJsonObject { put("name", "genre"); putJsonArray("options") { genres.forEach { add(JsonPrimitive(it)) } } })
                    add(buildJsonObject { put("name", "skip") })
                }
            })
            add(buildJsonObject {
                put("type", "series"); put("id", "hamura-search"); put("name", "Buscar animes")
                putJsonArray("extra") {
                    add(buildJsonObject { put("name", "search"); put("isRequired", true) })
                    add(buildJsonObject { put("name", "skip") })
                }
            })
        }
    }

    // ---------------- catálogo ----------------

    private const val FIELDS = """id title{romaji english} coverImage{extraLarge large} bannerImage description(asHtml:false)
        genres seasonYear startDate{year} format status episodes duration averageScore"""

    private suspend fun catalog(catalogId: String, extra: String): JsonObject {
        val args = extra.removeSuffix(".json").split('&').filter { it.contains('=') }
            .associate { decode(it.substringBefore('=')) to decode(it.substringAfter('=')) }
        val skip = args["skip"]?.toIntOrNull() ?: 0
        val page = skip / PAGE + 1
        val (season, year) = currentSeason(0)
        val (nSeason, nYear) = currentSeason(1)
        if (catalogId == "hamura-airing") {
            val now = kotlin.time.Clock.System.now().toEpochMilliseconds() / 1000
            val q = "query { Page(page:$page, perPage:$PAGE) { airingSchedules(notYetAired:true, airingAt_greater:$now, airingAt_lesser:${now + 7 * 86400}, sort:TIME) { episode media { $FIELDS isAdult countryOfOrigin } } } }"
            val items = anilist(q)["data"]?.jsonObject?.get("Page")?.jsonObject?.get("airingSchedules")?.jsonArray ?: JsonArray(emptyList())
            val seen = HashSet<String>()
            return buildJsonObject {
                putJsonArray("metas") {
                    for (it in items) {
                        val media = (it as? JsonObject)?.get("media") as? JsonObject ?: continue
                        if (media.str("isAdult") == "true") continue
                        if (seen.add(media.str("id").orEmpty())) add(preview(media))
                    }
                }
            }
        }
        val filters = StringBuilder("type:ANIME, isAdult:false")
        args["genre"]?.takeIf { it.isNotBlank() }?.let { filters.append(", genre:\"${it.replace("\"", "")}\"") }
        val sort: String
        when (catalogId) {
            "hamura-trending" -> sort = "TRENDING_DESC"
            "hamura-season" -> { sort = "POPULARITY_DESC"; filters.append(", season:$season, seasonYear:$year") }
            "hamura-popular" -> sort = "POPULARITY_DESC"
            "hamura-top" -> { sort = "SCORE_DESC"; filters.append(", averageScore_greater:60") }
            "hamura-next" -> { sort = "POPULARITY_DESC"; filters.append(", season:$nSeason, seasonYear:$nYear") }
            "hamura-movies" -> { sort = "POPULARITY_DESC"; filters.append(", format:MOVIE") }
            "hamura-search" -> {
                val q = args["search"].orEmpty().replace("\"", "").trim()
                if (q.isEmpty()) return buildJsonObject { putJsonArray("metas") {} }
                sort = "SEARCH_MATCH"; filters.append(", search:\"$q\"")
            }
            else -> return buildJsonObject { putJsonArray("metas") {} }
        }
        val query = "query { Page(page:$page, perPage:$PAGE) { media($filters, sort:[$sort]) { $FIELDS } } }"
        val root = anilist(query)
        val media = root["data"]?.jsonObject?.get("Page")?.jsonObject?.get("media")?.jsonArray ?: JsonArray(emptyList())
        return buildJsonObject {
            putJsonArray("metas") { media.forEach { add(preview(it.jsonObject)) } }
        }
    }

    private fun preview(m: JsonObject): JsonObject = buildJsonObject {
        put("id", "anilist:${m.str("id")}")
        put("type", "series")
        put("name", title(m))
        cover(m)?.let { put("poster", it); put("posterShape", "poster") }
        (m.str("bannerImage") ?: cover(m))?.let { put("background", it) }
        clean(m.str("description"))?.let { put("description", it) }
        year(m)?.let { put("releaseInfo", it.toString()) }
        score(m)?.let { put("imdbRating", it) }
        putJsonArray("genres") { m.strList("genres").forEach { add(JsonPrimitive(it)) } }
    }

    // ---------------- meta ----------------

    private suspend fun meta(id: String): JsonObject {
        val aid = id.removePrefix("anilist:").substringBefore(':').toIntOrNull() ?: error("ID de anime inválido: $id")
        val query = """query { Media(id:$aid, type:ANIME) { $FIELDS
            idMal nextAiringEpisode{episode} trailer{id site} studios(isMain:true){nodes{name}} } }"""
        val (root, ids) = coroutineScope {
            val a = async { anilist(query) }
            val k = async { withTimeoutOrNull(3_500) { kitsuId(aid.toString()) } }
            val r = async { withTimeoutOrNull(3_500) { armIds(aid.toString()) } }
            val rootJson = a.await()
            val kid = k.await()
            val arm = r.await()
            rootJson to Triple(kid ?: arm?.kitsu, arm?.imdb, arm?.mal)
        }
        val m = root["data"]?.jsonObject?.get("Media")?.jsonObject ?: error("Anime não encontrado")
        val kitsu = ids.first
        AnimeIds.put(AnimeIds.Entry(aid.toString(), kitsu, m.str("idMal") ?: ids.third, ids.second))
        val aired = (m["nextAiringEpisode"] as? JsonObject)?.get("episode")?.jsonPrimitive?.intOrNull?.minus(1)
        val total = m["episodes"]?.jsonPrimitive?.intOrNull ?: aired
        val isMovie = m.str("format") == "MOVIE"
        val count = (if (isMovie) 1 else total ?: 1).coerceIn(1, 2000)
        val prefix = if (kitsu != null) "kitsu:$kitsu" else "anilist:$aid"
        return buildJsonObject {
            put("id", "anilist:$aid")
            put("type", "series")
            put("name", title(m))
            cover(m)?.let { put("poster", it) }
            (m.str("bannerImage") ?: cover(m))?.let { put("background", it) }
            clean(m.str("description"))?.let { put("description", it) }
            year(m)?.let { put("releaseInfo", it.toString()) }
            score(m)?.let { put("imdbRating", it) }
            m["duration"]?.jsonPrimitive?.intOrNull?.let { put("runtime", "$it min") }
            put("status", if (m.str("status") == "RELEASING") "Continuing" else "Ended")
            putJsonArray("genres") { m.strList("genres").forEach { add(JsonPrimitive(it)) } }
            (m["trailer"] as? JsonObject)?.let { t ->
                if (t.str("site").equals("youtube", true) && t.str("id") != null) {
                    putJsonArray("trailers") { add(buildJsonObject { put("source", t.str("id")!!); put("type", "Trailer") }) }
                }
            }
            val studios = (m["studios"] as? JsonObject)?.get("nodes")?.jsonArray?.mapNotNull { (it as? JsonObject)?.str("name") }.orEmpty()
            if (studios.isNotEmpty()) putJsonArray("links") {
                studios.forEach { add(buildJsonObject { put("name", it); put("category", "Studio"); put("url", "https://anilist.co/anime/$aid") }) }
            }
            putJsonArray("videos") {
                for (n in 1..count) add(buildJsonObject {
                    put("id", "$prefix:$n")
                    put("title", if (isMovie) "Filme" else "Episódio $n")
                    put("season", 1)
                    put("episode", n)
                    cover(m)?.let { put("thumbnail", it) }
                })
            }
        }
    }

    // ---------------- rede ----------------

    private suspend fun anilist(query: String): JsonObject {
        val body = buildJsonObject { put("query", query) }.toString()
        val text = httpPostJsonWithHeaders(ANILIST, body, mapOf("Accept" to "application/json"))
        return json.parseToJsonElement(text).jsonObject
    }

    /** ID do Kitsu a partir do ID do AniList (API pública de mapeamentos do Kitsu). Guarda o resultado em memória. */
    private suspend fun kitsuId(anilistId: String): String? {
        kitsuCache[anilistId]?.let { return it }
        return try {
            val url = "https://kitsu.io/api/edge/mappings?filter%5BexternalSite%5D=anilist%2Fanime&filter%5BexternalId%5D=$anilistId&include=item"
            val text = httpGetTextWithHeaders(url, mapOf("Accept" to "application/vnd.api+json"))
            val id = json.parseToJsonElement(text).jsonObject["data"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("relationships")?.jsonObject?.get("item")?.jsonObject?.get("data")?.jsonObject?.str("id")
            if (id != null) kitsuCache[anilistId] = id
            id
        } catch (e: Exception) { null }
    }

    /** IDs do mesmo anime em outros catálogos (serviço público de mapeamento "ARM"). Falha em silêncio. */
    private suspend fun armIds(anilistId: String): AnimeIds.Entry? = try {
        val text = httpGetText("https://arm.haglund.dev/api/v2/ids?source=anilist&id=$anilistId")
        val o = json.parseToJsonElement(text).jsonObject
        AnimeIds.Entry(anilistId, o.str("kitsu"), o.str("myanimelist"), o.str("imdb"))
    } catch (e: Exception) { null }

    // ---------------- utilidades ----------------

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun JsonObject.strList(key: String): List<String> =
        (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

    private fun title(m: JsonObject): String {
        val t = m["title"] as? JsonObject
        return t?.str("english") ?: t?.str("romaji") ?: "Sem título"
    }

    private fun cover(m: JsonObject): String? {
        val c = m["coverImage"] as? JsonObject
        return c?.str("extraLarge") ?: c?.str("large")
    }

    private fun year(m: JsonObject): Int? =
        m["seasonYear"]?.jsonPrimitive?.intOrNull ?: ((m["startDate"] as? JsonObject)?.get("year") as? JsonPrimitive)?.intOrNull

    private fun score(m: JsonObject): String? =
        m["averageScore"]?.jsonPrimitive?.doubleOrNull?.let { (it / 10.0).toString().let { s -> if (s.length > 3) s.take(3) else s } }

    private fun clean(html: String?): String? =
        html?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")?.replace(Regex("<[^>]+>"), "")?.trim()?.takeIf { it.isNotBlank() }

    private fun decode(s: String): String {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) { out.add(v.toByte()); i += 3; continue }
            }
            if (c == '+') out.add(' '.code.toByte()) else out.addAll(c.toString().encodeToByteArray().toList())
            i++
        }
        return out.toByteArray().decodeToString()
    }

    /** (estação, ano) da temporada atual (+ [offset] temporadas). */
    private fun currentSeason(offset: Int): Pair<String, Int> {
        val ms = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val days = ms / 86_400_000L
        // data civil a partir de dias desde 1970 (algoritmo de Howard Hinnant)
        val z = days + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val month = (mp + if (mp < 10) 3 else -9).toInt()
        val year = (yoe + era * 400 + if (month <= 2) 1 else 0).toInt()
        val names = listOf("WINTER", "SPRING", "SUMMER", "FALL")
        val idx = (month - 1) / 3 + offset
        return names[idx % 4] to year + idx / 4
    }
}
