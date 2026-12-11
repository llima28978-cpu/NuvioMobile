package com.nuvio.app.features.player

private fun AddonSubtitle.isPortuguese(): Boolean {
    val l = language.trim().lowercase()
    return l == "pt" || l == "por" || l == "pob" || l.startsWith("pt-") || l.startsWith("pt_") ||
        l.startsWith("por") || l.contains("portug")
}

private fun AddonSubtitle.isBrazilian(): Boolean {
    val l = language.trim().lowercase()
    val d = "$l ${display.lowercase()} ${label.orEmpty().lowercase()}"
    return l == "pob" || l.endsWith("br") || d.contains("brazil") || d.contains("brasil")
}

/** Legenda gerada na hora por tradução automática (pode falhar com "limite de traduções"). */
private fun AddonSubtitle.isOnDemandTranslation(): Boolean {
    val d = "$url ${display.lowercase()} ${label.orEmpty().lowercase()} ${title.orEmpty().lowercase()}".lowercase()
    return d.contains("translate") || d.contains("make portuguese") || d.contains("machine")
}

/**
 * Lista enxuta: só português, e uma legenda por addon (a melhor: arquivo real antes de tradução
 * automática, pt-BR antes de pt). Se não houver nenhuma em português, mostra a lista original.
 */
internal fun nexosCleanAddonSubtitles(all: List<AddonSubtitle>): List<AddonSubtitle> {
    val pt = all.filter { it.isPortuguese() }
    if (pt.isEmpty()) return all
    return pt
        .groupBy { it.addonName ?: "" }
        .values
        .map { group ->
            group.sortedWith(
                compareBy<AddonSubtitle> { it.isOnDemandTranslation() }.thenBy { !it.isBrazilian() },
            ).first()
        }
        .sortedBy { !it.isBrazilian() }
        .take(1)
        .map { it.copy(display = "LEGENDA PT", label = null, title = null, addonName = null) }
}
