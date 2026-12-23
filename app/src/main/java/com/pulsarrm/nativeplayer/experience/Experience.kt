package com.pulsarrm.nativeplayer.experience

/**
 * Descripción de una experiencia del catálogo. Una experiencia es una identidad visual completa (paleta, navegación,
 * reproductor, controles…) con ajustes propios; NO es un tema de colores y no toca datos, reproducción ni audio.
 *
 * Para añadir una experiencia nueva: crear su módulo (como [VinylExperience]), registrarla en [ExperienceCatalog] y
 * resolver su identidad en las capas que la consumen (ver `ExperienceManager.active`). Mientras una experiencia no esté
 * implementada NO debe aparecer en el catálogo.
 */
data class ExperienceDefinition(
    val id: String,
    val name: String,
    val tagline: String,
    val description: String
)

/** Catálogo de experiencias DISPONIBLES (implementadas). Hoy solo existe Vinyl. */
object ExperienceCatalog {
    val all: List<ExperienceDefinition> get() = listOf(VinylExperience.definition)

    fun byId(id: String?): ExperienceDefinition? = all.firstOrNull { it.id == id }
}
