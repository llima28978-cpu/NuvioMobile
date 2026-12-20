package com.nuvio.app.features.addons

internal suspend fun fetchAddonResponseText(
    url: String,
    forceRefresh: Boolean = false,
): String =
    if (HamuraAnimeAddon.handles(url) || url == HamuraAnimeAddon.MANIFEST_URL) {
        // Addon embutido (catálogo de animes do AniList): atendido localmente, sem servidor.
        HamuraAnimeAddon.respond(url)
    } else if (forceRefresh) {
        httpGetTextWithHeaders(
            url = url,
            headers = mapOf("Cache-Control" to "no-cache"),
        )
    } else {
        httpGetText(url)
    }
