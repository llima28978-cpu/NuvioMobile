package com.nuvio.app.features.profiles

import androidx.compose.runtime.staticCompositionLocalOf

/** Abre a galeria do aparelho. Entrega "file://..." de uma cópia local da imagem, ou null se cancelou. */
interface GalleryPicker {
    fun pick(onResult: (String?) -> Unit)

    /** Envia uma foto local (file:///) para o servidor e devolve a URL pública (ou null se falhar). */
    fun upload(fileUrl: String, onResult: (String?) -> Unit) { onResult(null) }
}

val LocalGalleryPicker = staticCompositionLocalOf<GalleryPicker?> { null }
