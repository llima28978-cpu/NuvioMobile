package com.nuvio.app.features.nexosai

import com.nuvio.app.core.prefs.NexosPrefs
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.httpPostJsonWithHeaders
import com.nuvio.app.features.library.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class AiResult(
    val id: String,
    val type: String,
    val name: String,
    val poster: String?,
    val year: String?,
)

data class AiMessage(
    val fromUser: Boolean,
    val text: String,
    val results: List<AiResult> = emptyList(),
    val isError: Boolean = false,
)

/** NEXOS AI: assistente (Gemini) que sugere títulos e os encontra no catálogo do Cinemeta. */
object NexosAi {
    private const val KEY_API = "nx_ai_key"
    private const val KEY_MODEL = "nx_ai_model"
    const val DEFAULT_MODEL = "gemini-flash-latest"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _messages = MutableStateFlow<List<AiMessage>>(emptyList())
    val messages: StateFlow<List<AiMessage>> = _messages.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Definido pela navegação do app: abre a tela de detalhes de um título. */
    var openDetails: ((type: String, id: String, title: String) -> Unit)? = null

    var apiKey: String
        get() = NexosPrefs.get(KEY_API).orEmpty()
        set(value) { NexosPrefs.put(KEY_API, value.trim()) }

    var model: String
        get() = NexosPrefs.get(KEY_MODEL)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL
        set(value) { NexosPrefs.put(KEY_MODEL, value.trim()) }

    fun clearChat() { _messages.value = emptyList() }

    private fun systemPrompt(): String {
        val favorites = runCatching {
            LibraryRepository.uiState.value.items.take(25).joinToString(", ") { it.name }
        }.getOrDefault("")
        return buildString {
            append("Você é o NEXOS AI, assistente do app de streaming NEXOS STREM. ")
            append("Ajude a achar filmes, séries e animes: por descrição de enredo, gênero, ator, diretor, ")
            append("recomendações personalizadas, conteúdos parecidos e perguntas sobre obras. ")
            append("Responda sempre em português do Brasil, de forma curta e amigável. ")
            append("Responda SOMENTE com um JSON no formato: ")
            append("{\"reply\":\"texto da resposta\",\"titles\":[{\"title\":\"nome original ou internacional\",\"year\":2010,\"type\":\"movie ou series\"}]}. ")
            append("Em titles coloque até 8 títulos reais que existem (use [] se a pergunta não pede títulos). ")
            append("Animes têm type series (ou movie se for filme). Nunca invente títulos. ")
            if (favorites.isNotBlank()) {
                append("Favoritos do usuário (use para personalizar): $favorites.")
            }
        }
    }

    suspend fun ask(text: String) {
        val question = text.trim()
        if (question.isEmpty() || _busy.value) return
        val key = apiKey
        _messages.value = _messages.value + AiMessage(fromUser = true, text = question)
        if (key.isBlank()) {
            _messages.value = _messages.value + AiMessage(
                false,
                "Falta a chave do Gemini. Toque na engrenagem no topo e cole sua chave (grátis no Google AI Studio).",
                isError = true,
            )
            return
        }
        _busy.value = true
        try {
            val body = buildJsonObject {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", systemPrompt()) }) })
                })
                put("contents", buildJsonArray {
                    // Últimas mensagens como contexto.
                    _messages.value.takeLast(10).forEach { m ->
                        add(buildJsonObject {
                            put("role", if (m.fromUser) "user" else "model")
                            put("parts", buildJsonArray { add(buildJsonObject { put("text", m.text) }) })
                        })
                    }
                })
                put("generationConfig", buildJsonObject {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.7)
                })
            }
            val raw = httpPostJsonWithHeaders(
                url = "https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent",
                body = body.toString(),
                headers = mapOf("x-goog-api-key" to key, "Content-Type" to "application/json"),
            )
            val root = json.parseToJsonElement(raw).jsonObject
            val answer = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?: error("sem resposta")
            val parsed = runCatching { json.parseToJsonElement(answer.trim().removeSurrounding("```json", "```").trim()).jsonObject }
                .getOrNull()
            val reply = parsed?.get("reply")?.jsonPrimitive?.contentOrNull ?: answer
            val titles = parsed?.get("titles")?.let { it as? JsonArray }.orEmpty()
            val results = resolveTitles(titles)
            _messages.value = _messages.value + AiMessage(false, reply, results)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val friendly = when {
                msg.contains("400") || msg.contains("403") || msg.contains("API key", true) ->
                    "A chave do Gemini parece inválida. Confira nas configurações (engrenagem)."
                msg.contains("429") -> "Limite de uso do Gemini atingido. Tente de novo em instantes."
                else -> "Não consegui falar com o Gemini agora. Verifique a internet e a chave."
            }
            _messages.value = _messages.value + AiMessage(false, friendly, isError = true)
        } finally {
            _busy.value = false
        }
    }

    private suspend fun resolveTitles(titles: List<JsonElement>): List<AiResult> = coroutineScope {
        titles.take(8).map { el ->
            async {
                val o = el as? JsonObject ?: return@async null
                val title = o["title"]?.jsonPrimitive?.contentOrNull ?: return@async null
                val year = o["year"]?.jsonPrimitive?.intOrNull
                val type = if (o["type"]?.jsonPrimitive?.contentOrNull == "movie") "movie" else "series"
                searchCinemeta(title, year, type)
            }
        }.mapNotNull { runCatching { it.await() }.getOrNull() }.distinctBy { it.id }
    }

    private suspend fun searchCinemeta(title: String, year: Int?, type: String): AiResult? {
        val query = encode(title)
        for (t in listOf(type, if (type == "movie") "series" else "movie")) {
            val text = runCatching {
                httpGetText("https://v3-cinemeta.strem.io/catalog/$t/top/search=$query.json")
            }.getOrNull() ?: continue
            val metas = runCatching { json.parseToJsonElement(text).jsonObject["metas"]?.jsonArray }.getOrNull() ?: continue
            val list = metas.mapNotNull { it as? JsonObject }
            val pick = list.firstOrNull { m ->
                year != null && m["releaseInfo"]?.jsonPrimitive?.contentOrNull?.startsWith(year.toString()) == true
            } ?: list.firstOrNull() ?: continue
            val id = pick["id"]?.jsonPrimitive?.contentOrNull ?: continue
            return AiResult(
                id = id,
                type = pick["type"]?.jsonPrimitive?.contentOrNull ?: t,
                name = pick["name"]?.jsonPrimitive?.contentOrNull ?: title,
                poster = pick["poster"]?.jsonPrimitive?.contentOrNull,
                year = pick["releaseInfo"]?.jsonPrimitive?.contentOrNull,
            )
        }
        return null
    }

    private fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 128 || ch in "-_.~") append(ch)
            else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
    }
}
