package com.nuvio.app.features.profiles

import androidx.compose.runtime.staticCompositionLocalOf

/** Abre a galeria do aparelho. Entrega "file://..." de uma cópia local da imagem, ou null se cancelou. */
interface GalleryPicker {
    fun pick(onResult: (String?) -> Unit)
}

val LocalGalleryPicker = staticCompositionLocalOf<GalleryPicker?> { null }
